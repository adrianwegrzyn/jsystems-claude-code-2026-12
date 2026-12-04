import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { StageProgress } from '../../../shared/stage-progress/stage-progress';
import { StageStep } from '../../../shared/stage-progress/stage-steps';

/** Error state of the panel (AC-43, AC-44): the failed stage, *Spróbuj ponownie*, and the inline stage progress while retrying. */
@Component({
  selector: 'app-stage-failure',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatButtonModule, StageProgress],
  template: `
    <p class="failure">Etap {{ stageLabel() }} nie powiódł się</p>
    @if (retrying()) {
      <app-stage-progress [steps]="steps()" />
    }
    @if (error(); as message) {
      <p class="retry-error" role="alert">{{ message }}</p>
    }
    <button matButton="filled" type="button" [disabled]="retrying()" (click)="retry.emit()">
      Spróbuj ponownie
    </button>
  `,
  styles: `
    :host {
      display: grid;
      gap: 12px;
      justify-items: start;
    }
    p {
      margin: 0;
    }
    .failure {
      padding: 8px 12px;
      border-radius: var(--hsdc-radius-sm);
      background: var(--hsdc-error-bg);
      color: var(--hsdc-error);
      font-weight: 700;
    }
    .retry-error {
      color: var(--hsdc-error);
      font: var(--mat-sys-body-small);
    }
  `,
})
export class StageFailure {
  readonly stageLabel = input.required<string>();
  readonly steps = input.required<StageStep[]>();
  readonly retrying = input(false);
  readonly error = input<string | null>(null);
  readonly retry = output<void>();
}
