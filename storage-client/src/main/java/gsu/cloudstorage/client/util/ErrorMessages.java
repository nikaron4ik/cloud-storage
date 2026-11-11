package gsu.cloudstorage.client.util;

import gsu.cloudstorage.api.dto.ErrorCode;

public final class ErrorMessages {

    private ErrorMessages() {
    }

    public static String toUserMessage(ErrorCode code) {
        if (code == null) {
            return "Неизвестная ошибка";
        }
        return switch (code) {
            case AUTH_INVALID_CREDENTIALS -> "Неверный логин или пароль";
            case AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID -> "Сессия истекла. Войдите снова";
            case USER_EMAIL_TAKEN -> "Пользователь с таким email уже зарегистрирован";
            case VALIDATION_FAILED -> "Пожалуйста, проверьте правильность введённых данных";
            case QUOTA_EXCEEDED -> "Недостаточно свободного места в хранилище";
            case NODE_NAME_CONFLICT -> "В этой папке уже есть файл или папка с таким именем";
            case NODE_NAME_INVALID -> "Недопустимое имя: нельзя символы / \\ : * ? \" < > |, имена «.» и «..», длиннее 255 символов";
            case NODE_NOT_FOUND -> "Объект не найден — возможно, он уже удалён";
            case NODE_CYCLE -> "Нельзя переместить папку внутрь неё самой";
            case NODE_NOT_A_FOLDER -> "Перемещать и создавать можно только внутрь папки";
            case INTERNAL_ERROR -> "Внутренняя ошибка сервера. Попробуйте позже";
            case UPLOAD_INCOMPLETE -> "Загрузка файла прервана или завершилась с ошибкой";
            case CONTENT_LENGTH_REQUIRED -> "Не удалось определить размер отправляемого файла";
            default -> "Произошла ошибка: " + code.name();
        };
    }
}