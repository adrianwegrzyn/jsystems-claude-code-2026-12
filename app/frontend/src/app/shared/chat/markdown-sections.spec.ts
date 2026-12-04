import { splitSections } from './markdown-sections';

describe('splitSections', () => {
  it('splits on ### headings and flags only the Konflikt section', () => {
    const sections = splitSections('### Podsumowanie\nA\n\n### Konflikt\nB\n\n### Krok\nC');
    expect(sections.map((s) => s.conflict)).toEqual([false, true, false]);
    expect(sections[1].markdown).toBe('### Konflikt\nB');
  });

  it('keeps text before the first heading as its own section', () => {
    const sections = splitSections('Wstęp\n\n### Konflikt\nB');
    expect(sections).toHaveLength(2);
    expect(sections[0]).toEqual({ markdown: 'Wstęp', conflict: false });
  });

  it('returns a single plain section when there are no headings', () => {
    expect(splitSections('Zwykły tekst')).toEqual([{ markdown: 'Zwykły tekst', conflict: false }]);
  });

  it('does not split inside a fenced code block', () => {
    const sections = splitSections('### A\n```\n### Konflikt\n```');
    expect(sections).toHaveLength(1);
    expect(sections[0].conflict).toBe(false);
  });

  it('returns nothing for empty content', () => {
    expect(splitSections('')).toEqual([]);
  });
});
