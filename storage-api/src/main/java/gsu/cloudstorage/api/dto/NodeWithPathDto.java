package gsu.cloudstorage.api.dto;

import java.util.List;

public record NodeWithPathDto(NodeDto node, List<NodeDto> path) { }
