import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { StageStep } from './stage-steps';

/** The 4-stage progress list: spinner while running, check when done, error icon when failed (ADR-005 section 3.6). */
@Component({
  selector: 'app-stage-progress',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MatIconModule, MatProgressSpinnerModule],
  template: `
    <ol aria-live="polite">
      @for (step of steps(); track step.code) {
        <li [attr.data-state]="step.state">
          <span class="marker">
            @switch (step.state) {
              @case ('running') {
                <mat-progress-spinner mode="indeterminate" [diameter]="20" aria-label="W trakcie" />
              }
              @case ('done') {
                <mat-icon fontSet="material-symbols-outlined" class="done">check_circle</mat-icon>
              }
              @case ('failed') {
                <mat-icon fontSet="material-symbols-outlined" class="failed">error</mat-icon>
              }
              @default {
                <mat-icon fontSet="material-symbols-outlined" class="pending">radio_button_unchecked</mat-icon>
              }
            }
          </span>
          <span class="label">{{ step.label }}</span>
        </li>
      }
    </ol>
  `,
  styles: `
    ol {
      list-style: none;
      margin: 0;
      padding: 0;
      display: grid;
      gap: 8px;
    }
    li {
      display: flex;
      align-items: center;
      gap: 12px;
    }
    .marker {
      display: inline-flex;
      width: 24px;
      height: 24px;
      align-items: center;
      justify-content: center;
    }
    .done {
      color: var(--hsdc-success);
    }
    .failed {
      color: var(--hsdc-error);
    }
    .pending {
      color: var(--mat-sys-outline);
    }
    li[data-state='pending'] .label {
      color: var(--mat-sys-on-surface-variant);
    }
    li[data-state='running'] .label {
      font-weight: 700;
    }
  `,
})
export class StageProgress {
  readonly steps = input.required<StageStep[]>();
}
