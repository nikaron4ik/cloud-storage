package gsu.cloudstorage.api.dto;

public enum ErrorCode {
    VALIDATION_FAILED(400),
    UPLOAD_INCOMPLETE(400),
    AUTH_INVALID_CREDENTIALS(401),
    AUTH_TOKEN_INVALID(401),
    AUTH_TOKEN_EXPIRED(401),
    NODE_NOT_FOUND(404),
    SHARE_NOT_FOUND(404),
    NODE_NAME_CONFLICT(409),
    USER_EMAIL_TAKEN(409),
    NODE_CYCLE(409),
    NODE_NOT_A_FOLDER(409),
    NODE_NAME_INVALID(422),
    CONTENT_LENGTH_REQUIRED(411),
    QUOTA_EXCEEDED(413),
    SHARE_PASSWORD_REQUIRED(401),
    INTERNAL_ERROR(500);

    private final int httpStatus;

    ErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
