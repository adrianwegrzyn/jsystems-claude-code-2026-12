import { Harness, stubObjectUrls } from './testing/new-case-harness';

describe('Datepicker Polish labels', () => {
  let h: Harness;

  beforeEach(() => {
    stubObjectUrls();
    h = Harness.create();
  });

  afterEach(() => h.http.verify());

  const toggle = () => h.field('purchaseDate').querySelector('mat-datepicker-toggle button')!;

  it('the toggle button is labelled "Otwórz kalendarz"', () => {
    expect(toggle().getAttribute('aria-label')).toBe('Otwórz kalendarz');
  });

  it('the open calendar uses Polish navigation labels', async () => {
    (toggle() as HTMLElement).click();
    await h.settle();
    const labels = Array.from(document.querySelectorAll('mat-calendar [aria-label]')).map((e) =>
      e.getAttribute('aria-label'),
    );
    expect(labels).toContain('Poprzedni miesiąc');
    expect(labels).toContain('Następny miesiąc');
    expect(labels).toContain('Wybierz miesiąc i rok');
  });
});
