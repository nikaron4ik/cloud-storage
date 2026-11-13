package gsu.cloudstorage.client.transfer;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import gsu.cloudstorage.client.session.ClientConfig;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.concurrent.Worker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TransferManager {

    private static final int MAX_PARALLEL = 2;

    private final StorageApi api;
    private final ClientConfig config;
    private final ElevatorMusic elevatorMusic;
    private final ObservableList<TransferItem> transfers = FXCollections.observableArrayList();
    private final ExecutorService executor = Executors.newFixedThreadPool(MAX_PARALLEL, runnable -> {
        Thread thread = new Thread(runnable, "transfer-worker");
        thread.setDaemon(true);
        return thread;
    });

    public TransferManager(StorageApi api, ClientConfig config) {
        this.api = api;
        this.config = config;
        this.elevatorMusic = new ElevatorMusic(config.isElevatorMusicEnabled());
    }

    public ObservableList<TransferItem> getTransfers() {
        return transfers;
    }

    /**
     * @param onEachSuccess вызывается в FX-потоке после каждого успешно загруженного файла
     */
    public void enqueueUpload(UUID folderId, List<Path> files, Runnable onEachSuccess) {
        for (Path file : files) {
            UploadTask task = new UploadTask(api, folderId, file);
            task.setOnSucceeded(e -> {
                if (onEachSuccess != null) {
                    onEachSuccess.run();
                }
            });
            attachElevatorMusic(task, sizeOrZero(file));
            submit(new TransferItem(file.getFileName().toString(), TransferDirection.UPLOAD, task));
        }
    }

    /**
     * @param targetFile полный путь, куда сохранить файл (то, что пользователь выбрал в диалоге)
     */
    public void enqueueDownload(NodeDto node, Path targetFile) {
        DownloadTask task = new DownloadTask(api, node.id(), node.sizeBytes(), targetFile);
        submit(new TransferItem(targetFile.getFileName().toString(), TransferDirection.DOWNLOAD, task));
    }

    private void submit(TransferItem item) {
        item.getTask().setOnFailed(e -> {
            Throwable error = item.getTask().getException();
            if (error instanceof ApiException || error instanceof NetworkException) {
                // Ожидаемая ошибка (квота, конфликт имени, нет сети) — пользователь уже видит её в списке.
                System.err.println("Передача «" + item.getFileName() + "» не удалась: " + error.getMessage());
            } else if (error != null) {
                error.printStackTrace();
            }
        });
        transfers.add(item);
        executor.execute(item.getTask());
    }

    // ---------- Музыка из лифта ----------

    /** Вызвать после изменения настроек музыки: включение/выключение действует сразу. */
    public void musicSettingsChanged() {
        elevatorMusic.setEnabled(config.isElevatorMusicEnabled());
    }

    private static long sizeOrZero(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0; // размер неизвестен — без музыки, ошибку покажет сама загрузка
        }
    }

    /**
     * Порог сравнивается в момент старта загрузки (RUNNING), а не при постановке в очередь:
     * новый порог из настроек применяется и к файлам, которые ещё ждут в очереди.
     * playing запоминает, включали ли музыку для ЭТОЙ задачи, — чтобы stop() вызвался ровно в паре со start().
     * Слушатель состояния Task вызывается в FX-потоке.
     */
    private void attachElevatorMusic(Task<?> task, long sizeBytes) {
        boolean[] playing = {false};
        task.stateProperty().addListener((obs, oldState, newState) -> {
            if (newState == Worker.State.RUNNING) {
                if (sizeBytes >= config.getElevatorMusicThresholdBytes()) {
                    playing[0] = true;
                    elevatorMusic.start();
                }
            } else if (oldState == Worker.State.RUNNING && playing[0]) {
                playing[0] = false;
                elevatorMusic.stop();
            }
        });
    }

    // ---------- Управление списком ----------

    /** Есть ли передачи, которые ещё не завершились (в очереди или выполняются). */
    public boolean hasActive() {
        return transfers.stream().anyMatch(item -> !item.isFinished());
    }

    /**
     * Отменить всё незавершённое и очистить список.
     * Вызывается при выходе, смене сервера и истечении сессии. Только из FX-потока.
     */
    public void cancelAll() {
        List.copyOf(transfers).forEach(TransferItem::cancel);
        transfers.clear();
    }

    public void clearCompleted() {
        transfers.removeIf(TransferItem::isFinished);
    }

    public void removeItem(TransferItem item) {
        transfers.remove(item);
    }

    public void shutdown() {
        elevatorMusic.dispose();
        executor.shutdownNow();
    }
}