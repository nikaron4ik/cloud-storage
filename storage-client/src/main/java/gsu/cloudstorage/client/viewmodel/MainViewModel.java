package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.api.dto.RefreshRequest;
import gsu.cloudstorage.api.dto.TokenPair;
import gsu.cloudstorage.api.dto.UserDto;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.util.SizeFormat;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.concurrent.Executor;

public class MainViewModel {

    private final StorageApi api;
    private final Session session;
    private final Executor background;
    private final Executor ui;

    private final StringProperty userName = new SimpleStringProperty("");
    private final StringProperty userEmail = new SimpleStringProperty("");
    private final StringProperty quotaText = new SimpleStringProperty("");
    private final DoubleProperty quotaRatio = new SimpleDoubleProperty(0);

    public MainViewModel(StorageApi api, Session session, Executor background, Executor ui) {
        this.api = api;
        this.session = session;
        this.background = background;
        this.ui = ui;
        loadFromSession();
    }

    private void loadFromSession() {
        UserDto user = session.getUser();
        if (user == null) {
            return;
        }

        boolean hasName = user.displayName() != null && !user.displayName().isBlank();
        userName.set(hasName ? user.displayName() : user.email());
        userEmail.set(user.email());

        double ratio = user.quotaBytes() > 0 ? (double) user.usedBytes() / user.quotaBytes() : 0;
        quotaRatio.set(ratio);
        quotaText.set(SizeFormat.format(user.usedBytes()) + " из " + SizeFormat.format(user.quotaBytes())
                + " (" + Math.round(ratio * 100) + "%)");
    }

    /** Перечитать профиль с сервера (после загрузки или удаления меняется занятое место). */
    public void refreshProfile() {
        background.execute(() -> {
            try {
                UserDto updated = api.getMe();
                session.setUser(updated);
                ui.execute(this::loadFromSession);
            } catch (ApiException | NetworkException ignored) {
                // Не удалось — остаются старые цифры, обновятся при следующей операции.
            }
        });
    }

    /** Локальный выход — сразу; отзыв refresh-токена на сервере — в фоне, его ошибка не важна. */
    public void logout() {
        TokenPair tokens = session.getTokens();
        session.clear();

        if (tokens != null) {
            background.execute(() -> {
                try {
                    api.logout(new RefreshRequest(tokens.refreshToken()));
                } catch (ApiException | NetworkException ignored) {
                    // Локально пользователь уже вышел; токен на сервере истечёт сам.
                }
            });
        }
    }

    public StringProperty userNameProperty() { return userName; }
    public StringProperty userEmailProperty() { return userEmail; }
    public StringProperty quotaTextProperty() { return quotaText; }
    public DoubleProperty quotaRatioProperty() { return quotaRatio; }
}