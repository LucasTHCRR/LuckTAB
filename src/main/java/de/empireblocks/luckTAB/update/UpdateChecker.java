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

import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

import de.empireblocks.updaterapi.UpdaterAPI;
import de.empireblocks.updaterapi.provider.ModrinthProvider;

// Meldet Operatoren beim Beitritt, dass es eine neuere Version gibt. Der Vergleich kommt aus der updater-api.
public final class UpdateChecker {

    public static final String PROJECT_URL = "https://modrinth.com/project/MzWKBKRk";

    private final UpdaterAPI api;
    private final Logger logger;

    private volatile String availableVersion;

    public UpdateChecker(String currentVersion, Logger logger) {
        this.logger = logger;
        String agent = "LucasTHCR/LuckTAB/" + currentVersion + " (https://paperstream.dev)";
        // Ein Release-Build sieht nur Releases, ein Beta-Build auch Betas
        Set<String> types = currentVersion.toUpperCase(Locale.ROOT).endsWith("-RELEASE")
                ? Set.of("release") : Set.of("release", "beta");
        this.api = UpdaterAPI.builder(currentVersion, agent)
                .addProvider(new ModrinthProvider("MzWKBKRk", agent))
                .detectMinecraftVersion()
                .acceptedTypes(types)
                .logger(logger)
                .build();
    }

    public void check() {
        try {
            UpdaterAPI.UpdateCheckResult result = api.checkForUpdates();
            if (result.updateAvailable()) {
                availableVersion = result.best().versionNumber();
                logger.warning("New version available: " + availableVersion);
                logger.warning("Download: " + PROJECT_URL);
            }
        } catch (RuntimeException exception) {
            logger.info("Could not check for updates: " + exception.getMessage());
        }
    }

    public String availableVersion() {
        return availableVersion;
    }
}
