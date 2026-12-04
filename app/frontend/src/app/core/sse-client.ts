import { HttpClient, HttpDownloadProgressEvent, HttpEventType } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { createParser } from 'eventsource-parser';
import { Observable, catchError, throwError } from 'rxjs';
import { toApiError } from './api-error';
import { SSE_EVENT_TYPES, SseEvent } from './sse-event';

export interface SseRequest {
  url: string;
  /** FormData (multipart) or a JSON-serialisable object. */
  body?: unknown;
}

export const STREAM_INTERRUPTED = 'Połączenie z serwerem zostało przerwane';

/** POST + text/event-stream over HttpClient download progress (ADR-005 section 3.5, D-005-2). */
@Injectable({ providedIn: 'root' })
export class SseClient {
  private readonly http = inject(HttpClient);

  /**
   * Cold observable: the request starts on subscribe and the fetch is aborted on unsubscribe.
   * HTTP failures error with an `ApiError`; a stream that ends without done/message/error
   * emits an `error` event with code STREAM_INTERRUPTED and completes.
   */
  stream(request: SseRequest): Observable<SseEvent> {
    return new Observable<SseEvent>((subscriber) => {
      let consumed = 0;
      let terminated = false;

      const parser = createParser({
        onEvent: (event) => {
          const name = event.event as SseEvent['type'] | undefined;
          if (!name || !SSE_EVENT_TYPES.includes(name)) {
            return;
          }
          let data: object;
          try {
            data = JSON.parse(event.data) as object;
          } catch {
            return;
          }
          const parsed = { type: name, ...data } as SseEvent;
          if (parsed.type === 'done' || parsed.type === 'message' || parsed.type === 'error') {
            terminated = true;
          }
          subscriber.next(parsed);
        },
      });

      const feed = (cumulativeText: string) => {
        if (cumulativeText.length > consumed) {
          parser.feed(cumulativeText.slice(consumed));
          consumed = cumulativeText.length;
        }
      };

      // reportUploadProgress is never set: the fetch backend rejects it (NG02824).
      const subscription = this.http
        .request('POST', request.url, {
          body: request.body,
          observe: 'events',
          responseType: 'text',
          reportDownloadProgress: true,
        })
        .pipe(catchError((err) => throwError(() => toApiError(err))))
        .subscribe({
          next: (event) => {
            if (event.type === HttpEventType.DownloadProgress) {
              feed((event as HttpDownloadProgressEvent).partialText ?? '');
            } else if (event.type === HttpEventType.Response) {
              feed(typeof event.body === 'string' ? event.body : '');
            }
          },
          error: (err) => subscriber.error(err),
          complete: () => {
            if (!terminated) {
              subscriber.next({
                type: 'error',
                code: 'STREAM_INTERRUPTED',
                message: STREAM_INTERRUPTED,
              });
            }
            subscriber.complete();
          },
        });

      return () => subscription.unsubscribe();
    });
  }
}
