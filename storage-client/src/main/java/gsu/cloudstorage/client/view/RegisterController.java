package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.api.HttpStorageApi;
import gsu.cloudstorage.client.app.SceneRouter;
import gsu.cloudstorage.client.viewmodel.RegisterViewModel;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;

// ВСЕ элементы управления должны быть из javafx.scene.control:
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;

public class RegisterController {
    @FXML private TextField nameField;
    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button registerButton;
    @FXML private ProgressIndicator busyIndicator;

    private RegisterViewModel viewModel;

    @FXML
    public void initialize() {
        viewModel = new RegisterViewModel(new HttpStorageApi());

        nameField.textProperty().bindBidirectional(viewModel.nameProperty());
        emailField.textProperty().bindBidirectional(viewModel.emailProperty());
        passwordField.textProperty().bindBidirectional(viewModel.passwordProperty());
        errorLabel.textProperty().bind(viewModel.errorMessageProperty());

        registerButton.disableProperty().bind(viewModel.isLoadingProperty());
        busyIndicator.visibleProperty().bind(viewModel.isLoadingProperty());
    }

    @FXML
    public void onRegisterClick(ActionEvent actionEvent) {
        viewModel.register(() -> {
            SceneRouter.getInstance().showLogin();
        });
    }

    @FXML
    public void onBackToLoginClick(ActionEvent actionEvent) {
        SceneRouter.getInstance().showLogin();
    }

}
