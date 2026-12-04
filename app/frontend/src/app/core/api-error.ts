import { HttpErrorResponse } from '@angular/common/http';

export const CONNECTION_FAILED = 'Nie udało się połączyć z serwerem';
export const UNEXPECTED_ERROR = 'Wystąpił nieoczekiwany błąd';

/** A non-2xx response mapped from RFC 9457 problem+json (ADR-001 section 3.2). */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly code: string | null = null,
    readonly fieldErrors: Record<string, string> = {},
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

interface Problem {
  detail?: unknown;
  code?: unknown;
  fieldErrors?: unknown;
}

export function toApiError(err: unknown): ApiError {
  if (err instanceof ApiError) {
    return err;
  }
  if (!(err instanceof HttpErrorResponse)) {
    return new ApiError(0, UNEXPECTED_ERROR);
  }
  if (err.status === 0) {
    return new ApiError(0, CONNECTION_FAILED);
  }
  const contentType = err.headers?.get('Content-Type') ?? '';
  if (contentType.includes('application/problem+json')) {
    const problem = parseProblem(err.error);
    if (problem) {
      const fieldErrors: Record<string, string> = {};
      if (problem.fieldErrors && typeof problem.fieldErrors === 'object') {
        for (const [field, msg] of Object.entries(problem.fieldErrors)) {
          fieldErrors[field] = String(msg);
        }
      }
      return new ApiError(
        err.status,
        typeof problem.detail === 'string' ? problem.detail : UNEXPECTED_ERROR,
        typeof problem.code === 'string' ? problem.code : null,
        fieldErrors,
      );
    }
  }
  return new ApiError(err.status, UNEXPECTED_ERROR);
}

function parseProblem(body: unknown): Problem | null {
  try {
    const value = typeof body === 'string' ? JSON.parse(body) : body;
    return value && typeof value === 'object' ? (value as Problem) : null;
  } catch {
    return null;
  }
}
