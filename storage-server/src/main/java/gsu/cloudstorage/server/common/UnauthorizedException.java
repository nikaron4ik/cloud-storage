package gsu.cloudstorage.server.common;

import gsu.cloudstorage.api.dto.ErrorCode;

public class UnauthorizedException extends AppException {

    public UnauthorizedException(ErrorCode errorCode) {
        super(errorCode);
    }

    public UnauthorizedException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
