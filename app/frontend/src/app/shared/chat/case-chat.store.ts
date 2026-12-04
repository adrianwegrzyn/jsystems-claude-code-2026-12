import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { Subscription } from 'rxjs';
import { toApiError } from '../../core/api-error';
import { ConfigService } from '../../core/config.service';
import { SseClient } from '../../core/sse-client';
import { SseEvent } from '../../core/sse-event';
import { MessageView } from '../../features/case/case.model';
import { ChatItem, ChatRole, ChatStatus } from './chat.model';

/** After *Stop* the saved STOPPED row is fetched this long afterwards (AC-37 consistency). */
export const RELOAD_AFTER_STOP_MS = 1000;
const DEFAULT_MAX = 2000;

/**
 * State of the case conversation: the saved rows (`CaseView.messages`) followed by local bubbles created
 * while a reply streams. A fresh set of saved rows replaces the local bubbles when nothing is streaming.
 */
@Injectable()
export class CaseChatStore {
  private readonly sse = inject(SseClient);
  private readonly config = inject(ConfigService);

  readonly caseId = signal<string | undefined>(undefined);
  private readonly saved = signal<MessageView[] | null>(null);
  private readonly local = signal<ChatItem[]>([]);

  readonly streaming = signal(false);
  /** Backend `detail` of a rejected request (400/404/409), shown under the composer. */
  readonly error = signal<string | null>(null);
  readonly draft = signal('');

  /** Called about a second after *Stop*, so the owner can reload the case. */
  onStopped: () => void = () => undefined;

  readonly max = computed(() => this.config.config()?.limits.chatMessageMax ?? DEFAULT_MAX);
  readonly items = computed<ChatItem[]>(() => [
    ...(this.saved() ?? []).map(toItem),
    ...this.local(),
  ]);

  private subscription: Subscription | null = null;
  private reloadTimer: ReturnType<typeof setTimeout> | null = null;
  private counter = 0;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.subscription?.unsubscribe();
      this.clearReloadTimer();
    });
  }

  setSaved(messages: MessageView[] | null): void {
    this.saved.set(messages);
    if (!this.streaming()) {
      this.local.set([]);
    }
  }

  send(text: string, fromComposer = true): void {
    const id = this.caseId();
    const content = text.trim();
    if (!id || !content || this.streaming()) {
      return;
    }
    this.clearReloadTimer();
    this.error.set(null);
    if (fromComposer) {
      this.draft.set('');
    }
    const user = this.localItem('USER', content, 'COMPLETE');
    const reply = this.localItem('ASSISTANT', '', 'STREAMING');
    this.local.update((items) => [...items, user, reply]);
    this.streaming.set(true);

    this.subscription = this.sse.stream({ url: `/api/cases/${id}/messages`, body: { content } }).subscribe({
      next: (event) => this.onEvent(reply.key, event),
      error: (err) => {
        this.local.update((items) => items.filter((i) => i.key !== user.key && i.key !== reply.key));
        this.error.set(toApiError(err).message);
        if (fromComposer && !this.draft()) {
          this.draft.set(content);
        }
        this.finish();
      },
      complete: () => this.finish(),
    });
  }

  /** Re-sends the user text that precedes the given failed reply as a new message. */
  retry(item: ChatItem): void {
    const items = this.items();
    for (let i = items.findIndex((x) => x.key === item.key) - 1; i >= 0; i--) {
      if (items[i].role === 'USER') {
        this.send(items[i].content, false);
        return;
      }
    }
  }

  /** Aborts the fetch (the backend saves the partial reply), keeps the partial text locally. */
  stop(): void {
    if (!this.streaming()) {
      return;
    }
    this.subscription?.unsubscribe();
    this.local.update((items) =>
      items.map((i) => (i.status === 'STREAMING' ? { ...i, status: 'STOPPED' as const } : i)),
    );
    this.finish();
    this.clearReloadTimer();
    this.reloadTimer = setTimeout(() => {
      this.reloadTimer = null;
      this.onStopped();
    }, RELOAD_AFTER_STOP_MS);
  }

  private onEvent(key: string, event: SseEvent): void {
    switch (event.type) {
      case 'tool':
        this.patch(key, (i) => ({ ...i, tools: [...i.tools, { name: event.name, label: event.label }] }));
        break;
      case 'delta':
        this.patch(key, (i) => ({ ...i, content: i.content + event.text }));
        break;
      case 'message':
        this.patch(key, (i) => ({ ...i, id: event.messageId, status: toStatus(event.status) }));
        break;
      case 'error':
        this.patch(key, (i) => ({ ...i, status: 'FAILED' }));
        break;
    }
  }

  private patch(key: string, change: (item: ChatItem) => ChatItem): void {
    this.local.update((items) => items.map((i) => (i.key === key ? change(i) : i)));
  }

  private finish(): void {
    this.streaming.set(false);
    this.subscription = null;
  }

  private clearReloadTimer(): void {
    if (this.reloadTimer !== null) {
      clearTimeout(this.reloadTimer);
      this.reloadTimer = null;
    }
  }

  private localItem(role: ChatRole, content: string, status: ChatStatus): ChatItem {
    return { key: `l${++this.counter}`, id: null, role, kind: 'REPLY', content, status, tools: [] };
  }
}

function toStatus(status: string): ChatStatus {
  return status === 'STOPPED' || status === 'FAILED' ? status : 'COMPLETE';
}

function toItem(message: MessageView): ChatItem {
  return {
    key: `m${message.id}`,
    id: message.id,
    role: message.role === 'USER' ? 'USER' : 'ASSISTANT',
    kind: message.kind,
    content: message.content,
    status: toStatus(message.status),
    tools: [],
  };
}
