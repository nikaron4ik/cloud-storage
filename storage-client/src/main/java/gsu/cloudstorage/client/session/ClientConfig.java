package gsu.cloudstorage.client.session;

public class ClientConfig {
    public static final String DEFAULT_URL = "http://localhost:8080";
    public static final String ENV_VAR_NAME = "CLOUD_SERVER_URL";

    public static String getServerUrl() {
        String envUrl = System.getenv(ENV_VAR_NAME);

        if (envUrl != null && !envUrl.isBlank()) {
            return envUrl;
        }
        return DEFAULT_URL;
    }
}
