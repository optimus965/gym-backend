package com.gymdesk.shared.error;

/** The requested resource does not exist, or is concealed from the caller (404). */
public class NotFoundException extends ApiException {
    public NotFoundException(String detail) {
        super(ErrorCode.NOT_FOUND, detail);
    }

    public static NotFoundException of(String resource, String id) {
        return new NotFoundException(resource + " not found");
    }
}
