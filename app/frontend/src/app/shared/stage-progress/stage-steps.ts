/** Pipeline order of ADR-001 section 4. The Polish labels come from `/api/config` `stageLabels`. */
export const STAGE_ORDER = ['IMAGE', 'RULES', 'JEV', 'AGENT'] as const;

export type StepState = 'pending' | 'running' | 'done' | 'failed';

export interface StageStep {
  code: string;
  label: string;
  state: StepState;
}

/** All stages pending; stages before `firstPending` start as done (a retry reuses them). */
export function initialSteps(labels: Record<string, string>, firstPending?: string): StageStep[] {
  const cut = firstPending ? STAGE_ORDER.indexOf(firstPending as (typeof STAGE_ORDER)[number]) : -1;
  return STAGE_ORDER.map((code, index) => ({
    code,
    label: labels[code] ?? code,
    state: index < cut ? 'done' : 'pending',
  }));
}

const EVENT_STATES: Record<string, StepState> = {
  STARTED: 'running',
  COMPLETED: 'done',
  FAILED: 'failed',
};

/** Returns a new list with the stage of an SSE `stage` event updated. */
export function applyStageEvent(
  steps: StageStep[],
  event: { stage: string; status: string },
): StageStep[] {
  const state = EVENT_STATES[event.status];
  if (!state) {
    return steps;
  }
  return steps.map((step) => (step.code === event.stage ? { ...step, state } : step));
}
