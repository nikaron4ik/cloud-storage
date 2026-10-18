package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.client.util.NodeNameRules;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongConsumer;

/**
 * Заглушка сервера для разработки UI без бэкенда (-Dcloud.fake=true).
 * Повторяет правила сервера из ARCHITECTURE.md (разделы 5.3–5.6), чтобы UI
 * на фейке и на настоящем сервере вёл себя одинаково.
 */
public class FakeStorageApi implements StorageApi {

    private static final long DELAY_MS = 300;
    private static final long QUOTA_BYTES = 15L * 1024 * 1024 * 1024;

    /** «Скорость» передачи: блок 1 МБ раз в 20 мс ≈ 50 МБ/с. */
    private static final int TRANSFER_CHUNK = 1024 * 1024;
    private static final long TRANSFER_CHUNK_DELAY_MS = 20;

    /** Сначала папки, потом файлы; внутри — по имени без учёта регистра. Как на сервере. */
    private static final Comparator<NodeDto> SERVER_ORDER =
            Comparator.comparing((NodeDto n) -> n.type() != NodeType.FOLDER)
                    .thenComparing(n -> n.name().toLowerCase(Locale.ROOT));

    /** Все обращения к nodes — только под этой блокировкой: вызовы идут из нескольких потоков. */
    private final Object lock = new Object();
    private final Map<UUID, NodeDto> nodes = new HashMap<>();
    private final UUID rootId;

