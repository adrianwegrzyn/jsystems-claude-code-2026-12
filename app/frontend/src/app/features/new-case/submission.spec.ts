import { HttpDownloadProgressEvent, HttpEventType } from '@angular/common/http';
import { TestRequest } from '@angular/common/http/testing';
import { ORDER_5026, PROBLEM_HEADERS, SUBMIT_400_BODY } from './testing/new-case-fixtures';
import { Harness, jpeg, stubObjectUrls } from './testing/new-case-harness';

const sse = (name: string, data: object) => `event: ${name}\ndata: ${JSON.stringify(data)}\n\n`;
const caseEvent = (caseId = 7) => sse('case', { caseId });
const stage = (stage: string, status: string) => sse('stage', { stage, status, label: 'x' });
const done = (caseId = 7) => sse('done', { caseId, status: 'AWAITING_DECISION', nextStep: 'READY' });

function progress(req: TestRequest, partialText: string) {
  req.event({ type: HttpEventType.DownloadProgress, loaded: partialText.length, partialText } as HttpDownloadProgressEvent);
}

function readBlob(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(blob);
  });
}

describe('NewCasePage submission', () => {
  let h: Harness;

  beforeEach(() => {
    stubObjectUrls();
    h = Harness.create();
  });

  afterEach(() => h.http.verify());

  const states = () =>
    Array.from(h.el.querySelectorAll('app-stage-progress li')).map((li) => li.getAttribute('data-state'));
  const labels = () =>
    Array.from(h.el.querySelectorAll('app-stage-progress .label')).map((l) => l.textContent!.trim());
  const submitError = () => h.el.querySelector('.submit-error')?.textContent?.trim() ?? null;

  async function submitValid(file = jpeg()): Promise<TestRequest> {
    await h.fillValid(file);
    await h.submit();
    return h.postRequest();
  }

  it('sends multipart: part case is JSON, part image is the file (no order)', async () => {
    const file = jpeg('telefon.jpg');
    const req = await submitValid(file);
    const body = req.request.body as FormData;
    expect(body).toBeInstanceOf(FormData);
    const casePart = body.get('case') as Blob;
    expect(casePart.type).toBe('application/json');
    expect(JSON.parse(await readBlob(casePart))).toEqual({
      type: 'COMPLAINT',
      equipmentCategory: 'SMARTPHONE',
      modelName: 'Pixelon One 15',
      purchaseDate: '2026-06-25',
      reasonCategory: 'BATTERY_ISSUE',
      description: 'Telefon nie ładuje się od kilku dni.',
      continueWithoutOrder: true,
    });
    const image = body.get('image') as File;
    expect(image.name).toBe('telefon.jpg');
    expect(image.type).toBe('image/jpeg');
    expect(Array.from(body.keys()).sort()).toEqual(['case', 'image']);
  });

  it('includes the order number and the item id for a loaded order', async () => {
    await h.lookup(5026, ORDER_5026);
    await h.chooseType('Reklamacja');
    await h.pick('reasonCategory', 'Wada ekranu');
    await h.typeAndBlur('description', 'Pęknięty ekran po upadku.');
    await h.attach(jpeg());
    await h.submit();
    const body = h.postRequest().request.body as FormData;
    expect(JSON.parse(await readBlob(body.get('case') as Blob))).toEqual({
      type: 'COMPLAINT',
      orderNumber: '5026',
      orderItemId: 6860,
      equipmentCategory: 'SMARTPHONE',
      modelName: 'Pixelon One 15',
      purchaseDate: '2026-06-25',
      reasonCategory: 'SCREEN_DEFECT',
      description: 'Pęknięty ekran po upadku.',
      continueWithoutOrder: false,
    });
  });

  it('AC-14: disables the form and shows the 4 stage labels from the config as pending', async () => {
    await submitValid();
    expect(h.page.form.disabled).toBe(true);
    expect(h.button('Wyślij do analizy')!.disabled).toBe(true);
    expect(labels()).toEqual(['Analiza zdjęcia', 'Reguły', 'Model decyzyjny', 'Propozycja agenta']);
    expect(states()).toEqual(['pending', 'pending', 'pending', 'pending']);
  });

  it('AC-14: stage events move the steps from running to done', async () => {
    const req = await submitValid();
    progress(req, caseEvent() + stage('IMAGE', 'STARTED'));
    await h.settle();
    expect(states()).toEqual(['running', 'pending', 'pending', 'pending']);
    progress(req, caseEvent() + stage('IMAGE', 'STARTED') + stage('IMAGE', 'COMPLETED') + stage('RULES', 'STARTED'));
    await h.settle();
    expect(states()).toEqual(['done', 'running', 'pending', 'pending']);
    expect(h.navigate).not.toHaveBeenCalled();
  });

  it('a failed stage shows the failed state', async () => {
    const req = await submitValid();
    progress(req, caseEvent() + stage('IMAGE', 'STARTED') + stage('IMAGE', 'FAILED'));
    await h.settle();
    expect(states()[0]).toBe('failed');
  });

  it('done navigates to the case', async () => {
    const req = await submitValid();
    const all =
      caseEvent() +
      ['IMAGE', 'RULES', 'JEV', 'AGENT'].map((s) => stage(s, 'STARTED') + stage(s, 'COMPLETED')).join('') +
      done();
    progress(req, all);
    req.flush(all);
    await h.settle();
    expect(states()).toEqual(['done', 'done', 'done', 'done']);
    expect(h.navigate).toHaveBeenCalledTimes(1);
    expect(h.navigate).toHaveBeenCalledWith(['/sprawa', 7]);
  });

  it('ignores a second submit while the first one is running', async () => {
    await submitValid();
    await h.submit();
    h.http.expectNone('/api/cases');
  });

  it('400: re-enables the form and maps every field error under its field', async () => {
    const req = await submitValid();
    req.flush(SUBMIT_400_BODY, { status: 400, statusText: 'Bad Request', headers: PROBLEM_HEADERS });
    await h.settle();
    expect(h.page.form.enabled).toBe(true);
    expect(h.button('Wyślij do analizy')!.disabled).toBe(false);
    expect(h.el.querySelector('app-stage-progress')).toBeNull();
    expect(h.error('description')).toBe('Opis jest wymagany dla reklamacji (min. 10 znaków)');
    expect(h.error('image')).toBe('Dodaj zdjęcie urządzenia');
    expect(h.error('equipmentCategory')).toBe('Wybierz kategorię sprzętu');
    expect(h.error('modelName')).toBe('Podaj model urządzenia');
    expect(h.error('purchaseDate')).toBe('Data zakupu nie może być późniejsza niż 2026-07-01');
    expect(h.error('reasonCategory')).toBe('Kategoria przyczyny nie pasuje do typu zgłoszenia');
    expect(h.navigate).not.toHaveBeenCalled();
  });

  it('400: the server error disappears when the field is edited', async () => {
    const req = await submitValid();
    req.flush(SUBMIT_400_BODY, { status: 400, statusText: 'Bad Request', headers: PROBLEM_HEADERS });
    await h.settle();
    await h.typeAndBlur('modelName', 'Nowy model');
    expect(h.error('modelName')).toBeNull();
  });

  it('a stream that breaks after the case event shows the message and still navigates to the case', async () => {
    const req = await submitValid();
    const partial = caseEvent() + stage('IMAGE', 'STARTED');
    progress(req, partial);
    req.flush(partial);
    await h.settle();
    expect(submitError()).toBe('Połączenie z serwerem zostało przerwane');
    expect(h.navigate).toHaveBeenCalledWith(['/sprawa', 7]);
  });

  it('a stream that breaks before the case event shows the message, does not navigate and re-enables the form', async () => {
    const req = await submitValid();
    req.flush('');
    await h.settle();
    expect(submitError()).toBe('Połączenie z serwerem zostało przerwane');
    expect(h.navigate).not.toHaveBeenCalled();
    expect(h.page.form.enabled).toBe(true);
  });

  it('a network failure shows the connection error and re-enables the form', async () => {
    const req = await submitValid();
    req.error(new ProgressEvent('error'));
    await h.settle();
    expect(submitError()).toBe('Nie udało się połączyć z serwerem');
    expect(h.page.form.enabled).toBe(true);
  });
});
