import { Harness, jpeg, stubObjectUrls } from './testing/new-case-harness';

describe('NewCasePage form', () => {
  let h: Harness;

  beforeEach(() => {
    stubObjectUrls();
    h = Harness.create();
  });

  afterEach(() => h.http.verify());

  it('AC-01: fields appear in the specified order with Polish labels (no order loaded: no item select)', () => {
    expect(h.fieldNames()).toEqual([
      'type',
      'orderNumber',
      'equipmentCategory',
      'modelName',
      'purchaseDate',
      'reasonCategory',
      'description',
      'image',
    ]);
    expect(h.label('type')).toBe('Typ zgłoszenia');
    expect(h.label('orderNumber')).toBe('Numer zamówienia (opcjonalnie)');
    expect(h.label('equipmentCategory')).toBe('Kategoria sprzętu');
    expect(h.label('modelName')).toBe('Model urządzenia');
    expect(h.label('purchaseDate')).toBe('Data zakupu');
    expect(h.label('reasonCategory')).toBe('Kategoria przyczyny');
    expect(h.label('description')).toBe('Opis');
    expect(h.label('image')).toBe('Zdjęcie');
    expect(h.button('Wyślij do analizy')).toBeDefined();
  });

  it('AC-01: the type toggle offers Reklamacja and Zwrot', () => {
    const labels = Array.from(h.field('type').querySelectorAll('button')).map((b) => b.textContent!.trim());
    expect(labels).toEqual(['Reklamacja', 'Zwrot']);
  });

  it('AC-10: the description label shows "(wymagane)" only for Reklamacja', async () => {
    expect(h.label('description')).toBe('Opis');
    await h.chooseType('Reklamacja');
    expect(h.label('description')).toBe('Opis (wymagane)');
    await h.chooseType('Zwrot');
    expect(h.label('description')).toBe('Opis');
  });

  it('AC-02: the equipment category list holds exactly the 7 Polish categories', async () => {
    expect(await h.openSelect('equipmentCategory')).toEqual([
      'laptop',
      'monitor',
      'router',
      'smartfon',
      'smartwatch',
      'tablet',
      'słuchawki',
    ]);
  });

  it('AC-03: reasons for Zwrot', async () => {
    await h.chooseType('Zwrot');
    expect(await h.openSelect('reasonCategory')).toEqual([
      'Zmiana decyzji',
      'Nie spełnia oczekiwań',
      'Dostarczono niewłaściwy produkt',
    ]);
  });

  it('AC-03: reasons for Reklamacja', async () => {
    await h.chooseType('Reklamacja');
    expect(await h.openSelect('reasonCategory')).toEqual([
      'Problem z baterią',
      'Problemy z łącznością',
      'Uszkodzenie w transporcie',
      'Wada fabryczna',
      'Problemy z wydajnością',
      'Wada ekranu',
    ]);
  });

  it('AC-03: changing the type clears the selected reason category', async () => {
    await h.chooseType('Reklamacja');
    await h.pick('reasonCategory', 'Wada ekranu');
    expect(h.page.form.controls.reasonCategory.value).toBe('SCREEN_DEFECT');
    await h.chooseType('Zwrot');
    expect(h.page.form.controls.reasonCategory.value).toBeNull();
  });

  describe('validation messages', () => {
    it('AC-09: a purchase date after the business date blocks with the exact text, on blur', async () => {
      await h.typeAndBlur('purchaseDate', '2026-07-02');
      expect(h.error('purchaseDate')).toBe('Data zakupu nie może być późniejsza niż 2026-07-01');
    });

    it('AC-09: a purchase date equal to the business date is valid', async () => {
      await h.typeAndBlur('purchaseDate', '2026-07-01');
      expect(h.page.form.controls.purchaseDate.valid).toBe(true);
      expect(h.error('purchaseDate')).toBeNull();
    });

    it('AC-10: a complaint description shorter than 10 characters shows the exact text on blur', async () => {
      await h.chooseType('Reklamacja');
      await h.typeAndBlur('description', 'krótki');
      expect(h.error('description')).toBe('Opis jest wymagany dla reklamacji (min. 10 znaków)');
    });

    it('AC-10: a return needs no description; both types are limited to 2000 characters', async () => {
      await h.chooseType('Zwrot');
      await h.typeAndBlur('description', '');
      expect(h.error('description')).toBeNull();
      await h.typeAndBlur('description', 'a'.repeat(2001));
      expect(h.error('description')).toBe('Opis może mieć maksymalnie 2000 znaków');
      await h.typeAndBlur('description', 'a'.repeat(2000));
      expect(h.error('description')).toBeNull();
    });

    it('switching the type to Reklamacja revalidates a short description', async () => {
      await h.chooseType('Zwrot');
      await h.typeAndBlur('description', 'krótki');
      await h.chooseType('Reklamacja');
      expect(h.error('description')).toBe('Opis jest wymagany dla reklamacji (min. 10 znaków)');
    });

    it('required fields show the backend texts on blur of the model name', async () => {
      await h.typeAndBlur('modelName', '   ');
      expect(h.error('modelName')).toBe('Podaj model urządzenia');
    });

    it('on submit every invalid field shows its exact message and no request is sent', async () => {
      await h.submit();
      expect(h.error('type')).toBe('Wybierz typ zgłoszenia');
      expect(h.error('equipmentCategory')).toBe('Wybierz kategorię sprzętu');
      expect(h.error('modelName')).toBe('Podaj model urządzenia');
      expect(h.error('purchaseDate')).toBe('Podaj datę zakupu');
      expect(h.error('reasonCategory')).toBe('Wybierz kategorię przyczyny');
      expect(h.error('image')).toBe('Dodaj zdjęcie urządzenia');
      h.http.expectNone('/api/cases');
    });

    it('AC-11: submitting a complaint with a short description and no image shows both texts', async () => {
      await h.chooseType('Reklamacja');
      await h.typeAndBlur('description', 'krótki');
      await h.submit();
      expect(h.error('description')).toBe('Opis jest wymagany dla reklamacji (min. 10 znaków)');
      expect(h.error('image')).toBe('Dodaj zdjęcie urządzenia');
    });

    it('a non-numeric order number shows the backend text without a request', async () => {
      await h.typeAndBlur('orderNumber', 'abc');
      expect(h.error('orderNumber')).toBe('Numer zamówienia musi być liczbą');
      h.http.expectNone('/api/orders/abc');
    });
  });

  describe('image', () => {
    it('AC-11/AC-12: a JPEG shows a thumbnail and a Usuń button that removes it again', async () => {
      await h.attach(jpeg());
      const img = h.field('image').querySelector('img')!;
      expect(img.getAttribute('src')).toBe('blob:test-1');
      expect(h.field('image').textContent).toContain('telefon.jpg');
      h.field('image')
        .querySelectorAll('button')
        .forEach((b) => b.textContent!.trim() === 'Usuń' && b.click());
      await h.settle();
      expect(h.field('image').querySelector('img')).toBeNull();
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-1');
      expect(h.page.imageFile()).toBeNull();
    });

    it('accepts PNG and WebP by MIME type', async () => {
      await h.attach(jpeg('a.png', 'image/png'));
      expect(h.error('image')).toBeNull();
      await h.attach(jpeg('a.webp', 'image/webp'));
      expect(h.error('image')).toBeNull();
      expect(h.page.imageFile()!.name).toBe('a.webp');
    });

    it('AC-12: another format is rejected with the exact text and not attached', async () => {
      await h.attach(jpeg('a.gif', 'image/gif'));
      expect(h.error('image')).toBe('Dozwolone formaty: JPEG, PNG, WebP');
      expect(h.page.imageFile()).toBeNull();
      expect(h.field('image').querySelector('img')).toBeNull();
    });

    it('AC-12: a file over 10 MB is rejected with the exact text', async () => {
      const big = jpeg();
      Object.defineProperty(big, 'size', { value: 10 * 1024 * 1024 + 1 });
      await h.attach(big);
      expect(h.error('image')).toBe('Plik przekracza limit 10 MB');
      expect(h.page.imageFile()).toBeNull();
    });

    it('a new file replaces the old one and revokes its object URL', async () => {
      await h.attach(jpeg('a.jpg'));
      await h.attach(jpeg('b.jpg'));
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-1');
      expect(h.field('image').textContent).toContain('b.jpg');
    });

    it('revokes the object URL when the page is destroyed', async () => {
      await h.attach(jpeg());
      h.fixture.destroy();
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:test-1');
    });
  });

  it('the form is enabled initially', () => {
    expect(h.page.form.enabled).toBe(true);
  });
});
