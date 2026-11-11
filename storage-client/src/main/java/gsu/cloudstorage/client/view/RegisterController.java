package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.viewmodel.RegisterViewModel;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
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

    private final AppContext context;
    private final RegisterViewModel viewModel;

    public RegisterController(AppContext context) {
        this.context = context;
        this.viewModel = new RegisterViewModel(context.api(), context.background(), context.ui());
    }

    @FXML
    public void initialize() {
        nameField.textProperty().bindBidirectional(viewModel.nameProperty());
        emailField.textProperty().bindBidirectional(viewModel.emailProperty());
        passwordField.textProperty().bindBidirectional(viewModel.passwordProperty());
        errorLabel.textProperty().bind(viewModel.errorMessageProperty());
        registerButton.disableProperty().bind(viewModel.loadingProperty());
        busyIndicator.visibleProperty().bind(viewModel.loadingProperty());
    }

    @FXML
    public void onRegisterClick(ActionEvent event) {
        viewModel.register(context.router()::showLogin);
    }

    @FXML
    public void onBackToLoginClick(ActionEvent event) {
        context.router().showLogin();
    }
}