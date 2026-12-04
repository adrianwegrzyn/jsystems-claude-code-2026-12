import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationRef } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideMarkdown } from 'ngx-markdown';
import { ConfigService } from '../../core/config.service';
import { CasePage } from './case.page';
import { CaseView } from './case.model';
import { APP_CONFIG, closedView, failedView, needsReviewView, readyView } from './testing/case-fixtures';

describe('CasePage', () => {
  let fixture: ComponentFixture<CasePage>;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideMarkdown()] });
    TestBed.inject(ConfigService).config.set(APP_CONFIG);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function open(view: CaseView) {
    fixture = TestBed.createComponent(CasePage);
    fixture.componentRef.setInput('id', String(view.id));
    fixture.detectChanges();
    http.expectOne(`/api/cases/${view.id}`).flush(view);
    await TestBed.inject(ApplicationRef).whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  const headings = (el: HTMLElement) =>
    Array.from(el.querySelectorAll('aside.case-panel h2')).map((h) => h.textContent!.trim());

  it('shows a Polish loading text, then the case title', async () => {
    fixture = TestBed.createComponent(CasePage);
    fixture.componentRef.setInput('id', '2');
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Wczytywanie sprawy');
    http.expectOne('/api/cases/2').flush(readyView());
    await TestBed.inject(ApplicationRef).whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('h1')!.textContent).toContain('Sprawa #2');
  });

  it('renders the panel sections 1-6 in ADR order', async () => {
    const el = await open(readyView());
    expect(headings(el)).toEqual([
      'Dane sprawy',
      'Zdjęcie',
      'Reguły',
      'Oceny modelu decyzyjnego',
      'Następny krok',
      'Decyzja',
    ]);
  });

  it('puts the chat column (aria-label Rozmowa) with the saved messages and a composer before the panel', async () => {
    const el = await open(readyView());
    const grid = el.querySelector('.case-grid')!;
    const chat = grid.children[0] as HTMLElement;
    expect(chat.tagName).toBe('SECTION');
    expect(chat.classList.contains('case-chat')).toBe(true);
    expect(chat.getAttribute('aria-label')).toBe('Rozmowa');
    expect(chat.querySelectorAll('app-chat-message')).toHaveLength(1);
    expect(chat.textContent).toContain('Treść testowa.');
    expect(chat.querySelector('textarea')).not.toBeNull();
    expect(grid.children[1].tagName).toBe('ASIDE');
  });

  it('READY case: the image comes from imageUrl and the controls offer both buttons', async () => {
    const el = await open(readyView());
    expect(el.querySelector('img')!.getAttribute('src')).toBe('/api/cases/2/image');
    expect(el.textContent).toContain('Tekst testowy opisu zdjęcia.');
    const buttons = Array.from(el.querySelectorAll('aside button')).map((b) => b.textContent!.trim());
    expect(buttons).toEqual(['Zatwierdź decyzję', 'Zmień decyzję']);
  });

  it('shows the next-step badge with the Polish label and the reason line', async () => {
    const el = await open(needsReviewView());
    const section = el.querySelector('app-next-step-section, .next-step')!;
    expect(section.textContent).toContain('Wymaga weryfikacji');
    expect(section.textContent).toContain('Tekst testowy uzasadnienia weryfikacji.');
  });

  it('shows judgments with the probability bars when present', async () => {
    const el = await open(readyView());
    const meters = el.querySelectorAll('[role="meter"]');
    expect(meters.length).toBe(3); // J1 is not applicable and has no bar
    expect(el.textContent).toContain('nie dotyczy');
    expect(el.textContent).toContain('73%');
    expect(el.textContent).toContain('niska pewność');
  });

  it('CLOSED: shows the saved decision and no controls', async () => {
    const el = await open(closedView());
    expect(el.querySelector('aside button')).toBeNull();
    expect(el.textContent).toContain('Odrzucona');
  });

  it('FAILED: shows the failure in place of the judgments with Spróbuj ponownie, and the manual form', async () => {
    const el = await open(failedView());
    expect(headings(el)).toEqual([
      'Dane sprawy',
      'Zdjęcie',
      'Reguły',
      'Błąd etapu',
      'Następny krok',
      'Decyzja',
    ]);
    expect(el.textContent).toContain('Etap Model decyzyjny nie powiódł się');
    const buttons = Array.from(el.querySelectorAll('aside button')).map((b) => b.textContent!.trim());
    expect(buttons).toEqual(['Spróbuj ponownie', 'Zapisz decyzję']);
    expect(el.textContent).toContain('Brak propozycji — decyzję podejmuje konsultant');
  });

  it('shows the case summary with the differences in warning colour', async () => {
    const view = readyView();
    view.differences = [{ field: 'modelName', formValue: 'Model A', orderValue: 'Model B' }];
    const el = await open(view);
    const diff = el.querySelector('.difference')!;
    expect(diff.textContent).toContain('Model');
    expect(diff.textContent).toContain('formularz „Model A”');
    expect(diff.textContent).toContain('zamówienie „Model B”');
  });

  it('shows "Zamówienie niezweryfikowane" without a verified order', async () => {
    const view = readyView();
    view.orderVerification = 'NOT_PROVIDED';
    view.order = null;
    view.form.orderNumber = null;
    const el = await open(view);
    expect(el.textContent).toContain('Zamówienie niezweryfikowane');
  });

  it('shows the backend text when the case cannot be loaded', async () => {
    fixture = TestBed.createComponent(CasePage);
    fixture.componentRef.setInput('id', '99');
    fixture.detectChanges();
    http.expectOne('/api/cases/99').flush(JSON.stringify({ status: 404, detail: 'Nie znaleziono sprawy' }), {
      status: 404,
      statusText: 'Not Found',
      headers: { 'Content-Type': 'application/problem+json' },
    });
    await TestBed.inject(ApplicationRef).whenStable();
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')!.textContent).toContain(
      'Nie znaleziono sprawy',
    );
  });
});
