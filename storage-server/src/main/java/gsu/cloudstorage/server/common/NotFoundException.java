package gsu.cloudstorage.server.common;

import gsu.cloudstorage.api.dto.ErrorCode;

public class NotFoundException extends AppException {

    public NotFoundException(ErrorCode errorCode) {
        super(errorCode);
    }

    public NotFoundException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
