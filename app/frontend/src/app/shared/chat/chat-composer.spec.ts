import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ChatComposer } from './chat-composer';

describe('ChatComposer', () => {
  let fixture: ComponentFixture<ChatComposer>;
  let el: HTMLElement;
  let sent: string[];
  let stops: number;

  beforeEach(() => {
    fixture = TestBed.createComponent(ChatComposer);
    sent = [];
    stops = 0;
    fixture.componentInstance.send.subscribe((text) => sent.push(text));
    fixture.componentInstance.stop.subscribe(() => stops++);
    fixture.detectChanges();
    el = fixture.nativeElement;
  });

  const textarea = () => el.querySelector('textarea')!;
  const buttons = () => Array.from(el.querySelectorAll('button'));
  const sendButton = () => buttons().find((b) => b.textContent!.trim() === 'Wyślij')!;

  function type(value: string) {
    textarea().value = value;
    textarea().dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  function press(init: KeyboardEventInit) {
    const event = new KeyboardEvent('keydown', { cancelable: true, bubbles: true, ...init });
    textarea().dispatchEvent(event);
    fixture.detectChanges();
    return event;
  }

  it('shows the counter n/2000 and updates it while typing', () => {
    expect(el.textContent).toContain('0/2000');
    type('abc');
    expect(el.textContent).toContain('3/2000');
  });

  it('uses the limit from the input', () => {
    fixture.componentRef.setInput('max', 50);
    fixture.detectChanges();
    expect(el.textContent).toContain('0/50');
  });

  it('disables Wyślij for empty and whitespace-only text', () => {
    expect(sendButton().disabled).toBe(true);
    type('   \n ');
    expect(sendButton().disabled).toBe(true);
    type('Pytanie');
    expect(sendButton().disabled).toBe(false);
  });

  it('emits the trimmed text on Wyślij', () => {
    type('  Pytanie  ');
    sendButton().click();
    expect(sent).toEqual(['Pytanie']);
  });

  it('accepts 2000 characters and rejects 2001 with the backend text', () => {
    type('a'.repeat(2000));
    expect(sendButton().disabled).toBe(false);
    expect(el.textContent).not.toContain('maksymalnie 2000');
    type('a'.repeat(2001));
    expect(sendButton().disabled).toBe(true);
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('Wiadomość może mieć maksymalnie 2000 znaków');
    expect(el.textContent).toContain('2001/2000');
  });

  it('Enter sends, Shift+Enter does not', () => {
    type('Pytanie');
    const shift = press({ key: 'Enter', shiftKey: true });
    expect(sent).toEqual([]);
    expect(shift.defaultPrevented).toBe(false);
    const plain = press({ key: 'Enter' });
    expect(plain.defaultPrevented).toBe(true);
    expect(sent).toEqual(['Pytanie']);
  });

  it('Enter on an empty draft sends nothing', () => {
    press({ key: 'Enter' });
    expect(sent).toEqual([]);
  });

  it('while streaming: textarea and Wyślij disabled, Stop visible and emitting', () => {
    type('Pytanie');
    fixture.componentRef.setInput('streaming', true);
    fixture.detectChanges();
    expect(textarea().disabled).toBe(true);
    expect(sendButton().disabled).toBe(true);
    const stop = buttons().find((b) => b.textContent!.trim() === 'Stop')!;
    stop.click();
    expect(stops).toBe(1);
  });

  it('hides Stop when no reply is streaming', () => {
    expect(buttons().some((b) => b.textContent!.trim() === 'Stop')).toBe(false);
  });

  it('shows the backend error under the composer', () => {
    fixture.componentRef.setInput('error', 'Poczekaj na zakończenie odpowiedzi');
    fixture.detectChanges();
    expect(el.querySelector('[role="alert"]')!.textContent).toContain('Poczekaj na zakończenie odpowiedzi');
  });
});
