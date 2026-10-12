package gsu.cloudstorage.server.node;


import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.server.common.UnprocessableException;

import java.util.regex.Pattern;

public class NameValidator {

    private static final int MAX_NAME_LENGTH = 255;

    private static final Pattern FORBIDDEN_CHARS = Pattern.compile("[/\\\\:*?\"<>|\\x00-\\x1F]");

    private NameValidator() {}

    public static String validateAndNormalize(String name) {
        if (name == null) {
            throw new UnprocessableException(ErrorCode.NODE_NAME_INVALID, "Имя не может быть null");
        }

        String trimmed = name.trim();

        if (trimmed.isEmpty()) {
            throw new UnprocessableException(ErrorCode.NODE_NAME_INVALID, "Имя не может быть пустым");
        }

        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new UnprocessableException(ErrorCode.NODE_NAME_INVALID,
                    "Длина имени превышает " + MAX_NAME_LENGTH + " символов");
        }

        if (".".equals(trimmed) || "..".equals(trimmed)) {
            throw new UnprocessableException(ErrorCode.NODE_NAME_INVALID,
                    "Имя не может быть '.' или '..'");
        }

        if (FORBIDDEN_CHARS.matcher(trimmed).find()) {
            throw new UnprocessableException(ErrorCode.NODE_NAME_INVALID,
                    "Имя содержит недопустимые символы (/ \\ : * ? \" < > |)");
        }

        return trimmed;
    }
}
