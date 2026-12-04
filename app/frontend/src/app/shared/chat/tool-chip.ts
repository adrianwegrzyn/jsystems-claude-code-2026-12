import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** Inline chip for a tool call of the agent, e.g. "Sprawdzam historię klienta". */
@Component({
  selector: 'app-tool-chip',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: '{{ label() }}',
  styles: `
    :host {
      display: inline-block;
      padding: 2px 12px;
      border-radius: var(--hsdc-radius-pill);
      background: var(--mat-sys-surface-container);
      color: var(--mat-sys-on-surface-variant);
      font: var(--mat-sys-label-medium);
    }
  `,
})
export class ToolChip {
  readonly label = input.required<string>();
}
