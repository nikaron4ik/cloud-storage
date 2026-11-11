package gsu.cloudstorage.client.session;

import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;

import java.util.function.Consumer;

/**
 * Текущая сессия. Пишется из фоновых потоков, читается из FX-потока,
 * поэтому поля volatile — так запись из одного потока гарантированно видна в другом.
 *
 * При каждом изменении токенов или пользователя и при очистке вызывается onChange —
 * через него SessionPersistence синхронизирует session.json.
 */
public class Session {

    private volatile TokenPair tokens;
    private volatile UserDto user;
    private volatile boolean rememberMe;
    private volatile Consumer<Session> onChange = session -> { };

    public TokenPair getTokens() { return tokens; }

    public void setTokens(TokenPair tokens) {
        this.tokens = tokens;
        onChange.accept(this);
    }

    public UserDto getUser() { return user; }

    public void setUser(UserDto user) {
        this.user = user;
        onChange.accept(this);
    }

    public boolean isRememberMe() { return rememberMe; }

    /** Выставлять до setTokens: от флага зависит, сохранятся ли токены на диск. */
    public void setRememberMe(boolean rememberMe) { this.rememberMe = rememberMe; }

    public boolean isLoggedIn() { return tokens != null; }

    public void setOnChange(Consumer<Session> onChange) {
        this.onChange = onChange == null ? session -> { } : onChange;
    }

    public void clear() {
        tokens = null;
        user = null;
        rememberMe = false;
        onChange.accept(this);
    }
}