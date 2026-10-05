package gsu.cloudstorage.client.app;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;

public class SceneRouter {

    private final Stage stage;
    private final AppContext context;

    SceneRouter(Stage stage, AppContext context) {
        this.stage = stage;
        this.context = context;
        stage.setTitle("CloudDrive");
        stage.setWidth(900);
        stage.setHeight(600);
    }

    public void showLogin()    { loadScene("/view/login.fxml"); }
    public void showRegister() { loadScene("/view/register.fxml"); }
    public void showMain()     { loadScene("/view/main.fxml"); }

    private void loadScene(String fxmlPath) {
        URL resource = getClass().getResource(fxmlPath);
        if (resource == null) {
            throw new IllegalStateException("FXML не найден: " + fxmlPath);
        }

        FXMLLoader loader = new FXMLLoader(resource);
        loader.setControllerFactory(this::createController);

        try {
            Parent root = loader.load();
            stage.setScene(new Scene(root));
            stage.show();
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось загрузить " + fxmlPath, e);
        }
    }

    private Object createController(Class<?> type) {
        try {
            return type.getConstructor(AppContext.class).newInstance(context);
        } catch (NoSuchMethodException e) {
            try {
                return type.getConstructor().newInstance();
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException("Не удалось создать контроллер " + type.getName(), ex);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Не удалось создать контроллер " + type.getName(), e);
        }
    }
}