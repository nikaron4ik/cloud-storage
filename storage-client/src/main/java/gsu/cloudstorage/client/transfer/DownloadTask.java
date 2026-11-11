package gsu.cloudstorage.client.transfer;

import gsu.cloudstorage.client.api.StorageApi;
import javafx.concurrent.Task;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

public class DownloadTask extends Task<Path> {

    private final StorageApi api;
    private final UUID nodeId;
    private final long totalBytes;
    private final Path targetFile;

    public DownloadTask(StorageApi api, UUID nodeId, long totalBytes, Path targetFile) {
        this.api = api;
        this.nodeId = nodeId;
        this.totalBytes = Math.max(totalBytes, 1);
        this.targetFile = targetFile;
    }

    @Override
    protected Path call() throws Exception {
        updateProgress(0, totalBytes);
        updateMessage("Подключение...");

        Path partFile = targetFile.resolveSibling(targetFile.getFileName() + ".part");

        try (InputStream is = api.downloadFile(nodeId);
             OutputStream os = Files.newOutputStream(partFile)) {

            byte[] buffer = new byte[64 * 1024];
            long downloaded = 0;
            int read;

            updateMessage("Скачивание...");

            while ((read = is.read(buffer)) != -1) {
                if (isCancelled()) {
                    throw new InterruptedException("Скачивание отменено пользователем");
                }
                os.write(buffer, 0, read);
                downloaded += read;
                updateProgress(downloaded, totalBytes);
            }

        } catch (Exception e) {
            Files.deleteIfExists(partFile);
            throw e;
        }

        if (isCancelled()) {
            Files.deleteIfExists(partFile);
            return null;
        }

        Files.move(partFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
        updateMessage("Готово");
        updateProgress(totalBytes, totalBytes);

        return targetFile;
    }
}