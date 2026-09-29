package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.api.HttpStorageApi;
import gsu.cloudstorage.client.app.SceneRouter;
import gsu.cloudstorage.client.viewmodel.LoginViewModel;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.*;

public class LoginController {

    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button loginButton;
    @FXML private ProgressIndicator busyIndicator;

    private LoginViewModel viewModel;

    @FXML
    public void initialize() {
        viewModel = new LoginViewModel(new HttpStorageApi());

        emailField.textProperty().bindBidirectional(viewModel.emailProperty());
        passwordField.textProperty().bindBidirectional(viewModel.passwordProperty());
        errorLabel.textProperty().bind(viewModel.errorMessageProperty());

        loginButton.disableProperty().bind(viewModel.isLoadingProperty());

        busyIndicator.visibleProperty().bind(viewModel.isLoadingProperty());
    }

    @FXML
    public void onLoginClick(ActionEvent actionEvent) {
        viewModel.login(() -> {
            SceneRouter.getInstance().showMain();
        });
    }

    @FXML
    public void onRegisterClick(ActionEvent actionEvent) {
        SceneRouter.getInstance().showRegister();
    }
}