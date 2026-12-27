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

package de.empireblocks.luckTAB.api;

import java.util.List;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

// Schnittstelle fuer andere Plugins, nutzbar sobald LuckTAB aktiv ist.
public final class LuckTabAPI {

    private LuckTabAPI() {
    }

    private static LuckTAB plugin() {
        LuckTAB plugin = JavaPlugin.getPlugin(LuckTAB.class);
        if (!plugin.isEnabled()) {
            throw new IllegalStateException("LuckTAB is not enabled");
        }
        return plugin;
    }

    // Eigene Sidebar fuer einen Spieler, danach kommt sein normales Design zurueck
    public static void showSidebar(Player player, String title, List<String> lines, int seconds) {
        plugin().announcements().show(player.getUniqueId(), title, lines, seconds);
    }

    public static void clearSidebar(Player player) {
        plugin().announcements().clear(player.getUniqueId());
    }

    // Dasselbe wie /lucktab announce
    public static void announce(List<String> message, int seconds) {
        plugin().announcements().announce(message, seconds);
    }

    public static void stopAnnouncement() {
        plugin().announcements().stop();
    }

    // Eigener Prefix nur fuer diesen Spieler, in Tab, Nametag und Chat. null nimmt ihn wieder weg.
    // Gilt bis zum Verlassen des Servers.
    public static void setPrefix(Player player, String prefix) {
        String[] own = plugin().ranks().overrideOf(player);
        plugin().ranks().override(player, prefix, own[1]);
    }

    public static void setSuffix(Player player, String suffix) {
        String[] own = plugin().ranks().overrideOf(player);
        plugin().ranks().override(player, own[0], suffix);
    }

    // Text fuer %lucktab_line_<id>% in der Config, id aus Buchstaben, Ziffern und _. null leert die Zeile.
    public static void setLine(Player player, String id, String text) {
        if (!id.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid line id: " + id);
        }
        plugin().setCustomLine(player, id, text);
    }

    // Die LuckPerms-Gruppe, nach der LuckTAB den Spieler anzeigt, oder null
    public static String rankGroup(Player player) {
        RankEntry entry = plugin().ranks().cached(player);
        return entry == null ? null : entry.group();
    }

    // Der Prefix wie konfiguriert, mit Farbcodes und Gradient-Tags, oder null
    public static String rankPrefix(Player player) {
        RankEntry entry = plugin().ranks().cached(player);
        return entry == null ? null : entry.prefix();
    }
}
