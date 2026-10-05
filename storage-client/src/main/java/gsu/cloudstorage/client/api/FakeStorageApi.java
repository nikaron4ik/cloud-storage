package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.*;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.LongConsumer;

public class FakeStorageApi implements StorageApi {

    private static final long DELAY_MS = 500;

    private final UUID rootId = UUID.randomUUID();

    private void simulateDelay() throws NetworkException {
        try {
            Thread.sleep(DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос прерван", e);
        }
    }

    @Override
    public TokenPair register(RegisterRequest request) throws ApiException, NetworkException {
        simulateDelay();
        if (request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Поля не могут быть пустыми");
        }
        return new TokenPair("fake-access-token", "fake-refresh-token");
    }

    @Override
    public TokenPair login(LoginRequest request) throws ApiException, NetworkException {
        simulateDelay();
        if (request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isBlank()) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Поля не могут быть пустыми");
        }
        return new TokenPair("fake-access-token", "fake-refresh-token");
    }

    @Override
    public TokenPair refresh(RefreshRequest request) throws ApiException, NetworkException {
        simulateDelay();
        return new TokenPair("new-access-token", "new-refresh-token");
    }

    @Override
    public void logout(RefreshRequest request) throws ApiException, NetworkException {
        simulateDelay();
    }

    @Override
    public UserDto getMe() throws ApiException, NetworkException {
        simulateDelay();
        return new UserDto(
                UUID.randomUUID(),
                "nikita@clouddrive.ru",                     // email
                "Никита",                                   // displayName
                15L * 1024 * 1024 * 1024,                   // quotaBytes: 15 ГБ
                2L * 1024 * 1024 * 1024 + 500L * 1024 * 1024 // usedBytes: 2.5 ГБ
        );
    }

    @Override
    public NodeDto getRoot() throws ApiException, NetworkException {
        simulateDelay();
        return new NodeDto(rootId, null, "root", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
    }

    @Override
    public NodeWithPathDto getNode(UUID id) throws ApiException, NetworkException {
        simulateDelay();
        NodeDto node = new NodeDto(id, rootId, "Тестовая папка", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
        NodeDto root = new NodeDto(rootId, null, "root", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
        return new NodeWithPathDto(node, List.of(root));
    }

    @Override
    public PageDto<NodeDto> getChildren(UUID id, int page, int size) throws ApiException, NetworkException {
        simulateDelay();
        List<NodeDto> items = List.of(
                new NodeDto(UUID.randomUUID(), id, "Исходники_Java", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now()),
                new NodeDto(UUID.randomUUID(), id, "Курсовая_проект.docx", NodeType.FILE, 2L * 1024 * 1024,
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document", Instant.now(), Instant.now()),
                new NodeDto(UUID.randomUUID(), id, "Архитектура_v02.pdf", NodeType.FILE, 500L * 1024,
                        "application/pdf", Instant.now(), Instant.now())
        );
        return new PageDto<>(items, page, size, items.size());
    }

    @Override
    public NodeDto createFolder(CreateFolderRequest request) throws ApiException, NetworkException {
        simulateDelay();
        return new NodeDto(UUID.randomUUID(), request.parentId(), request.name(), NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
    }

    @Override
    public NodeDto updateNode(UUID id, UpdateNodeRequest request) throws ApiException, NetworkException {
        simulateDelay();
        return new NodeDto(id, request.parentId(), request.name(), NodeType.FILE, 1024L, "application/octet-stream", Instant.now(), Instant.now());
    }

    @Override
    public void deleteNode(UUID id) throws ApiException, NetworkException {
        simulateDelay();
    }

    @Override
    public NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener)
            throws ApiException, NetworkException {
        for (int i = 1; i <= 10; i++) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new NetworkException("Загрузка отменена", e);
            }
            if (progressListener != null) {
                progressListener.accept(i * 1000L);
            }
        }
        return new NodeDto(UUID.randomUUID(), folderId, name, NodeType.FILE, 10_000L, "application/octet-stream", Instant.now(), Instant.now());
    }

    @Override
    public InputStream downloadFile(UUID id) throws ApiException, NetworkException {
        simulateDelay();
        return new ByteArrayInputStream("Тестовое содержимое скачанного файла".getBytes(StandardCharsets.UTF_8));
    }
}