    public FakeStorageApi() {
        NodeDto root = newFolder(null, "root");
        rootId = root.id();
        nodes.put(rootId, root);

        NodeDto docs = newFolder(rootId, "Документы");
        nodes.put(docs.id(), docs);

        NodeDto src = newFolder(rootId, "Исходники");
        nodes.put(src.id(), src);

        Instant now = Instant.now();
        NodeDto file = new NodeDto(UUID.randomUUID(), docs.id(), "Курсовая_проект.docx", NodeType.FILE,
                2_500_000L, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", now, now);
        nodes.put(file.id(), file);
    }

    // ---------- Аутентификация ----------

    @Override
    public TokenPair register(RegisterRequest request) throws NetworkException {
        simulateDelay();
        return new TokenPair("fake-access-token", "fake-refresh-token");
    }

    @Override
    public TokenPair login(LoginRequest request) throws NetworkException {
        simulateDelay();
        return new TokenPair("fake-access-token", "fake-refresh-token");
    }

    @Override
    public TokenPair refresh(RefreshRequest request) throws NetworkException {
        simulateDelay();
        return new TokenPair("new-access-token", "new-refresh-token");
    }

    @Override
    public void logout(RefreshRequest request) throws NetworkException {
        simulateDelay();
    }

    @Override
    public UserDto getMe() throws NetworkException {
        simulateDelay();
        synchronized (lock) {
            return new UserDto(UUID.randomUUID(), "nikita@clouddrive.ru", "Никита", QUOTA_BYTES, usedBytes());
        }
    }

    // ---------- Узлы ----------

    @Override
    public NodeDto getRoot() throws NetworkException {
        simulateDelay();
        synchronized (lock) {
            return nodes.get(rootId);
        }
    }

    @Override
    public NodeWithPathDto getNode(UUID id) throws ApiException, NetworkException {
        simulateDelay();
        synchronized (lock) {
            NodeDto target = require(id);

            List<NodeDto> path = new ArrayList<>();
            UUID parentId = target.parentId();
            while (parentId != null) {
                NodeDto parent = nodes.get(parentId);
                path.add(0, parent);
                parentId = parent.parentId();
            }
            return new NodeWithPathDto(target, List.copyOf(path));
        }
    }

    @Override
    public PageDto<NodeDto> getChildren(UUID id, int page, int size) throws ApiException, NetworkException {
        simulateDelay();
        synchronized (lock) {
            requireFolder(id);

            List<NodeDto> all = nodes.values().stream()
                    .filter(n -> id.equals(n.parentId()))
                    .sorted(SERVER_ORDER)
                    .toList();

            int from = Math.min(page * size, all.size());
            int to = Math.min(from + size, all.size());
            return new PageDto<>(List.copyOf(all.subList(from, to)), page, size, all.size());
        }
    }

    @Override
    public NodeDto createFolder(CreateFolderRequest request) throws ApiException, NetworkException {
        simulateDelay();
        synchronized (lock) {
            String name = requireValidName(request.name());
            requireFolder(request.parentId());
            requireNameFree(request.parentId(), name, null);

            NodeDto folder = newFolder(request.parentId(), name);
            nodes.put(folder.id(), folder);
            return folder;
        }
    }

    @Override
    public NodeDto updateNode(UUID id, UpdateNodeRequest request) throws ApiException, NetworkException {
        simulateDelay();
        synchronized (lock) {
            NodeDto existing = require(id);
            if (existing.parentId() == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Корневую папку нельзя изменить");
            }

            String newName = request.name() != null ? requireValidName(request.name()) : existing.name();
            UUID newParentId = request.parentId() != null ? request.parentId() : existing.parentId();

            if (!newParentId.equals(existing.parentId())) {
                requireFolder(newParentId);
                if (existing.type() == NodeType.FOLDER
                        && (newParentId.equals(id) || isInside(newParentId, id))) {
                    throw new ApiException(ErrorCode.NODE_CYCLE, "Папку нельзя переместить внутрь неё самой");
                }
            }
            requireNameFree(newParentId, newName, id);

            NodeDto updated = new NodeDto(id, newParentId, newName, existing.type(),
                    existing.sizeBytes(), existing.mimeType(), existing.createdAt(), Instant.now());
            nodes.put(id, updated);
            return updated;
        }
    }

    @Override
    public void deleteNode(UUID id) throws ApiException, NetworkException {
        simulateDelay();
        synchronized (lock) {
            NodeDto existing = require(id);
            if (existing.parentId() == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Корневую папку нельзя удалить");
            }

            Deque<UUID> toVisit = new ArrayDeque<>(List.of(id));
            List<UUID> toDelete = new ArrayList<>();
            while (!toVisit.isEmpty()) {
                UUID current = toVisit.pop();
                toDelete.add(current);
                nodes.values().stream()
                        .filter(n -> current.equals(n.parentId()))
                        .forEach(n -> toVisit.push(n.id()));
            }
            toDelete.forEach(nodes::remove);
        }
    }

    // ---------- Файлы ----------

    @Override
    public NodeDto uploadFile(UUID folderId, String name, Path file, LongConsumer progressListener)
            throws ApiException, NetworkException {
        long fileSize;
        try {
            fileSize = Files.size(file);
        } catch (IOException e) {
            throw new NetworkException("Не удалось прочитать файл: " + file, e);
        }

        // 1. Проверки — как на сервере до приёма первого байта.
        String validName;
        synchronized (lock) {
            validName = requireValidName(name);
            requireFolder(folderId);
            requireNameFree(folderId, validName, null);
            requireQuota(fileSize);
        }

        // 2. «Передача» — без блокировки, чтобы остальной фейк не зависал.
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[TRANSFER_CHUNK];
            long sent = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                Thread.sleep(TRANSFER_CHUNK_DELAY_MS); // при отмене задачи бросит InterruptedException
                sent += read;
                if (progressListener != null) {
                    progressListener.accept(sent);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Загрузка отменена", e);
        } catch (IOException e) {
            throw new NetworkException("Ошибка чтения файла: " + e.getMessage(), e);
        }

        // 3. Создание узла. Проверяем ещё раз: пока шла передача, могли загрузить файл с тем же именем.
        synchronized (lock) {
            requireFolder(folderId);
            requireNameFree(folderId, validName, null);
            requireQuota(fileSize);

            Instant now = Instant.now();
            NodeDto node = new NodeDto(UUID.randomUUID(), folderId, validName, NodeType.FILE,
                    fileSize, "application/octet-stream", now, now);
            nodes.put(node.id(), node);
            return node;
        }
    }

    @Override
    public InputStream downloadFile(UUID id) throws ApiException, NetworkException {
        simulateDelay();
        long size;
        synchronized (lock) {
            NodeDto node = require(id);
            if (node.type() != NodeType.FILE) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED, "Скачать можно только файл");
            }
            size = node.sizeBytes();
        }
        return new SlowZeroInputStream(size);
    }

    /** Поток из size нулевых байт с «сетевой» скоростью; реагирует на прерывание потока. */
    private static final class SlowZeroInputStream extends InputStream {
        private final long size;
        private long position = 0;

        SlowZeroInputStream(long size) {
            this.size = size;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) == -1 ? -1 : 0;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (position >= size) {
                return -1;
            }
            try {
                Thread.sleep(TRANSFER_CHUNK_DELAY_MS * length / TRANSFER_CHUNK + 1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException("Скачивание отменено");
            }
            int count = (int) Math.min(length, size - position);
            Arrays.fill(buffer, offset, offset + count, (byte) 0);
            position += count;
            return count;
        }
    }

    // ---------- Вспомогательное (вызывать только под lock) ----------

    private static NodeDto newFolder(UUID parentId, String name) {
        Instant now = Instant.now();
        return new NodeDto(UUID.randomUUID(), parentId, name, NodeType.FOLDER, 0L, null, now, now);
    }

    private long usedBytes() {
        return nodes.values().stream().mapToLong(NodeDto::sizeBytes).sum();
    }

    private void requireQuota(long additionalBytes) throws ApiException {
        if (usedBytes() + additionalBytes > QUOTA_BYTES) {
            throw new ApiException(ErrorCode.QUOTA_EXCEEDED, "Недостаточно места");
        }
    }

    private NodeDto require(UUID id) throws ApiException {
        NodeDto node = id == null ? null : nodes.get(id);
        if (node == null) {
            throw new ApiException(ErrorCode.NODE_NOT_FOUND, "Узел не найден");
        }
        return node;
    }

    private NodeDto requireFolder(UUID id) throws ApiException {
        NodeDto node = require(id);
        if (node.type() != NodeType.FOLDER) {
            throw new ApiException(ErrorCode.NODE_NOT_A_FOLDER, "Это не папка");
        }
        return node;
    }

    private static String requireValidName(String name) throws ApiException {
        String error = NodeNameRules.check(name);
        if (error != null) {
            throw new ApiException(ErrorCode.NODE_NAME_INVALID, error);
        }
        return name.trim();
    }

    private void requireNameFree(UUID parentId, String name, UUID exceptId) throws ApiException {
        boolean taken = nodes.values().stream()
                .anyMatch(n -> parentId.equals(n.parentId())
                        && n.name().equals(name)
                        && !n.id().equals(exceptId));
        if (taken) {
            throw new ApiException(ErrorCode.NODE_NAME_CONFLICT, "Имя уже занято");
        }
    }

    private boolean isInside(UUID candidateId, UUID ancestorId) {
        UUID current = nodes.get(candidateId).parentId();
        while (current != null) {
            if (current.equals(ancestorId)) {
                return true;
            }
            current = nodes.get(current).parentId();
        }
        return false;
    }

    private void simulateDelay() throws NetworkException {
        try {
            Thread.sleep(DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetworkException("Запрос прерван", e);
        }
    }
}