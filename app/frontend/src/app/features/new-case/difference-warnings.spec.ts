import { differenceWarnings, UNVERIFIED_WARNING } from './difference-warnings';
import { ORDER_5026 } from './testing/new-case-fixtures';
import { Harness, stubObjectUrls } from './testing/new-case-harness';

const item = ORDER_5026.items[0];
const labels = { SMARTPHONE: 'smartfon', TABLET: 'tablet' };

describe('differenceWarnings', () => {
  const base = { equipmentCategory: 'SMARTPHONE', modelName: 'Pixelon One 15', purchaseDate: '2026-06-25' };

  it('is empty when the form matches the item', () => {
    expect(differenceWarnings(base, item, ORDER_5026.orderDate, labels)).toEqual([]);
  });

  it('gives one line per differing field with both values', () => {
    const lines = differenceWarnings(
      { equipmentCategory: 'TABLET', modelName: 'Inny model', purchaseDate: '2026-06-20' },
      item,
      ORDER_5026.orderDate,
      labels,
    );
    expect(lines).toEqual([
      'Kategoria sprzętu: formularz „tablet”, zamówienie „smartfon”',
      'Model urządzenia: formularz „Inny model”, zamówienie „Pixelon One 15”',
      'Data zakupu: formularz „2026-06-20”, zamówienie „2026-06-25”',
    ]);
  });

  it('names only the differing field', () => {
    expect(differenceWarnings({ ...base, modelName: 'X' }, item, ORDER_5026.orderDate, labels)).toEqual([
      'Model urządzenia: formularz „X”, zamówienie „Pixelon One 15”',
    ]);
  });

  it('ignores surrounding whitespace and case in the model name, and empty form values', () => {
    expect(
      differenceWarnings(
        { equipmentCategory: null, modelName: '  pixelon one 15 ', purchaseDate: null },
        item,
        ORDER_5026.orderDate,
        labels,
      ),
    ).toEqual([]);
  });

  it('without an item returns the single unverified line', () => {
    expect(differenceWarnings(base, null, null, labels)).toEqual([UNVERIFIED_WARNING]);
    expect(UNVERIFIED_WARNING).toBe('Zamówienie niezweryfikowane — sprawa trafi do weryfikacji');
  });
});

describe('NewCasePage warnings', () => {
  let h: Harness;

  beforeEach(() => {
    stubObjectUrls();
    h = Harness.create();
  });

  afterEach(() => h.http.verify());

  const lines = () => Array.from(h.el.querySelectorAll('.warnings li')).map((li) => li.textContent!.trim());

  it('shows the unverified line above the submit button when no order is loaded', () => {
    expect(lines()).toEqual(['Zamówienie niezweryfikowane — sprawa trafi do weryfikacji']);
    const warnings = h.el.querySelector('.warnings')!;
    const submit = h.button('Wyślij do analizy')!;
    expect(warnings.compareDocumentPosition(submit) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('shows no warning when the loaded order agrees with the form (autofill)', async () => {
    await h.lookup(5026, ORDER_5026);
    expect(lines()).toEqual([]);
    expect(h.el.querySelector('.warnings')).toBeNull();
  });

  it('AC-06: shows one line per field edited away from the order item, and submit stays enabled', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.typeAndBlur('modelName', 'Inny model');
    await h.pick('equipmentCategory', 'tablet');
    expect(lines()).toEqual([
      'Kategoria sprzętu: formularz „tablet”, zamówienie „smartfon”',
      'Model urządzenia: formularz „Inny model”, zamówienie „Pixelon One 15”',
    ]);
    expect(h.button('Wyślij do analizy')!.disabled).toBe(false);
  });

  it('AC-06: the purchase date difference names both dates', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.typeAndBlur('purchaseDate', '2026-06-20');
    expect(lines()).toEqual(['Data zakupu: formularz „2026-06-20”, zamówienie „2026-06-25”']);
  });

  it('returns to the unverified line when the order is not found', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.typeAndBlur('orderNumber', '');
    expect(lines()).toEqual(['Zamówienie niezweryfikowane — sprawa trafi do weryfikacji']);
  });
});
