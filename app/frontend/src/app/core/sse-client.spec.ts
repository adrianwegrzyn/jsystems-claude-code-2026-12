import { HttpDownloadProgressEvent, HttpEventType, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ApiError } from './api-error';
import { SseClient } from './sse-client';
import { SseEvent } from './sse-event';

// Only our own HTTP boundary (Angular HttpClient) is replaced here;
// no LLM or Jev is involved in these tests.
describe('SseClient', () => {
  let client: SseClient;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    client = TestBed.inject(SseClient);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  function collect(request = { url: '/api/cases', body: { a: 1 } }) {
    const events: SseEvent[] = [];
    let error: unknown;
    let completed = false;
    const subscription = client.stream(request).subscribe({
      next: (e) => events.push(e),
      error: (e) => (error = e),
      complete: () => (completed = true),
    });
    return {
      events,
      subscription,
      get error() {
        return error;
      },
      get completed() {
        return completed;
      },
    };
  }

  function progress(req: ReturnType<HttpTestingController['expectOne']>, partialText: string) {
    req.event({
      type: HttpEventType.DownloadProgress,
      loaded: partialText.length,
      partialText,
    } as HttpDownloadProgressEvent);
  }

  it('posts with download progress only, never upload progress (NG02824)', () => {
    collect();
    const req = http.expectOne('/api/cases');
    expect(req.request.method).toBe('POST');
    expect(req.request.reportDownloadProgress).toBe(true);
    expect(req.request.reportUploadProgress).toBe(false);
    expect(req.request.responseType).toBe('text');
    expect(req.request.body).toEqual({ a: 1 });
  });

  it('parses events split in the middle of a line, in order', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    const full =
      'event: case\ndata: {"caseId":7}\n\n' +
      'event: stage\ndata: {"stage":"IMAGE","status":"STARTED","label":"Analiza zdjęcia"}\n\n' +
      'event: done\ndata: {"caseId":7,"status":"READY","nextStep":"PROPOSAL_READY"}\n\n';
    progress(req, full.slice(0, 20));
    progress(req, full.slice(0, 60));
    progress(req, full.slice(0, 130));
    progress(req, full);
    req.flush(full);

    expect(result.events.map((e) => e.type)).toEqual(['case', 'stage', 'done']);
    expect(result.events[0]).toEqual({ type: 'case', caseId: 7 });
    expect(result.events[1]).toEqual({
      type: 'stage',
      stage: 'IMAGE',
      status: 'STARTED',
      label: 'Analiza zdjęcia',
    });
    expect(result.completed).toBe(true);
  });

  it('does not double count the cumulative partialText', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    const a = 'event: delta\ndata: {"text":"Ala "}\n\n';
    const b = a + 'event: delta\ndata: {"text":"ma kota"}\n\n';
    progress(req, a);
    progress(req, a); // repeated progress with no new data
    progress(req, b);
    const done = b + 'event: message\ndata: {"messageId":1,"status":"COMPLETE"}\n\n';
    progress(req, done);
    req.flush(done);

    const deltas = result.events.filter((e) => e.type === 'delta');
    expect(deltas).toEqual([
      { type: 'delta', text: 'Ala ' },
      { type: 'delta', text: 'ma kota' },
    ]);
    expect(result.events.at(-1)?.type).toBe('message');
  });

  it('keeps Polish characters intact across chunk boundaries', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    const full =
      'event: delta\ndata: {"text":"zażółć gęślą jaźń"}\n\nevent: message\ndata: {"messageId":2,"status":"COMPLETE"}\n\n';
    progress(req, full.slice(0, 30));
    progress(req, full);
    req.flush(full);
    expect(result.events[0]).toEqual({ type: 'delta', text: 'zażółć gęślą jaźń' });
  });

  it('emits an error event when the stream ends without done or message', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    const partial = 'event: case\ndata: {"caseId":9}\n\n';
    progress(req, partial);
    req.flush(partial);

    expect(result.events.map((e) => e.type)).toEqual(['case', 'error']);
    expect(result.events[1]).toEqual({
      type: 'error',
      code: 'STREAM_INTERRUPTED',
      message: 'Połączenie z serwerem zostało przerwane',
    });
    expect(result.completed).toBe(true);
  });

  it('does not add a second error after a server error event', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    const body = 'event: error\ndata: {"code":"JEV_TIMEOUT","message":"Usługa jest niedostępna"}\n\n';
    progress(req, body);
    req.flush(body);
    expect(result.events).toEqual([
      { type: 'error', code: 'JEV_TIMEOUT', message: 'Usługa jest niedostępna' },
    ]);
  });

  it('parses a body delivered only on the final response', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    req.flush('event: message\ndata: {"messageId":3,"status":"COMPLETE"}\n\n');
    expect(result.events).toEqual([{ type: 'message', messageId: 3, status: 'COMPLETE' }]);
  });

  it('maps a 400 problem+json to ApiError with field errors', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    req.flush(
      JSON.stringify({
        status: 400,
        detail: 'Nieprawidłowe dane żądania',
        code: 'VALIDATION_FAILED',
        fieldErrors: { description: 'Opis jest wymagany dla reklamacji (min. 10 znaków)' },
      }),
      {
        status: 400,
        statusText: 'Bad Request',
        headers: { 'Content-Type': 'application/problem+json' },
      },
    );

    expect(result.events).toEqual([]);
    expect(result.error).toBeInstanceOf(ApiError);
    const err = result.error as ApiError;
    expect(err.status).toBe(400);
    expect(err.code).toBe('VALIDATION_FAILED');
    expect(err.message).toBe('Nieprawidłowe dane żądania');
    expect(err.fieldErrors).toEqual({
      description: 'Opis jest wymagany dla reklamacji (min. 10 znaków)',
    });
  });

  it('maps a network failure to a Polish ApiError', () => {
    const result = collect();
    http.expectOne('/api/cases').error(new ProgressEvent('error'));
    const err = result.error as ApiError;
    expect(err).toBeInstanceOf(ApiError);
    expect(err.message).toBe('Nie udało się połączyć z serwerem');
  });

  it('aborts the request when unsubscribed', () => {
    const result = collect();
    const req = http.expectOne('/api/cases');
    result.subscription.unsubscribe();
    expect(req.cancelled).toBe(true);
  });
});
