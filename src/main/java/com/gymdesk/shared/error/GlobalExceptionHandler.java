package com.gymdesk.shared.error;

import com.gymdesk.shared.web.RequestCorrelationFilter;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Central mapping of expected failures to RFC 9457 ProblemDetail responses with a
 * stable {@code code} and the {@code requestId}. Unexpected failures are logged once
 * here with their cause and returned as a safe generic 500; no SQL, stack trace,
 * secret, internal class name or other tenant's identifier ever reaches the client.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApi(ApiException ex) {
        return problem(ex.code(), ex.safeDetail(), ex.fieldErrors());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleBeanValidation(MethodArgumentNotValidException ex) {
        List<ApiException.FieldError> fields = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> ApiException.FieldError.of(fe.getField(),
                        fe.getDefaultMessage() == null ? "invalid" : fe.getDefaultMessage()))
                .toList();
        return problem(ErrorCode.VALIDATION_FAILED, "One or more fields are invalid.", fields);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<ApiException.FieldError> fields = ex.getConstraintViolations().stream()
                .map(v -> ApiException.FieldError.of(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return problem(ErrorCode.VALIDATION_FAILED, "One or more fields are invalid.", fields);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class})
    public ProblemDetail handleMalformed(Exception ex) {
        return problem(ErrorCode.VALIDATION_FAILED, "The request could not be read.", List.of());
    }

    /** Access denied raised by method security rather than the application layer. */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return problem(ErrorCode.ACCESS_DENIED, ErrorCode.ACCESS_DENIED.defaultTitle(), List.of());
    }

    /** A unique/foreign-key/check violation that slipped past application checks. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("event=persistence.constraint_violation requestId={} outcome=failed",
                RequestCorrelationFilter.currentRequestId(), ex);
        return problem(ErrorCode.CONFLICT, "The request conflicts with existing data.", List.of());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
        return problem(ErrorCode.CONFLICT, "The resource changed concurrently. Refresh and try again.", List.of());
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        // Log once at the reporting boundary with the full cause; return nothing sensitive.
        log.error("event=request.unexpected_error requestId={} outcome=failed exceptionType={}",
                RequestCorrelationFilter.currentRequestId(), ex.getClass().getName(), ex);
        return problem(ErrorCode.UNEXPECTED, ErrorCode.UNEXPECTED.defaultTitle(), List.of());
    }

    private static ProblemDetail problem(ErrorCode code, String detail, List<ApiException.FieldError> fieldErrors) {
        HttpStatus status = code.status();
        ProblemDetail pd = ProblemDetail.forStatus(status);
        pd.setTitle(code.defaultTitle());
        pd.setDetail(detail);
        pd.setProperty("code", code.name());
        pd.setProperty("requestId", RequestCorrelationFilter.currentRequestId());
        if (!fieldErrors.isEmpty()) {
            pd.setProperty("fieldErrors", fieldErrors.stream()
                    .map(fe -> java.util.Map.of("field", fe.field(), "message", fe.message()))
                    .toList());
        }
        return pd;
    }
}
