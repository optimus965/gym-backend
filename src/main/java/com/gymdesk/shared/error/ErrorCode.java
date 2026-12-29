package com.gymdesk.shared.error;

import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes. Documented in
 * docs/knowledge/contracts/error-catalog.md. The Flutter client maps by HTTP
 * status (400/422 validation, 401/403 permission, 404 not found, 409 conflict,
 * 5xx storage/unexpected); the {@code code} adds precise troubleshooting.
 */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Request is invalid"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "You do not have permission to perform this action"),
    PROTECTED_ROLE_IMMUTABLE(HttpStatus.FORBIDDEN, "Protected roles cannot be modified"),
    ROLE_NOT_GRANTABLE(HttpStatus.FORBIDDEN, "This role cannot be granted to staff"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    CONFLICT(HttpStatus.CONFLICT, "The request conflicts with the current state"),
    INVITE_ALREADY_PENDING(HttpStatus.CONFLICT, "An invitation for this email is already pending"),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "Idempotency key reused with a different request"),
    ATTENDANCE_ALREADY_RECORDED(HttpStatus.CONFLICT, "Attendance already recorded for today"),
    MEMBERSHIP_RENEWAL_CONFLICT(HttpStatus.CONFLICT, "The membership has changed. Refresh and try again."),
    ROLE_IN_USE(HttpStatus.CONFLICT, "Role is assigned to users and cannot be deleted"),
    ASSIGNMENT_EXISTS(HttpStatus.CONFLICT, "This role is already assigned in the same scope"),
    OWNER_REQUIRED(HttpStatus.CONFLICT, "The organization must keep at least one owner"),
    ATTENDANCE_NOT_ELIGIBLE(HttpStatus.UNPROCESSABLE_ENTITY, "Member is not eligible to check in"),
    STORAGE_FAILURE(HttpStatus.INTERNAL_SERVER_ERROR, "A storage error occurred"),
    UNEXPECTED(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");

    private final HttpStatus status;
    private final String defaultTitle;

    ErrorCode(HttpStatus status, String defaultTitle) {
        this.status = status;
        this.defaultTitle = defaultTitle;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultTitle() {
        return defaultTitle;
    }
}
