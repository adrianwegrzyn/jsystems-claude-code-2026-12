import { HttpDownloadProgressEvent, HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideMarkdown } from 'ngx-markdown';
import { vi } from 'vitest';
import { ConfigService } from '../../core/config.service';
import { MessageView } from '../../features/case/case.model';
import { APP_CONFIG } from '../../features/case/testing/case-fixtures';
import { CaseChat } from './case-chat';
import {
  ERROR_EVENT,
  MESSAGE_EVENT,
  PROBLEM_HEADERS,
  TOOL_EVENT,
  delta,
  problem,
  savedMessages,
} from './testing/chat-fixtures';

describe('CaseChat', () => {
  let fixture: ComponentFixture<CaseChat>;
  let http: HttpTestingController;
  let reloads: number;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideMarkdown()],
    });
    TestBed.inject(ConfigService).config.set(APP_CONFIG);
    http = TestBed.inject(HttpTestingController);
    reloads = 0;
  });

  afterEach(() => {
    vi.useRealTimers();
    http.verify();
  });

  async function settle() {
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  async function open(messages: MessageView[] | null, retrying = false) {
    fixture = TestBed.createComponent(CaseChat);
    fixture.componentRef.setInput('caseId', '7');
    fixture.componentRef.setInput('messages', messages);
    fixture.componentRef.setInput('retrying', retrying);
    fixture.componentInstance.reload.subscribe(() => reloads++);
    await settle();
    return fixture.nativeElement as HTMLElement;
  }

  const bubbles = (el: HTMLElement) => Array.from(el.querySelectorAll('app-chat-message')) as HTMLElement[];
  const buttonByText = (el: HTMLElement, text: string) =>
    Array.from(el.querySelectorAll('button')).find((b) => b.textContent!.trim() === text) as
      | HTMLButtonElement
      | undefined;

  async function ask(el: HTMLElement, text: string) {
    const textarea = el.querySelector('textarea')!;
    textarea.value = text;
    textarea.dispatchEvent(new Event('input'));
    fixture.detectChanges();
    buttonByText(el, 'Wyślij')!.click();
    await settle();
  }

  function progress(req: TestRequest, partialText: string) {
    req.event({
      type: HttpEventType.DownloadProgress,
      loaded: partialText.length,
      partialText,
    } as HttpDownloadProgressEvent);
  }

  it('renders the saved messages in order, with the first one as Markdown', async () => {
    const el = await open(savedMessages());
    const items = bubbles(el);
    expect(items).toHaveLength(5);
    expect(items[0].querySelectorAll('h3')).toHaveLength(3);
    expect(items[0].querySelectorAll('.conflict')).toHaveLength(1);
    expect(items[1].textContent).toContain('Tekst testowy pytania.');
    expect(items[2].textContent).toContain('Tekst testowy odpowiedzi.');
    expect(items[3].textContent).toContain('Tekst testowy drugiego pytania.');
    expect(items[4].textContent).toContain('Odpowiedź zatrzymana');
  });

  it('shows "Brak wiadomości" with no messages and "Przygotowuję propozycję…" while retrying', async () => {
    let el = await open([]);
    expect(el.textContent).toContain('Brak wiadomości');
    expect(el.querySelector('textarea')).not.toBeNull();
    el = await open(null, true);
    expect(el.textContent).toContain('Przygotowuję propozycję…');
    expect(el.textContent).not.toContain('Brak wiadomości');
  });

  it('posts the content, shows the user bubble at once and grows the reply delta by delta', async () => {
    const el = await open(savedMessages().slice(0, 1));
    const question = 'Jakie są wcześniejsze reklamacje?';
    await ask(el, question);

    const req = http.expectOne('/api/cases/7/messages');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ content: question });
    let items = bubbles(el);
    expect(items).toHaveLength(3);
    expect(items[1].textContent).toContain(question);
    expect(el.querySelector('textarea')!.disabled).toBe(true);
    expect(buttonByText(el, 'Stop')).toBeDefined();

    const states: string[] = [];
    let wire = TOOL_EVENT;
    progress(req, wire);
    await settle();
    expect(bubbles(el)[2].querySelector('app-tool-chip')!.textContent).toContain('Sprawdzam historię klienta');
    for (const part of ['Tekst', ' testowy', ' odpowiedzi.']) {
      wire += delta(part);
      progress(req, wire);
      await settle();
      states.push(bubbles(el)[2].textContent!.replace('Sprawdzam historię klienta', '').trim());
    }
    expect(new Set(states).size).toBe(3);
    expect(states[0]).toContain('Tekst');
    expect(states[2]).toContain('Tekst testowy odpowiedzi.');
    // the chip stays inside the bubble
    expect(bubbles(el)[2].querySelectorAll('app-tool-chip')).toHaveLength(1);

    req.flush(wire + MESSAGE_EVENT);
    await settle();
    items = bubbles(el);
    expect(items[2].textContent).toContain('Tekst testowy odpowiedzi.');
    expect(items[2].querySelector('.status-line')).toBeNull();
    expect(el.querySelector('textarea')!.disabled).toBe(false);
    expect(buttonByText(el, 'Stop')).toBeUndefined();
    expect(el.querySelector('textarea')!.value).toBe('');
  });

  it('an error event marks the reply FAILED and Ponów re-sends the same text as a new message', async () => {
    const el = await open([]);
    await ask(el, 'Pytanie testowe');
    http.expectOne('/api/cases/7/messages').flush(delta('Część') + ERROR_EVENT);
    await settle();

    const failed = bubbles(el)[1];
    expect(failed.textContent).toContain('Część');
    expect(failed.querySelector('.status-line')!.textContent).toContain('Nie udało się uzyskać odpowiedzi');
    expect(el.querySelector('textarea')!.disabled).toBe(false);

    buttonByText(failed, 'Ponów')!.click();
    await settle();
    const again = http.expectOne('/api/cases/7/messages');
    expect(again.request.body).toEqual({ content: 'Pytanie testowe' });
    expect(bubbles(el).filter((b) => b.textContent!.includes('Pytanie testowe'))).toHaveLength(2);
    again.flush(delta('Tekst') + MESSAGE_EVENT);
    await settle();
  });

  it('Ponów is also offered for a saved FAILED reply and re-sends the preceding user message', async () => {
    const messages = savedMessages().slice(0, 3);
    messages[2] = { ...messages[2], status: 'FAILED', content: '' };
    const el = await open(messages);
    buttonByText(bubbles(el)[2], 'Ponów')!.click();
    await settle();
    const req = http.expectOne('/api/cases/7/messages');
    expect(req.request.body).toEqual({ content: 'Tekst testowy pytania.' });
    req.flush(delta('Tekst') + MESSAGE_EVENT);
    await settle();
  });

  it('Stop cancels the request, keeps the partial text, re-enables the composer and reloads after about a second', async () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    const el = await open([]);
    await ask(el, 'Pytanie testowe');
    const req = http.expectOne('/api/cases/7/messages');
    progress(req, delta('Częściowy tekst'));
    await settle();

    buttonByText(el, 'Stop')!.click();
    await settle();
    expect(req.cancelled).toBe(true);
    const reply = bubbles(el)[1];
    expect(reply.textContent).toContain('Częściowy tekst');
    expect(reply.querySelector('.status-line')!.textContent).toContain('Odpowiedź zatrzymana');
    expect(el.querySelector('textarea')!.disabled).toBe(false);
    expect(buttonByText(el, 'Stop')).toBeUndefined();

    expect(reloads).toBe(0);
    vi.advanceTimersByTime(1000);
    expect(reloads).toBe(1);
  });

  it('replaces local bubbles with the saved rows when new messages arrive while idle', async () => {
    const el = await open([]);
    await ask(el, 'Pytanie testowe');
    http.expectOne('/api/cases/7/messages').flush(delta('Tekst') + MESSAGE_EVENT);
    await settle();
    expect(bubbles(el)).toHaveLength(2);

    const saved = savedMessages();
    fixture.componentRef.setInput('messages', saved);
    await settle();
    expect(bubbles(el)).toHaveLength(saved.length);
  });

  it.each([
    [409, 'Poczekaj na zakończenie odpowiedzi', 'Conflict', 'CONFLICT'],
    [400, 'Wiadomość nie może być pusta', 'Bad Request', 'VALIDATION_FAILED'],
    [404, 'Nie znaleziono sprawy', 'Not Found', 'NOT_FOUND'],
  ])('HTTP %i shows the backend detail under the composer and re-enables it', async (status, detail, title, code) => {
    const el = await open(savedMessages().slice(0, 1));
    await ask(el, 'Pytanie testowe');
    http
      .expectOne('/api/cases/7/messages')
      .flush(problem(status, detail, title, code), { status, statusText: title, headers: PROBLEM_HEADERS });
    await settle();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain(detail);
    expect(el.querySelector('textarea')!.disabled).toBe(false);
    // no phantom bubbles, and the typed text is back in the textarea
    expect(bubbles(el)).toHaveLength(1);
    expect(el.querySelector('textarea')!.value).toBe('Pytanie testowe');
  });

  it('clears an earlier error when the next message is sent', async () => {
    const el = await open([]);
    await ask(el, 'Pytanie testowe');
    http
      .expectOne('/api/cases/7/messages')
      .flush(problem(409, 'Poczekaj na zakończenie odpowiedzi', 'Conflict', 'CONFLICT'), {
        status: 409,
        statusText: 'Conflict',
        headers: PROBLEM_HEADERS,
      });
    await settle();
    buttonByText(el, 'Wyślij')!.click();
    await settle();
    expect(el.querySelector('[role="alert"]')).toBeNull();
    http.expectOne('/api/cases/7/messages').flush(delta('Tekst') + MESSAGE_EVENT);
    await settle();
  });

  it('uses the chat limit from the config in the counter', async () => {
    const config = structuredClone(APP_CONFIG);
    config.limits.chatMessageMax = 300;
    TestBed.inject(ConfigService).config.set(config);
    const el = await open([]);
    expect(el.textContent).toContain('0/300');
  });
});
