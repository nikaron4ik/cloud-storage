package gsu.cloudstorage.client.app;

import gsu.cloudstorage.client.api.FakeStorageApi;
import gsu.cloudstorage.client.api.HttpStorageApi;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.ClientConfig;
import gsu.cloudstorage.client.session.Session;
import gsu.cloudstorage.client.session.SessionPersistence;
import gsu.cloudstorage.client.session.SessionStore;
import gsu.cloudstorage.client.transfer.TransferManager;
import javafx.application.Platform;
import javafx.stage.Stage;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Всё общее для клиента в одном месте: настройки, сессия, API, потоки, навигация.
 * Создаётся один раз в Main.start().
 *
 * Работа без сервера: запустить с -Dcloud.fake=true.
 */
public final class AppContext {

    private final boolean fake = Boolean.getBoolean("cloud.fake");

    private final ClientConfig config = ClientConfig.inUserHome();
    // Для фейка — свой файл: его «токены» на настоящем сервере недействительны.
    private final SessionStore sessionStore = SessionStore.inUserHome(fake ? "session-fake.json" : "session.json");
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
        SessionPersistence.attach(session, sessionStore, config::getServerUrl);

        this.router = new SceneRouter(stage, this);

        if (fake) {
            this.api = new FakeStorageApi();
        } else {
            this.api = new HttpStorageApi(config::getServerUrl, session,
                    () -> Platform.runLater(this::onSessionExpired));
        }

        this.transferManager = new TransferManager(this.api, config);
    }

    public ClientConfig config() { return config; }
    public SessionStore sessionStore() { return sessionStore; }
    public Session session() { return session; }
    public StorageApi api() { return api; }
    public SceneRouter router() { return router; }
    public Executor background() { return background; }
    public Executor ui() { return Platform::runLater; }
    public TransferManager transferManager() { return transferManager; }

    /**
     * Переключиться на другой сервер. Сохранённая сессия относится к старому серверу,
     * поэтому она удаляется. Текущую сессию вызывающий код завершает сам (до вызова).
     */
    public void changeServerUrl(String newUrl) {
        config.setServerUrl(newUrl);
        sessionStore.clear();
    }

    /** Refresh-токен отклонён сервером: отменить передачи этого пользователя и вернуться ко входу. */
    private void onSessionExpired() {
        transferManager.cancelAll();
        router.showLogin();
    }

    public void shutdown() {
        background.shutdownNow();
        transferManager.shutdown();
    }
}