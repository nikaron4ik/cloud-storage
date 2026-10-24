package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.LoginRequest;
import gsu.cloudstorage.api.dto.RefreshRequest;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.session.SessionStore;
import gsu.cloudstorage.client.util.ErrorMessages;
import gsu.cloudstorage.client.util.InputValidator;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Состояние окна входа. Не зависит от javafx.scene и Platform:
 * background — где выполнять сетевые вызовы, ui — как вернуть результат в UI.
 * В приложении ui = Platform::runLater, в тестах ui = Runnable::run.
 */
public class LoginViewModel {

    private final StorageApi api;
    private final Session session;
    private final SessionStore sessionStore;
    private final Supplier<String> serverUrl;
    private final Executor background;
    private final Executor ui;

    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty password = new SimpleStringProperty("");
    private final BooleanProperty rememberMe = new SimpleBooleanProperty(false);
    private final StringProperty errorMessage = new SimpleStringProperty("");
    private final BooleanProperty loading = new SimpleBooleanProperty(false);

    public LoginViewModel(StorageApi api, Session session, SessionStore sessionStore,
                          Supplier<String> serverUrl, Executor background, Executor ui) {
        this.api = api;
        this.session = session;
        this.sessionStore = sessionStore;
        this.serverUrl = serverUrl;
        this.background = background;
        this.ui = ui;
    }

    /**
     * Вызывается при открытии окна входа. Если есть сохранённая сессия для текущего
     * сервера — обновляет её через refresh и вызывает onSuccess. Иначе ничего не делает.
     */
    public void tryAutoLogin(Runnable onSuccess) {
        Optional<SessionStore.SavedSession> stored = sessionStore.load();
        if (stored.isEmpty()) {
            return;
        }
        SessionStore.SavedSession saved = stored.get();

        if (!serverUrl.get().equals(saved.serverUrl())) {
            sessionStore.clear();
            return;
        }

        if (saved.email() != null) {
            email.set(saved.email());
        }
        rememberMe.set(true);
        errorMessage.set("");
        loading.set(true);

        background.execute(() -> {
            try {
                session.setRememberMe(true);
                TokenPair tokens = api.refresh(new RefreshRequest(saved.refreshToken()));
                session.setTokens(tokens);
                session.setUser(api.getMe());

                ui.execute(() -> {
                    loading.set(false);
                    onSuccess.run();
                });
            } catch (ApiException e) {
                fail("Сессия истекла, войдите снова");
            } catch (NetworkException e) {
                ui.execute(() -> {
                    loading.set(false);
                    errorMessage.set(e.getMessage() + ". Автовход повторится при следующем запуске");
                });
            } catch (RuntimeException e) {
                fail("Непредвиденная ошибка: " + e.getMessage());
            }
        });
    }

    public void login(Runnable onSuccess) {
        errorMessage.set("");

        String currentEmail = email.get() == null ? "" : email.get().trim();
        String currentPassword = password.get() == null ? "" : password.get();
        boolean remember = rememberMe.get();

        if (currentEmail.isEmpty() || currentPassword.isEmpty()) {
            errorMessage.set("Введите email и пароль");
            return;
        }
        if (!InputValidator.isValidEmail(currentEmail)) {
            errorMessage.set("Введите корректный email");
            return;
        }

        loading.set(true);

        background.execute(() -> {
            try {
                session.setRememberMe(remember);
                session.setTokens(api.login(new LoginRequest(currentEmail, currentPassword)));
                session.setUser(api.getMe());

                ui.execute(() -> {
                    loading.set(false);
                    password.set("");
                    onSuccess.run();
                });
            } catch (ApiException e) {
                fail(ErrorMessages.toUserMessage(e.getErrorCode()));
            } catch (NetworkException e) {
                fail(e.getMessage());
            } catch (RuntimeException e) {
                fail("Непредвиденная ошибка: " + e.getMessage());
            }
        });
    }

    /** Любая ошибка — сессия сбрасывается целиком (и session.json удаляется), чтобы не остаться «наполовину вошедшим». */
    private void fail(String message) {
        session.clear();
        ui.execute(() -> {
            loading.set(false);
            errorMessage.set(message);
        });
    }

    public StringProperty emailProperty() { return email; }
    public StringProperty passwordProperty() { return password; }
    public BooleanProperty rememberMeProperty() { return rememberMe; }
    public StringProperty errorMessageProperty() { return errorMessage; }
    public BooleanProperty loadingProperty() { return loading; }
}