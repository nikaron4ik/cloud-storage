package gsu.cloudstorage.server.storage;

import gsu.cloudstorage.server.common.UploadIncompleteException;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final int BUFFER_SIZE = 64 * 1024;

    private final Path rootDir;
    private final Path tempDir;

    public FileStorageService(StorageProperties properties) {
        this.rootDir = properties.getRoot().toAbsolutePath().normalize();
        this.tempDir = properties.getTemp().toAbsolutePath().normalize();
    }

    @PostConstruct
    private void init() {
        try {
            Files.createDirectories(rootDir);
            Files.createDirectories(tempDir);
        } catch (IOException e) {
            throw new IllegalArgumentException("Не удалось создать директории хранилища: " + rootDir + ", " + tempDir, e);
        }
    }

    /**
     * Потоковое сохранение по схеме:
     * 1. Запись во временный файл в tempDir с подчетом байт.
     * 2. Атомарное перемещение в rootDir по завершении.
     */
    public void save(UUID fileId, InputStream inputStream, long expectedSize) throws IOException {
        Path tempFile = tempDir.resolve("upload-" + UUID.randomUUID() + ".tmp");
        Path targetFile = resolvePath(fileId);

        Files.createDirectories(tempFile.getParent());
        Files.createDirectories(targetFile.getParent());

        long written = 0;

        try (InputStream in = new BufferedInputStream(inputStream, BUFFER_SIZE);
             OutputStream out = new BufferedOutputStream(
                     Files.newOutputStream(tempFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE),
                     BUFFER_SIZE)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int bytesRead;
            while((bytesRead = readFromClient(in, buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
                written += bytesRead;
                if (written > expectedSize) {
                    throw new IOException("Фактический размер превысил Content-Length (" + expectedSize + ")");
                }
            }
            out.flush();
        } catch (Exception e) {
            deleteQuietly(tempFile);
            throw e;
        }

        if (written != expectedSize) {
            deleteQuietly(tempFile);
            throw new UploadIncompleteException("Передано " + written + " байт, ожидалось " + expectedSize);
        }

        try {
            Files.move(tempFile, targetFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Открытие потока для скачивания файла.
     */
    public InputStream openStream(UUID fileId) throws IOException {
        Path filePath = resolvePath(fileId);
        if (!Files.isRegularFile(filePath)) {
            throw new IOException("Файл отсутствует на диске: " + fileId);
        }
        return Files.newInputStream(filePath, StandardOpenOption.READ);
    }

    /**
     * Удаление физического файла с диска.
     */
    public void delete(UUID fileId) {
        Path filePath = resolvePath(fileId);
        deleteQuietly(filePath);
    }

    /**
     * Проверка физического наличия файла на диске.
     */
    public boolean exists(UUID fileId) {
        return Files.isRegularFile(resolvePath(fileId));
    }

    /**
     * Двухуровневое шардирование путей (aa/bb/uuid)
     * для предотвращения замедления ФС при миллионах файлов.
     */
    private Path resolvePath(UUID fileId) {
        String cleanId = fileId.toString().replace("-", "");
        String sub1 = cleanId.substring(0, 2);
        String sub2 = cleanId.substring(2, 4);
        return rootDir.resolve(sub1).resolve(sub2).resolve(fileId.toString());
    }

    private static int readFromClient(InputStream in, byte[] buffer) {
        try {
            return in.read(buffer);
        } catch (IOException exception) {
            throw new UploadIncompleteException("Соединение с сервером прервано: " + exception.getMessage());
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {}
    }
}
