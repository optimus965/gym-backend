package com.gymdesk.shared.error;

import java.util.List;
import java.util.Map;

/**
 * Base type for expected, mapped failures. Each carries a stable {@link ErrorCode}
 * (which fixes the HTTP status) plus a safe, client-facing detail. Field errors
 * are included for validation failures. Never put SQL, stack traces, secrets or
 * other tenants' identifiers in {@code detail}.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final String detail;
    private final transient List<FieldError> fieldErrors;

    public ApiException(ErrorCode code, String detail) {
        this(code, detail, List.of());
    }

    public ApiException(ErrorCode code, String detail, List<FieldError> fieldErrors) {
        super(code.name() + ": " + detail);
        this.code = code;
        this.detail = detail;
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public ErrorCode code() {
        return code;
    }

    public String safeDetail() {
        return detail;
    }

    public List<FieldError> fieldErrors() {
        return fieldErrors;
    }

    /** A single invalid field, surfaced to the client for form display. */
    public record FieldError(String field, String message) {
        public static FieldError of(String field, String message) {
            return new FieldError(field, message);
        }
    }

    public Map<String, Object> asProperties() {
        return Map.of("code", code.name());
    }
}
