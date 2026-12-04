import { TestBed } from '@angular/core/testing';
import { MAT_DATE_LOCALE } from '@angular/material/core';
import { ISO_INPUT, IsoDateAdapter, fromIsoDate, toIsoDate } from './iso-date-adapter';

describe('IsoDateAdapter', () => {
  let adapter: IsoDateAdapter;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [IsoDateAdapter, { provide: MAT_DATE_LOCALE, useValue: 'pl-PL' }],
    });
    adapter = TestBed.inject(IsoDateAdapter);
  });

  it('parses RRRR-MM-DD as a local calendar day', () => {
    expect(adapter.parse('2026-07-01')).toEqual(new Date(2026, 6, 1));
  });

  it('parses DD.MM.RRRR with the day first', () => {
    expect(adapter.parse('01.07.2026')).toEqual(new Date(2026, 6, 1));
  });

  it('rejects impossible days and free text', () => {
    expect(adapter.parse('2026-02-30')).toBeNull();
    expect(adapter.parse('jutro')).toBeNull();
    expect(adapter.parse('')).toBeNull();
  });

  it('formats the input as RRRR-MM-DD', () => {
    expect(adapter.format(new Date(2026, 5, 5), ISO_INPUT)).toBe('2026-06-05');
  });

  it('round-trips through the helpers', () => {
    expect(toIsoDate(fromIsoDate('2026-12-31')!)).toBe('2026-12-31');
  });
});
