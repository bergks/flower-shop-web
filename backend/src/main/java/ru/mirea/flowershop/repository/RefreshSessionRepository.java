package ru.mirea.flowershop.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ru.mirea.flowershop.domain.RefreshSession;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface RefreshSessionRepository extends JpaRepository<RefreshSession, UUID> {
    @Query("select s.user.id from RefreshSession s where s.tokenHash = :hash")
    Optional<UUID> findOwnerByTokenHash(String hash);

    Optional<RefreshSession> findByTokenHash(String tokenHash);

    Optional<RefreshSession> findByIdAndUserIdAndRevokedAtIsNullAndExpiresAtAfter(
            UUID id, UUID userId, OffsetDateTime now);

    @Modifying
    @Query("update RefreshSession s set s.revokedAt = :now where s.user.id = :userId and s.revokedAt is null")
    int revokeAll(UUID userId, OffsetDateTime now);
}
