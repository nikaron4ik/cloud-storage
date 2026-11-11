package gsu.cloudstorage.server.node;

import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.server.common.*;
import gsu.cloudstorage.server.storage.FileStorageService;
import gsu.cloudstorage.server.user.User;
import gsu.cloudstorage.server.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronization;

import javax.print.attribute.standard.Media;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class NodeService {

    private static final String ROOT_NAME = "root";

    public static final int MAX_PAGE_SIZE = 1000;

    private static final String NAME_CONFLICT_MESSAGE = "Элемент с таким именем уже существует в этой папке";

    private final NodeRepository nodeRepository;
    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;

    public NodeService(NodeRepository nodeRepository,
                       UserRepository userRepository,
                       FileStorageService fileStorageService) {
        this.nodeRepository = nodeRepository;
        this.userRepository = userRepository;
        this.fileStorageService = fileStorageService;
    }

    /**
     * Получение корневой папки пользователя.
     * При отсутствии папка создаётся лениво.
     */
    @Transactional
    public NodeDto getRoot(UUID ownerId) {
        return nodeRepository.findByOwnerIdAndParentIsNull(ownerId)
                .map(this::toDto)
                .orElseGet(() -> createRoot(ownerId));
    }

    /**
     * Получение узла вместе с путём от корня до родителя
     */
    @Transactional(readOnly = true)
    public NodeWithPathDto get(UUID id, UUID ownerId) {
        Node node = findNodeOrThrow(id, ownerId);

        List<NodeDto> breadcrumbs = nodeRepository.findPathToNode(id, ownerId).stream()
                .map(this::toDto)
                .toList();

        return new NodeWithPathDto(toDto(node), breadcrumbs);
    }

    /**
     * Постраничный просмотр содержимого папки.
     * Сортировка: папки -> файлы; внутри группы - по имени без учёта регистра
     */
    @Transactional(readOnly = true)
    public PageDto<NodeDto> getChildren(UUID id, UUID ownerId, int page, int size) {
        Node folder = findNodeOrThrow(id, ownerId);
        if (!folder.isFolder()) {
            throw new ConflictException(ErrorCode.NODE_NOT_A_FOLDER, "Узел не является папкой");
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Pageable pageable = PageRequest.of(safePage, safeSize,
                Sort.by(Sort.Order.desc("type"), Sort.Order.asc("name").ignoreCase()));

        Page<Node> childrenPage = nodeRepository.findByOwnerIdAndParentId(ownerId, id, pageable);

        List<NodeDto> items = childrenPage.getContent().stream()
                .map(this::toDto)
                .toList();

        return new PageDto<>(items, childrenPage.getNumber(), childrenPage.getSize(), childrenPage.getTotalElements());
    }

    @Transactional
    public NodeDto createFolder(UUID ownerId, CreateFolderRequest request) {
        if (request.parentId() == null) {
            throw new UnprocessableException(ErrorCode.VALIDATION_FAILED, "Родительская папка обязательна");
        }

        String normalizedName = NameValidator.validateAndNormalize(request.name());
        Node parent = findNodeOrThrow(request.parentId(), ownerId);

        if (!parent.isFolder()) {
            throw new ConflictException(ErrorCode.NODE_NOT_A_FOLDER, "Родительский узел не является папкой");
        }

        if (nodeRepository.existsByOwnerIdAndParentIdAndName(ownerId, parent.getId(), normalizedName)) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, "Элемент с таким именем уже существует в этой папке");
        }

        User owner = parent.getOwner();
        Node folder = new Node(owner, parent, normalizedName, NodeType.FOLDER);
        folder = saveOrConflict(folder);

        return toDto(folder);
    }

    @Transactional
    public NodeDto update(UUID id, UUID ownerId, UpdateNodeRequest request) {
        Node node = findNodeOrThrow(id, ownerId);

        if (node.getParent() == null) {
            throw new ConflictException(ErrorCode.VALIDATION_FAILED, "Нельзя изменять или перемещать корневой каталок");
        }

        Node targetParent = node.getParent();
        String targetName = node.getName();

        if (request.parentId() != null && !request.parentId().equals(node.parentId())) {
            targetParent = findNodeOrThrow(request.parentId(), ownerId);

            if (!targetParent.isFolder()) {
                throw new ConflictException(ErrorCode.NODE_NOT_A_FOLDER, "Целевой узел не является папкой");
            }

            if (nodeRepository.isDescendantOrSelf(node.getId(), targetParent.getId(), ownerId)) {
                throw new ConflictException(ErrorCode.NODE_CYCLE, "Нельзя переместить узел в самого себе или в потомка");
            }
        }

        if (request.name() != null) {
            targetName = NameValidator.validateAndNormalize(request.name());
        }

        boolean nameChanged = !targetName.equals(node.getName());
        boolean parentChanged = !targetParent.getId().equals(node.parentId());

        if ((nameChanged || parentChanged) &&
                nodeRepository.existsByOwnerIdAndParentIdAndName(ownerId, targetParent.getId(), targetName)) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, "Элемент с таким именем уже существует в папке назначения");
        }

        node.setParent(targetParent);
        node.setName(targetName);
        node = saveOrConflict(node);

        return toDto(node);
    }

    /**
     * Потоковая загрузка файла.
     */
    @Transactional
    public NodeDto uploadFile(UUID ownerId, UUID folderId, String name,
                              InputStream inputStream, long contentLength, String contentType) {
        if (contentLength < 0) {
            throw new LengthRequiredException("Требуется заголовок Content-Length");
        }

        Node parent = findNodeOrThrow(folderId, ownerId);
        if (!parent.isFolder()) {
            throw new ConflictException(ErrorCode.NODE_NOT_A_FOLDER, "Родительский узел не являет папкой");
        }

        String normalizedName = NameValidator.validateAndNormalize(name);

        if (nodeRepository.existsByOwnerIdAndParentIdAndName(ownerId, parent.getId(), normalizedName)) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, NAME_CONFLICT_MESSAGE);
        }

        User user = userRepository.findById(ownerId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.AUTH_TOKEN_INVALID, "Пользователь не найден"));

        if (user.getUsedBytes() + contentLength > user.getQuotaBytes()) {
            throw new QuotaExceededException("Превышена дисковая квота пользователя");
        }

        Node fileNode = new Node(user, parent, normalizedName, NodeType.FILE);
        fileNode.setSizeBytes(contentLength);
        fileNode.setMimeType(resolveMimeType(normalizedName, contentType));
        fileNode = saveOrConflict(fileNode);

        UUID fileId = fileNode.getId();

        try {
            fileStorageService.save(fileId, inputStream, contentLength);
        } catch (UploadIncompleteException exception) {
            fileStorageService.delete(fileId);
            throw exception;
        } catch (IOException exception) {
            fileStorageService.delete(fileId);
            throw new InternalException("Ошибка дискового хранилища: " + exception.getMessage(), exception);
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    fileStorageService.delete(fileId);
                }
            }
        });

        if (userRepository.addUsedBytesWithinQuota(ownerId, contentLength) == 0) {
            throw new QuotaExceededException("Превышена дисковая квота пользователя");
        }

        return toDto(fileNode);
    }

    /**
     * Потоковое скачивание файла
     */
    @Transactional(readOnly = true)
    public DownloadFileResult download(UUID id, UUID ownerId) {
        Node node = findNodeOrThrow(id, ownerId);
        if (!node.isFile()) {
            throw new ConflictException(ErrorCode.VALIDATION_FAILED, "Скачать можно файл, а не папку");
        }

        try {
            InputStream stream = fileStorageService.openStream(node.getId());
            return new DownloadFileResult(
                    node.getName(),
                    node.getMimeType() != null ? node.getMimeType() : MediaType.APPLICATION_OCTET_STREAM_VALUE,
                    node.getSizeBytes(),
                    stream
            );
        } catch (IOException exception) {
            throw new NotFoundException(ErrorCode.NODE_NOT_FOUND, "Файл не найден на диске");
        }
    }

    /**
     * Полное рекурсивное удаление папки или файла с освобождением квоты и очисткой диска.
     */
    @Transactional
    public void delete(UUID id, UUID ownerId) {
        Node node = findNodeOrThrow(id, ownerId);

        if (node.getParent() == null) {
            throw new ConflictException(ErrorCode.VALIDATION_FAILED, "Нельзя удалить корневую папку");
        }

        List<UUID> subtreeIds = nodeRepository.findSubtreeIds(id, ownerId);
        List<Node> allSubtreeNodes = nodeRepository.findAllByIdInAndOwnerId(subtreeIds, ownerId);

        List<UUID> fileIdsToDelete = new ArrayList<>();
        long reclaimedBytes = 0;

        for (Node n : allSubtreeNodes) {
            if (n.getType() == NodeType.FILE) {
                fileIdsToDelete.add(n.getId());
                if (n.getSizeBytes() != null) {
                    reclaimedBytes += n.getSizeBytes();
                }
            }
        }

        if (reclaimedBytes > 0) {
            userRepository.updateUsedBytes(ownerId, -reclaimedBytes);
        }

        nodeRepository.deleteAllInBatch(allSubtreeNodes);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (UUID fileId : fileIdsToDelete) {
                    fileStorageService.delete(fileId);
                }
            }
        });
    }

    private Node findNodeOrThrow(UUID id, UUID ownerId) {
        return nodeRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.NODE_NOT_FOUND, "Узел не найден"));
    }

    private Node saveOrConflict(Node node) {
        try {
            return nodeRepository.saveAndFlush(node);
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, NAME_CONFLICT_MESSAGE);
        }
    }

    private static String resolveMimeType(String fileName, String contentType) {
        if (contentType != null && !contentType.isBlank()) {
            try {
                MediaType parsed = MediaType.parseMediaType(contentType);
                if (!MediaType.APPLICATION_OCTET_STREAM.equalsTypeAndSubtype(parsed)) {
                    String value = parsed.toString();
                    if (value.length() <= 255) {
                        return value;
                    }
                }
            } catch (InvalidMediaTypeException ignored) {
                // мусор в заголовке
            }
        }
        return MediaTypeFactory.getMediaType(fileName)
                .map(MediaType::toString)
                .orElse(MediaType.APPLICATION_OCTET_STREAM_VALUE);
    }

    private NodeDto createRoot(UUID ownerId) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.NODE_NOT_FOUND, "Пользователь не найден"));

        Node root = new Node(owner, null, ROOT_NAME, NodeType.FOLDER);
        try {
            root = nodeRepository.saveAndFlush(root);
        } catch (DataIntegrityViolationException exception) {
            // Защита от гонки потоков, если корень уже был создан
            root = nodeRepository.findByOwnerIdAndParentIsNull(ownerId).orElseThrow();
        }
        return toDto(root);
    }

    private NodeDto toDto(Node node) {
        return new NodeDto(
                node.getId(),
                node.parentId(),
                node.getName(),
                node.getType(),
                node.getSizeBytes(),
                node.getMimeType(),
                node.getCreatedAt(),
                node.getUpdatedAt()
        );
    }
}
