package de.empireblocks.luckTAB.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.scoreboard.Score;

// The only class that touches Adventure. Loading it on Spigot throws NoClassDefFoundError,
// so every caller has to check the capability flags in LuckTAB first.
public final class PaperText {

    private static final LegacyComponentSerializer SECTION = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private PaperText() {
    }

    public static Component component(String legacy) {
        return legacy == null || legacy.isEmpty() ? Component.empty() : SECTION.deserialize(legacy);
    }

    public static void scoreName(Score score, String legacy) {
        score.customName(component(legacy));
    }
}
