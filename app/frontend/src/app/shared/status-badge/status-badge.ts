import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type BadgeTone = 'success' | 'warning' | 'error' | 'accent' | 'neutral';

/** A pill chip in the brand status colours (design-guidelines "Status pills"). Colours come from theme variables only. */
@Component({
  selector: 'app-status-badge',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[attr.data-tone]': 'tone()' },
  template: '{{ label() }}',
  styles: `
    :host {
      display: inline-block;
      padding: 4px 12px;
      border-radius: var(--hsdc-radius-pill);
      font: var(--mat-sys-label-large);
      font-weight: 700;
      white-space: nowrap;
      background: var(--mat-sys-surface-container);
      color: var(--mat-sys-on-surface-variant);
    }
    :host([data-tone='success']) {
      background: var(--hsdc-success-bg);
      color: var(--hsdc-success);
    }
    :host([data-tone='warning']) {
      background: var(--hsdc-warning-bg);
      color: var(--hsdc-warning);
    }
    :host([data-tone='error']) {
      background: var(--hsdc-error-bg);
      color: var(--hsdc-error);
    }
    :host([data-tone='accent']) {
      background: transparent;
      color: var(--hsdc-accent);
      box-shadow: inset 0 0 0 1px var(--hsdc-accent);
    }
  `,
})
export class StatusBadge {
  readonly label = input.required<string>();
  readonly tone = input<BadgeTone>('neutral');
}
