package gsu.cloudstorage.client.util;

import gsu.cloudstorage.api.dto.ErrorCode;

public class ErrorMessages {

    private ErrorMessages() {};

    public static String toUserMessage(ErrorCode code) {
        if (code == null) {
            return "Неизвестная ошибка";
        }
        return switch (code) {
            case AUTH_INVALID_CREDENTIALS -> "Неверный логин или пароль";
            case AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID -> "Сессия истекла. Войдите снова";
            case USER_EMAIL_TAKEN -> "Пользователь с таким email уже зарегистрирован";
            case VALIDATION_FAILED -> "Пожалуйста, проверьте правильность введенных данных";
            case QUOTA_EXCEEDED -> "Недостаточно свободного места в хранилище";
            case NODE_NAME_CONFLICT -> "Файл или папка с таким именем уже существуют";
            case NODE_NOT_FOUND -> "Объект не найден";
            case INTERNAL_ERROR -> "Внутренняя ошибка сервера. Попробуйте позже";
            default -> "Произошла ошибка: " + code.name();
        };
    }
}
