import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideMarkdown } from 'ngx-markdown';
import { ChatMessage } from './chat-message';
import { ChatItem } from './chat.model';
import { FIRST_MARKDOWN } from './testing/chat-fixtures';

function item(partial: Partial<ChatItem>): ChatItem {
  return {
    key: 'm1',
    id: 1,
    role: 'ASSISTANT',
    kind: 'REPLY',
    content: 'Tekst testowy.',
    status: 'COMPLETE',
    tools: [],
    ...partial,
  };
}

describe('ChatMessage', () => {
  let fixture: ComponentFixture<ChatMessage>;

  beforeEach(() => TestBed.configureTestingModule({ providers: [provideMarkdown()] }));

  async function render(message: ChatItem, retryDisabled = false) {
    fixture = TestBed.createComponent(ChatMessage);
    fixture.componentRef.setInput('message', message);
    fixture.componentRef.setInput('retryDisabled', retryDisabled);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('renders assistant Markdown with ### headings as headings', async () => {
    const el = await render(item({ kind: 'FIRST', content: FIRST_MARKDOWN }));
    const headings = Array.from(el.querySelectorAll('h3')).map((h) => h.textContent!.trim());
    expect(headings).toEqual(['Podsumowanie', 'Konflikt', 'Następny krok']);
  });

  it('puts only the Konflikt section in the warning container', async () => {
    const el = await render(item({ kind: 'FIRST', content: FIRST_MARKDOWN }));
    const conflicts = el.querySelectorAll('.conflict');
    expect(conflicts).toHaveLength(1);
    expect(conflicts[0].querySelector('h3')!.textContent).toContain('Konflikt');
    expect(conflicts[0].textContent).toContain('Tekst testowy konfliktu.');
  });

  it('does not render raw HTML from assistant content', async () => {
    const el = await render(
      item({ content: 'Przed <script>window.__pwned = 1</script><img src="x" onerror="window.__pwned = 1"> po' }),
    );
    expect(el.querySelector('script')).toBeNull();
    expect(el.querySelector('img[onerror]')).toBeNull();
    expect((window as unknown as { __pwned?: number }).__pwned).toBeUndefined();
    expect(el.textContent).toContain('Przed');
  });

  it('shows user text literally, without interpreting Markdown or HTML', async () => {
    const el = await render(item({ role: 'USER', content: 'Pytanie <b>x</b> i **gwiazdki**' }));
    expect(el.querySelector('b')).toBeNull();
    expect(el.querySelector('strong')).toBeNull();
    expect(el.textContent).toContain('Pytanie <b>x</b> i **gwiazdki**');
  });

  it('marks a STOPPED reply and keeps its partial text', async () => {
    const el = await render(item({ status: 'STOPPED', content: 'Częściowy tekst' }));
    expect(el.textContent).toContain('Częściowy tekst');
    expect(el.querySelector('.status-line')!.textContent).toContain('Odpowiedź zatrzymana');
    expect(el.querySelector('button')).toBeNull();
  });

  it('marks a FAILED reply and offers Ponów, which emits retry', async () => {
    const el = await render(item({ status: 'FAILED', content: '' }));
    expect(el.querySelector('.status-line')!.textContent).toContain('Nie udało się uzyskać odpowiedzi');
    const button = el.querySelector('button')!;
    expect(button.textContent!.trim()).toBe('Ponów');
    let retries = 0;
    fixture.componentInstance.retry.subscribe(() => retries++);
    button.click();
    expect(retries).toBe(1);
  });

  it('disables Ponów while retryDisabled is set', async () => {
    const el = await render(item({ status: 'FAILED' }), true);
    expect(el.querySelector('button')!.disabled).toBe(true);
  });

  it('shows a chip per tool call inside the bubble', async () => {
    const el = await render(
      item({
        status: 'STREAMING',
        content: '',
        tools: [{ name: 'get_customer_history', label: 'Sprawdzam historię klienta' }],
      }),
    );
    expect(el.querySelector('app-tool-chip')!.textContent).toContain('Sprawdzam historię klienta');
  });
});
