import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { StatusBadge } from '../status-badge/status-badge';

/** Probability bar: a plain element with `role="meter"`, the visible percentage and the threshold (ADR-005 section 3.6). */
@Component({
  selector: 'app-probability-bar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusBadge],
  template: `
    <div
      class="track"
      role="meter"
      aria-valuemin="0"
      aria-valuemax="100"
      [attr.aria-valuenow]="percent()"
      [attr.aria-valuetext]="percent() + '%'"
      [attr.aria-label]="'Prawdopodobieństwo ' + percent() + '%, próg ' + thresholdPercent() + '%'"
    >
      <div class="fill" [class.low]="low()" [style.width.%]="percent()"></div>
      <div class="mark" [style.left.%]="thresholdPercent()"></div>
    </div>
    <span class="value">{{ percent() }}%</span>
    <span class="threshold">próg {{ thresholdPercent() }}%</span>
    @if (low()) {
      <app-status-badge label="niska pewność" tone="warning" />
    }
  `,
  styles: `
    :host {
      display: flex;
      align-items: center;
      gap: 8px;
      flex-wrap: wrap;
    }
    .track {
      position: relative;
      flex: 1 1 80px;
      min-width: 80px;
      height: 8px;
      border-radius: var(--hsdc-radius-pill);
      background: var(--mat-sys-surface-container-high);
    }
    .fill {
      height: 100%;
      border-radius: inherit;
      background: var(--hsdc-success);
    }
    .fill.low {
      background: var(--hsdc-warning);
    }
    .mark {
      position: absolute;
      top: -3px;
      bottom: -3px;
      width: 2px;
      background: var(--mat-sys-on-surface);
    }
    .value {
      font-weight: 700;
    }
    .threshold {
      font: var(--mat-sys-label-small);
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class ProbabilityBar {
  /** 0..1 */
  readonly probability = input.required<number>();
  readonly threshold = input.required<number>();
  /** The backend flag; when absent, "below the threshold" is computed here. */
  readonly lowConfidence = input<boolean | undefined>(undefined);

  protected readonly percent = computed(() => Math.round(this.probability() * 100));
  protected readonly thresholdPercent = computed(() => Math.round(this.threshold() * 100));
  protected readonly low = computed(
    () => this.lowConfidence() ?? this.probability() < this.threshold(),
  );
}
