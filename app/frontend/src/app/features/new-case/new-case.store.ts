import { HttpClient } from '@angular/common/http';
import { DestroyRef, Injectable, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { Subscription, firstValueFrom } from 'rxjs';
import { toApiError } from '../../core/api-error';
import { ConfigService } from '../../core/config.service';
import { SseClient } from '../../core/sse-client';
import { SseEvent } from '../../core/sse-event';
import { StageStep, applyStageEvent, initialSteps } from '../../shared/stage-progress/stage-steps';
import { CaseSubmission, OrderLookup } from './new-case.model';

/** State of the new-case page (ADR-005 sections 3.3, 3.4, 3.6): order lookup and the streamed submission. */
@Injectable()
export class NewCaseStore {
  private readonly http = inject(HttpClient);
  private readonly sse = inject(SseClient);
  private readonly config = inject(ConfigService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly order = signal<OrderLookup | null>(null);
  readonly lookupLoading = signal(false);
  /** Backend text of a failed lookup (404 or 400). It never blocks submission. */
  readonly lookupError = signal<string | null>(null);

  readonly submitting = signal(false);
  readonly steps = signal<StageStep[]>([]);
  /** `fieldErrors` of a 400 on submit, keyed by JSON field name (plus `image`). */
  readonly fieldErrors = signal<Record<string, string>>({});
  readonly submitError = signal<string | null>(null);

  private lookupSequence = 0;
  private caseId: number | null = null;
  private finished = false;

  /**
   * Looks the order up; only the latest call is applied. Resolves to false when a newer call or
   * `clearOrder` superseded this one. A failed lookup leaves `order` null and sets `lookupError`.
   */
  async lookup(orderNumber: number): Promise<boolean> {
    const sequence = ++this.lookupSequence;
    this.lookupLoading.set(true);
    this.lookupError.set(null);
    this.order.set(null);
    try {
      const order = await firstValueFrom(this.http.get<OrderLookup>(`/api/orders/${orderNumber}`));
      if (sequence !== this.lookupSequence) {
        return false;
      }
      this.order.set(order);
    } catch (err) {
      if (sequence !== this.lookupSequence) {
        return false;
      }
      this.lookupError.set(toApiError(err).message);
    }
    this.lookupLoading.set(false);
    return true;
  }

  /** Forgets the loaded order and ignores a lookup that is still in flight. */
  clearOrder(): void {
    this.lookupSequence++;
    this.order.set(null);
    this.lookupError.set(null);
    this.lookupLoading.set(false);
  }

  clearLookupError(): void {
    this.lookupError.set(null);
  }

  /** Streams `POST /api/cases` (multipart). `done`, or a broken stream after `case`, navigates to the case. */
  submit(submission: CaseSubmission, image: File): Subscription | undefined {
    if (this.submitting()) {
      return undefined;
    }
    this.caseId = null;
    this.finished = false;
    this.fieldErrors.set({});
    this.submitError.set(null);
    this.steps.set(initialSteps(this.config.config()?.stageLabels ?? {}));
    this.submitting.set(true);

    const body = new FormData();
    body.append('case', new Blob([JSON.stringify(submission)], { type: 'application/json' }));
    body.append('image', image, image.name);

    return this.sse
      .stream({ url: '/api/cases', body })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (event) => this.onEvent(event),
        error: (err) => this.onFailure(err),
        complete: () => {
          if (!this.finished) {
            this.submitting.set(false);
          }
        },
      });
  }

  private onEvent(event: SseEvent): void {
    switch (event.type) {
      case 'case':
        this.caseId = event.caseId;
        break;
      case 'stage':
        this.steps.update((steps) => applyStageEvent(steps, event));
        break;
      case 'done':
        this.finish(event.caseId);
        break;
      case 'error':
        // The case is saved in every outcome (D-001-1), so it can still be opened.
        this.submitError.set(event.message);
        if (this.caseId !== null) {
          this.finish(this.caseId);
        } else {
          this.submitting.set(false);
        }
        break;
    }
  }

  private onFailure(err: unknown): void {
    const error = toApiError(err);
    if (error.status === 400 && Object.keys(error.fieldErrors).length > 0) {
      this.fieldErrors.set(error.fieldErrors);
    } else {
      this.submitError.set(error.message);
    }
    this.submitting.set(false);
  }

  /** The form stays disabled (submitting) while the router navigates away. */
  private finish(caseId: number): void {
    this.finished = true;
    void this.router.navigate(['/sprawa', caseId]);
  }
}
