import { BadgeTone } from './status-badge';

/** Tone and Polish label of the enum codes shown as badges. Decision, next-step and stage labels come from `/api/config`. */
const RULE_OUTCOMES: Record<string, { label: string; tone: BadgeTone }> = {
  SPELNIONA: { label: 'spełniona', tone: 'success' },
  NIESPELNIONA: { label: 'niespełniona', tone: 'error' },
  NIE_DOTYCZY: { label: 'nie dotyczy', tone: 'neutral' },
  BRAK_DANYCH: { label: 'brak danych', tone: 'warning' },
  KWALIFIKUJE_SIE: { label: 'kwalifikuje się', tone: 'success' },
  NIE_KWALIFIKUJE_SIE: { label: 'nie kwalifikuje się', tone: 'error' },
  BRAK_ZNANEGO_PROBLEMU: { label: 'brak znanego problemu', tone: 'warning' },
  BRAK_KARTY_PRODUKTU: { label: 'brak karty produktu', tone: 'warning' },
};

const NEXT_STEP_TONES: Record<string, BadgeTone> = {
  READY: 'success',
  NEEDS_REVIEW: 'warning',
  ASK_CUSTOMER: 'accent',
};

const CASE_STATUSES: Record<string, { label: string; tone: BadgeTone }> = {
  PROCESSING: { label: 'W trakcie przetwarzania', tone: 'accent' },
  AWAITING_DECISION: { label: 'Oczekuje na decyzję', tone: 'warning' },
  FAILED: { label: 'Błąd przetwarzania', tone: 'error' },
  CLOSED: { label: 'Zamknięta', tone: 'success' },
};

export function ruleOutcome(code: string): { label: string; tone: BadgeTone } {
  return RULE_OUTCOMES[code] ?? { label: code, tone: 'neutral' };
}

export function nextStepTone(code: string): BadgeTone {
  return NEXT_STEP_TONES[code] ?? 'neutral';
}

export function caseStatus(code: string): { label: string; tone: BadgeTone } {
  return CASE_STATUSES[code] ?? { label: code, tone: 'neutral' };
}
