package com.upcraft.crm.common.web;

import java.sql.SQLException;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.upcraft.crm.common.dto.FieldErrorResponseDTO;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.ForbiddenException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.common.exception.UnauthorizedException;

/**
 * The one place that turns exceptions into RFC 9457 problem+json responses (ADR-0010). Every body
 * carries {@code code} from {@link ErrorCode} and the {@code traceId} of the request. It extends
 * Spring's base handler so the framework's own errors (unknown URL, wrong method, wrong content type,
 * bad parameter) keep their proper 4xx status instead of turning into a 500. Unexpected errors return
 * a generic body: the stack trace goes to the log, never to the client.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String NO_STORE_CACHE_CONTROL = "no-store";
    private static final int MAXIMUM_CAUSE_DEPTH = 10;

    /**
     * Handles failed authentication (wrong credentials, bad refresh token).
     *
     * @param unauthorizedException the thrown exception; its message is logged, not returned
     * @return a 401 problem response
     */
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<Object> handleUnauthorized(UnauthorizedException unauthorizedException) {
        log.info("Authentication refused. code={}, reason={}",
                unauthorizedException.getErrorCode(), unauthorizedException.getMessage());
        return buildResponse(unauthorizedException.getErrorCode(), unauthorizedException.getErrorCode().getHttpStatus(),
                new HttpHeaders(), List.of());
    }

    /**
     * Handles a known caller who is not allowed to do the action.
     *
     * @param forbiddenException the thrown exception; its message is logged, not returned
     * @return a 403 problem response
     */
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Object> handleForbidden(ForbiddenException forbiddenException) {
        log.info("Action refused. code={}, reason={}",
                forbiddenException.getErrorCode(), forbiddenException.getMessage());
        return buildResponse(forbiddenException.getErrorCode(), forbiddenException.getErrorCode().getHttpStatus(),
                new HttpHeaders(), List.of());
    }

    /**
     * Handles a request that cannot be accepted, such as an unusable invitation link.
     *
     * @param badRequestException the thrown exception; its message is logged, not returned
     * @return a 400 problem response
     */
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<Object> handleBadRequest(BadRequestException badRequestException) {
        log.info("Request refused. code={}, reason={}",
                badRequestException.getErrorCode(), badRequestException.getMessage());
        return buildResponse(badRequestException.getErrorCode(), badRequestException.getErrorCode().getHttpStatus(),
                new HttpHeaders(), List.of());
    }

    /**
     * Handles a request that clashes with existing data, such as a role name that is already used.
     *
     * @param conflictException the thrown exception; its message is logged, not returned
     * @return a 409 problem response
     */
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<Object> handleConflict(ConflictException conflictException) {
        log.info("Request conflicts with existing data. code={}, reason={}",
                conflictException.getErrorCode(), conflictException.getMessage());
        return buildResponse(conflictException.getErrorCode(), conflictException.getErrorCode().getHttpStatus(),
                new HttpHeaders(), List.of());
    }

    /**
     * Handles a thing that does not exist, or belongs to another business.
     *
     * @param notFoundException the thrown exception; its message is logged, not returned
     * @return a 404 problem response
     */
    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<Object> handleNotFound(NotFoundException notFoundException) {
        log.info("Resource not found. code={}, reason={}",
                notFoundException.getErrorCode(), notFoundException.getMessage());
        return buildResponse(notFoundException.getErrorCode(), notFoundException.getErrorCode().getHttpStatus(),
                new HttpHeaders(), List.of());
    }

    /**
     * Handles a method-security refusal (the caller lacks the page right an endpoint needs). Without this the
     * catch-all handler below would turn it into a 500.
     *
     * @param accessDeniedException the refusal raised by method security; its message is logged, not returned
     * @return a 403 problem response with code ACCESS_DENIED
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDenied(AccessDeniedException accessDeniedException) {
        log.info("Access refused by method security. reason={}", accessDeniedException.getClass().getSimpleName());
        return buildResponse(ErrorCode.ACCESS_DENIED, ErrorCode.ACCESS_DENIED.getHttpStatus(),
                new HttpHeaders(), List.of());
    }

    /**
     * Handles a caller who is going too fast, or a server that is protecting itself.
     *
     * @param tooManyRequestsException the thrown exception; its message is logged, not returned
     * @return a 429 problem response with a Retry-After header
     */
    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<Object> handleTooManyRequests(TooManyRequestsException tooManyRequestsException) {
        log.warn("Request throttled. reason={}", tooManyRequestsException.getMessage());
        HttpHeaders retryHeaders = new HttpHeaders();
        retryHeaders.set(HttpHeaders.RETRY_AFTER, Long.toString(tooManyRequestsException.getRetryAfterSeconds()));
        return buildResponse(tooManyRequestsException.getErrorCode(), HttpStatus.TOO_MANY_REQUESTS, retryHeaders,
                List.of());
    }

    /**
     * Handles request bodies that fail Jakarta validation.
     *
     * @param validationException the framework exception holding the field errors
     * @param headers headers the framework suggests for the response
     * @param status the status the framework suggests
     * @param request the current request
     * @return a 400 problem response with one entry per invalid field
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException validationException,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldErrorResponseDTO> fieldErrors = validationException.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> new FieldErrorResponseDTO(fieldError.getField(), fieldError.getDefaultMessage()))
                .toList();
        return buildResponse(ErrorCode.VALIDATION_FAILED, status, headers, fieldErrors);
    }

    /**
     * Handles bodies that are missing or are not valid JSON.
     *
     * @param unreadableException the framework exception
     * @param headers headers the framework suggests for the response
     * @param status the status the framework suggests
     * @param request the current request
     * @return a 400 problem response
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException unreadableException,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        log.info("Unreadable request body. reason={}", unreadableException.getClass().getSimpleName());
        return buildResponse(ErrorCode.VALIDATION_FAILED, status, headers, List.of());
    }

    /**
     * Builds the response for every error the framework itself detects (unknown URL 404, wrong method
     * 405, wrong content type 415, bad parameter 400, ...): the proper status with a code, no internal text.
     *
     * @param exception the framework exception
     * @param body the body the framework prepared (ignored; ours is built from the status)
     * @param headers headers the framework wants on the response (for example Allow)
     * @param statusCode the status the framework chose
     * @param request the current request
     * @return the problem response
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, @Nullable Object body,
            HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ErrorCode errorCode = mapStatusToErrorCode(statusCode);
        if (statusCode.is5xxServerError()) {
            log.error("Framework error. code={}", errorCode, exception);
        } else {
            log.info("Request refused by the framework. code={}, exception={}",
                    errorCode, exception.getClass().getSimpleName());
        }
        return buildResponse(errorCode, statusCode, headers, List.of());
    }

    /**
     * Catches everything else so no stack trace or class name ever reaches the client. A failure that comes from
     * the database is logged by exception class and SQLState only: PostgreSQL puts the values of the failing row
     * (for example a contact's name, email and phone) into its error text, and personal data must not reach the logs.
     * The trace id on the log line leads to the database's own log for the detail.
     *
     * @param unexpectedException the unexpected failure
     * @return a generic 500 problem response
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception unexpectedException) {
        String sqlState = findSqlState(unexpectedException);
        if (sqlState == null) {
            log.error("Unexpected error.", unexpectedException);
        } else {
            log.error("Database error. exception={}, sqlState={}", unexpectedException.getClass().getSimpleName(),
                    sqlState);
        }
        return buildResponse(ErrorCode.INTERNAL_ERROR, HttpStatus.INTERNAL_SERVER_ERROR, new HttpHeaders(), List.of());
    }

    /**
     * Looks through the cause chain for a database error and returns its SQLState, so the handler can tell a database
     * failure (whose text may hold row values) from any other failure.
     *
     * @param failure the failure to inspect
     * @return the SQLState of the first SQL exception in the chain, an empty text when it has none, or null when the
     *         chain holds no SQL exception
     */
    private String findSqlState(Throwable failure) {
        Throwable current = failure;
        int depth = 0;
        while (current != null && depth < MAXIMUM_CAUSE_DEPTH) {
            if (current instanceof SQLException sqlException) {
                return sqlException.getSQLState() == null ? "" : sqlException.getSQLState();
            }
            current = current.getCause();
            depth++;
        }
        return null;
    }

    /**
     * Picks the stable error code for a status chosen by the framework.
     */
    private ErrorCode mapStatusToErrorCode(HttpStatusCode statusCode) {
        if (statusCode.is5xxServerError()) {
            return ErrorCode.INTERNAL_ERROR;
        }
        return switch (statusCode.value()) {
            case 404 -> ErrorCode.RESOURCE_NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            default -> ErrorCode.BAD_REQUEST;
        };
    }

    /**
     * Builds the problem body shared by every handler. Headers the framework asked for (Allow,
     * Accept, Retry-After) are kept; the response is never cached.
     */
    private ResponseEntity<Object> buildResponse(ErrorCode errorCode, HttpStatusCode statusCode,
            HttpHeaders suggestedHeaders, List<FieldErrorResponseDTO> fieldErrors) {
        ProblemDetail problemDetail = ProblemDetail.forStatus(statusCode);
        problemDetail.setTitle(errorCode.getTitle());
        problemDetail.setProperty("code", errorCode.name());
        problemDetail.setProperty("traceId", MDC.get(TraceIdFilter.TRACE_ID_MDC_KEY));
        if (!fieldErrors.isEmpty()) {
            problemDetail.setProperty("errors", fieldErrors);
        }
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.addAll(suggestedHeaders);
        responseHeaders.set(HttpHeaders.CACHE_CONTROL, NO_STORE_CACHE_CONTROL);
        return ResponseEntity.status(statusCode).headers(responseHeaders).body(problemDetail);
    }
}
