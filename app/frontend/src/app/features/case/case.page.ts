import { ChangeDetectionStrategy, Component, effect, inject, input } from '@angular/core';
import { ConfigService } from '../../core/config.service';
import { CaseChat } from '../../shared/chat/case-chat';
import { caseStatus } from '../../shared/status-badge/badge-tones';
import { StatusBadge } from '../../shared/status-badge/status-badge';
import { CaseStore } from './case.store';
import { CaseImage } from './panel/case-image';
import { CaseSummary } from './panel/case-summary';
import { DecisionControls, ManualDecision } from './panel/decision-controls';
import { JudgmentsList } from './panel/judgments-list';
import { NextStep } from './panel/next-step';
import { RulesTable } from './panel/rules-table';
import { StageFailure } from './panel/stage-failure';

/** `/sprawa/:id`: the chat column (mount point for T20) and the decision panel (ADR-005 section 3.6). */
@Component({
  selector: 'app-case-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [CaseStore],
  imports: [
    CaseChat,
    CaseSummary,
    CaseImage,
    RulesTable,
    JudgmentsList,
    NextStep,
    DecisionControls,
    StageFailure,
    StatusBadge,
  ],
  templateUrl: './case.page.html',
  styleUrl: './case.page.scss',
})
export class CasePage {
  protected readonly store = inject(CaseStore);
  private readonly config = inject(ConfigService);

  /** Bound from the `:id` route parameter. */
  readonly id = input.required<string>();

  constructor() {
    effect(() => this.store.id.set(this.id()));
  }

  protected status(code: string) {
    return caseStatus(code);
  }

  protected stageLabel(code: string | null): string {
    return (code && this.config.config()?.stageLabels[code]) || code || '';
  }

  protected save(value: ManualDecision): void {
    void this.store.saveManual(value.decision, value.justification);
  }
}
