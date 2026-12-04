import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { ConfigService } from '../../../core/config.service';
import { BadgeTone, StatusBadge } from '../../../shared/status-badge/status-badge';
import { OrderLookup, OrderStatus } from '../new-case.model';

const STATUSES: Record<OrderStatus, { label: string; tone: BadgeTone }> = {
  completed: { label: 'Zamówienie zrealizowane', tone: 'success' },
  cancelled: { label: 'Zamówienie anulowane', tone: 'warning' },
  pending: { label: 'Zamówienie w realizacji', tone: 'warning' },
};

const TYPE_LABELS: Record<string, string> = { COMPLAINT: 'Reklamacja', RETURN: 'Zwrot' };

/** The order summary card of PRD 9.1: header data, status chip, selected item and the customer's history (AC-08). */
@Component({
  selector: 'app-order-summary',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [StatusBadge],
  template: `
    <h2>Zamówienie #{{ order().orderNumber }}</h2>
    <app-status-badge [label]="status().label" [tone]="status().tone" />
    <dl>
      <dt>Data zamówienia</dt>
      <dd>{{ order().orderDate }}</dd>
      <dt>Kraj klienta</dt>
      <dd>{{ order().customerCountry }}</dd>
    </dl>
    <p class="item">Pozycja: {{ item()?.productName ?? 'nie wybrano' }}</p>
    <h3>Wcześniejsze zgłoszenia klienta</h3>
    @if (order().history.entries.length === 0) {
      <p class="empty">Brak wcześniejszych zgłoszeń</p>
    } @else {
      <ul class="history">
        @for (entry of order().history.entries; track $index) {
          <li>
            {{ entry.date }} · {{ entry.productName }} · {{ typeLabel(entry.type) }} · {{ decisionLabel(entry.decision) }}
          </li>
        }
        @if (order().history.remainingCount > 0) {
          <li class="more">i {{ order().history.remainingCount }} więcej</li>
        }
      </ul>
    }
  `,
  styles: `
    :host {
      display: block;
      padding: 20px;
      border-radius: var(--hsdc-radius-card);
      background: var(--mat-sys-surface);
      box-shadow: var(--hsdc-shadow-card-soft);
    }
    h2 {
      margin: 0 0 8px;
      font: var(--mat-sys-title-medium);
      font-weight: 800;
      color: var(--mat-sys-primary);
    }
    h3 {
      margin: 16px 0 8px;
      font: var(--mat-sys-title-small);
      font-weight: 700;
    }
    dl {
      display: grid;
      grid-template-columns: max-content 1fr;
      gap: 4px 16px;
      margin: 12px 0;
    }
    dt {
      color: var(--mat-sys-on-surface-variant);
    }
    dd {
      margin: 0;
    }
    .item {
      margin: 0;
      font-weight: 700;
    }
    .history {
      margin: 0;
      padding-left: 20px;
      display: grid;
      gap: 4px;
    }
    .more,
    .empty {
      color: var(--mat-sys-on-surface-variant);
    }
    .empty {
      margin: 0;
    }
  `,
})
export class OrderSummary {
  private readonly config = inject(ConfigService);

  readonly order = input.required<OrderLookup>();
  /** `itemId` of the item selected in the form, or null. */
  readonly itemId = input<number | null>(null);

  protected readonly status = computed(() => STATUSES[this.order().status]);
  protected readonly item = computed(() => this.order().items.find((i) => i.itemId === this.itemId()) ?? null);

  protected typeLabel(type: string): string {
    return TYPE_LABELS[type] ?? type;
  }

  protected decisionLabel(code: string): string {
    return this.config.config()?.decisionLabels[code] ?? code;
  }
}
