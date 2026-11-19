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
    @ValueSource(strings = {"2.2", "2.4", "2.7", "2.8", "2.9"})
    void oldReleaseConfigIsCompletedAndKeepsItsValues(String release, @TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        String old = new String(resource("config-history/" + release + ".yml").readAllBytes(), StandardCharsets.UTF_8);
        Files.writeString(file, old);
        YamlConfiguration before = load(file);

        ConfigHistory.upgrade(file, ConfigHistoryTest::resource, Logger.getAnonymousLogger());

        YamlConfiguration after = load(file);
        assertEquals(4, after.getInt("version"));
        assertTrue(after.contains("auto-update"), "auto-update added");
        assertFalse(after.getBoolean("auto-update"));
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
        assertTrue(Files.readString(file).contains("\nversion: 4"));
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
}
