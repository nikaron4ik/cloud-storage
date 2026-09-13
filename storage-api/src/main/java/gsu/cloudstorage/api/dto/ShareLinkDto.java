package gsu.cloudstorage.api.dto;

import java.time.Instant;
import java.util.UUID;

public record ShareLinkDto(UUID id, UUID nodeId, String token, Instant expiresAt,
                           boolean passwordProtected, long downloadCount, Instant createdAt) {
}
