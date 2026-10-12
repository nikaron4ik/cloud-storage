package gsu.cloudstorage.client.util;

/**
 * Правила имени файла или папки — те же, что проверяет сервер (ErrorCode.NODE_NAME_INVALID).
 */
public final class NodeNameRules {

    public static final int MAX_LENGTH = 255;

    private NodeNameRules() {
    }

    /** @return текст ошибки для пользователя или null, если имя допустимо */
    public static String check(String name) {
        if (name == null || name.isBlank()) {
            return "Имя не может быть пустым";
        }
        String trimmed = name.trim();
        if (trimmed.length() > MAX_LENGTH) {
            return "Имя длиннее " + MAX_LENGTH + " символов";
        }
        if (trimmed.equals(".") || trimmed.equals("..")) {
            return "Имя не может быть «.» или «..»";
        }
        for (char c : trimmed.toCharArray()) {
            if (c == '/' || c == '\\') {
                return "Имя не может содержать символы / и \\";
            }
            if (Character.isISOControl(c)) {
                return "Имя содержит недопустимые символы";
            }
        }
        return null;
    }
}