package gsu.cloudstorage.server.node;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping(ApiPaths.V1 + "/nodes")
public class NodeController {

    private final NodeService nodeService;

    public NodeController(NodeService nodeService) {
        this.nodeService = nodeService;
    }

    @GetMapping("/root")
    public NodeDto getRoot(@AuthenticationPrincipal UUID userId) {
        return nodeService.getRoot(userId);
    }

    @GetMapping("/{id}")
    public NodeWithPathDto get(@PathVariable UUID id,
                               @AuthenticationPrincipal UUID userId) {
        return nodeService.get(id, userId);
    }

    @GetMapping("/{id}/children")
    public PageDto<NodeDto> getChildren(@PathVariable UUID id,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int size,
                                        @AuthenticationPrincipal UUID userId) {
        return nodeService.getChildren(id, userId, page, size);
    }

    @PostMapping("/folders")
    @ResponseStatus(HttpStatus.CREATED)
    public NodeDto createFolder(@Valid @RequestBody CreateFolderRequest request,
                                @AuthenticationPrincipal UUID userId) {
        return nodeService.createFolder(userId, request);
    }

    @PatchMapping("/{id}")
    public NodeDto update(@PathVariable UUID id,
                          @Valid @RequestBody UpdateNodeRequest request,
                          @AuthenticationPrincipal UUID userId) {
        return nodeService.update(id, userId, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id,
                       @AuthenticationPrincipal UUID userId) {
        nodeService.delete(id, userId);
    }
}
