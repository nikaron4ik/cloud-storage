package gsu.cloudstorage.client.app;

import javafx.application.Application;
import javafx.stage.Stage;

public class Main extends Application {

    private AppContext context;

    @Override
    public void start(Stage primaryStage) {
        context = new AppContext(primaryStage);

        primaryStage.setOnCloseRequest(event -> {
            if (context.transferManager().hasActive()
                    && !gsu.cloudstorage.client.util.Dialogs.showConfirmation("Выход",
                    "Есть незавершённые передачи", "Закрыть приложение и отменить их?")) {
                event.consume();
            }
        });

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