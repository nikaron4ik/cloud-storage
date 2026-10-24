package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.session.SessionPersistence;
import gsu.cloudstorage.client.session.SessionStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class LoginViewModelTest {

    private static final String SERVER = "http://test-server:8080";

    @TempDir
    Path tempDir;

    private Session session;
    private SessionStore store;
    private LoginViewModel viewModel;
    private boolean navigated;

    @BeforeEach
    void setUp() {
        session = new Session();
        store = new SessionStore(tempDir.resolve("session.json"));
        SessionPersistence.attach(session, store, () -> SERVER);
        viewModel = new LoginViewModel(new FakeStorageApi(), session, store, () -> SERVER, Runnable::run, Runnable::run);
        navigated = false;
    }

    @Test
    void successfulLoginFillsSession() {
        login("user@test.com", "password123", false);

        assertThat(navigated).isTrue();
        assertThat(session.isLoggedIn()).isTrue();
        assertThat(session.getUser()).isNotNull();
        assertThat(viewModel.loadingProperty().get()).isFalse();
    }

    @Test
    void emptyFieldsShowErrorWithoutCallingApi() {
        viewModel.login(() -> { throw new AssertionError("не должно вызываться"); });

        assertThat(viewModel.errorMessageProperty().get()).isNotEmpty();
        assertThat(session.isLoggedIn()).isFalse();
    }

    @Test
    void loginWithoutRememberMeDoesNotSaveSession() {
        login("user@test.com", "password123", false);

        assertThat(store.load()).isEmpty();
    }

    @Test
    void loginWithRememberMeSavesRefreshTokenAndEmail() {
        login("user@test.com", "password123", true);

        SessionStore.SavedSession saved = store.load().orElseThrow();
        assertThat(saved.serverUrl()).isEqualTo(SERVER);
        assertThat(saved.refreshToken()).isEqualTo(session.getTokens().refreshToken());
        assertThat(saved.email()).isEqualTo(session.getUser().email());
    }

    @Test
    void autoLoginRestoresSessionAndSavesRotatedToken() {
        store.save(new SessionStore.SavedSession(SERVER, "user@test.com", "old-refresh-token"));

        viewModel.tryAutoLogin(() -> navigated = true);

        assertThat(navigated).isTrue();
        assertThat(session.isLoggedIn()).isTrue();
        assertThat(store.load().orElseThrow().refreshToken()).isEqualTo("new-refresh-token");
    }

    @Test
    void autoLoginIgnoresSessionOfAnotherServer() {
        store.save(new SessionStore.SavedSession("http://other:8080", "user@test.com", "token"));

        viewModel.tryAutoLogin(() -> navigated = true);

        assertThat(navigated).isFalse();
        assertThat(store.load()).isEmpty();
    }

    @Test
    void clearingSessionDeletesSavedFile() {
        login("user@test.com", "password123", true);
        assertThat(store.load()).isPresent();

        session.clear();

        assertThat(store.load()).isEmpty();
    }

    private void login(String email, String password, boolean remember) {
        viewModel.emailProperty().set(email);
        viewModel.passwordProperty().set(password);
        viewModel.rememberMeProperty().set(remember);
        viewModel.login(() -> navigated = true);
    }
}