package gsu.cloudstorage.api.dto;

import java.time.Instant;
import java.util.UUID;

public record CreateShareRequest(UUID nodeId, Instant expiresAt, String password) { }
