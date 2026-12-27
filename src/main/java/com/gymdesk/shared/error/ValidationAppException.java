package com.gymdesk.shared.error;

import java.util.List;

/** Request failed domain/application validation (422). */
public class ValidationAppException extends ApiException {
    public ValidationAppException(String detail) {
        super(ErrorCode.VALIDATION_FAILED, detail);
    }

    public ValidationAppException(String detail, List<FieldError> fieldErrors) {
        super(ErrorCode.VALIDATION_FAILED, detail, fieldErrors);
    }
}
