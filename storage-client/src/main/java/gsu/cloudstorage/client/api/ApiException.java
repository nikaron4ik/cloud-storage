package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.ErrorCode; // Проверь правильность пути к DTO твоего напарника

public class ApiException extends Exception {
    private final ErrorCode errorCode;

    public ApiException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}