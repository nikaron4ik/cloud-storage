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

    @Modifying
    @Query("""
        UPDATE User u
        SET u.usedBytes = u.usedBytes + :delta
        WHERE u.id = :userId
    """)
    void updateUsedBytes(@Param("userId") UUID userId,
                         @Param("delta") long delta);
}
