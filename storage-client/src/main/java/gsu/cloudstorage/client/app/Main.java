package gsu.cloudstorage.client.app;

import javafx.application.Application;
import javafx.stage.Stage;

public class Main extends Application {
    @Override
    public void start(Stage primaryStage) throws Exception {
        SceneRouter router = new SceneRouter(primaryStage);
        router.showLogin();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
