package gsu.cloudstorage.client.transfer;

import gsu.cloudstorage.api.dto.NodeDto;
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
            if (error != null) {
                error.printStackTrace();
            }
        });
        transfers.add(item);
        executor.execute(item.getTask());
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