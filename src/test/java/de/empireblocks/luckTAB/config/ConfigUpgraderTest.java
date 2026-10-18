package de.empireblocks.luckTAB.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// The upgrader writes to a file someone tuned by hand, so these tests care as much about what it
// leaves alone as about what it adds. The old configs under old-configs/ are the files that
// shipped with those releases, line endings included.
class ConfigUpgraderTest {

    private static String resource(String name) throws IOException {
        try (InputStream in = ConfigUpgraderTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String shipped() throws IOException {
        return resource("config.yml");
    }

    private static Path write(Path dir, String content) throws IOException {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    private static YamlConfiguration parse(String yaml) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        return config;
    }

    @Test
    void everyBundledBlockIsKnown() throws IOException {
        // A block missing from KNOWN_BLOCKS would never reach an existing server, while the
        // version marker still moves on and the upgrader then stays quiet for good.
        List<String> unknown = new ArrayList<>(ConfigUpgrader.topLevelBlocks(shipped()).keySet());
        unknown.removeAll(ConfigUpgrader.KNOWN_BLOCKS);
        unknown.remove(ConfigUpgrader.VERSION_KEY);
        assertEquals(List.of(), unknown);
    }

    @Test
    void bundledFileCarriesTheCurrentVersion() throws IOException {
        assertEquals(ConfigUpgrader.CURRENT_VERSION, ConfigUpgrader.readVersion(shipped()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.2", "2.4", "2.7"})
    void oldReleaseConfigIsCompletedAndKeepsItsValues(String release, @TempDir Path dir) throws Exception {
        String old = resource("old-configs/" + release + ".yml");
        Path file = write(dir, old);

        ConfigUpgrader.Result result = ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);
        assertNull(result.failure());
        assertTrue(result.added().contains("bedrock"), result.added().toString());

        String upgraded = Files.readString(file, StandardCharsets.UTF_8);
        YamlConfiguration before = parse(old);
        YamlConfiguration after = parse(upgraded);

        // Every value the old file had is still there, unchanged.
        for (String key : before.getKeys(true)) {
            if (!before.isConfigurationSection(key)) {
                assertEquals(before.get(key), after.get(key), key);
            }
        }
        // And everything the bundled file has is now present.
        YamlConfiguration bundled = parse(shipped());
        for (String key : bundled.getKeys(false)) {
            assertTrue(after.contains(key), key);
        }
        assertEquals(ConfigUpgrader.CURRENT_VERSION, after.getInt(ConfigUpgrader.VERSION_KEY));
        assertTrue(Files.exists(dir.resolve("config.yml.bak")));
    }

    @Test
    void crlfFileKeepsItsLineEndings(@TempDir Path dir) throws Exception {
        Path file = write(dir, resource("old-configs/2.4.yml"));
        ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);

        String upgraded = Files.readString(file, StandardCharsets.UTF_8);
        assertFalse(upgraded.replace("\r\n", "").contains("\n"), "a bare LF slipped into a CRLF file");
        // 2.4 had no toggle options in its scoreboard block, so the merge must have found it.
        assertTrue(parse(upgraded).contains("scoreboard.toggle-enabled"));
    }

    @Test
    void upgradeIsIdempotent(@TempDir Path dir) throws Exception {
        Path file = write(dir, resource("old-configs/2.7.yml"));
        ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);
        String once = Files.readString(file, StandardCharsets.UTF_8);

        ConfigUpgrader.Result second = ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);
        assertFalse(second.changedAnything());
        assertEquals(once, Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void currentFileIsNotTouched(@TempDir Path dir) throws Exception {
        Path file = write(dir, shipped());
        ConfigUpgrader.Result result = ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);
        assertFalse(result.changedAnything());
        assertFalse(Files.exists(dir.resolve("config.yml.bak")));
    }

    @Test
    void ownPingStepsAndAnimationsGetNoExamplesAdded(@TempDir Path dir) throws Exception {
        String own = """
                config-version: 1
                ping-icons:
                  80: "&a+"
                  200: "&c-"
                animations:
                  mine:
                    interval: 20
                    frames:
                      - "a"
                """;
        Path file = write(dir, own);
        ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);

        YamlConfiguration after = parse(Files.readString(file, StandardCharsets.UTF_8));
        assertEquals(Set.of("80", "200"), after.getConfigurationSection("ping-icons").getKeys(false));
        assertEquals(Set.of("mine"), after.getConfigurationSection("animations").getKeys(false));
    }

    @Test
    void optionsWithADifferentFallbackAreNotAdded(@TempDir Path dir) throws Exception {
        Path file = write(dir, resource("old-configs/2.4.yml"));
        ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);

        YamlConfiguration after = parse(Files.readString(file, StandardCharsets.UTF_8));
        // 2.4 showed no ping behind the name and had no /sidebar command; an upgrade keeps it so.
        assertFalse(after.contains("tab-list.name-suffix"));
        assertFalse(after.contains("scoreboard.toggle-command"));
        assertFalse(after.contains("scoreboard.toggle-aliases"));
    }

    @Test
    void missingChildFollowsTheFilesIndentation(@TempDir Path dir) throws Exception {
        String own = """
                config-version: 1
                bedrock:
                    enabled: false
                """;
        Path file = write(dir, own);
        ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);

        YamlConfiguration after = parse(Files.readString(file, StandardCharsets.UTF_8));
        assertFalse(after.getBoolean("bedrock.enabled"));
        assertEquals(20, after.getInt("bedrock.update-interval"));
    }

    @Test
    void trailingCommentOnTheKeyLineStillMerges(@TempDir Path dir) throws Exception {
        String own = """
                config-version: 1
                bedrock:   # tuned for our Geyser proxy
                  enabled: true
                """;
        Path file = write(dir, own);
        ConfigUpgrader.upgrade(file, shipped(), ConfigUpgrader.CURRENT_VERSION);

        String upgraded = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(upgraded.contains("# tuned for our Geyser proxy"));
        assertTrue(parse(upgraded).contains("bedrock.animations"));
    }

    @Test
    void commentedOutKeyCountsAsMissing() {
        assertFalse(ConfigUpgrader.declaresKey("# bedrock:\n#   enabled: true\n", "bedrock"));
        assertTrue(ConfigUpgrader.declaresKey("bedrock:\n  enabled: true\n", "bedrock"));
    }

    @Test
    void versionMarkerIsIntroducedWhenAbsent() {
        String result = ConfigUpgrader.setVersion("afk:\n  enabled: true\n", 2, "\n");
        assertEquals(2, ConfigUpgrader.readVersion(result));
        assertTrue(result.startsWith("config-version: 2\n"));
    }

    @Test
    void missingFileIsLeftAlone(@TempDir Path dir) throws Exception {
        ConfigUpgrader.Result result = ConfigUpgrader.upgrade(dir.resolve("config.yml"), shipped(),
                ConfigUpgrader.CURRENT_VERSION);
        assertFalse(result.changedAnything());
        assertFalse(Files.exists(dir.resolve("config.yml")));
    }
}
