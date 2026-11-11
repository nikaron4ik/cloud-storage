package gsu.cloudstorage.client.util;

/**
 * Правила имени файла или папки — те же, что проверяет сервер (NameValidator, ErrorCode.NODE_NAME_INVALID).
 * Если правила на сервере поменяются — поменять и здесь, и текст в ErrorMessages.
 */
public final class NodeNameRules {

    public static final int MAX_LENGTH = 255;

    /** Совпадает с FORBIDDEN_CHARS в NameValidator на сервере (кроме управляющих — они проверяются отдельно). */
    public static final String FORBIDDEN_CHARS = "/\\:*?\"<>|";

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
            if (FORBIDDEN_CHARS.indexOf(c) >= 0) {
                return "Имя не может содержать символы / \\ : * ? \" < > |";
            }
            if (Character.isISOControl(c)) {
                return "Имя содержит недопустимые символы";
            }
        }
        return null;
    }
}