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
import java.util.logging.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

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
