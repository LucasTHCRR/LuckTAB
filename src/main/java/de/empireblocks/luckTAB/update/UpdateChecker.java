package de.empireblocks.luckTAB.update;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.logging.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

/** Asks the Modrinth API whether a newer release than the running one exists. */
public final class UpdateChecker {

    public static final String PROJECT_URL = "https://modrinth.com/project/MzWKBKRk";

    private static final String API_URL = "https://api.modrinth.com/v2/project/MzWKBKRk/version";
    private static final int TIMEOUT_MILLIS = 5000;

    private final String currentVersion;
    private final Logger logger;

    private volatile String availableVersion;

    public UpdateChecker(String currentVersion, Logger logger) {
        this.currentVersion = currentVersion;
        this.logger = logger;
    }

    /** Blocking, so it must be called off the main thread. */
    public void check() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(API_URL).toURL().openConnection();
            connection.setRequestMethod("GET");
            connection.setRequestProperty("User-Agent", "LuckTAB/" + currentVersion);
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return;
            }

            try (InputStreamReader reader = new InputStreamReader(connection.getInputStream())) {
                JsonArray versions = JsonParser.parseReader(reader).getAsJsonArray();
                if (versions.isEmpty()) {
                    return;
                }
                report(versions.get(0).getAsJsonObject().get("version_number").getAsString());
            }
        } catch (Exception exception) {
            logger.info("Could not check for updates: " + exception.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void report(String latest) {
        if (latest.equalsIgnoreCase(currentVersion)) {
            logger.info("Running version " + currentVersion + " — up to date!");
            return;
        }
        availableVersion = latest;
        logger.warning("New version available: " + latest);
        logger.warning("Download: " + PROJECT_URL);
    }

    /** The newer version found, or {@code null} if the plugin is up to date. */
    public String availableVersion() {
        return availableVersion;
    }
}
