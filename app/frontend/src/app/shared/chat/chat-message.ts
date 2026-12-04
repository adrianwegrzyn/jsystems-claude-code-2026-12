import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MarkdownComponent } from 'ngx-markdown';
import { ChatItem, FAILED_TEXT, STOPPED_TEXT } from './chat.model';
import { splitSections } from './markdown-sections';
import { ToolChip } from './tool-chip';

/**
 * One bubble. Assistant text is Markdown rendered through ngx-markdown with its default DomSanitizer
 * sanitisation (D-005-3); user text is interpolated as plain text and never parsed.
 */
@Component({
  selector: 'app-chat-message',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MarkdownComponent, MatButtonModule, ToolChip],
  host: {
    '[attr.data-role]': 'message().role',
    '[attr.data-status]': 'message().status',
    '[attr.aria-busy]': "message().status === 'STREAMING' ? 'true' : null",
  },
  template: `
    @if (message().tools.length > 0) {
      <div class="tools">
        @for (tool of message().tools; track $index) {
          <app-tool-chip [label]="tool.label" />
        }
      </div>
    }
    @if (message().role === 'USER') {
      <p class="plain">{{ message().content }}</p>
    } @else if (message().kind === 'NOTE') {
      <p class="plain note">{{ message().content }}</p>
    } @else {
      @for (section of sections(); track $index) {
        <div class="section" [class.conflict]="section.conflict">
          <markdown [data]="section.markdown" />
        </div>
      }
      @if (message().status === 'STREAMING' && !message().content) {
        <p class="waiting">Piszę odpowiedź…</p>
      }
    }
    @if (message().status === 'STOPPED') {
      <p class="status-line">{{ stoppedText }}</p>
    } @else if (message().status === 'FAILED') {
      <p class="status-line failed" role="alert">
        {{ failedText }}
        <button matButton type="button" [disabled]="retryDisabled()" (click)="retry.emit()">Ponów</button>
      </p>
    }
  `,
  styles: `
    :host {
      display: block;
      max-width: 85%;
      padding: 12px 16px;
      border-radius: var(--hsdc-radius-card);
      background: var(--mat-sys-surface);
      box-shadow: var(--hsdc-shadow-card-soft);
      overflow-wrap: anywhere;
    }
    :host([data-role='USER']) {
      align-self: flex-end;
      // Neutral grey from the tokens: the maroon primary-container is pink and reads like the error state.
      background: var(--mat-sys-surface-container);
      color: var(--mat-sys-on-surface);
    }
    :host([data-role='ASSISTANT']) {
      align-self: flex-start;
    }
    .tools {
      display: flex;
      flex-wrap: wrap;
      gap: 6px;
      margin-bottom: 8px;
    }
    .plain {
      margin: 0;
      white-space: pre-wrap;
    }
    .note {
      font-style: italic;
      color: var(--mat-sys-on-surface-variant);
    }
    .waiting {
      margin: 0;
      color: var(--mat-sys-on-surface-variant);
    }
    .section + .section {
      margin-top: 8px;
    }
    .conflict {
      padding: 8px 12px;
      border-radius: var(--hsdc-radius-sm);
      background: var(--hsdc-warning-bg);
      // Body text keeps the readable surface colour: the warning orange on its own background is
      // below WCAG AA for paragraphs (guidelines use it only for short status pills).
      box-shadow: inset 4px 0 0 var(--hsdc-warning);
    }
    .section ::ng-deep h3 {
      margin: 0 0 4px;
      font: var(--mat-sys-title-small);
      font-weight: 800;
      color: var(--mat-sys-primary);
    }
    .section ::ng-deep p {
      margin: 0 0 8px;
    }
    .section ::ng-deep :last-child {
      margin-bottom: 0;
    }
    .section ::ng-deep ul,
    .section ::ng-deep ol {
      margin: 0 0 8px;
      padding-left: 20px;
    }
    .status-line {
      display: flex;
      align-items: center;
      gap: 8px;
      margin: 8px 0 0;
      font: var(--mat-sys-label-medium);
      color: var(--mat-sys-on-surface-variant);
    }
    .status-line.failed {
      color: var(--hsdc-error);
    }
  `,
})
export class ChatMessage {
  readonly message = input.required<ChatItem>();
  /** True while another reply streams; *Ponów* would be rejected by the backend (409). */
  readonly retryDisabled = input(false);
  readonly retry = output<void>();

  protected readonly stoppedText = STOPPED_TEXT;
  protected readonly failedText = FAILED_TEXT;
  protected readonly sections = computed(() => splitSections(this.message().content));
}
