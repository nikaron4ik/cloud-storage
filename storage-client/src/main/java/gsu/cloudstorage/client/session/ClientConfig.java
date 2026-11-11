package gsu.cloudstorage.client.session;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Настройки клиента, которые переживают перезапуск. Сейчас — только адрес сервера.
 * Файл: ~/.cloudstorage/config.properties (обычный текстовый формат key=value).
 *
 * Откуда берётся адрес, по приоритету:
 *   1) сохранён пользователем в диалоге настроек;
 *   2) переменная окружения CLOUD_SERVER_URL (удобно при разработке);
 *   3) http://localhost:8080.
 */
public class ClientConfig {

    public static final String DEFAULT_URL = "http://localhost:8080";
    public static final String ENV_VAR_NAME = "CLOUD_SERVER_URL";

    private static final String KEY_SERVER_URL = "server.url";

    private final Path file;
    private volatile String serverUrl;

    public ClientConfig(Path file) {
        this.file = file;
        this.serverUrl = loadServerUrl();
    }

    /**
     * Папка настроек клиента: по умолчанию C:\Users\<имя>\.cloudstorage.
     * Второй клиент на том же компьютере запускать с VM-опцией -Dcloud.home=C:\cloud-client-2
     */
    public static Path homeDir() {
        String custom = System.getProperty("cloud.home");
        if (custom != null && !custom.isBlank()) {
            return Path.of(custom);
        }
        return Path.of(System.getProperty("user.home"), ".cloudstorage");
    }

    /** Файл настроек в папке клиента (см. {@link #homeDir()}). */
    public static ClientConfig inUserHome() {
        return new ClientConfig(homeDir().resolve("config.properties"));
    }

    public String getServerUrl() {
        return serverUrl;
    }

    /** Сохранить новый адрес. Перед вызовом адрес нужно проверить через {@link #validate(String)}. */
    public synchronized void setServerUrl(String url) {
        String normalized = normalize(url);
        Properties properties = new Properties();
        properties.setProperty(KEY_SERVER_URL, normalized);
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                properties.store(writer, "CloudDrive client settings");
            }
        } catch (IOException e) {
            System.err.println("Не удалось сохранить настройки в " + file + ": " + e.getMessage());
        }
        serverUrl = normalized;
    }

    /** Убрать пробелы и слэш в конце: "http://host:8080/ " → "http://host:8080". */
    public static String normalize(String url) {
        String trimmed = url == null ? "" : url.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    /** @return текст ошибки для пользователя или null, если адрес годится */
    public static String validate(String url) {
        String normalized = normalize(url);
        if (normalized.isEmpty()) {
            return "Адрес сервера не может быть пустым";
        }
        try {
            URI uri = new URI(normalized);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) {
                return "Адрес должен начинаться с http:// или https://";
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                return "В адресе нет имени или IP сервера";
            }
            if (uri.getPath() != null && !uri.getPath().isEmpty()) {
                return "Укажите только адрес сервера, без пути после порта (например, http://100.64.0.5:8080)";
            }
            return null;
        } catch (URISyntaxException e) {
            return "Некорректный адрес: " + e.getReason();
        }
    }

    private String loadServerUrl() {
        if (Files.exists(file)) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
                String saved = properties.getProperty(KEY_SERVER_URL);
                if (saved != null && validate(saved) == null) {
                    return normalize(saved);
                }
            } catch (IOException e) {
                System.err.println("Не удалось прочитать настройки из " + file + ": " + e.getMessage());
            }
        }

        String env = System.getenv(ENV_VAR_NAME);
        if (env != null && validate(env) == null) {
            return normalize(env);
        }
        return DEFAULT_URL;
    }
}