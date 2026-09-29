package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.RegisterRequest;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.concurrent.CompletableFuture;

public class RegisterViewModel {
    private final StorageApi api;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty password = new SimpleStringProperty("");
    private final StringProperty errorMessage = new SimpleStringProperty("");
    private final BooleanProperty isLoading = new SimpleBooleanProperty(false);

    public RegisterViewModel(StorageApi api) {
        this.api = api;
    }

    public void register(Runnable onSuccess) {
        errorMessage.set("");

        String currentName = name.get();
        String currentEmail = email.get();
        String currentPassword = password.get();

        if (currentName == null || currentName.isBlank() ||
            currentEmail == null || currentEmail.isBlank() ||
            currentPassword == null || currentPassword.isBlank()) {
            errorMessage.set("Пожалуйста, заполните все поля");
            return;
        }

        isLoading.set(true);

        CompletableFuture.runAsync(() -> {
           try {
               RegisterRequest request = new RegisterRequest(currentName, currentEmail, currentPassword);

               api.register(request);
               Platform.runLater(onSuccess);
           } catch (ApiException e) {
               Platform.runLater(() -> errorMessage.set(e.getMessage()));
           } catch (NetworkException e) {
               Platform.runLater(() -> errorMessage.set("Ошибка сети: " + e.getMessage()));
           } catch (Exception e) {
               Platform.runLater(() -> errorMessage.set("Внутренняя ошибка: " + e.getMessage()));
           } finally {
               Platform.runLater(() -> isLoading.set(false));
           }
        });
    }

    public StringProperty nameProperty() { return name; }
    public StringProperty emailProperty() { return email; }
    public StringProperty passwordProperty() { return password; }
    public StringProperty errorMessageProperty() { return errorMessage; }
    public BooleanProperty isLoadingProperty() { return isLoading; }
}
