package gsu.cloudstorage.client.app;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import java.io.IOException;
import java.net.URL;

public class SceneRouter {
    private static SceneRouter instance;
    private final Stage stage;

    public SceneRouter(Stage stage) {
        this.stage = stage;
        instance = this;
        this.stage.setTitle("CloudDrive"); // Название из твоего макета
        this.stage.setWidth(900);
        this.stage.setHeight(600);
    }

    public static SceneRouter getInstance() {
        return instance;
    }

    public void showLogin() {
        loadScene("/view/login.fxml");
    }

    public void showMain() {
        loadScene("/view/main.fxml");
    }

    public void showRegister() {
        loadScene("/view/register.fxml");
    }

    private void loadScene(String fxmlPath) {
        try {
            URL resource = getClass().getResource(fxmlPath);
            if (resource == null) {
                throw new IOException("Файл не найден: " + fxmlPath);
            }
            FXMLLoader loader = new FXMLLoader(resource);

            // Заметка на будущее: передаём AppContext в контроллеры

            Parent root = loader.load();
            Scene scene = new Scene(root);
            stage.setScene(scene);
            stage.show();
        } catch (IOException e) {
            e.printStackTrace();
            throw new RuntimeException("Не удалось загрузить интерфейс", e);
        }
    }
}