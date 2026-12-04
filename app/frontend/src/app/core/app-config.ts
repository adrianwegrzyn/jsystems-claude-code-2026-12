/** Mirrors ConfigResponse (ADR-001 section 4). Labels are Polish and come from the backend. */
export interface CodeLabel {
  code: string;
  label: string;
}

export interface AppConfig {
  businessDate: string;
  features: { phase2: boolean; phase3: boolean };
  limits: {
    descriptionMinComplaint: number;
    descriptionMax: number;
    chatMessageMax: number;
    imageMaxBytes: number;
    allowedFormats: string[];
  };
  equipmentCategories: CodeLabel[];
  reasonCategories: Record<string, CodeLabel[]>;
  stageLabels: Record<string, string>;
  decisionLabels: Record<string, string>;
  nextStepLabels: Record<string, string>;
}
