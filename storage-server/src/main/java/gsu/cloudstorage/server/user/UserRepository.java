package gsu.cloudstorage.server.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);

    /** Безусловное изменение занятого места. Используется при удалении */
    @Modifying
    @Query("""
        UPDATE User u
        SET u.usedBytes = u.usedBytes + :delta
        WHERE u.id = :userId
    """)
    void updateUsedBytes(@Param("userId") UUID userId,
                         @Param("delta") long delta);

    /**
     * Увеличение занятого места, если оно не превысит квоту.
     *
     * @return 1 - место зарезервировано, 0 - квоты не хватает
     */
    @Modifying
    @Query("""
        UPDATE User u
        SET u.usedBytes = u.usedBytes + :delta
        WHERE u.id = :userId AND u.usedBytes + :delta <= u.quotaBytes
    """)
    int addUsedBytesWithinQuota(@Param("userId") UUID userId,
                                @Param("delta") long delta);
}
