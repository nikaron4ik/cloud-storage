package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.RegisterRequest;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.util.ErrorMessages;
import gsu.cloudstorage.client.util.InputValidator;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.concurrent.Executor;

public class RegisterViewModel {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private final StorageApi api;
    private final Executor background;
    private final Executor ui;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty password = new SimpleStringProperty("");
    private final StringProperty errorMessage = new SimpleStringProperty("");
    private final BooleanProperty loading = new SimpleBooleanProperty(false);

    public RegisterViewModel(StorageApi api, Executor background, Executor ui) {
        this.api = api;
        this.background = background;
        this.ui = ui;
    }

    public void register(Runnable onSuccess) {
        errorMessage.set("");

        String currentName = name.get() == null ? "" : name.get().trim();
        String currentEmail = email.get() == null ? "" : email.get().trim();
        String currentPassword = password.get() == null ? "" : password.get();

        if (currentName.isEmpty() || currentEmail.isEmpty() || currentPassword.isEmpty()) {
            errorMessage.set("Заполните все поля");
            return;
        }
        if (!gsu.cloudstorage.client.util.InputValidator.isValidEmail(currentEmail)) {
            errorMessage.set("Введите корректный email");
            return;
        }
        if (currentPassword.length() < MIN_PASSWORD_LENGTH) {
            errorMessage.set("Пароль должен быть не короче " + MIN_PASSWORD_LENGTH + " символов");
            return;
        }
        if (currentPassword.length() > InputValidator.MAX_PASSWORD_LENGTH) {
            errorMessage.set("Пароль не должен превышать " + gsu.cloudstorage.client.util.InputValidator.MAX_PASSWORD_LENGTH + " символов");
            return;
        }

        loading.set(true);

        background.execute(() -> {
            try {
                api.register(new RegisterRequest(currentEmail, currentPassword, currentName));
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

    private void fail(String message) {
        ui.execute(() -> {
            loading.set(false);
            errorMessage.set(message);
        });
    }

    public StringProperty nameProperty() { return name; }
    public StringProperty emailProperty() { return email; }
    public StringProperty passwordProperty() { return password; }
    public StringProperty errorMessageProperty() { return errorMessage; }
    public BooleanProperty loadingProperty() { return loading; }
}