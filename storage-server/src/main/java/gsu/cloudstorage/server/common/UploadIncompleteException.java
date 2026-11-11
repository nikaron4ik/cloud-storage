package gsu.cloudstorage.server.common;

import gsu.cloudstorage.api.dto.ErrorCode;

public class UploadIncompleteException extends AppException {

    public UploadIncompleteException(String message) {
        super(ErrorCode.UPLOAD_INCOMPLETE, message);
    }
}
