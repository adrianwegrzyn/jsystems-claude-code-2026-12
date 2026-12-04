import { Injectable } from '@angular/core';
import { NativeDateAdapter } from '@angular/material/core';

/** The display format token understood by `IsoDateAdapter.format`. */
export const ISO_INPUT = 'iso';

export const ISO_DATE_FORMATS = {
  parse: { dateInput: null },
  display: {
    dateInput: ISO_INPUT,
    monthYearLabel: { year: 'numeric', month: 'short' },
    dateA11yLabel: { year: 'numeric', month: 'long', day: 'numeric' },
    monthYearA11yLabel: { year: 'numeric', month: 'long' },
  },
};

/** `Date` to `RRRR-MM-DD` using the local calendar day (never UTC). */
export function toIsoDate(date: Date): string {
  const pad = (n: number, width = 2) => String(n).padStart(width, '0');
  return `${pad(date.getFullYear(), 4)}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** `RRRR-MM-DD` to a local-midnight `Date`; null for anything that is not a real calendar day. */
export function fromIsoDate(text: string): Date | null {
  return build(text.match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/), 1, 2, 3);
}

function build(match: RegExpMatchArray | null, y: number, m: number, d: number): Date | null {
  if (!match) {
    return null;
  }
  const year = Number(match[y]);
  const month = Number(match[m]);
  const day = Number(match[d]);
  const date = new Date(year, month - 1, day);
  const real = date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day;
  return real ? date : null;
}

/**
 * Typed dates are `RRRR-MM-DD` (the format of the API and of the PRD messages) or `DD.MM.RRRR`.
 * The native adapter would read `01.07.2026` as 7 January, so parsing is explicit.
 */
@Injectable()
export class IsoDateAdapter extends NativeDateAdapter {
  override parse(value: unknown): Date | null {
    if (typeof value !== 'string') {
      return super.parse(value);
    }
    const text = value.trim();
    if (!text) {
      return null;
    }
    return fromIsoDate(text) ?? build(text.match(/^(\d{1,2})\.(\d{1,2})\.(\d{4})$/), 3, 2, 1);
  }

  override format(date: Date, displayFormat: unknown): string {
    return displayFormat === ISO_INPUT ? toIsoDate(date) : super.format(date, displayFormat as object);
  }
}
