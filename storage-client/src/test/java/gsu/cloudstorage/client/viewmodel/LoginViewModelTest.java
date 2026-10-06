package gsu.cloudstorage.client.viewmodel;

import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.session.Session;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoginViewModelTest {

    @Test
    void successfulLoginFillsSession() {
        Session session = new Session();
        LoginViewModel viewModel = new LoginViewModel(new FakeStorageApi(), session, Runnable::run, Runnable::run);
        boolean[] navigated = {false};

        viewModel.emailProperty().set("user@test.com");
        viewModel.passwordProperty().set("password123");
        viewModel.login(() -> navigated[0] = true);

        assertThat(navigated[0]).isTrue();
        assertThat(session.isLoggedIn()).isTrue();
        assertThat(session.getUser()).isNotNull();
        assertThat(viewModel.loadingProperty().get()).isFalse();
    }

    @Test
    void emptyFieldsShowErrorWithoutCallingApi() {
        Session session = new Session();
        LoginViewModel viewModel = new LoginViewModel(new FakeStorageApi(), session, Runnable::run, Runnable::run);

        viewModel.login(() -> { throw new AssertionError("не должно вызываться"); });

        assertThat(viewModel.errorMessageProperty().get()).isNotEmpty();
        assertThat(session.isLoggedIn()).isFalse();
    }

    @Test
    void invalidEmailShowsErrorWithoutCallingApi() {
        Session session = new Session();
        LoginViewModel viewModel = new LoginViewModel(new FakeStorageApi(), session, Runnable::run, Runnable::run);

        viewModel.emailProperty().set("not-an-email");
        viewModel.passwordProperty().set("password123");
        viewModel.login(() -> { throw new AssertionError("не должно вызываться"); });

        assertThat(viewModel.errorMessageProperty().get()).isEqualTo("Введите корректный email!");
        assertThat(session.isLoggedIn()).isFalse();
    }
}