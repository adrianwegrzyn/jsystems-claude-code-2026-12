/** One chat bubble. Saved rows come from `CaseView.messages`; local ones are created while a reply streams. */
export type ChatRole = 'USER' | 'ASSISTANT';
export type ChatStatus = 'COMPLETE' | 'STOPPED' | 'FAILED' | 'STREAMING';

export interface ToolCall {
  name: string;
  label: string;
}

export interface ChatItem {
  /** Stable key for `@for` tracking: `m{id}` for saved rows, `l{n}` for local ones. */
  key: string;
  id: number | null;
  role: ChatRole;
  /** `FIRST` (opening agent message), `REPLY` (chat turn) or `NOTE` (system note). */
  kind: string;
  content: string;
  status: ChatStatus;
  tools: ToolCall[];
}

export const STOPPED_TEXT = 'Odpowiedź zatrzymana';
export const FAILED_TEXT = 'Nie udało się uzyskać odpowiedzi';
export const overLimitText = (max: number) => `Wiadomość może mieć maksymalnie ${max} znaków`;
