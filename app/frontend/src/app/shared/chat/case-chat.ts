import {
  ChangeDetectionStrategy,
  Component,
  afterRenderEffect,
  effect,
  inject,
  input,
  output,
  untracked,
  viewChild,
  ElementRef,
} from '@angular/core';
import { MessageView } from '../../features/case/case.model';
import { CaseChatStore } from './case-chat.store';
import { ChatComposer } from './chat-composer';
import { ChatMessage } from './chat-message';

/** The case conversation: saved messages, the streaming reply and the composer (ADR-005 section 3.6, Chat). */
@Component({
  selector: 'app-case-chat',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [CaseChatStore],
  imports: [ChatMessage, ChatComposer],
  template: `
    <div class="messages" #list>
      @for (item of store.items(); track item.key) {
        <app-chat-message [message]="item" [retryDisabled]="store.streaming()" (retry)="store.retry(item)" />
      } @empty {
        <p class="empty">{{ retrying() ? 'Przygotowuję propozycję…' : 'Brak wiadomości' }}</p>
      }
    </div>
    <app-chat-composer
      [(draft)]="store.draft"
      [max]="store.max()"
      [streaming]="store.streaming()"
      [error]="store.error()"
      (send)="store.send($event)"
      (stop)="store.stop()"
    />
  `,
  styles: `
    :host {
      display: grid;
      gap: 16px;
      min-width: 0;
    }
    .messages {
      display: flex;
      flex-direction: column;
      gap: 12px;
      max-height: 65vh;
      overflow-y: auto;
      padding: 4px;
    }
    .empty {
      margin: 0;
      color: var(--mat-sys-on-surface-variant);
    }
  `,
})
export class CaseChat {
  protected readonly store = inject(CaseChatStore);

  readonly caseId = input.required<string>();
  /** `CaseView.messages`. */
  readonly messages = input<MessageView[] | null>(null);
  /** The retry of a failed stage is running, so the first message is still being prepared. */
  readonly retrying = input(false);
  /** Ask the owner to reload the case (after *Stop*, so the saved STOPPED row replaces the local bubble). */
  readonly reload = output<void>();

  private readonly list = viewChild.required<ElementRef<HTMLElement>>('list');

  constructor() {
    this.store.onStopped = () => this.reload.emit();
    effect(() => this.store.caseId.set(this.caseId()));
    effect(() => {
      const messages = this.messages();
      untracked(() => this.store.setSaved(messages));
    });
    afterRenderEffect(() => {
      this.store.items();
      const el = this.list().nativeElement;
      el.scrollTop = el.scrollHeight;
    });
  }
}
