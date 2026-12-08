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

package de.empireblocks.luckTAB.config;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Logger;

import de.empireblocks.updaterapi.config.VersionedUpgrader;

// Bringt eine bestehende config.yml auf den Stand der aktuellen Version, mit dem VersionedUpgrader
// aus der updater-api. Er braucht die ausgelieferte Datei jeder Version.
public final class ConfigHistory {

    // Vor 2.8 gab es keinen Marker, deshalb stehen 2.2 bis 2.7 unter negativen Nummern und 1.
    // 2 ist die Datei aus 2.8, 3 die aus 2.9, 4 die aus 3.0, 5 die aktuelle. Nur die Reihenfolge zaehlt.
    private static final Map<Integer, String> HISTORY = Map.of(
            -2, "config-history/2.2.yml",
            -1, "config-history/2.4.yml",
            1, "config-history/2.7.yml",
            2, "config-history/2.8.yml",
            3, "config-history/2.9.yml",
            4, "config-history/3.0.yml",
            5, "config.yml");

    private ConfigHistory() {}

    public static void upgrade(Path file, Function<String, InputStream> resources, Logger logger) {
        // 2.8 und 2.9 schrieben "config-version", die updater-api liest "version"
        VersionedUpgrader.Result result = VersionedUpgrader.upgradeFromResources(file, resources, HISTORY, "config-version");
        VersionedUpgrader.log(result, logger, "config.yml");
    }
}
