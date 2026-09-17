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

package de.empireblocks.luckTAB.text;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.scoreboard.Objective;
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

    // The red numbers on the right of the sidebar. Blank hides them, a fixed format replaces them
    // with text of your own; both need the number format API of Paper 1.20.4 and newer.
    public static void hideNumbers(Objective objective) {
        objective.numberFormat(NumberFormat.blank());
    }

    public static void fixedNumber(Score score, String legacy) {
        score.numberFormat(NumberFormat.fixed(component(legacy)));
    }

    public static void blankNumber(Score score) {
        score.numberFormat(NumberFormat.blank());
    }

    // The name part of a chat line, carrying the hover card and the click action.
    public static Component interactive(String legacy, String hoverLegacy, String clickAction, String clickValue) {
        Component component = component(legacy);
        if (hoverLegacy != null && !hoverLegacy.isEmpty()) {
            component = component.hoverEvent(HoverEvent.showText(component(hoverLegacy)));
        }
        if (clickValue == null || clickValue.isEmpty()) {
            return component;
        }
        return component.clickEvent(clickEvent(clickAction, clickValue));
    }

    private static ClickEvent clickEvent(String action, String value) {
        return switch (action == null ? "suggest_command" : action.toLowerCase(java.util.Locale.ROOT)) {
            case "run_command" -> ClickEvent.runCommand(value);
            case "open_url" -> ClickEvent.openUrl(value);
            case "copy_to_clipboard" -> ClickEvent.copyToClipboard(value);
            default -> ClickEvent.suggestCommand(value);
        };
    }

    public static Component join(Component left, Component right) {
        return left.append(right);
    }

    public static String plain(Component component) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(component);
    }
}
