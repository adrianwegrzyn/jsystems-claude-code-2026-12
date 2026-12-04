import { HttpClient, HttpErrorResponse, httpResource } from '@angular/common/http';
import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { firstValueFrom } from 'rxjs';
import { toApiError } from '../../core/api-error';
import { ConfigService } from '../../core/config.service';
import { SseClient } from '../../core/sse-client';
import { SseEvent } from '../../core/sse-event';
import { StageStep, applyStageEvent, initialSteps } from '../../shared/stage-progress/stage-steps';
import { CaseView, DecisionRequest } from './case.model';

/** State of the case screen (ADR-005 section 3.3): the view (GET), decision commands and the retry stream. */
@Injectable()
export class CaseStore {
  private readonly http = inject(HttpClient);
  private readonly sse = inject(SseClient);
  private readonly config = inject(ConfigService);
  private readonly destroyRef = inject(DestroyRef);

  /** The `:id` route parameter; the page sets it. */
  readonly id = signal<string | undefined>(undefined);

  private readonly resource = httpResource<CaseView>(() => {
    const id = this.id();
    return id ? `/api/cases/${id}` : undefined;
  });

  readonly view = computed(() => (this.resource.hasValue() ? this.resource.value() : undefined));
  readonly loading = computed(() => this.resource.isLoading() && !this.view());
  readonly loadError = computed<string | null>(() => {
    const error = this.resource.error();
    return error ? toApiError(unwrap(error)).message : null;
  });

  /** A decision request is running. */
  readonly busy = signal(false);
  readonly decisionError = signal<string | null>(null);

  readonly retrying = signal(false);
  readonly retrySteps = signal<StageStep[]>([]);
  readonly retryError = signal<string | null>(null);

  confirm(): Promise<void> {
    return this.decide({ action: 'CONFIRM' });
  }

  saveManual(decision: string, justification: string): Promise<void> {
    return this.decide({ action: 'MANUAL', decision: decision as DecisionRequest['decision'], justification });
  }

  /** Reruns the failed stage and the ones after it; stage events drive the progress list, `done` reloads the case. */
  retry(): void {
    const id = this.id();
    if (!id || this.retrying()) {
      return;
    }
    this.retryError.set(null);
    this.retrySteps.set(initialSteps(this.config.config()?.stageLabels ?? {}, this.view()?.failedStage ?? undefined));
    this.retrying.set(true);
    this.sse
      .stream({ url: `/api/cases/${id}/retry` })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (event) => this.onRetryEvent(event),
        error: (err) => {
          this.retryError.set(toApiError(err).message);
          this.retrying.set(false);
        },
        complete: () => this.retrying.set(false),
      });
  }

  reload(): void {
    this.resource.reload();
  }

  private onRetryEvent(event: SseEvent): void {
    if (event.type === 'stage') {
      this.retrySteps.update((steps) => applyStageEvent(steps, event));
    } else if (event.type === 'done') {
      this.retrying.set(false);
      this.reload();
    } else if (event.type === 'error') {
      this.retryError.set(event.message);
      this.retrying.set(false);
      this.reload();
    }
  }

  private async decide(request: DecisionRequest): Promise<void> {
    const id = this.id();
    if (!id || this.busy()) {
      return;
    }
    this.decisionError.set(null);
    this.busy.set(true);
    try {
      const view = await firstValueFrom(this.http.post<CaseView>(`/api/cases/${id}/decision`, request));
      this.resource.set(view);
    } catch (err) {
      this.decisionError.set(toApiError(err).message);
    } finally {
      this.busy.set(false);
    }
  }
}

/** `resource` may wrap a non-Error rejection (an `HttpErrorResponse`) in an Error with a `cause`. */
function unwrap(error: unknown): unknown {
  if (error instanceof HttpErrorResponse) {
    return error;
  }
  const cause = (error as { cause?: unknown } | null)?.cause;
  return cause instanceof HttpErrorResponse ? cause : error;
}
