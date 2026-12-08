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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConfigHistoryTest {

    private static InputStream resource(String name) {
        return ConfigHistoryTest.class.getClassLoader().getResourceAsStream(name);
    }

    private static YamlConfiguration load(Path file) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        return yaml;
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.2", "2.4", "2.7", "2.8", "2.9", "3.0"})
    void oldReleaseConfigIsCompletedAndKeepsItsValues(String release, @TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        String old = new String(resource("config-history/" + release + ".yml").readAllBytes(), StandardCharsets.UTF_8);
        Files.writeString(file, old);
        YamlConfiguration before = load(file);

        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());

        YamlConfiguration after = load(file);
        assertEquals(5, after.getInt("version"));
        assertTrue(after.contains("auto-update"), "auto-update added");
        assertFalse(after.getBoolean("auto-update"));
        assertEquals(20, after.getInt("ping-refresh-seconds"));
        assertTrue(after.isSet("tab-list.sort-by"), "sort options added");
        assertTrue(after.isList("scoreboard.announce.lines"), "announce block added");
        assertTrue(after.contains("icons"), "icons block added");
        assertTrue(after.contains("bedrock"), "bedrock block added");
        assertEquals(before.getString("prefix-source"), after.getString("prefix-source", before.getString("prefix-source")));
        assertEquals(before.getStringList("prefixes"), after.getStringList("prefixes"));
        assertTrue(Files.exists(dir.resolve("config.yml.bak")));
    }

    @Test
    void ownPingStepsAndAnimationsGetNoExamplesAdded(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        String old = new String(resource("config-history/2.7.yml").readAllBytes(), StandardCharsets.UTF_8)
                .replace("\n  50:", "\n  55:");
        Files.writeString(file, old);
        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());
        assertTrue(load(file).contains("ping-icons.55"));
        assertFalse(load(file).contains("ping-icons.50"));
    }

    @Test
    void oldMarkerIsRenamedAndNothingElseChanges(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        String current = new String(resource("config-history/2.9.yml").readAllBytes(), StandardCharsets.UTF_8)
                .replace("\nversion: 3", "\nconfig-version: 3");
        Files.writeString(file, current);
        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());
        assertTrue(Files.readString(file).contains("\nversion: 5"));
        assertTrue(Files.readString(file).contains("auto-update: false"));
    }

    @Test
    void upgradeIsIdempotent(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, new String(resource("config-history/2.7.yml").readAllBytes(), StandardCharsets.UTF_8));
        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());
        String once = Files.readString(file);
        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());
        assertEquals(once, Files.readString(file));
    }

    @Test
    void flatListsDoNotMakeKeysAppearTwice(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        String old = new String(resource("config-history/2.9.yml").readAllBytes(), StandardCharsets.UTF_8);
        // so speichert der Server die Datei nach /lucktab setprefix
        Files.writeString(file, old.replaceAll("(?m)^  - ", "- ").replace("\nprefixes:\n- ", "\nprefixes:\n- ")
                + "\nauto-update: true\n");
        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());
        assertEquals(1, Files.readString(file).split("(?m)^auto-update:", -1).length - 1);
    }
}
