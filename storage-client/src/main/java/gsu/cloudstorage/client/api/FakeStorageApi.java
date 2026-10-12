package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.*;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongConsumer;

/**
 * Заглушка сервера для разработки UI без бэкенда (-Dcloud.fake=true).
 * Хранит виртуальную файловую систему в памяти для тестирования навигации (T-13).
 */
public class FakeStorageApi implements StorageApi {

    private static final long DELAY_MS = 300;

    private final UUID rootId = UUID.randomUUID();
    private final Map<UUID, NodeDto> nodes = new ConcurrentHashMap<>();
    private final Map<UUID, List<NodeDto>> children = new ConcurrentHashMap<>();

    public FakeStorageApi() {
        // Инициализация in-memory дерева
        NodeDto root = new NodeDto(rootId, null, "root", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
        nodes.put(rootId, root);
        children.put(rootId, new ArrayList<>());

        UUID docsId = UUID.randomUUID();
        NodeDto docs = new NodeDto(docsId, rootId, "Документы", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
        nodes.put(docsId, docs);
        children.get(rootId).add(docs);
        children.put(docsId, new ArrayList<>());

        UUID srcId = UUID.randomUUID();
        NodeDto src = new NodeDto(srcId, rootId, "Исходники", NodeType.FOLDER, 0L, null, Instant.now(), Instant.now());
        nodes.put(srcId, src);
        children.get(rootId).add(src);
        children.put(srcId, new ArrayList<>());

        UUID fileId = UUID.randomUUID();
        NodeDto file = new NodeDto(fileId, docsId, "Курсовая_проект.docx", NodeType.FILE, 2500000L,
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", Instant.now(), Instant.now());
        nodes.put(fileId, file);
        children.get(docsId).add(file);
    }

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
        return new TokenPair("fake-access-token", "fake-refresh-token");
    }

    @Override
    public TokenPair login(LoginRequest request) throws ApiException, NetworkException {
        simulateDelay();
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
        return new UserDto(UUID.randomUUID(), "nikita@clouddrive.ru", "Никита", 15L * 1024 * 1024 * 1024, 2500000L);
    }

    @Override
    public NodeDto getRoot() throws ApiException, NetworkException {
        simulateDelay();
        return nodes.get(rootId);
    }

    @Override
    public NodeWithPathDto getNode(UUID id) throws ApiException, NetworkException {
        simulateDelay();
        NodeDto target = nodes.get(id);
        if (target == null) throw new ApiException(ErrorCode.NODE_NOT_FOUND, "Узел не найден");

        List<NodeDto> path = new ArrayList<>();
        // Начинаем собирать путь не с самого узла, а с его родителя
        NodeDto current = target.parentId() != null ? nodes.get(target.parentId()) : null;
        while (current != null) {
            path.add(0, current);
            current = current.parentId() != null ? nodes.get(current.parentId()) : null;
        }
        return new NodeWithPathDto(target, path);
    }

    @Override
    public PageDto<NodeDto> getChildren(UUID id, int page, int size) throws ApiException, NetworkException {
        simulateDelay();
        if (!nodes.containsKey(id)) throw new ApiException(ErrorCode.NODE_NOT_FOUND, "Папка не найдена");
        List<NodeDto> items = children.getOrDefault(id, Collections.emptyList());
        return new PageDto<>(items, page, size, items.size());
    }

    // Заглушки для будущих задач T-14 и T-15
    @Override
    public NodeDto createFolder(CreateFolderRequest request) { throw new UnsupportedOperationException("T-14"); }
    @Override
    public NodeDto updateNode(UUID id, UpdateNodeRequest request) { throw new UnsupportedOperationException("T-14"); }
    @Override
    public void deleteNode(UUID id) { throw new UnsupportedOperationException("T-14"); }
    @Override
    public NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener) { throw new UnsupportedOperationException("T-15"); }
    @Override
    public InputStream downloadFile(UUID id) { throw new UnsupportedOperationException("T-15"); }
}