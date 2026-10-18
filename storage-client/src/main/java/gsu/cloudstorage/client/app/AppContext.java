package gsu.cloudstorage.client.app;

import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.api.HttpStorageApi;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.ClientConfig;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.transfer.TransferManager;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppContext {

    private final Session session = new Session();
    private final ExecutorService background = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "api-worker");
        thread.setDaemon(true); // не держать JVM после закрытия окна
        return thread;
    });
    private final SceneRouter router;
    private final StorageApi api;
    private final TransferManager transferManager;

    public AppContext(Stage stage) {
        this.router = new SceneRouter(stage, this);

        if (Boolean.getBoolean("cloud.fake")) {
            this.api = new FakeStorageApi();
        } else {
            this.api = new HttpStorageApi(ClientConfig.getServerUrl(), session,
                    () -> Platform.runLater(router::showLogin));
        }

        this.transferManager = new TransferManager(this.api);
    }

    public Session session() { return session; }
    public StorageApi api() { return api; }
    public SceneRouter router() { return router; }
    public Executor background() { return background; }
    public Executor ui() { return Platform::runLater; }

    public TransferManager transferManager() { return transferManager; }

    public void shutdown() {
        background.shutdownNow();
        transferManager.shutdown();
    }
}