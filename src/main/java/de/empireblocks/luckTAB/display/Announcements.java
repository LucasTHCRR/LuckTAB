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

package de.empireblocks.luckTAB.display;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

// Sidebars auf Zeit: eine fuer alle (/lucktab announce) und eine pro Spieler (API).
// Laeuft die Zeit ab, waehlt die Sidebar wieder das normale Design.
public final class Announcements {

    private static final String DEFAULT_TITLE = "&6&lAnnouncement";
    private static final List<String> DEFAULT_LINES = List.of("", "%announcement%", "", "&8%announce_seconds%s");

    private record Shown(String title, List<String> lines, long endsAt) {

        boolean over() {
            return System.nanoTime() - endsAt >= 0;
        }

        long secondsLeft() {
            return Math.max(1L, (endsAt - System.nanoTime() + 999_999_999L) / 1_000_000_000L);
        }
    }

    private final Plugin plugin;
    private final Map<UUID, Shown> personal = new ConcurrentHashMap<>();
    private volatile Shown everyone;

    public Announcements(Plugin plugin) {
        this.plugin = plugin;
    }

    public void announce(List<String> message, int seconds) {
        ConfigurationSection config = plugin.getConfig().getConfigurationSection("scoreboard.announce");
        String title = config == null ? DEFAULT_TITLE : config.getString("title", DEFAULT_TITLE);
        List<String> layout = config == null || !config.isList("lines") ? DEFAULT_LINES : config.getStringList("lines");

        List<String> lines = new ArrayList<>();
        for (String line : layout) {
            if (line.contains("%announcement%")) {
                for (String part : message) {
                    lines.add(line.replace("%announcement%", part));
                }
            } else {
                lines.add(line);
            }
        }
        everyone = shown(title, lines, seconds);
    }

    public boolean stop() {
        Shown before = everyone;
        everyone = null;
        return before != null && !before.over();
    }

    public void show(UUID player, String title, List<String> lines, int seconds) {
        personal.put(player, shown(title, lines, seconds));
    }

    public void clear(UUID player) {
        personal.remove(player);
    }

    // null, wenn gerade nichts angesagt ist
    ConfigurationSection view(Player player) {
        Shown shown = everyone;
        if (shown != null && shown.over()) {
            everyone = null;
            shown = null;
        }
        if (shown == null) {
            shown = personal.get(player.getUniqueId());
            if (shown != null && shown.over()) {
                personal.remove(player.getUniqueId(), shown);
                shown = null;
            }
        }
        if (shown == null) {
            return null;
        }

        String left = String.valueOf(shown.secondsLeft());
        List<String> lines = new ArrayList<>();
        for (String line : shown.lines()) {
            lines.add(line.replace("%announce_seconds%", left));
        }
        MemoryConfiguration view = new MemoryConfiguration();
        view.set("title", shown.title().replace("%announce_seconds%", left));
        view.set("lines", lines);
        return view;
    }

    private static Shown shown(String title, List<String> lines, int seconds) {
        return new Shown(title, List.copyOf(lines), System.nanoTime() + Math.max(1, seconds) * 1_000_000_000L);
    }
}
