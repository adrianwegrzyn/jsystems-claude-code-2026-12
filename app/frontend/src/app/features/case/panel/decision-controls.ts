import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { ConfigService } from '../../../core/config.service';
import { CaseView } from '../case.model';

export const JUSTIFICATION_MAX = 2000;
export const JUSTIFICATION_REQUIRED = 'Podaj uzasadnienie decyzji';
export const DECISION_REQUIRED = 'Wybierz decyzję';

export interface ManualDecision {
  decision: string;
  justification: string;
}

/** Final-decision controls (AC-38, AC-39) or the saved decision (AC-41). */
@Component({
  selector: 'app-decision-controls',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    DatePipe,
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
  ],
  template: `
    @if (view().status === 'PROCESSING') {
      <p class="note">Sprawa jest w trakcie przetwarzania. Decyzję można zapisać po zakończeniu analizy.</p>
    } @else if (view().status === 'CLOSED' && view().finalDecision; as final) {
      <dl class="saved">
        <dt>Decyzja</dt>
        <dd class="decision">{{ decisionLabel(final.decision) }}</dd>
        <dt>Źródło</dt>
        <dd>{{ final.source === 'AI' ? 'AI' : 'Konsultant' }}</dd>
        @if (final.justification) {
          <dt>Uzasadnienie</dt>
          <dd>{{ final.justification }}</dd>
        }
        <dt>Czas</dt>
        <dd>{{ final.decidedAt | date: 'yyyy-MM-dd HH:mm' }}</dd>
      </dl>
    } @else {
      @if (!showForm()) {
        <div class="actions">
          <button matButton="filled" type="button" [disabled]="busy()" (click)="confirmed.emit()">
            Zatwierdź decyzję
          </button>
          <button matButton="outlined" type="button" [disabled]="busy()" (click)="changing.set(true)">
            Zmień decyzję
          </button>
        </div>
      } @else {
        <form class="manual" [formGroup]="form" (ngSubmit)="submit()">
          <mat-form-field appearance="outline">
            <mat-label>Decyzja</mat-label>
            <mat-select formControlName="decision" (selectionChange)="decisionMessage.set(null)">
              @for (option of options(); track option.code) {
                <mat-option [value]="option.code">{{ option.label }}</mat-option>
              }
            </mat-select>
          </mat-form-field>
          @if (decisionMessage(); as message) {
            <p class="field-error">{{ message }}</p>
          }
          <mat-form-field appearance="outline">
            <mat-label>Uzasadnienie</mat-label>
            <textarea
              matInput
              rows="4"
              formControlName="justification"
              [attr.maxlength]="max"
              (input)="justificationMessage.set(null)"
            ></textarea>
            <mat-hint align="end">{{ length() }} / {{ max }}</mat-hint>
          </mat-form-field>
          @if (justificationMessage(); as message) {
            <p class="field-error">{{ message }}</p>
          }
          <div class="actions">
            <button matButton="filled" type="submit" [disabled]="busy()">Zapisz decyzję</button>
            @if (canConfirm()) {
              <button matButton type="button" [disabled]="busy()" (click)="changing.set(false)">Anuluj</button>
            }
          </div>
        </form>
      }
      @if (error(); as message) {
        <p class="request-error" role="alert">{{ message }}</p>
      }
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .actions {
      display: flex;
      gap: 12px;
      flex-wrap: wrap;
    }
    .manual {
      display: grid;
      gap: 8px;
    }
    .field-error,
    .request-error {
      margin: 0;
      color: var(--hsdc-error);
      font: var(--mat-sys-body-small);
    }
    .request-error {
      margin-top: 12px;
      padding: 8px 12px;
      border-radius: var(--hsdc-radius-sm);
      background: var(--hsdc-error-bg);
    }
    .note {
      color: var(--mat-sys-on-surface-variant);
    }
    .saved {
      display: grid;
      grid-template-columns: max-content 1fr;
      gap: 4px 16px;
      margin: 0;
    }
    dt {
      color: var(--mat-sys-on-surface-variant);
    }
    dd {
      margin: 0;
      white-space: pre-wrap;
    }
    .decision {
      font-weight: 800;
    }
  `,
})
export class DecisionControls {
  private readonly config = inject(ConfigService);

  readonly view = input.required<CaseView>();
  readonly busy = input(false);
  readonly error = input<string | null>(null);

  readonly confirmed = output<void>();
  readonly saved = output<ManualDecision>();

  protected readonly max = JUSTIFICATION_MAX;
  protected readonly changing = signal(false);
  protected readonly decisionMessage = signal<string | null>(null);
  protected readonly justificationMessage = signal<string | null>(null);

  readonly form = new FormGroup({
    decision: new FormControl<string | null>(null),
    justification: new FormControl('', { nonNullable: true }),
  });

  private readonly justification = toSignal(this.form.controls.justification.valueChanges, {
    initialValue: '',
  });
  protected readonly length = computed(() => this.justification().length);

  readonly options = computed(() =>
    Object.entries(this.config.config()?.decisionLabels ?? {}).map(([code, label]) => ({ code, label })),
  );

  /** AC-38: one-click confirmation only for a ready proposal that has a decision. */
  protected readonly canConfirm = computed(() => {
    const view = this.view();
    return (
      view.status === 'AWAITING_DECISION' &&
      view.proposal?.nextStep === 'READY' &&
      view.proposal.decision !== null
    );
  });
  protected readonly showForm = computed(() => !this.canConfirm() || this.changing());

  protected decisionLabel(code: string): string {
    return this.config.config()?.decisionLabels[code] ?? code;
  }

  protected submit(): void {
    const decision = this.form.controls.decision.value;
    const justification = this.form.controls.justification.value.trim();
    this.decisionMessage.set(decision ? null : DECISION_REQUIRED);
    this.justificationMessage.set(justification ? null : JUSTIFICATION_REQUIRED);
    if (decision && justification) {
      this.saved.emit({ decision, justification });
    }
  }
}
