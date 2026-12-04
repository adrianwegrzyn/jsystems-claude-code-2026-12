import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { ConfigService } from '../../../core/config.service';
import { CaseView } from '../case.model';

const TYPE_LABELS: Record<string, string> = { RETURN: 'Zwrot', COMPLAINT: 'Reklamacja' };
const FIELD_LABELS: Record<string, string> = {
  equipmentCategory: 'Kategoria sprzętu',
  modelName: 'Model',
  purchaseDate: 'Data zakupu',
};

/** Section 1: the case data as a definition list; differences in warning colour (AC-06, PRD 9.2). */
@Component({
  selector: 'app-case-summary',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <dl>
      <dt>Typ</dt>
      <dd>{{ typeLabel() }}</dd>
      <dt>Kategoria przyczyny</dt>
      <dd>{{ reasonLabel() }}</dd>
      <dt>Produkt</dt>
      <dd>{{ view().form.modelName }} ({{ equipmentLabel() }})</dd>
      <dt>Data zakupu</dt>
      <dd>{{ view().form.purchaseDate }}</dd>
      <dt>Zamówienie</dt>
      @if (view().orderVerification === 'VERIFIED') {
        <dd>{{ view().form.orderNumber }}</dd>
      } @else {
        <dd class="warning">Zamówienie niezweryfikowane</dd>
      }
    </dl>
    @if (differences().length > 0) {
      <ul class="differences">
        @for (diff of differences(); track diff.field) {
          <li class="difference">
            {{ fieldLabel(diff.field) }}: formularz „{{ diff.formValue }}”, zamówienie „{{ diff.orderValue }}”
          </li>
        }
      </ul>
    }
  `,
  styles: `
    dl {
      display: grid;
      grid-template-columns: max-content 1fr;
      gap: 4px 16px;
      margin: 0;
    }
    dt {
      color: var(--mat-sys-on-surface-variant);
    }
    dd {
      margin: 0;
    }
    .warning,
    .difference {
      color: var(--hsdc-warning);
      font-weight: 700;
    }
    .differences {
      margin: 12px 0 0;
      padding: 8px 12px 8px 28px;
      border-radius: var(--hsdc-radius-sm);
      background: var(--hsdc-warning-bg);
    }
  `,
})
export class CaseSummary {
  private readonly config = inject(ConfigService);

  readonly view = input.required<CaseView>();

  protected readonly differences = computed(() => this.view().differences ?? []);
  protected readonly typeLabel = computed(() => TYPE_LABELS[this.view().type] ?? this.view().type);
  protected readonly reasonLabel = computed(() => {
    const view = this.view();
    const categories = this.config.config()?.reasonCategories[view.type] ?? [];
    return categories.find((c) => c.code === view.reasonCategory)?.label ?? view.reasonCategory;
  });
  protected readonly equipmentLabel = computed(() => {
    const code = this.view().form.equipmentCategory;
    return this.config.config()?.equipmentCategories.find((c) => c.code === code)?.label ?? code;
  });

  protected fieldLabel(field: string): string {
    return FIELD_LABELS[field] ?? field;
  }
}
