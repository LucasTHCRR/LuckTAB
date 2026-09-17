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

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.Animations;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Afk;
import de.empireblocks.luckTAB.util.Vanish;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

@SuppressWarnings("deprecation")
public final class TabListDisplay {

    private static final int DEFAULT_FRAME_INTERVAL = 100;

    private final Plugin plugin;
    private final TextRenderer text;
    private final RankRegistry ranks;

    public TabListDisplay(Plugin plugin, TextRenderer text, RankRegistry ranks) {
        this.plugin = plugin;
        this.text = text;
        this.ranks = ranks;
    }

    public void updateHeaderFooter(Player player) {
        if (Vanish.isVanished(player)) {
            return;
        }

        ConfigurationSection headerFooter = plugin.getConfig().getConfigurationSection("header-footer");
        if (headerFooter == null || !headerFooter.getBoolean("enabled", true)) {
            return;
        }

        ConfigurationSection designs = headerFooter.getConfigurationSection("designs");
        if (designs == null) {
            return;
        }

        ConfigurationSection design = Designs.select(designs, player);
        if (design == null) {
            return;
        }

        int interval = design.getInt("frame-interval", headerFooter.getInt("frame-interval", DEFAULT_FRAME_INTERVAL));
        player.setPlayerListHeaderFooter(
                text.buildMultiline(block(design, "header", interval), player),
                text.buildMultiline(block(design, "footer", interval), player));
    }

    // Either a fixed block of lines, or - when "frames" is present - the block that is due right
    // now. Frames rotate as a whole, so header and footer stay in step with each other.
    private List<String> block(ConfigurationSection design, String key, int interval) {
        List<?> frames = design.getList("frames");
        if (frames == null || frames.isEmpty()) {
            return design.getStringList(key);
        }

        List<List<String>> blocks = new ArrayList<>();
        for (Object frame : frames) {
            blocks.add(linesOf(frame, key));
        }
        return Animations.frameAt(blocks, text.tick(), interval);
    }

    @SuppressWarnings("unchecked")
    private List<String> linesOf(Object frame, String key) {
        if (!(frame instanceof java.util.Map<?, ?> map)) {
            return List.of();
        }
        Object value = map.get(key);
        if (value instanceof List<?> list) {
            return (List<String>) list;
        }
        return value == null ? List.of() : List.of(String.valueOf(value));
    }

    public void updateListName(Player player) {
        if (Vanish.isVanished(player)) {
            player.setPlayerListName(null);
            return;
        }

        RankEntry entry = ranks.cached(player);
        if (entry == null) {
            return;
        }

        float offset = text.gradientOffset();
        String raw = afkTag(player)
                + text.gradient(entry.prefix(), offset)
                + nameColor(player, entry)
                + player.getName()
                + text.gradient(entry.suffix(), offset)
                + suffix(player);

        String name = text.parse(raw);
        if (!name.equals(player.getPlayerListName())) {
            player.setPlayerListName(name);
        }
    }

    private String afkTag(Player player) {
        return isAfk(player) ? text.afkTag() : "";
    }

    // An away player is grayed out instead of keeping their rank color, if that is configured.
    private String nameColor(Player player, RankEntry entry) {
        if (isAfk(player) && plugin.getConfig().getBoolean("afk.gray-name", true)) {
            return plugin.getConfig().getString("afk.gray-color", "&7");
        }
        return entry.colorOrReset();
    }

    private boolean isAfk(Player player) {
        return plugin.getConfig().getBoolean("afk.enabled", true) && Afk.isAfk(player);
    }

    // Free-form text behind the player name, typically the ping.
    private String suffix(Player player) {
        String suffix = plugin.getConfig().getString("tab-list.name-suffix", "");
        return suffix == null || suffix.isEmpty() ? "" : text.renderToString(suffix, player);
    }
}
