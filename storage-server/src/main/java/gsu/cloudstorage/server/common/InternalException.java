package gsu.cloudstorage.server.common;

import gsu.cloudstorage.api.dto.ErrorCode;

public class InternalException extends AppException {

    public InternalException(String message) {
        super(ErrorCode.INTERNAL_ERROR, message);
    }

    public InternalException(String message, Throwable cause) {
        super(ErrorCode.INTERNAL_ERROR, message);
        initCause(cause);
    }
}
