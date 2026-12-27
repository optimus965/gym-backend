package com.gymdesk.shared.error;

/** The caller is authenticated but lacks permission / scope / ownership (403). */
public class AccessDeniedAppException extends ApiException {
    public AccessDeniedAppException(String detail) {
        super(ErrorCode.ACCESS_DENIED, detail);
    }

    public AccessDeniedAppException(ErrorCode code, String detail) {
        super(code, detail);
    }
}
