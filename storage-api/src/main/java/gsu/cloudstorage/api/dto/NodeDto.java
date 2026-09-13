package gsu.cloudstorage.api.dto;

import java.time.Instant;
import java.util.UUID;

public record NodeDto(UUID id, UUID parentId, String name, NodeType type,
                      long sizeBytes, String mimeType, Instant createdAt, Instant updatedAt) { }
