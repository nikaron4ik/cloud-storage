package gsu.cloudstorage.api.dto;

import java.util.UUID;

public record UpdateNodeRequest(String name, UUID parentId) { }
