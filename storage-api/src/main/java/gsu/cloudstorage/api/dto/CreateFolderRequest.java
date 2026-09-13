package gsu.cloudstorage.api.dto;

import java.util.UUID;

public record CreateFolderRequest(UUID parentId, String name) { }
