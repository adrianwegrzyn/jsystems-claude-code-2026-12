// Test fixtures for the case screen. The JSON SHAPE (keys, nesting, enum codes, nulls) is copied from the
// real captures of GET /api/cases/{id} made on 2026-12-04 (T19 brief, "Captures"). Every model-authored
// value (image description, judgment values and probabilities, chat text, conflict text) is replaced
// with an obviously synthetic one; no model output is stored here.
import { AppConfig } from '../../../core/app-config';
import { CaseView } from '../case.model';

export const APP_CONFIG: AppConfig = {
  businessDate: '2026-07-01',
  features: { phase2: false, phase3: false },
  limits: {
    descriptionMinComplaint: 10,
    descriptionMax: 2000,
    chatMessageMax: 2000,
    imageMaxBytes: 10485760,
    allowedFormats: ['image/jpeg', 'image/png', 'image/webp'],
  },
  equipmentCategories: [
    { code: 'SMARTPHONE', label: 'Smartfon' },
    { code: 'LAPTOP', label: 'Laptop' },
  ],
  reasonCategories: {
    RETURN: [{ code: 'NOT_AS_EXPECTED', label: 'Nie spełnia oczekiwań' }],
    COMPLAINT: [{ code: 'BATTERY_ISSUE', label: 'Problem z baterią' }],
  },
  stageLabels: {
    IMAGE: 'Analiza zdjęcia',
    RULES: 'Reguły',
    JEV: 'Model decyzyjny',
    AGENT: 'Propozycja agenta',
  },
  decisionLabels: {
    ACCEPTED: 'Uznana',
    REJECTED: 'Odrzucona',
    PARTIAL_REFUND: 'Częściowy zwrot',
  },
  nextStepLabels: {
    READY: 'Propozycja gotowa',
    NEEDS_REVIEW: 'Wymaga weryfikacji',
    ASK_CUSTOMER: 'Dopytaj klienta',
  },
};

const IMAGE_TEXT = 'Tekst testowy opisu zdjęcia.';

/** Shape of `view-2-ready.http` (day-15 return, AWAITING_DECISION, READY, hard rule). */
export function readyView(): CaseView {
  return {
    id: 2,
    status: 'AWAITING_DECISION',
    type: 'RETURN',
    reasonCategory: 'NOT_AS_EXPECTED',
    form: {
      type: 'RETURN',
      orderNumber: '4897',
      orderItemId: null,
      equipmentCategory: 'LAPTOP',
      modelName: 'Model Testowy 1',
      purchaseDate: '2026-06-16',
      reasonCategory: 'NOT_AS_EXPECTED',
      description: 'Opis testowy zgłoszenia.',
      continueWithoutOrder: false,
    },
    orderVerification: 'VERIFIED',
    order: {
      orderNumber: 4897,
      orderDate: '2026-06-16',
      status: 'completed',
      customerCountry: 'PL',
      items: [
        { itemId: 1, productId: 1, productName: 'Model Testowy 1', equipmentCategory: 'LAPTOP', unitPrice: 100 },
      ],
    },
    differences: [],
    imageDescription: {
      text: IMAGE_TEXT,
      signsOfUse: 'MINOR',
      resellable: false,
      damageType: null,
      plausibleCauses: null,
    },
    imageUrl: '/api/cases/2/image',
    rules: [
      {
        id: 'R1',
        namePl: 'Zamówienie istnieje',
        result: 'SPELNIONA',
        inputs: { 'numer zamówienia': '4897' },
        explanationPl: 'Zamówienie 4897 istnieje w bazie.',
      },
      {
        id: 'R4',
        namePl: 'Okno zwrotu (14 dni)',
        result: 'NIESPELNIONA',
        inputs: { 'dni od zakupu': '15', limit: '14' },
        explanationPl: 'Zwrot poza oknem 14 dni (15 dni od zakupu).',
      },
      {
        id: 'R5',
        namePl: 'Gwarancja (24 mies.)',
        result: 'NIE_DOTYCZY',
        inputs: { 'typ sprawy': 'zwrot' },
        explanationPl: 'Reguła dotyczy tylko reklamacji.',
      },
    ],
    judgments: [
      {
        id: 'J1',
        labelPl: 'Zgodność ze znanym problemem',
        value: 'NIE',
        probability: 0.5,
        threshold: 0.8,
        lowConfidence: true,
        applicable: false,
      },
      {
        id: 'J2',
        labelPl: 'Uszkodzenie lub ślady użytkowania przez klienta',
        value: 'TAK',
        probability: 0.9,
        threshold: 0.8,
        lowConfidence: false,
        applicable: true,
      },
      {
        id: 'J3',
        labelPl: 'Rekomendowana decyzja',
        value: 'PARTIAL_REFUND',
        probability: 0.734,
        threshold: 0.8,
        lowConfidence: true,
        applicable: true,
      },
      {
        id: 'J4',
        labelPl: 'Następny krok',
        value: 'ASK_CUSTOMER',
        probability: 0.8,
        threshold: 0.8,
        lowConfidence: false,
        applicable: true,
      },
    ],
    appliedThresholds: { j1: 0.8, j2: 0.8, j3: 0.8, j4: 0.8, capturedAt: '2026-12-04T12:00:00.000Z' },
    proposal: {
      decision: 'REJECTED',
      nextStep: 'READY',
      reasonLine: 'Tekst testowy uzasadnienia.',
      decidedByHardRule: true,
      conflict: { present: false, aiSide: null, otherSide: null },
      injectionDetected: false,
    },
    stages: [
      { stage: 'IMAGE', status: 'COMPLETED', attempt: 1, error: null },
      { stage: 'RULES', status: 'COMPLETED', attempt: 1, error: null },
      { stage: 'JEV', status: 'COMPLETED', attempt: 1, error: null },
      { stage: 'AGENT', status: 'COMPLETED', attempt: 1, error: null },
    ],
    failedStage: null,
    messages: [
      {
        id: 2,
        role: 'ASSISTANT',
        kind: 'FIRST',
        content: 'Treść testowa.',
        status: 'COMPLETE',
        createdAt: '2026-12-04T12:00:01.000Z',
      },
    ],
    finalDecision: null,
    createdAt: '2026-12-04T12:00:00.000Z',
    updatedAt: '2026-12-04T12:00:02.000Z',
  };
}

