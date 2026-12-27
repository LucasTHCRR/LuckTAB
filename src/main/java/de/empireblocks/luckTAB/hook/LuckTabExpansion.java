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

package de.empireblocks.luckTAB.hook;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.util.Afk;
import de.empireblocks.luckTAB.util.Bedrock;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

// Exposes the LuckTAB values to every other plugin that reads PlaceholderAPI - which is how
// DiscordSRV picks up the ranks and colors for its chat bridge: put %lucktab_prefix% into the
// DiscordSRV message format and the Discord side shows the same rank as the tab list.
public final class LuckTabExpansion extends PlaceholderExpansion {

    private final LuckTAB plugin;

    public LuckTabExpansion(LuckTAB plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() {
        return "lucktab";
    }

    @Override
    public String getAuthor() {
        return "LucasTHCR";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onPlaceholderRequest(Player player, String params) {
        if (params.startsWith("icon_")) {
            String icon = plugin.text().icons().get(params.substring("icon_".length()));
            return icon == null ? null : plugin.text().parse(icon);
        }
        if (params.startsWith("online_")) {
            return String.valueOf(plugin.network().online(params.substring("online_".length())));
        }
        if (params.equals("network_online")) {
            return String.valueOf(plugin.network().active()
                    ? plugin.network().total() : org.bukkit.Bukkit.getOnlinePlayers().size());
        }
        if (player == null) {
            return "";
        }

        if (params.startsWith("line_")) {
            return plugin.text().parse(plugin.customLine(player, params.substring("line_".length())));
        }

        RankEntry entry = plugin.ranks().cachedOrLookup(player);
        boolean plain = params.endsWith("_plain");
        String key = plain ? params.substring(0, params.length() - "_plain".length()) : params;

        String value = value(player, entry, key);
        if (value == null) {
            // null tells PlaceholderAPI that this is not one of ours, so it leaves the text alone.
            return null;
        }
        return plain ? ChatColor.stripColor(plugin.text().parse(value)) : plugin.text().parse(value);
    }

    private String value(Player player, RankEntry entry, String key) {
        float offset = plugin.text().gradientOffset();
        return switch (key) {
            case "prefix", "rank" -> entry == null ? "" : plugin.text().gradient(entry.prefix(), offset);
            case "suffix" -> entry == null ? "" : plugin.text().gradient(entry.suffix(), offset);
            case "color" -> entry == null ? "" : entry.color();
            case "group" -> entry == null ? "default" : entry.group();
            case "rank_display" -> entry == null ? ""
                    : plugin.text().gradient(entry.prefix(), offset) + entry.color()
                            + entry.group() + plugin.text().gradient(entry.suffix(), offset);
            case "badges" -> plugin.ranks().badges(player);
            case "ping_colored" -> plugin.text().pingColorPlaceholder("%lucktab_ping_colored%", player);
            case "tps", "tps_colored", "mspt" -> plugin.text().serverLoadPlaceholders("%lucktab_" + key + "%");
            case "ping_icon" -> plugin.text().pingIcon(plugin.text().ping(player));
            case "afk" -> Afk.isAfk(player) ? plugin.text().afkTag() : "";
            case "bedrock" -> String.valueOf(Bedrock.is(player));
            case "platform" -> Bedrock.is(player) ? "Bedrock" : "Java";
            case "sidebar_hidden" -> String.valueOf(plugin.toggles().hidden(player.getUniqueId()));
            default -> null;
        };
    }
}
