package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.LoginRequest;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.util.ErrorMessages;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.concurrent.CompletableFuture;

public class LoginViewModel {
    private final StorageApi api;

    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty password = new SimpleStringProperty("");
    private final StringProperty errorMessage = new SimpleStringProperty("");

    private final BooleanProperty isLoading = new SimpleBooleanProperty(false);

    public LoginViewModel(StorageApi api) {
        this.api = api;
    }

    public void login(Runnable onSuccess) {
        errorMessage.set("");

        String currentEmail = email.get();
        String currentPassword = password.get();

        if (currentEmail == null || currentEmail.isBlank() ||
            currentPassword == null || currentPassword.isBlank()) {
            errorMessage.set("Пожалуйста, заполните все поля");
            return;
        }

        isLoading.set(true);

        CompletableFuture.runAsync(() -> {
            try {
                LoginRequest request = new LoginRequest(currentEmail, currentPassword);
                TokenPair tokens = api.login(request);

                Session.getInstance().login(tokens, null);
                UserDto user = api.getMe();

                Session.getInstance().login(tokens, user);

                Platform.runLater(onSuccess);
            } catch (ApiException e) {
                String friendlyMsg = ErrorMessages.toUserMessage(e.getErrorCode());
                Platform.runLater(() -> errorMessage.set(friendlyMsg));
            } catch (NetworkException e) {
                Platform.runLater(() -> errorMessage.set(e.getMessage()));
            } catch (Exception e) {
                Platform.runLater(() -> errorMessage.set("Внутренняя ошибка: " + e.getMessage()));
            } finally {
                Platform.runLater(() -> isLoading.set(false));
            }
        });
    }

    public StringProperty emailProperty() { return email; }
    public StringProperty passwordProperty() { return password; }
    public StringProperty errorMessageProperty() { return errorMessage; }
    public BooleanProperty isLoadingProperty() { return isLoading; }
}
