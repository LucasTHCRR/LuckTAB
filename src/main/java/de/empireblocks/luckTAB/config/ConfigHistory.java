package de.empireblocks.luckTAB.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.logging.Logger;

import de.empireblocks.updaterapi.config.VersionedUpgrader;

// Bringt eine bestehende config.yml auf den Stand der aktuellen Version, mit dem VersionedUpgrader
// aus der updater-api. Er braucht die ausgelieferte Datei jeder Version.
public final class ConfigHistory {

    // Vor 2.8 gab es keinen Marker, deshalb stehen 2.2 bis 2.7 unter negativen Nummern und 1.
    // 2 ist die Datei aus 2.8, 3 die aus 2.9, 4 die aktuelle. Nur die Reihenfolge zaehlt.
    private static final Map<Integer, String> HISTORY = Map.of(
            -2, "config-history/2.2.yml",
            -1, "config-history/2.4.yml",
            1, "config-history/2.7.yml",
            2, "config-history/2.8.yml",
            3, "config-history/2.9.yml",
            4, "config.yml");

    private ConfigHistory() {}

    public static Map<Integer, String> shipped(Function<String, InputStream> resources) throws IOException {
        Map<Integer, String> shipped = new TreeMap<>();
        for (Map.Entry<Integer, String> entry : HISTORY.entrySet()) {
            try (InputStream in = resources.apply(entry.getValue())) {
                if (in == null) {
                    throw new IOException("missing resource " + entry.getValue());
                }
                shipped.put(entry.getKey(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return shipped;
    }

    // 2.8 und 2.9 schrieben "config-version", die updater-api liest "version"
    static void renameOldMarker(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (!text.contains("config-version:") || text.matches("(?s).*(^|\\n)version:.*")) {
            return;
        }
        Files.writeString(file, text.replaceFirst("(^|\\n)config-version:", "$1version:"), StandardCharsets.UTF_8);
    }

    public static void upgrade(Path file, Function<String, InputStream> resources, Logger logger) {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            renameOldMarker(file);
            VersionedUpgrader.Result result = VersionedUpgrader.upgrade(file, shipped(resources));
            if (result.failure() != null) {
                logger.warning("config.yml could not be updated automatically (" + result.failure()
                        + "). Your file is unchanged.");
            } else if (!result.added().isEmpty()) {
                logger.info("Added " + result.added().size() + " new option(s) to config.yml: "
                        + String.join(", ", result.added()) + ". Your previous file is kept as config.yml.bak.");
            } else if (result.fromVersion() < result.toVersion()) {
                logger.info("config.yml was already complete, its version marker is now up to date.");
            }
        } catch (IOException e) {
            logger.warning("config.yml could not be updated automatically (" + e.getMessage()
                    + "). Your file is unchanged.");
        }
    }
}
