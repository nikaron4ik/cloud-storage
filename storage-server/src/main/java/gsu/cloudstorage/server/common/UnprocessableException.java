package gsu.cloudstorage.server.common;

import gsu.cloudstorage.api.dto.ErrorCode;

public class UnprocessableException extends AppException {

    public UnprocessableException(ErrorCode errorCode) {
        super(errorCode);
    }

    public UnprocessableException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

}
