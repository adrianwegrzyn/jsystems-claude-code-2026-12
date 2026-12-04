import { HttpDownloadProgressEvent, HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, TestRequest, provideHttpClientTesting } from '@angular/common/http/testing';
import { ApplicationRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ConfigService } from '../../core/config.service';
import { CaseStore } from './case.store';
import { APP_CONFIG, closedView, failedView, needsReviewView, readyView } from './testing/case-fixtures';

// Only our own HTTP boundary (Angular HttpClient) is replaced; no LLM or Jev is involved.
describe('CaseStore', () => {
  let store: CaseStore;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), CaseStore],
    });
    TestBed.inject(ConfigService).config.set(APP_CONFIG);
    store = TestBed.inject(CaseStore);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const settle = () => TestBed.inject(ApplicationRef).whenStable();

  async function load(view = failedView()) {
    store.id.set(String(view.id));
    TestBed.tick();
    http.expectOne(`/api/cases/${view.id}`).flush(view);
    await settle();
  }

  function progress(req: TestRequest, partialText: string) {
    req.event({
      type: HttpEventType.DownloadProgress,
      loaded: partialText.length,
      partialText,
    } as HttpDownloadProgressEvent);
  }

  const stageEvent = (stage: string, status: string) =>
    `event: stage\ndata: ${JSON.stringify({ stage, status, label: 'x' })}\n\n`;

  it('loads the case view for the id', async () => {
    await load(readyView());
    expect(store.view()?.id).toBe(2);
    expect(store.loadError()).toBeNull();
  });

  it('exposes the backend text when loading fails', async () => {
    store.id.set('99');
    TestBed.tick();
    http.expectOne('/api/cases/99').flush(
      JSON.stringify({ status: 404, detail: 'Nie znaleziono sprawy' }),
      { status: 404, statusText: 'Not Found', headers: { 'Content-Type': 'application/problem+json' } },
    );
    await settle();
    expect(store.view()).toBeUndefined();
    expect(store.loadError()).toBe('Nie znaleziono sprawy');
  });

  it('confirm() posts CONFIRM and replaces the view with the returned CaseView', async () => {
    await load(readyView());
    const done = store.confirm();
    const req = http.expectOne('/api/cases/2/decision');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ action: 'CONFIRM' });
    expect(store.busy()).toBe(true);
    req.flush(closedView());
    await done;
    expect(store.busy()).toBe(false);
    expect(store.view()?.status).toBe('CLOSED');
    expect(store.decisionError()).toBeNull();
  });

  it('saveManual() posts MANUAL with the decision and justification', async () => {
    await load(needsReviewView());
    const done = store.saveManual('ACCEPTED', 'Uzasadnienie testowe.');
    const req = http.expectOne('/api/cases/1/decision');
    expect(req.request.body).toEqual({
      action: 'MANUAL',
      decision: 'ACCEPTED',
      justification: 'Uzasadnienie testowe.',
    });
    req.flush({ ...closedView(), id: 1 });
    await done;
    expect(store.view()?.status).toBe('CLOSED');
  });

  it('shows the problem+json text of a rejected decision and keeps the view', async () => {
    await load(readyView());
    const done = store.confirm();
    http.expectOne('/api/cases/2/decision').flush(
      JSON.stringify({ status: 409, detail: 'Decyzja została już zapisana' }),
      { status: 409, statusText: 'Conflict', headers: { 'Content-Type': 'application/problem+json' } },
    );
    await done;
    expect(store.decisionError()).toBe('Decyzja została już zapisana');
    expect(store.view()?.status).toBe('AWAITING_DECISION');
    expect(store.busy()).toBe(false);
  });

  it('clears an earlier decision error on the next attempt', async () => {
    await load(readyView());
    const first = store.confirm();
    http.expectOne('/api/cases/2/decision').flush(
      JSON.stringify({ status: 409, detail: 'Decyzja została już zapisana' }),
      { status: 409, statusText: 'Conflict', headers: { 'Content-Type': 'application/problem+json' } },
    );
    await first;
    const second = store.confirm();
    expect(store.decisionError()).toBeNull();
    http.expectOne('/api/cases/2/decision').flush(closedView());
    await second;
  });

  it('retry() starts the progress list at the failed stage, then follows stage events', async () => {
    await load(failedView());
    store.retry();
    const req = http.expectOne('/api/cases/3/retry');
    expect(req.request.method).toBe('POST');
    expect(store.retrying()).toBe(true);
    expect(store.retrySteps().map((s) => s.state)).toEqual(['done', 'done', 'pending', 'pending']);

    const started = stageEvent('JEV', 'STARTED');
    progress(req, started);
    expect(store.retrySteps().map((s) => s.state)).toEqual(['done', 'done', 'running', 'pending']);

    const jevDone = started + stageEvent('JEV', 'COMPLETED') + stageEvent('AGENT', 'STARTED');
    progress(req, jevDone);
    expect(store.retrySteps().map((s) => s.state)).toEqual(['done', 'done', 'done', 'running']);
    req.flush(jevDone);
    // the stream ended without done: the interruption is reported and the case is reloaded
    expect(store.retryError()).toBe('Połączenie z serwerem zostało przerwane');
    TestBed.tick(); // the reload is issued by the resource effect
    http.expectOne('/api/cases/3').flush(failedView());
    await settle();
  });

  it('retry() reloads the case on done and stops retrying', async () => {
    await load(failedView());
    store.retry();
    const req = http.expectOne('/api/cases/3/retry');
    const body =
      stageEvent('JEV', 'COMPLETED') +
      stageEvent('AGENT', 'COMPLETED') +
      'event: done\ndata: {"caseId":3,"status":"AWAITING_DECISION","nextStep":"READY"}\n\n';
    req.flush(body);

    expect(store.retrying()).toBe(false);
    expect(store.retryError()).toBeNull();
    TestBed.tick(); // the reload is issued by the resource effect
    const reload = http.expectOne('/api/cases/3');
    reload.flush({ ...readyView(), id: 3 });
    await settle();
    expect(store.view()?.status).toBe('AWAITING_DECISION');
  });

  it('retry() shows an error event message and reloads the case', async () => {
    await load(failedView());
    store.retry();
    const req = http.expectOne('/api/cases/3/retry');
    req.flush(
      stageEvent('JEV', 'FAILED') +
        'event: error\ndata: {"code":"MODEL_TIMEOUT","message":"Etap nie powiódł się"}\n\n',
    );
    expect(store.retrySteps()[2].state).toBe('failed');
    expect(store.retryError()).toBe('Etap nie powiódł się');
    expect(store.retrying()).toBe(false);
    TestBed.tick(); // the reload is issued by the resource effect
    http.expectOne('/api/cases/3').flush(failedView());
    await settle();
  });

  it('retry() shows the problem+json text when the request is rejected', async () => {
    await load(failedView());
    store.retry();
    http.expectOne('/api/cases/3/retry').flush(
      JSON.stringify({ status: 409, detail: 'Sprawa nie wymaga ponowienia' }),
      { status: 409, statusText: 'Conflict', headers: { 'Content-Type': 'application/problem+json' } },
    );
    await settle();
    expect(store.retryError()).toBe('Sprawa nie wymaga ponowienia');
    expect(store.retrying()).toBe(false);
  });
});
