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

    private final StringProperty userName = new SimpleStringProperty("");
    private final StringProperty userEmail = new SimpleStringProperty("");
    private final StringProperty quotaText = new SimpleStringProperty("");
    private final DoubleProperty quotaRatio = new SimpleDoubleProperty(0);

    public MainViewModel(StorageApi api, Session session, Executor background) {
        this.api = api;
        this.session = session;
        this.background = background;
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

    public void logout() {
        TokenPair tokens = session.getTokens();
        session.clear();

        if (tokens != null) {
            background.execute(() -> {
                try {
                    api.logout(new RefreshRequest(tokens.refreshToken()));
                } catch (ApiException | NetworkException ignored) {
                }
            });
        }
    }

    public StringProperty userNameProperty() { return userName; }
    public StringProperty userEmailProperty() { return userEmail; }
    public StringProperty quotaTextProperty() { return quotaText; }
    public DoubleProperty quotaRatioProperty() { return quotaRatio; }
}