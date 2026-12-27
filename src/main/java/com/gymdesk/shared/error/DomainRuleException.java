package com.gymdesk.shared.error;

/** A business rule was violated; the caller supplies the precise code + status. */
public class DomainRuleException extends ApiException {
    public DomainRuleException(ErrorCode code, String detail) {
        super(code, detail);
    }
}
