import { TestBed } from '@angular/core/testing';
import { readyView } from '../testing/case-fixtures';
import { RulesTable } from './rules-table';

describe('RulesTable', () => {
  function render(rules: ReturnType<typeof readyView>['rules']) {
    const fixture = TestBed.createComponent(RulesTable);
    fixture.componentRef.setInput('rules', rules);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('has the columns ID, Nazwa, Wynik and Dane wejściowe', () => {
    const el = render(readyView().rules);
    const headers = Array.from(el.querySelectorAll('th')).map((th) => th.textContent!.trim());
    expect(headers).toEqual(['ID', 'Nazwa', 'Wynik', 'Dane wejściowe']);
  });

  it('renders one row per rule with a result chip and the inputs', () => {
    const el = render(readyView().rules);
    const rows = Array.from(el.querySelectorAll('tr[mat-row]'));
    expect(rows).toHaveLength(3);
    expect(rows[1].textContent).toContain('R4');
    expect(rows[1].textContent).toContain('Okno zwrotu (14 dni)');
    expect(rows[1].textContent).toContain('niespełniona');
    expect(rows[1].textContent).toContain('dni od zakupu: 15');
    expect(rows[1].textContent).toContain('limit: 14');
    const chips = Array.from(el.querySelectorAll('app-status-badge'));
    expect(chips.map((c) => c.getAttribute('data-tone'))).toEqual(['success', 'error', 'neutral']);
  });

  it('shows a Polish placeholder when there are no rules', () => {
    const el = render(null);
    expect(el.querySelector('table')).toBeNull();
    expect(el.textContent).toContain('Brak wyników reguł');
  });
});
