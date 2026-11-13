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
 * Настройки клиента, которые переживают перезапуск.
 * Файл: config.properties в папке клиента (см. {@link #homeDir()}), обычный текстовый формат key=value.
 *
 * Откуда берётся адрес сервера, по приоритету:
 *   1) сохранён пользователем в диалоге настроек;
 *   2) переменная окружения CLOUD_SERVER_URL (удобно при разработке);
 *   3) http://localhost:8080.
 *
 * Все настройки лежат в одном файле, поэтому при любом сохранении пишется ВСЁ содержимое,
 * а не только изменённый ключ — иначе смена адреса стёрла бы настройки музыки и наоборот.
 */
public class ClientConfig {

    public static final String DEFAULT_URL = "http://localhost:8080";
    public static final String ENV_VAR_NAME = "CLOUD_SERVER_URL";

    public static final boolean DEFAULT_MUSIC_ENABLED = true;
    public static final int DEFAULT_MUSIC_THRESHOLD_MB = 100;
    public static final int MIN_MUSIC_THRESHOLD_MB = 1;
    public static final int MAX_MUSIC_THRESHOLD_MB = 1_000_000; // ~1 ТБ, больше квоты всё равно не бывает

    private static final String KEY_SERVER_URL = "server.url";
    private static final String KEY_MUSIC_ENABLED = "music.enabled";
    private static final String KEY_MUSIC_THRESHOLD_MB = "music.threshold.mb";

    private final Path file;
    /** Всё содержимое файла. Доступ — только под synchronized. */
    private final Properties properties = new Properties();

    private volatile String serverUrl;
    private volatile boolean musicEnabled;
    private volatile int musicThresholdMb;

    public ClientConfig(Path file) {
        this.file = file;
        loadFile();
        this.serverUrl = resolveServerUrl();
        this.musicEnabled = parseBoolean(properties.getProperty(KEY_MUSIC_ENABLED), DEFAULT_MUSIC_ENABLED);
        this.musicThresholdMb = clampThreshold(
                parseInt(properties.getProperty(KEY_MUSIC_THRESHOLD_MB), DEFAULT_MUSIC_THRESHOLD_MB));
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

    // ---------- Адрес сервера ----------

    public String getServerUrl() {
        return serverUrl;
    }

    /** Сохранить новый адрес. Перед вызовом адрес нужно проверить через {@link #validate(String)}. */
    public synchronized void setServerUrl(String url) {
        String normalized = normalize(url);
        properties.setProperty(KEY_SERVER_URL, normalized);
        save();
        serverUrl = normalized;
    }

    // ---------- Музыка из лифта ----------

    public boolean isElevatorMusicEnabled() {
        return musicEnabled;
    }

    public int getElevatorMusicThresholdMb() {
        return musicThresholdMb;
    }

    public long getElevatorMusicThresholdBytes() {
        return musicThresholdMb * 1024L * 1024L;
    }

    /** Сохранить настройки музыки. Порог вне допустимых границ приводится к ближайшей границе. */
    public synchronized void setElevatorMusic(boolean enabled, int thresholdMb) {
        int clamped = clampThreshold(thresholdMb);
        properties.setProperty(KEY_MUSIC_ENABLED, Boolean.toString(enabled));
        properties.setProperty(KEY_MUSIC_THRESHOLD_MB, Integer.toString(clamped));
        save();
        musicEnabled = enabled;
        musicThresholdMb = clamped;
    }

    // ---------- Проверка адреса ----------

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

    // ---------- Файл ----------

    private synchronized void loadFile() {
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            System.err.println("Не удалось прочитать настройки из " + file + ": " + e.getMessage());
        }
    }

    /** Записать всё содержимое properties. Вызывается только из synchronized-методов. */
    private void save() {
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                properties.store(writer, "CloudDrive client settings");
            }
        } catch (IOException e) {
            System.err.println("Не удалось сохранить настройки в " + file + ": " + e.getMessage());
        }
    }

    private String resolveServerUrl() {
        String saved = properties.getProperty(KEY_SERVER_URL);
        if (saved != null && validate(saved) == null) {
            return normalize(saved);
        }
        String env = System.getenv(ENV_VAR_NAME);
        if (env != null && validate(env) == null) {
            return normalize(env);
        }
        return DEFAULT_URL;
    }

    private static boolean parseBoolean(String value, boolean defaultValue) {
        return value == null ? defaultValue : Boolean.parseBoolean(value.trim());
    }

    private static int parseInt(String value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return defaultValue; // руками испортили файл — берём значение по умолчанию
        }
    }

    private static int clampThreshold(int mb) {
        return Math.min(Math.max(mb, MIN_MUSIC_THRESHOLD_MB), MAX_MUSIC_THRESHOLD_MB);
    }
}