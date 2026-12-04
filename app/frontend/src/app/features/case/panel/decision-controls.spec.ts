import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ConfigService } from '../../../core/config.service';
import { CaseView } from '../case.model';
import {
  APP_CONFIG,
  askCustomerView,
  closedView,
  failedView,
  needsReviewView,
  readyView,
} from '../testing/case-fixtures';
import { DecisionControls } from './decision-controls';

describe('DecisionControls', () => {
  let fixture: ComponentFixture<DecisionControls>;
  let confirmed: number;
  let saved: { decision: string; justification: string }[];

  function render(view: CaseView, extra: { busy?: boolean; error?: string | null } = {}) {
    TestBed.inject(ConfigService).config.set(APP_CONFIG);
    fixture = TestBed.createComponent(DecisionControls);
    confirmed = 0;
    saved = [];
    fixture.componentInstance.confirmed.subscribe(() => confirmed++);
    fixture.componentInstance.saved.subscribe((v) => saved.push(v));
    fixture.componentRef.setInput('view', view);
    fixture.componentRef.setInput('busy', extra.busy ?? false);
    fixture.componentRef.setInput('error', extra.error ?? null);
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const buttonTexts = (el: HTMLElement) =>
    Array.from(el.querySelectorAll('button')).map((b) => b.textContent!.trim());

  it('READY: Zatwierdź decyzję (primary) and Zmień decyzję, no form yet', () => {
    const el = render(readyView());
    expect(buttonTexts(el)).toEqual(['Zatwierdź decyzję', 'Zmień decyzję']);
    expect(el.querySelector('textarea')).toBeNull();
    expect(el.querySelector('button.mat-mdc-unelevated-button')).not.toBeNull();
  });

  it('READY: Zatwierdź decyzję emits a confirmation', () => {
    const el = render(readyView());
    (el.querySelectorAll('button')[0] as HTMLButtonElement).click();
    expect(confirmed).toBe(1);
  });

  it('READY: Zmień decyzję reveals the manual form', () => {
    const el = render(readyView());
    (el.querySelectorAll('button')[1] as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.querySelector('textarea')).not.toBeNull();
    expect(buttonTexts(el)).toContain('Zapisz decyzję');
  });

  it.each([
    ['NEEDS_REVIEW', needsReviewView],
    ['ASK_CUSTOMER', askCustomerView],
    ['FAILED', failedView],
  ])('%s: only the manual form, no confirmation', (_name, factory) => {
    const el = render(factory());
    expect(el.querySelector('textarea')).not.toBeNull();
    expect(el.querySelector('mat-select')).not.toBeNull();
    const texts = buttonTexts(el);
    expect(texts).toEqual(['Zapisz decyzję']);
    expect(texts).not.toContain('Zatwierdź decyzję');
  });

  it('FAILED does not offer confirmation even when a hard rule proposed a decision', () => {
    const view = failedView();
    view.proposal = { ...view.proposal!, decision: 'REJECTED', decidedByHardRule: true };
    const el = render(view);
    expect(buttonTexts(el)).toEqual(['Zapisz decyzję']);
  });

  it('blocks an empty justification with the backend text and emits nothing', async () => {
    const el = render(needsReviewView());
    fixture.componentInstance.form.controls.decision.setValue('ACCEPTED');
    (el.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Podaj uzasadnienie decyzji');
    expect(saved).toEqual([]);
  });

  it('treats a whitespace-only justification as empty', () => {
    const el = render(needsReviewView());
    fixture.componentInstance.form.controls.decision.setValue('ACCEPTED');
    fixture.componentInstance.form.controls.justification.setValue('   ');
    (el.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Podaj uzasadnienie decyzji');
    expect(saved).toEqual([]);
  });

  it('asks for a decision when none is selected', () => {
    const el = render(needsReviewView());
    fixture.componentInstance.form.controls.justification.setValue('Uzasadnienie testowe.');
    (el.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();
    expect(el.textContent).toContain('Wybierz decyzję');
    expect(saved).toEqual([]);
  });

  it('emits the decision and the trimmed justification', () => {
    const el = render(needsReviewView());
    fixture.componentInstance.form.controls.decision.setValue('PARTIAL_REFUND');
    fixture.componentInstance.form.controls.justification.setValue('  Uzasadnienie testowe.  ');
    (el.querySelector('button') as HTMLButtonElement).click();
    expect(saved).toEqual([{ decision: 'PARTIAL_REFUND', justification: 'Uzasadnienie testowe.' }]);
  });

  it('shows a 2000 character counter that follows the text', () => {
    const el = render(needsReviewView());
    expect(el.textContent).toContain('0 / 2000');
    fixture.componentInstance.form.controls.justification.setValue('abcde');
    fixture.detectChanges();
    expect(el.textContent).toContain('5 / 2000');
    expect(el.querySelector('textarea')!.getAttribute('maxlength')).toBe('2000');
  });

  it('offers the decisions with Polish labels from the config', () => {
    render(needsReviewView());
    expect(fixture.componentInstance.options()).toEqual([
      { code: 'ACCEPTED', label: 'Uznana' },
      { code: 'REJECTED', label: 'Odrzucona' },
      { code: 'PARTIAL_REFUND', label: 'Częściowy zwrot' },
    ]);
  });

  it('shows the error text from the backend under the controls', () => {
    const el = render(readyView(), { error: 'Zatwierdzenie jest możliwe tylko dla gotowej propozycji' });
    expect(el.querySelector('[role="alert"]')!.textContent).toContain(
      'Zatwierdzenie jest możliwe tylko dla gotowej propozycji',
    );
  });

  it('disables the buttons while a request is running', () => {
    const el = render(readyView(), { busy: true });
    const buttons = Array.from(el.querySelectorAll('button'));
    expect(buttons.every((b) => b.disabled)).toBe(true);
  });

  it('CLOSED by AI: shows the decision, source "AI", time and no controls (AC-41)', () => {
    const el = render(closedView());
    expect(el.querySelector('button')).toBeNull();
    expect(el.querySelector('textarea')).toBeNull();
    expect(el.textContent).toContain('Odrzucona');
    expect(el.textContent).toContain('Źródło');
    expect(el.textContent).toContain('AI');
    expect(el.textContent).toContain('2026-12-04');
  });

  it('CLOSED by a consultant: shows "Konsultant" and the justification', () => {
    const view = closedView();
    view.finalDecision = {
      decision: 'ACCEPTED',
      source: 'HUMAN',
      justification: 'Uzasadnienie testowe konsultanta.',
      differsFromProposal: true,
      decidedAt: '2026-12-04T12:06:00.000Z',
    };
    const el = render(view);
    expect(el.textContent).toContain('Konsultant');
    expect(el.textContent).toContain('Uznana');
    expect(el.textContent).toContain('Uzasadnienie testowe konsultanta.');
  });

  it('PROCESSING: no controls and a short Polish note', () => {
    const view = readyView();
    view.status = 'PROCESSING';
    const el = render(view);
    expect(el.querySelector('button')).toBeNull();
    expect(el.textContent).toContain('Sprawa jest w trakcie przetwarzania');
  });
});
