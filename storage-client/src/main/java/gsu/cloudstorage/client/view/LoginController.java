package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.viewmodel.LoginViewModel;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;

public class LoginController {

    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private Label errorLabel;
    @FXML private Button loginButton;
    @FXML private ProgressIndicator busyIndicator;

    private final AppContext context;
    private final LoginViewModel viewModel;

    public LoginController(AppContext context) {
        this.context = context;
        this.viewModel = new LoginViewModel(context.api(), context.session(), context.background(), context.ui());
    }

    @FXML
    public void initialize() {
        emailField.textProperty().bindBidirectional(viewModel.emailProperty());
        passwordField.textProperty().bindBidirectional(viewModel.passwordProperty());
        errorLabel.textProperty().bind(viewModel.errorMessageProperty());
        loginButton.disableProperty().bind(viewModel.loadingProperty());
        busyIndicator.visibleProperty().bind(viewModel.loadingProperty());
    }

    @FXML
    public void onLoginClick(ActionEvent event) {
        viewModel.login(context.router()::showMain);
    }

    @FXML
    public void onRegisterClick(ActionEvent event) {
        context.router().showRegister();
    }
}