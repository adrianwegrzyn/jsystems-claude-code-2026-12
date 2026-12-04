// Fixtures for the chat specs. The SHAPE is copied from the real captures of 2026-12-04:
//  - SSE wire format (`event:tool` / `data: {...}`, no space after `event:`) and event names:
//    `chat-history.http` (tool, delta..., message {messageId, status}).
//  - problem+json errors: `val-409.http`, `val-q-empty.json.http`, `val-q-long.json.http`, `val-404.http`.
//  - MessageView rows (FIRST, REPLY pairs, one STOPPED assistant reply): `view-7-chat.http`.
// Every message and delta text is synthetic Polish text written for these tests; no model output is stored.
import { MessageView } from '../../../features/case/case.model';

export function sseEvent(name: string, data: object): string {
  return `event:${name}\ndata: ${JSON.stringify(data)}\n\n`;
}

export const TOOL_EVENT = sseEvent('tool', { name: 'get_customer_history', label: 'Sprawdzam historię klienta' });
export const delta = (text: string) => sseEvent('delta', { text });
export const MESSAGE_EVENT = sseEvent('message', { messageId: 12, status: 'COMPLETE' });
export const ERROR_EVENT = sseEvent('error', { code: 'MODEL_HTTP_ERROR', message: 'Nie udało się uzyskać odpowiedzi' });

export const PROBLEM_HEADERS = { 'Content-Type': 'application/problem+json' };
export const problem = (status: number, detail: string, title: string, code: string) =>
  JSON.stringify({ detail, status, title, code });

export const FIRST_MARKDOWN =
  '### Podsumowanie\nTekst testowy podsumowania.\n\n### Konflikt\nTekst testowy konfliktu.\n\n### Następny krok\nTekst testowego kroku.';

export function savedMessages(): MessageView[] {
  return [
    {
      id: 1,
      role: 'ASSISTANT',
      kind: 'FIRST',
      content: FIRST_MARKDOWN,
      status: 'COMPLETE',
      createdAt: '2026-12-04T12:00:01.000Z',
    },
    {
      id: 2,
      role: 'USER',
      kind: 'REPLY',
      content: 'Tekst testowy pytania.',
      status: 'COMPLETE',
      createdAt: '2026-12-04T12:01:00.000Z',
    },
    {
      id: 3,
      role: 'ASSISTANT',
      kind: 'REPLY',
      content: 'Tekst testowy odpowiedzi.',
      status: 'COMPLETE',
      createdAt: '2026-12-04T12:01:03.000Z',
    },
    {
      id: 4,
      role: 'USER',
      kind: 'REPLY',
      content: 'Tekst testowy drugiego pytania.',
      status: 'COMPLETE',
      createdAt: '2026-12-04T12:02:00.000Z',
    },
    {
      id: 5,
      role: 'ASSISTANT',
      kind: 'REPLY',
      content: 'Tekst testowy',
      status: 'STOPPED',
      createdAt: '2026-12-04T12:02:02.000Z',
    },
  ];
}
