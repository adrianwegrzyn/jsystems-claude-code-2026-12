import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ConfigService } from '../../../core/config.service';
import { OrderLookup } from '../new-case.model';
import { APP_CONFIG, ORDER_4401, ORDER_4996, ORDER_5026, ORDER_5042 } from '../testing/new-case-fixtures';
import { OrderSummary } from './order-summary';

describe('OrderSummary', () => {
  let fixture: ComponentFixture<OrderSummary>;

  function render(order: OrderLookup, itemId: number | null = order.items[0].itemId) {
    TestBed.inject(ConfigService).config.set(APP_CONFIG);
    fixture = TestBed.createComponent(OrderSummary);
    fixture.componentRef.setInput('order', order);
    fixture.componentRef.setInput('itemId', itemId);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows number, date, country and the selected item', () => {
    const el = render(ORDER_5026);
    const text = el.textContent!;
    expect(text).toContain('Zamówienie #5026');
    expect(text).toContain('2026-06-25');
    expect(text).toContain('SK');
    expect(text).toContain('Pixelon One 15');
  });

  it('shows "nie wybrano" for the item until one is selected', () => {
    expect(render(ORDER_5042, null).textContent).toContain('Pozycja: nie wybrano');
  });

  it('shows the completed status as a success chip', () => {
    const badge = render(ORDER_5026).querySelector('app-status-badge')!;
    expect(badge.textContent!.trim()).toBe('Zamówienie zrealizowane');
    expect(badge.getAttribute('data-tone')).toBe('success');
  });

  it('highlights cancelled and pending orders as warnings with the exact texts', () => {
    let badge = render(ORDER_4401).querySelector('app-status-badge')!;
    expect(badge.textContent!.trim()).toBe('Zamówienie anulowane');
    expect(badge.getAttribute('data-tone')).toBe('warning');
    TestBed.resetTestingModule();
    badge = render(ORDER_4996).querySelector('app-status-badge')!;
    expect(badge.textContent!.trim()).toBe('Zamówienie w realizacji');
    expect(badge.getAttribute('data-tone')).toBe('warning');
  });

  it('AC-08: lists the history entries with date, product, type and decision, then "i {n} więcej"', () => {
    const el = render(ORDER_5026);
    const rows = Array.from(el.querySelectorAll('.history li')).map((li) => li.textContent!.replace(/\s+/g, ' ').trim());
    expect(rows).toHaveLength(6);
    expect(rows[0]).toBe('2026-12-04 · Pixelon One 15 · Reklamacja · Uznana');
    expect(rows[5]).toBe('i 1 więcej');
  });

  it('labels returns and partial refunds', () => {
    const el = render(ORDER_4401);
    const rows = Array.from(el.querySelectorAll('.history li')).map((li) => li.textContent!.replace(/\s+/g, ' ').trim());
    expect(rows).toEqual([
      '2026-03-18 · Pixelon Edge 27 · Reklamacja · Uznana',
      '2026-03-13 · Quantix SE 9 · Zwrot · Częściowy zwrot',
    ]);
  });

  it('shows a Polish empty state without history', () => {
    expect(render(ORDER_5042).textContent).toContain('Brak wcześniejszych zgłoszeń');
  });
});
