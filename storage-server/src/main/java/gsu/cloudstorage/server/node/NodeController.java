package gsu.cloudstorage.server.node;

import gsu.cloudstorage.api.ApiPaths;
import gsu.cloudstorage.api.dto.*;
import gsu.cloudstorage.server.common.LengthRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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

    @PostMapping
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

    /**
     * Потоковая загрузка файла
     */
    @PutMapping("/{folderId}/files")
    @ResponseStatus(HttpStatus.CREATED)
    public NodeDto uploadFile(@PathVariable UUID folderId,
                              @RequestParam("name") String name,
                              HttpServletRequest request,
                              @AuthenticationPrincipal UUID userId) throws IOException {
        long contentLength = request.getContentLengthLong();
        if (contentLength <= 0) {
            throw new LengthRequiredException("Требуется заголовок Content-Length больше 0");
        }

        return nodeService.uploadFile(
                userId,
                folderId,
                name,
                request.getInputStream(),
                contentLength,
                request.getContentType()
        );
    }

    /**
     * Потоковое скачивание файла
     */
    @GetMapping("/{id}/content")
    public ResponseEntity<StreamingResponseBody> downloadFile(@PathVariable UUID id,
                                                              @AuthenticationPrincipal UUID userId) {
        DownloadFileResult result = nodeService.download(id, userId);

        StreamingResponseBody responseBody = outputStream -> {
            try (InputStream in = result.stream()) {
                in.transferTo(outputStream);
            }

        };

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(result.name(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(result.mimeType()))
                .contentLength(result.sizeBytes())
                .body(responseBody);
    }
}
