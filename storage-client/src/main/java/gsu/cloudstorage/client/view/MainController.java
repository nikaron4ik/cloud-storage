package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.AppContext;
import gsu.cloudstorage.client.viewmodel.MainViewModel;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;

public class MainController {

    @FXML private Label userNameLabel;
    @FXML private Label userEmailLabel;
    @FXML private Label quotaLabel;
    @FXML private ProgressBar quotaProgressBar;

    private final AppContext context;
    private final MainViewModel viewModel;

    public MainController(AppContext context) {
        this.context = context;
        this.viewModel = new MainViewModel(context.api(), context.session(), context.background());
    }

    @FXML
    public void initialize() {
        userNameLabel.textProperty().bind(viewModel.userNameProperty());
        userEmailLabel.textProperty().bind(viewModel.userEmailProperty());
        quotaLabel.textProperty().bind(viewModel.quotaTextProperty());
        quotaProgressBar.progressProperty().bind(viewModel.quotaRatioProperty());
    }

    @FXML
    public void onLogoutClick(ActionEvent event) {
        viewModel.logout();
        context.router().showLogin();
    }
}