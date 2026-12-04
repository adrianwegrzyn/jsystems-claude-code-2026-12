/** SSE event types of ADR-001 section 4. `type` is the SSE `event:` name; the rest is the JSON `data:`. */
export interface CaseEvent {
  type: 'case';
  caseId: number;
}

export interface StageEvent {
  type: 'stage';
  stage: string;
  status: 'STARTED' | 'COMPLETED' | 'FAILED';
  label: string;
  message?: string;
}

export interface DoneEvent {
  type: 'done';
  caseId: number;
  status: string;
  nextStep: string;
}

export interface DeltaEvent {
  type: 'delta';
  text: string;
}

export interface ToolEvent {
  type: 'tool';
  name: string;
  label: string;
}

export interface MessageEvent {
  type: 'message';
  messageId: number;
  status: string;
}

export interface ErrorEvent {
  type: 'error';
  code: string;
  message: string;
}

export type SseEvent =
  | CaseEvent
  | StageEvent
  | DoneEvent
  | DeltaEvent
  | ToolEvent
  | MessageEvent
  | ErrorEvent;

export const SSE_EVENT_TYPES: readonly SseEvent['type'][] = [
  'case',
  'stage',
  'done',
  'delta',
  'tool',
  'message',
  'error',
];