/** Shape of `view-1-needs-review.http` (complaint, AWAITING_DECISION, NEEDS_REVIEW, conflict present). */
export function needsReviewView(): CaseView {
  const base = readyView();
  return {
    ...base,
    id: 1,
    type: 'COMPLAINT',
    reasonCategory: 'BATTERY_ISSUE',
    form: { ...base.form, type: 'COMPLAINT', reasonCategory: 'BATTERY_ISSUE', equipmentCategory: 'SMARTPHONE' },
    imageUrl: '/api/cases/1/image',
    imageDescription: {
      text: IMAGE_TEXT,
      signsOfUse: null,
      resellable: null,
      damageType: 'Tekst testowy rodzaju uszkodzenia',
      plausibleCauses: [{ cause: 'UNKNOWN', explanationPl: 'Tekst testowy przyczyny.' }],
    },
    proposal: {
      decision: 'ACCEPTED',
      nextStep: 'NEEDS_REVIEW',
      reasonLine: 'Tekst testowy uzasadnienia weryfikacji.',
      decidedByHardRule: false,
      conflict: { present: true, aiSide: 'Tekst testowy strony AI.', otherSide: 'Tekst testowy drugiej strony.' },
      injectionDetected: false,
    },
  };
}

/** The NEEDS_REVIEW capture shape with next step ASK_CUSTOMER (only the enum code differs). */
export function askCustomerView(): CaseView {
  const base = needsReviewView();
  return { ...base, proposal: { ...base.proposal!, nextStep: 'ASK_CUSTOMER' } };
}

/** Shape of `view-2-closed.http` (the ready case after CONFIRM). */
export function closedView(): CaseView {
  return {
    ...readyView(),
    status: 'CLOSED',
    finalDecision: {
      decision: 'REJECTED',
      source: 'AI',
      justification: null,
      differsFromProposal: false,
      decidedAt: '2026-12-04T12:05:00.000Z',
    },
    updatedAt: '2026-12-04T12:05:00.000Z',
  };
}

/** Shape of `view-3-failed.http`: JEV failed, `judgments` is null, no proposal decision, no messages. */
export function failedView(): CaseView {
  const base = needsReviewView();
  return {
    ...base,
    id: 3,
    status: 'FAILED',
    imageUrl: '/api/cases/3/image',
    judgments: null,
    appliedThresholds: null,
    proposal: {
      decision: null,
      nextStep: 'NEEDS_REVIEW',
      reasonLine: 'Brak propozycji — decyzję podejmuje konsultant',
      decidedByHardRule: false,
      conflict: { present: false, aiSide: null, otherSide: null },
      injectionDetected: false,
    },
    stages: [
      { stage: 'IMAGE', status: 'COMPLETED', attempt: 1, error: null },
      { stage: 'RULES', status: 'COMPLETED', attempt: 1, error: null },
      { stage: 'JEV', status: 'FAILED', attempt: 1, error: { code: 'MODEL_TIMEOUT', httpStatus: null } },
    ],
    failedStage: 'JEV',
    messages: [],
  };
}
