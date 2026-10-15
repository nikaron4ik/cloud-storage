package gsu.cloudstorage.server.common;

import gsu.cloudstorage.api.dto.ErrorCode;

public class LengthRequiredException extends AppException {

    public LengthRequiredException(String message) {
        super(ErrorCode.CONTENT_LENGTH_REQUIRED, message);
    }
}
