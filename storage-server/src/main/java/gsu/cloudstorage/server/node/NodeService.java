package gsu.cloudstorage.server.node;

import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.server.common.ConflictException;
import gsu.cloudstorage.server.common.NotFoundException;
import gsu.cloudstorage.server.common.UnprocessableException;
import gsu.cloudstorage.server.user.User;
import gsu.cloudstorage.server.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class NodeService {

    private static final String ROOT_NAME = "root";

    private final NodeRepository nodeRepository;
    private final UserRepository userRepository;

    public NodeService(NodeRepository nodeRepository, UserRepository userRepository) {
        this.nodeRepository = nodeRepository;
        this.userRepository = userRepository;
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

        Pageable pageable = PageRequest.of(page, size,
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
        folder = nodeRepository.save(folder);

        return toDto(folder);
    }

    @Transactional
    public NodeDto update(UUID id, UUID ownerId, UpdateNodeRequest request) {
        Node node = findNodeOrThrow(id, ownerId);

        if (node.getParent() == null) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, "Нельзя изменять или перемещать корневой каталок");
        }

        Node targetParent = node.getParent();
        String targetName = node.getName();

        if (request.parentId() != null && !request.parentId().equals(node.getParent())) {
            targetParent = findNodeOrThrow(request.parentId(), ownerId);

            if (!targetParent.isFolder()) {
                throw new ConflictException(ErrorCode.NODE_NOT_A_FOLDER, "Целевой узел не является папкой");
            }

            if (nodeRepository.isDescendantOrSelf(node.getId(), targetParent.getId(), ownerId)) {
                throw new ConflictException(ErrorCode.NODE_CYCLE, "Нельзя переместить узел в самого себе или в потомка");
            }
        }

        if (request.name() != null && !request.name().isBlank()) {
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
        node = nodeRepository.save(node);

        return toDto(node);
    }

    @Transactional
    public void delete(UUID id, UUID ownerId) {
        Node node = findNodeOrThrow(id, ownerId);

        if (node.getParent() == null) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, "Нельзя удалить корневую папку");
        }

        List<UUID> subtreeIds = nodeRepository.findSubtreeIds(id, ownerId);
        if (nodeRepository.containsFiles(subtreeIds)) {
            throw new ConflictException(ErrorCode.NODE_NAME_CONFLICT, "В данный момент нельзя удалять папки, содержащие файлы");
        }

        nodeRepository.delete(node);
    }


    private Node findNodeOrThrow(UUID id, UUID ownerId) {
        return nodeRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.NODE_NOT_FOUND, "Узел не найден"));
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
