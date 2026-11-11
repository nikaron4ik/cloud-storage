package gsu.cloudstorage.client.transfer;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.client.api.ApiException;
import gsu.cloudstorage.client.api.NetworkException;
import gsu.cloudstorage.client.api.StorageApi;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TransferManager {

    private static final int MAX_PARALLEL = 2;

    private final StorageApi api;
    private final ObservableList<TransferItem> transfers = FXCollections.observableArrayList();
    private final ExecutorService executor = Executors.newFixedThreadPool(MAX_PARALLEL, runnable -> {
        Thread thread = new Thread(runnable, "transfer-worker");
        thread.setDaemon(true);
        return thread;
    });

    public TransferManager(StorageApi api) {
        this.api = api;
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
                // Стектрейс не нужен: T-17 требует чистой консоли в штатном сценарии.
                System.err.println("Передача «" + item.getFileName() + "» не удалась: " + error.getMessage());
            } else if (error != null) {
                error.printStackTrace();
            }
        });
        transfers.add(item);
        executor.execute(item.getTask());
    }

    /** Есть ли передачи, которые ещё не завершились (в очереди или выполняются). */
    public boolean hasActive() {
        return transfers.stream().anyMatch(item -> !item.isFinished());
    }

    /**
     * Отменить всё незавершённое и очистить список.
     * Вызывается при выходе, смене сервера и истечении сессии. Только из FX-потока.
     * Задачи, ещё стоящие в очереди исполнителя, после отмены просто не запустятся.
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
        executor.shutdownNow();
    }
}