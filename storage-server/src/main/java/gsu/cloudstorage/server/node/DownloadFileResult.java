package gsu.cloudstorage.server.node;

import java.io.InputStream;

public record DownloadFileResult (
    String name,
    String mimeType,
    long sizeBytes,
    InputStream stream
) {}
