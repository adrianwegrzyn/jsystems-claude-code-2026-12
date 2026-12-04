import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { ConfigService } from '../../../core/config.service';
import { nextStepTone } from '../../../shared/status-badge/badge-tones';
import { StatusBadge } from '../../../shared/status-badge/status-badge';
import { Proposal } from '../case.model';

/** Section 5: the next-step badge with the one-line reason. */
@Component({
  selector: 'app-next-step',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusBadge],
  template: `
    @if (proposal(); as p) {
      <app-status-badge [label]="label()" [tone]="tone()" />
      <p class="reason">{{ p.reasonLine }}</p>
    }
  `,
  styles: `
    :host {
      display: block;
    }
    .reason {
      margin: 8px 0 0;
    }
  `,
})
export class NextStep {
  private readonly config = inject(ConfigService);

  readonly proposal = input.required<Proposal | null>();

  protected readonly label = computed(() => {
    const code = this.proposal()?.nextStep ?? '';
    return this.config.config()?.nextStepLabels[code] ?? code;
  });
  protected readonly tone = computed(() => nextStepTone(this.proposal()?.nextStep ?? ''));
}
