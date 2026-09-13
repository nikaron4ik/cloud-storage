package gsu.cloudstorage.api.dto;

import java.util.UUID;

public record UserDto(UUID id, String email, String displayName, long quotaBytes, long usedBytes) { }
