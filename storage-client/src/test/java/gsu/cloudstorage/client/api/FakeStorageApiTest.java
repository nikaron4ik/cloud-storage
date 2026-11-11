package gsu.cloudstorage.client.api;

import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.api.dto.NodeDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FakeStorageApiTest {

    private static final int SIZE = 3 * 1024 * 1024 + 123; // 3 МБ с хвостом — не кратно блоку

    @TempDir
    Path tempDir;

    @Test
    void uploadedFileAppearsInFolderWithCorrectSizeAndFullProgress() throws Exception {
        FakeStorageApi api = new FakeStorageApi();
        UUID rootId = api.getRoot().id();
        Path file = Files.write(tempDir.resolve("data.bin"), new byte[SIZE]);
        AtomicLong lastProgress = new AtomicLong();

        NodeDto uploaded = api.uploadFile(rootId, "data.bin", file, lastProgress::set);

        assertThat(uploaded.sizeBytes()).isEqualTo(SIZE);
        assertThat(lastProgress.get()).isEqualTo(SIZE);
        assertThat(api.getChildren(rootId, 0, 100).items())
                .extracting(NodeDto::name).contains("data.bin");
    }

    @Test
    void duplicateNameIsRejected() throws Exception {
        FakeStorageApi api = new FakeStorageApi();
        UUID rootId = api.getRoot().id();
        Path file = Files.write(tempDir.resolve("same.txt"), new byte[10]);
        api.uploadFile(rootId, "same.txt", file, null);

        assertThatThrownBy(() -> api.uploadFile(rootId, "same.txt", file, null))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NODE_NAME_CONFLICT));
    }

    @Test
    void downloadReturnsExactlyFileSizeBytes() throws Exception {
        FakeStorageApi api = new FakeStorageApi();
        UUID rootId = api.getRoot().id();
        Path file = Files.write(tempDir.resolve("down.bin"), new byte[SIZE]);
        NodeDto uploaded = api.uploadFile(rootId, "down.bin", file, null);

        try (InputStream in = api.downloadFile(uploaded.id())) {
            assertThat(in.readAllBytes()).hasSize(SIZE);
        }
    }
}