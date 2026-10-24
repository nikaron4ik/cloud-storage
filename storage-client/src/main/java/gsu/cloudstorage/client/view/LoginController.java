package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.viewmodel.LoginViewModel;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;

public class LoginController {

    @FXML private TextField emailField;
    @FXML private PasswordField passwordField;
    @FXML private CheckBox rememberCheckBox;
    @FXML private Label errorLabel;
    @FXML private Button loginButton;
    @FXML private ProgressIndicator busyIndicator;
    @FXML private Label serverLabel;

    private final AppContext context;
    private final LoginViewModel viewModel;

    public LoginController(AppContext context) {
        this.context = context;
        this.viewModel = new LoginViewModel(context.api(), context.session(), context.sessionStore(),
                context.config()::getServerUrl, context.background(), context.ui());
    }

    @FXML
    public void initialize() {
        emailField.textProperty().bindBidirectional(viewModel.emailProperty());
        passwordField.textProperty().bindBidirectional(viewModel.passwordProperty());
        rememberCheckBox.selectedProperty().bindBidirectional(viewModel.rememberMeProperty());
        errorLabel.textProperty().bind(viewModel.errorMessageProperty());
        loginButton.disableProperty().bind(viewModel.loadingProperty());
        busyIndicator.visibleProperty().bind(viewModel.loadingProperty());
        showServer();

        viewModel.tryAutoLogin(context.router()::showMain);
    }

    @FXML
    public void onLoginClick(ActionEvent event) {
        viewModel.login(context.router()::showMain);
    }

    @FXML
    public void onRegisterClick(ActionEvent event) {
        context.router().showRegister();
    }

    @FXML
    public void onServerSettingsClick(ActionEvent event) {
        ServerSettings.ask(context).ifPresent(url -> {
            context.changeServerUrl(url);
            showServer();
        });
    }

    private void showServer() {
        serverLabel.setText("Сервер: " + context.config().getServerUrl());
    }
}