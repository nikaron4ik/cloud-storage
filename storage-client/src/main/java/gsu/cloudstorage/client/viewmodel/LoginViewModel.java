package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.LoginRequest;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.util.ErrorMessages;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.concurrent.Executor;

/**
 * Состояние окна входа. Не зависит от javafx.scene и Platform:
 * background — где выполнять сетевые вызовы, ui — как вернуть результат в UI.
 * В приложении ui = Platform::runLater, в тестах ui = Runnable::run.
 */
public class LoginViewModel {

    private final StorageApi api;
    private final Session session;
    private final Executor background;
    private final Executor ui;

    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty password = new SimpleStringProperty("");
    private final StringProperty errorMessage = new SimpleStringProperty("");
    private final BooleanProperty loading = new SimpleBooleanProperty(false);

    public LoginViewModel(StorageApi api, Session session, Executor background, Executor ui) {
        this.api = api;
        this.session = session;
        this.background = background;
        this.ui = ui;
    }

    public void login(Runnable onSuccess) {
        errorMessage.set("");

        String currentEmail = email.get() == null ? "" : email.get().trim();
        String currentPassword = password.get() == null ? "" : password.get();

        if (currentEmail.isEmpty() || currentPassword.isEmpty()) {
            errorMessage.set("Введите email и пароль");
            return;
        }
        if (! gsu.cloudstorage.client.util.InputValidator.isValidEmail(currentEmail)) {
            errorMessage.set("Введите корректный email!");
            return;
        }

        loading.set(true);

        background.execute(() -> {
            try {
                TokenPair tokens = api.login(new LoginRequest(currentEmail, currentPassword));
                session.setTokens(tokens);

                UserDto user = api.getMe();
                session.setUser(user);

                ui.execute(() -> {
                    loading.set(false);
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

    /** Любая ошибка — сессия сбрасывается целиком, чтобы не остаться «наполовину вошедшим». */
    private void fail(String message) {
        session.clear();
        ui.execute(() -> {
            loading.set(false);
            errorMessage.set(message);
        });
    }

    public StringProperty emailProperty() { return email; }
    public StringProperty passwordProperty() { return password; }
    public StringProperty errorMessageProperty() { return errorMessage; }
    public BooleanProperty loadingProperty() { return loading; }
}