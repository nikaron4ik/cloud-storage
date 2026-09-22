package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.SceneRouter;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.ProgressBar;

public class MainController {
    /*@FXML
    private ProgressBar quotaProgressBar;

    @FXML
    public void initialize() {
        quotaProgressBar.setProgress(0.45);
    }
    */

    @FXML
    public void onLogoutClick(ActionEvent actionEvent) {
        SceneRouter.getInstance().showLogin();
    }
}
