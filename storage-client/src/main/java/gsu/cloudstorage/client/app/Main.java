package gsu.cloudstorage.client.app;

import javafx.application.Application;
import javafx.stage.Stage;

public class Main extends Application {

    private AppContext context;

    @Override
    public void start(Stage primaryStage) {
        context = new AppContext(primaryStage);
        context.router().showLogin();
    }

    @Override
    public void stop() {
        if (context != null) {
            context.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}