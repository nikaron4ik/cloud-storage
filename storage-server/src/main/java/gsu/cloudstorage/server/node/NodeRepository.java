package gsu.cloudstorage.server.node;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NodeRepository extends JpaRepository<Node, UUID> {

    /** Найти корневую папку пользователя (у корня parent_id IS NULL). */
    Optional<Node> findByOwnerIdAndParentIsNull(UUID ownerId);

    /** Безопасный поиск узла конкретного пользователя */
    Optional<Node> findByIdAndOwnerId(UUID id, UUID ownerId);

    /** Проверка существования элемента с именем в папке */
    boolean existsByOwnerIdAndParentIdAndName(UUID ownerId, UUID parentId, String name);

    /** Проверка существования корня с таким именем */
    boolean existsByOwnerIdAndParentIsNullAndName(UUID ownerId, String name);

    /** Постраничная выборка дочерних узлов в папке */
    Page<Node> findByOwnerIdAndParentId(UUID ownerId, UUID parentId, Pageable pageable);

    /** Получение всех узлов по списку ID */
    List<Node> findAllByIdInAndOwnerId(List<UUID> ids, UUID ownerId);

    /**
     * Построение цепочки предков от корня до родительского узла.
     * Рекурсивный CTE поднимается от nodeId вверх к корню, а ORDER BY depth DESC
     * упорядочивает результат сверху вниз (Root -> Subfolder1 -> ... -> Parent).
     * Сам nodeId исключается через WHERE id != :nodeId.
     */
    @Query(value = """
          WITH RECURSIVE path_tree AS (
                SELECT id, owner_id, parent_id, name, type, size_bytes, mime_type, created_at, updated_at, 1 AS depth
                FROM nodes
                WHERE id = :nodeId AND owner_id = :ownerId
                UNION ALL
                SELECT p.id, p.owner_id, p.parent_id, p.name, p.type, p.size_bytes, p.mime_type, p.created_at, p.updated_at, pt.depth + 1
                FROM nodes p
                JOIN path_tree pt ON p.id = pt.parent_id
          )
          SELECT id, owner_id, parent_id, name, type, size_bytes, mime_type, created_at, updated_at
          FROM path_tree
          WHERE id != :nodeId
          ORDER BY depth DESC
          """, nativeQuery = true)
    List<Node> findPathToNode(@Param("nodeId") UUID nodeId, @Param("ownerId") UUID ownerId);

    /**
     * Возвращает id всех узлов в поддереве (включая саму целевую папку).
     * Обход идёт сверху вниз от rootId к листьям.
     */
    @Query(value = """
        WITH RECURSIVE subtree AS (
                SELECT id
                FROM nodes
                WHERE id = :rootId AND owner_id = :ownerId
                UNION ALL 
                SELECT n.id
                FROM nodes n
                JOIN subtree s ON n.parent_id = s.id
        )
        SELECT id FROM subtree
        """, nativeQuery = true)
    List<UUID> findSubtreeIds(@Param("rootId") UUID rootId, @Param("ownerId") UUID ownerId);

    /**
     * Проверка на циклы (является targetFolderId узлом nodeId или его потомком)
     * Запрос поднимается от targetFolderId вверх к корню, и если
     * на пути встречается nodeId - возвращается true
     */
    @Query(value = """
        WITH RECURSIVE ancestors AS (
                SELECT id, parent_id
                FROM nodes
                WHERE id = :targetFolderId AND owner_id = :ownerId
                UNION ALL
                SELECT n.id, n.parent_id
                FROM nodes n
                JOIN ancestors a ON n.id = a.parent_id
        )
        SELECT EXISTS (
                SELECT 1 FROM ancestors WHERE id = :nodeId
        )
        """, nativeQuery = true)
    boolean isDescendantOrSelf(@Param("nodeId") UUID nodeId,
                               @Param("targetFolderId") UUID targetFolderId,
                               @Param("ownerId") UUID ownerId);

    /** Проверка, есть ли хоть один файл внутри указанного списка узлов. */
    @Query("SELECT count(n) > 0 FROM Node n WHERE n.id IN :nodeIds AND n.type = gsu.cloudstorage.api.dto.NodeType.FILE")
    boolean containsFiles(@Param("nodeIds") List<UUID> nodeIds);
}
