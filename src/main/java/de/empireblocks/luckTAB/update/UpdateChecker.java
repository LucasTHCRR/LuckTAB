/*
 * LuckTAB - LuckPerms-based tablist and sidebar plugin
 * Copyright (C) 2026  LucasTHCR
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package de.empireblocks.luckTAB.update;

import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class UpdateChecker {

    public static final String PROJECT_URL = "https://modrinth.com/project/MzWKBKRk";

    private static final String API_URL = "https://api.modrinth.com/v2/project/MzWKBKRk/version";
    private static final int TIMEOUT_MILLIS = 5000;
    private static final Pattern NUMBERS = Pattern.compile("^\\D*(\\d+(?:\\.\\d+)*)");

    private final String currentVersion;
    private final Logger logger;

    private volatile String availableVersion;

    public UpdateChecker(String currentVersion, Logger logger) {
        this.currentVersion = currentVersion;
        this.logger = logger;
    }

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

            try (InputStreamReader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                JsonArray versions = JsonParser.parseReader(reader).getAsJsonArray();
                report(newest(versions));
            }
        } catch (Exception exception) {
            logger.info("Could not check for updates: " + exception.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // The highest version this build should be offered. The list used to be taken at its first
    // entry and compared by string, so a server running a newer build was told to "update" to an
    // older one, and every release server was sent the latest beta.
    String newest(JsonArray versions) {
        Set<String> accepted = acceptedTypes(currentVersion);
        String best = null;
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            String type = version.has("version_type") ? version.get("version_type").getAsString() : "release";
            if (!accepted.contains(type.toLowerCase(Locale.ROOT)) || !version.has("version_number")) {
                continue;
            }
            String number = version.get("version_number").getAsString();
            if (best == null || compare(number, best) > 0) {
                best = number;
            }
        }
        return best;
    }

    // A release build is only offered releases. Whoever runs a beta wants betas and releases, and
    // an alpha everything.
    static Set<String> acceptedTypes(String version) {
        String upper = version.toUpperCase(Locale.ROOT);
        if (upper.contains("ALPHA")) {
            return Set.of("release", "beta", "alpha");
        }
        if (upper.contains("BETA")) {
            return Set.of("release", "beta");
        }
        return Set.of("release");
    }

    // Compares the leading numbers only: 2.10 is newer than 2.9, and 2.7.1 newer than 2.7. The
    // suffix carries no order, so 2.8-BETA and 2.8-RELEASE count as the same version - which is
    // why a release after a beta always moves the number up.
    static int compare(String left, String right) {
        List<Integer> a = numbers(left);
        List<Integer> b = numbers(right);
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int x = i < a.size() ? a.get(i) : 0;
            int y = i < b.size() ? b.get(i) : 0;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return 0;
    }

    private static List<Integer> numbers(String version) {
        List<Integer> parts = new ArrayList<>();
        Matcher matcher = NUMBERS.matcher(version);
        if (matcher.find()) {
            for (String part : matcher.group(1).split("\\.")) {
                try {
                    parts.add(Integer.parseInt(part));
                } catch (NumberFormatException exception) {
                    parts.add(0);
                }
            }
        }
        return parts;
    }

    private void report(String latest) {
        if (latest == null || compare(latest, currentVersion) <= 0) {
            logger.info("Running version " + currentVersion + " - up to date!");
            return;
        }
        availableVersion = latest;
        logger.warning("New version available: " + latest);
        logger.warning("Download: " + PROJECT_URL);
    }

    public String availableVersion() {
        return availableVersion;
    }
}
