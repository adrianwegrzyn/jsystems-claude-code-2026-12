/** Mirrors `CaseView` (ADR-001 section 4). Enum codes stay as string literal unions (ADR-005 section 4). */
export type CaseStatus = 'PROCESSING' | 'AWAITING_DECISION' | 'FAILED' | 'CLOSED';
export type CaseType = 'RETURN' | 'COMPLAINT';
export type Decision = 'ACCEPTED' | 'REJECTED' | 'PARTIAL_REFUND';
export type DecisionSource = 'AI' | 'HUMAN';
export type NextStep = 'READY' | 'NEEDS_REVIEW' | 'ASK_CUSTOMER';
export type StageCode = 'IMAGE' | 'RULES' | 'JEV' | 'AGENT';
export type OrderVerification = 'VERIFIED' | 'NOT_FOUND' | 'NOT_PROVIDED';

export type RuleOutcome =
  | 'SPELNIONA'
  | 'NIESPELNIONA'
  | 'NIE_DOTYCZY'
  | 'BRAK_DANYCH'
  | 'KWALIFIKUJE_SIE'
  | 'NIE_KWALIFIKUJE_SIE'
  | 'BRAK_ZNANEGO_PROBLEMU'
  | 'BRAK_KARTY_PRODUKTU';

export interface Difference {
  field: string;
  formValue: string;
  orderValue: string;
}

export interface CaseForm {
  type: CaseType;
  orderNumber: string | null;
  orderItemId: number | null;
  equipmentCategory: string;
  modelName: string;
  purchaseDate: string;
  reasonCategory: string;
  description: string | null;
  continueWithoutOrder: boolean;
}

export interface OrderItem {
  itemId: number;
  productId: number;
  productName: string;
  equipmentCategory: string;
  unitPrice: number;
}

export interface OrderSummary {
  orderNumber: number;
  orderDate: string;
  status: string;
  customerCountry: string;
  items: OrderItem[];
}

export interface ImageView {
  text: string;
  signsOfUse: 'NONE' | 'MINOR' | 'CLEAR' | null;
  resellable: boolean | null;
  damageType: string | null;
  plausibleCauses: { cause: string; explanationPl: string }[] | null;
}

export interface RuleResult {
  id: string;
  namePl: string;
  result: RuleOutcome;
  inputs: Record<string, string>;
  explanationPl: string;
}

export interface Judgment {
  id: 'J1' | 'J2' | 'J3' | 'J4';
  labelPl: string;
  value: string;
  probability: number;
  threshold: number;
  lowConfidence: boolean;
  applicable: boolean;
}

export interface AppliedThresholds {
  j1: number;
  j2: number;
  j3: number;
  j4: number;
  capturedAt: string;
}

export interface Conflict {
  present: boolean;
  aiSide: string | null;
  otherSide: string | null;
}

export interface Proposal {
  decision: Decision | null;
  nextStep: NextStep;
  reasonLine: string;
  decidedByHardRule: boolean;
  conflict: Conflict;
  injectionDetected: boolean;
}

export interface StageView {
  stage: StageCode;
  status: 'STARTED' | 'COMPLETED' | 'FAILED';
  attempt: number;
  error: { code: string; httpStatus: number | null } | null;
}

export interface MessageView {
  id: number;
  role: string;
  kind: string;
  content: string;
  status: string;
  createdAt: string;
}

export interface FinalDecision {
  decision: Decision;
  source: DecisionSource;
  justification: string | null;
  differsFromProposal: boolean | null;
  decidedAt: string;
}

export interface CaseView {
  id: number;
  status: CaseStatus;
  type: CaseType;
  reasonCategory: string;
  form: CaseForm;
  orderVerification: OrderVerification;
  order: OrderSummary | null;
  differences: Difference[] | null;
  imageDescription: ImageView | null;
  imageUrl: string | null;
  rules: RuleResult[] | null;
  judgments: Judgment[] | null;
  appliedThresholds: AppliedThresholds | null;
  proposal: Proposal | null;
  stages: StageView[] | null;
  failedStage: StageCode | null;
  messages: MessageView[] | null;
  finalDecision: FinalDecision | null;
  createdAt: string;
  updatedAt: string;
}

export interface DecisionRequest {
  action: 'CONFIRM' | 'MANUAL';
  decision?: Decision;
  justification?: string;
}
