package gsu.cloudstorage.client.session;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ClientConfigTest {

    @TempDir
    Path tempDir;

    @Test
    void savedUrlSurvivesRestart() {
        Path file = tempDir.resolve("config.properties");
        new ClientConfig(file).setServerUrl("http://100.64.0.5:8080/");

        ClientConfig reloaded = new ClientConfig(file);

        assertThat(reloaded.getServerUrl()).isEqualTo("http://100.64.0.5:8080");
    }

    @Test
    void validateAcceptsServerAddresses() {
        assertThat(ClientConfig.validate("http://localhost:8080")).isNull();
        assertThat(ClientConfig.validate("https://storage.example.com")).isNull();
        assertThat(ClientConfig.validate(" http://100.64.0.5:8080/ ")).isNull();
    }

    @Test
    void validateRejectsBadAddresses() {
        assertThat(ClientConfig.validate("")).isNotNull();
        assertThat(ClientConfig.validate("localhost:8080")).isNotNull();
        assertThat(ClientConfig.validate("ftp://host")).isNotNull();
        assertThat(ClientConfig.validate("http://host:8080/api/v1")).isNotNull();
    }
}