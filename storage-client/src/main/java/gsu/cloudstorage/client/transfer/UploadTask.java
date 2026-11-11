package gsu.cloudstorage.client.transfer;

import gsu.cloudstorage.api.dto.NodeDto;
import gsu.cloudstorage.client.api.StorageApi;
import javafx.concurrent.Task;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Загрузка одного файла.
 *
 * Отмена: TransferItem.cancel() → task.cancel(true) прерывает поток этой задачи,
 * ожидающий ответа в HttpClient.send(...), и JDK обрывает запрос. Сервер получает
 * оборванный поток, удаляет недописанный файл и откатывает транзакцию.
 */
public class UploadTask extends Task<NodeDto> {

    private final StorageApi api;
    private final UUID folderId;
    private final Path file;

    public UploadTask(StorageApi api, UUID folderId, Path file) {
        this.api = api;
        this.folderId = folderId;
        this.file = file;
    }

    @Override
    protected NodeDto call() throws Exception {
        long totalBytes = Files.size(file);
        // Для пустого файла 0/0 даёт «неопределённый» прогресс, и полоса бегает вечно.
        long progressMax = Math.max(totalBytes, 1);
        updateProgress(0, progressMax);
        updateMessage("Подключение...");

        NodeDto uploaded = api.uploadFile(folderId, file.getFileName().toString(), file, sentBytes -> {
            updateProgress(sentBytes, progressMax);
            updateMessage("Загрузка...");
        });
        updateProgress(progressMax, progressMax);
        return uploaded;
    }
}