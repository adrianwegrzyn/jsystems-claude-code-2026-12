import {
  BAD_NUMBER_BODY,
  NOT_FOUND_BODY,
  ORDER_4401,
  ORDER_4996,
  ORDER_5022,
  ORDER_5026,
  ORDER_5042,
  PROBLEM_HEADERS,
} from './testing/new-case-fixtures';
import { Harness, stubObjectUrls } from './testing/new-case-harness';

describe('NewCasePage order lookup', () => {
  let h: Harness;

  beforeEach(() => {
    stubObjectUrls();
    h = Harness.create();
  });

  afterEach(() => h.http.verify());

  const spinner = () => h.field('orderNumber').querySelector('mat-progress-spinner');
  const form = () => h.page.form.controls;

  it('AC-04: blur with a changed positive integer sends exactly one request and shows a spinner meanwhile', async () => {
    await h.type('orderNumber', '5026');
    h.http.expectNone('/api/orders/5026');
    await h.blur('orderNumber');
    expect(spinner()).not.toBeNull();
    const req = h.http.expectOne('/api/orders/5026');
    expect(req.request.method).toBe('GET');
    req.flush(ORDER_5026);
    await h.settle();
    expect(spinner()).toBeNull();
  });

  it('does not repeat the request when the value did not change, and sends a new one when it did', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.blur('orderNumber');
    h.http.expectNone('/api/orders/5026');
    await h.type('orderNumber', '5042');
    await h.blur('orderNumber');
    h.http.expectOne('/api/orders/5042').flush(ORDER_5042);
    await h.settle();
    expect(h.store.order()!.orderNumber).toBe(5042);
  });

  it('does not look up an empty value, zero or a non-number', async () => {
    for (const value of ['', '0', 'abc', '12.5', '-3']) {
      await h.typeAndBlur('orderNumber', value);
    }
    h.http.expectNone((r) => r.url.startsWith('/api/orders'));
  });

  it('the rest of the form stays enabled while the lookup runs', async () => {
    await h.typeAndBlur('orderNumber', '5026');
    expect(h.page.form.enabled).toBe(true);
    expect(h.control('modelName').disabled).toBe(false);
    h.http.expectOne('/api/orders/5026').flush(ORDER_5026);
    await h.settle();
  });

  it('AC-04: one item is preselected and shown in an item select under the order number', async () => {
    await h.lookup(5026, ORDER_5026);
    expect(h.fieldNames()).toEqual([
      'type',
      'orderNumber',
      'orderItemId',
      'equipmentCategory',
      'modelName',
      'purchaseDate',
      'reasonCategory',
      'description',
      'image',
    ]);
    expect(h.label('orderItemId')).toBe('Pozycja zamówienia');
    expect(form().orderItemId.value).toBe(6860);
    await h.settle();
    expect(h.field('orderItemId').textContent).toContain('Pixelon One 15');
  });

  it('AC-05: autofills category, model and purchase date from the item, and they stay editable', async () => {
    await h.lookup(5026, ORDER_5026);
    expect(form().equipmentCategory.value).toBe('SMARTPHONE');
    expect(form().modelName.value).toBe('Pixelon One 15');
    expect(form().purchaseDate.value).toEqual(new Date(2026, 5, 25));
    await h.typeAndBlur('modelName', 'Inny model');
    await h.typeAndBlur('purchaseDate', '2026-06-20');
    await h.pick('equipmentCategory', 'tablet');
    expect(form().modelName.value).toBe('Inny model');
    expect(form().purchaseDate.value).toEqual(new Date(2026, 5, 20));
    expect(form().equipmentCategory.value).toBe('TABLET');
  });

  it('AC-04: 2 items are not preselected and the item select is required on submit', async () => {
    await h.lookup(5042, ORDER_5042);
    expect(form().orderItemId.value).toBeNull();
    expect(form().modelName.value).toBe('');
    await h.submit();
    expect(h.error('orderItemId')).toBe('Wybierz pozycję zamówienia');
  });

  it('AC-04/AC-05: choosing one of 3 items autofills and a different choice refills', async () => {
    await h.lookup(5022, ORDER_5022);
    expect(await h.openSelect('orderItemId')).toEqual(['Pixelon One 15', 'Iberia Mini 23', 'SonicWave Edge 4']);
    await h.pick('orderItemId', 'Iberia Mini 23');
    expect(form().orderItemId.value).toBe(6855);
    expect(form().equipmentCategory.value).toBe('HEADPHONES');
    expect(form().modelName.value).toBe('Iberia Mini 23');
    expect(form().purchaseDate.value).toEqual(new Date(2026, 5, 23));
    await h.pick('orderItemId', 'Pixelon One 15');
    expect(form().modelName.value).toBe('Pixelon One 15');
    expect(form().equipmentCategory.value).toBe('SMARTPHONE');
  });

  it('AC-07: a 404 shows the backend text under the field and submission stays enabled', async () => {
    await h.type('orderNumber', '9999999');
    await h.blur('orderNumber');
    h.http
      .expectOne('/api/orders/9999999')
      .flush(NOT_FOUND_BODY, { status: 404, statusText: 'Not Found', headers: PROBLEM_HEADERS });
    await h.settle();
    expect(h.error('orderNumber')).toBe('Nie znaleziono zamówienia o numerze 9999999');
    expect(h.button('Wyślij do analizy')!.disabled).toBe(false);
    expect(h.fieldNames()).not.toContain('orderItemId');
    expect(h.el.querySelector('app-order-summary')).toBeNull();
  });

  it('a 400 from the lookup shows the backend text as the field error', async () => {
    await h.type('orderNumber', '77');
    await h.blur('orderNumber');
    h.http
      .expectOne('/api/orders/77')
      .flush(BAD_NUMBER_BODY, { status: 400, statusText: 'Bad Request', headers: PROBLEM_HEADERS });
    await h.settle();
    expect(h.error('orderNumber')).toBe('Numer zamówienia musi być liczbą');
  });

  it('a failed lookup after a successful one removes the order and the item select', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.type('orderNumber', '9999999');
    await h.blur('orderNumber');
    h.http
      .expectOne('/api/orders/9999999')
      .flush(NOT_FOUND_BODY, { status: 404, statusText: 'Not Found', headers: PROBLEM_HEADERS });
    await h.settle();
    expect(h.store.order()).toBeNull();
    expect(h.fieldNames()).not.toContain('orderItemId');
    expect(form().orderItemId.value).toBeNull();
  });

  it('clearing the order number removes the loaded order', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.typeAndBlur('orderNumber', '');
    expect(h.store.order()).toBeNull();
    expect(h.el.querySelector('app-order-summary')).toBeNull();
  });

  it('shows the order summary card with the selected item and history for the loaded order', async () => {
    await h.lookup(5026, ORDER_5026);
    const card = h.el.querySelector('app-order-summary') as HTMLElement;
    expect(card).not.toBeNull();
    expect(card.textContent).toContain('5026');
    expect(card.textContent).toContain('2026-06-25');
    expect(card.textContent).toContain('SK');
    expect(card.textContent).toContain('Pixelon One 15');
  });

  it('cancelled and pending orders get the highlighted status text', async () => {
    await h.lookup(4401, ORDER_4401);
    expect(h.el.querySelector('app-order-summary')!.textContent).toContain('Zamówienie anulowane');
    await h.type('orderNumber', '4996');
    await h.blur('orderNumber');
    h.http.expectOne('/api/orders/4996').flush(ORDER_4996);
    await h.settle();
    expect(h.el.querySelector('app-order-summary')!.textContent).toContain('Zamówienie w realizacji');
  });
});
