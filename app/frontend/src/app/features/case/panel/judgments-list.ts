import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { ConfigService } from '../../../core/config.service';
import { ProbabilityBar } from '../../../shared/probability-bar/probability-bar';
import { Judgment } from '../case.model';

/** Section 4: one row per Jev judgment (value, probability bar, threshold, "niska pewność"). */
@Component({
  selector: 'app-judgments-list',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ProbabilityBar],
  template: `
    <ul>
      @for (judgment of judgments(); track judgment.id) {
        <li>
          <div class="head">
            <span class="label">{{ judgment.id }} {{ judgment.labelPl }}</span>
            @if (judgment.applicable) {
              <span class="value">{{ valueLabel(judgment) }}</span>
            }
          </div>
          @if (judgment.applicable) {
            <app-probability-bar
              [probability]="judgment.probability"
              [threshold]="judgment.threshold"
              [lowConfidence]="judgment.lowConfidence"
            />
          } @else {
            <span class="na">nie dotyczy</span>
          }
        </li>
      }
    </ul>
  `,
  styles: `
    ul {
      list-style: none;
      margin: 0;
      padding: 0;
      display: grid;
      gap: 16px;
    }
    .head {
      display: flex;
      justify-content: space-between;
      gap: 8px;
      margin-bottom: 4px;
    }
    .value {
      font-weight: 700;
    }
    .na {
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class JudgmentsList {
  private readonly config = inject(ConfigService);

  readonly judgments = input.required<Judgment[]>();

  /** J3 holds a decision code and J4 a next-step code; J1/J2 hold TAK/NIE. */
  protected valueLabel(judgment: Judgment): string {
    const config = this.config.config();
    return (
      config?.decisionLabels[judgment.value] ?? config?.nextStepLabels[judgment.value] ?? judgment.value
    );
  }
}
