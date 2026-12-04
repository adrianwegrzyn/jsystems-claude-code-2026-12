export interface MarkdownSection {
  markdown: string;
  /** The section whose `###` heading starts with "Konflikt" (ADR-002 section 3.6). */
  conflict: boolean;
}

const HEADING = /^###\s+(.*)$/;
const FENCE = /^\s*(```|~~~)/;

/** Splits assistant Markdown on `### ` headings so that each section can be styled separately. */
export function splitSections(markdown: string): MarkdownSection[] {
  const sections: { lines: string[]; conflict: boolean }[] = [];
  let current: { lines: string[]; conflict: boolean } | null = null;
  let inFence = false;

  for (const line of markdown.split('\n')) {
    if (FENCE.test(line)) {
      inFence = !inFence;
    }
    const heading = inFence ? null : HEADING.exec(line);
    if (heading) {
      current = { lines: [line], conflict: heading[1].trim().toLowerCase().startsWith('konflikt') };
      sections.push(current);
    } else {
      if (!current) {
        current = { lines: [], conflict: false };
        sections.push(current);
      }
      current.lines.push(line);
    }
  }

  return sections
    .map((s) => ({ markdown: s.lines.join('\n').trim(), conflict: s.conflict }))
    .filter((s) => s.markdown.length > 0);
}
