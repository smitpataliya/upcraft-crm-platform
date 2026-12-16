import type { TFunction } from 'i18next';
import type { FieldValues, Path, UseFormSetError } from 'react-hook-form';
import { z } from 'zod';

const SECONDS_PER_MINUTE = 60;

const problemFieldErrorSchema = z.object({
  field: z.string(),
  message: z.string(),
});

const problemDetailSchema = z.object({
  type: z.string().optional(),
  title: z.string().optional(),
  status: z.number().optional(),
  detail: z.string().optional(),
  code: z.string().optional(),
  traceId: z.string().optional(),
  errors: z.array(problemFieldErrorSchema).optional(),
});

/**
 * Hand-written RFC 9457 field error shape (allowed exception because openapi.json omits error responses).
 */
export interface ProblemFieldError {
  field: string;
  message: string;
}

/**
 * Hand-written RFC 9457 problem+json payload returned by the backend GlobalExceptionHandler.
 */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  code?: string;
  traceId?: string;
  errors?: ProblemFieldError[];
}

/**
 * Normalized API error thrown by API helper wrappers on any non-2xx response.
 */
export class ApiProblemError extends Error {
  public readonly status: number;
  public readonly code: string | null;
  public readonly title: string;
  public readonly detail: string | null;
  public readonly traceId: string | null;
  public readonly fieldErrors: ProblemFieldError[];
  public readonly retryAfterSeconds: number | null;

  /**
   * Constructs a structured problem error preserving status, stable ErrorCode, traceId, field errors, and Retry-After wait time.
   */
  public constructor(options: {
    status: number;
    code: string | null;
    title: string;
    detail: string | null;
    traceId: string | null;
    fieldErrors: ProblemFieldError[];
    retryAfterSeconds: number | null;
  }) {
    super(options.detail ?? options.title);
    this.name = 'ApiProblemError';
    this.status = options.status;
    this.code = options.code;
    this.title = options.title;
    this.detail = options.detail;
    this.traceId = options.traceId;
    this.fieldErrors = options.fieldErrors;
    this.retryAfterSeconds = options.retryAfterSeconds;
  }
}

/**
 * Parses an HTTP Retry-After header value (delta seconds or HTTP-date) into whole seconds >= 1.
 */
export function parseRetryAfterSeconds(headerValue: string | null): number | null {
  if (!headerValue) {
    return null;
  }
  const trimmedValue = headerValue.trim();
  if (/^\d+$/.test(trimmedValue)) {
    const parsedSeconds = Number.parseInt(trimmedValue, 10);
    return Number.isFinite(parsedSeconds) && parsedSeconds > 0 ? parsedSeconds : 1;
  }
  const parsedDateMs = Date.parse(trimmedValue);
  if (!Number.isNaN(parsedDateMs)) {
    const diffSeconds = Math.ceil((parsedDateMs - Date.now()) / 1000);
    return diffSeconds > 0 ? diffSeconds : 1;
  }
  return null;
}

/**
 * Parses a failed Response and its parsed body into an ApiProblemError.
 * Falls back safely when the payload is missing or is not valid RFC 9457 JSON.
 */
export function parseProblemResponse(response: Response, parsedBody: unknown): ApiProblemError {
  const retryAfterSeconds = parseRetryAfterSeconds(response.headers.get('Retry-After'));
  const validatedProblem = problemDetailSchema.safeParse(parsedBody);

  if (validatedProblem.success) {
    const problemData = validatedProblem.data;
    return new ApiProblemError({
      status: problemData.status ?? response.status,
      code: problemData.code ?? null,
      title: problemData.title ?? response.statusText ?? 'Request failed',
      detail: problemData.detail ?? null,
      traceId: problemData.traceId ?? null,
      fieldErrors: problemData.errors ?? [],
      retryAfterSeconds,
    });
  }

  return new ApiProblemError({
    status: response.status,
    code: null,
    title: response.statusText || 'Request failed',
    detail: null,
    traceId: null,
    fieldErrors: [],
    retryAfterSeconds,
  });
}

/**
 * Formats a retry wait duration in seconds into a human-readable translated string.
 */
export function formatRetryWait(retryAfterSeconds: number | null, translate: TFunction): string {
  const effectiveSeconds = retryAfterSeconds && retryAfterSeconds > 0 ? retryAfterSeconds : 1;
  if (effectiveSeconds >= SECONDS_PER_MINUTE) {
    const minutes = Math.ceil(effectiveSeconds / SECONDS_PER_MINUTE);
    return translate('problem.waitMinutes', { count: minutes });
  }
  return translate('problem.waitSeconds', { count: effectiveSeconds });
}

/**
 * Resolves a user-facing translated message for an ApiProblemError or unexpected failure.
 */
export function getProblemMessage(error: unknown, translate: TFunction): string {
  if (!(error instanceof ApiProblemError)) {
    if (error instanceof TypeError) {
      return translate('problem.networkError');
    }
    return translate('problem.fallback');
  }

  const waitText = formatRetryWait(error.retryAfterSeconds, translate);

  if (error.code) {
    const translationKey = `problem.codes.${error.code}`;
    const translated = translate(translationKey, { wait: waitText, defaultValue: '' });
    if (translated) {
      return translated;
    }
  }

  if (error.status === 429) {
    return translate('problem.rateLimited', { wait: waitText });
  }

  return translate('problem.fallback');
}

/**
 * Extracts the traceId from an unknown error when it is an ApiProblemError.
 */
export function getProblemTraceId(error: unknown): string | null {
  if (error instanceof ApiProblemError) {
    return error.traceId;
  }
  return null;
}

/**
 * Maps backend problem+json field errors onto a React Hook Form instance.
 * Returns true if at least one field error was applied.
 */
export function applyProblemFieldErrors<TFieldValues extends FieldValues>(
  error: unknown,
  setFieldError: UseFormSetError<TFieldValues>,
  allowedFields?: ReadonlySet<string>,
): boolean {
  if (!(error instanceof ApiProblemError) || error.fieldErrors.length === 0) {
    return false;
  }

  let appliedAnyFieldError = false;
  for (const fieldError of error.fieldErrors) {
    if (allowedFields && !allowedFields.has(fieldError.field)) {
      continue;
    }
    setFieldError(fieldError.field as Path<TFieldValues>, {
      type: 'server',
      message: fieldError.message,
    });
    appliedAnyFieldError = true;
  }
  return appliedAnyFieldError;
}
