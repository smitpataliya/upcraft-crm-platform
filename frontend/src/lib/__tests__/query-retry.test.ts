import { describe, expect, it } from 'vitest';
import { ApiProblemError } from '@/lib/problem';
import { shouldRetryQuery } from '@/lib/query-client';

function problem(status: number): ApiProblemError {
  return new ApiProblemError({
    status,
    code: null,
    title: 'x',
    detail: null,
    traceId: null,
    retryAfterSeconds: null,
    fieldErrors: [],
  });
}

describe('shouldRetryQuery', () => {
  it.each([400, 403, 404, 409, 429])('does not retry a %i answer', (status) => {
    expect(shouldRetryQuery(0, problem(status))).toBe(false);
  });

  it('retries a 5xx answer and a network failure once', () => {
    expect(shouldRetryQuery(0, problem(503))).toBe(true);
    expect(shouldRetryQuery(0, new TypeError('Failed to fetch'))).toBe(true);
    expect(shouldRetryQuery(1, problem(503))).toBe(false);
  });
});
