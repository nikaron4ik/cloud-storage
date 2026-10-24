package gsu.cloudstorage.client.session;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;

/**
 * Сохранённая сессия для «Запомнить меня»: ~/.cloudstorage/session.json.
 *
 * Хранится refresh-токен, а не пароль: его можно отозвать на сервере (logout),
 * и он сам истекает через 30 дней. Access-токен на диск не попадает.
 */
public class SessionStore {

    /** То, что лежит в файле. serverUrl — чтобы не отправлять токен одного сервера на другой. */
    public record SavedSession(String serverUrl, String email, String refreshToken) { }

    private final Path file;
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public SessionStore(Path file) {
        this.file = file;
    }

    /** Файл в домашней папке пользователя. Для фейкового сервера — отдельный файл, чтобы не путать токены. */
    public static SessionStore inUserHome(String fileName) {
        return new SessionStore(Path.of(System.getProperty("user.home"), ".cloudstorage", fileName));
    }

    public synchronized Optional<SavedSession> load() {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            SavedSession saved = json.readValue(Files.readString(file, StandardCharsets.UTF_8), SavedSession.class);
            if (saved.refreshToken() == null || saved.refreshToken().isBlank()) {
                clear();
                return Optional.empty();
            }
            return Optional.of(saved);
        } catch (IOException | JacksonException e) {
            System.err.println("Повреждён файл сессии " + file + ", он будет удалён: " + e.getMessage());
            clear();
            return Optional.empty();
        }
    }

    public synchronized void save(SavedSession session) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, json.writeValueAsString(session), StandardCharsets.UTF_8);
            restrictToOwner();
        } catch (IOException | JacksonException e) {
            System.err.println("Не удалось сохранить сессию в " + file + ": " + e.getMessage());
        }
    }

    public synchronized void clear() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            System.err.println("Не удалось удалить файл сессии " + file + ": " + e.getMessage());
        }
    }

    /** Права 600 (только владелец) — на Linux и macOS. На Windows папка профиля и так закрыта от других пользователей. */
    private void restrictToOwner() throws IOException {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // Windows: файловая система не поддерживает POSIX-права.
        }
    }
}