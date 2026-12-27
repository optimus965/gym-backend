package com.gymdesk.shared.error;

/** The request conflicts with current state (409). Carries a precise code. */
public class ConflictException extends ApiException {
    public ConflictException(ErrorCode code, String detail) {
        super(code, detail);
    }

    public ConflictException(String detail) {
        super(ErrorCode.CONFLICT, detail);
    }
}
