package gsu.cloudstorage.client.view;

import gsu.cloudstorage.client.app.SceneRouter;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;

public class LoginController {
    @FXML
    public void onLoginClick(ActionEvent actionEvent) {
        SceneRouter.getInstance().showMain();
    }
}
