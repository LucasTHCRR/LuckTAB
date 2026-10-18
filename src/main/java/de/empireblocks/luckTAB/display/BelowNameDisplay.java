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

import java.util.Map;
import java.util.WeakHashMap;

import de.empireblocks.luckTAB.text.TextRenderer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Scoreboard;

// The second line under a player's name. Minecraft renders this slot as "<number> <objective
// title>", so the number has to come from something numeric - the player's health, or a
// placeholder that resolves to a number. Everything else belongs in the title.
@SuppressWarnings("deprecation")
public final class BelowNameDisplay {

    private static final String OBJECTIVE_NAME = "lucktab_below";
    private static final String TYPE_HEALTH = "health";

    private final Plugin plugin;
    private final TextRenderer text;

    // The title last sent per board: setDisplayName sends a packet even when nothing changed.
    private final Map<Scoreboard, String> titles = new WeakHashMap<>();

    public BelowNameDisplay(Plugin plugin, TextRenderer text) {
        this.plugin = plugin;
        this.text = text;
    }

    private ConfigurationSection config() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("below-name");
        return section != null && section.getBoolean("enabled", false) ? section : null;
    }

    public boolean enabled() {
        return config() != null;
    }

    public void update(Player observer, Scoreboard board) {
        ConfigurationSection config = config();
        if (config == null) {
            remove(board);
            return;
        }

        boolean health = TYPE_HEALTH.equalsIgnoreCase(config.getString("type", TYPE_HEALTH));
        Objective objective = objective(board, config, observer, health);
        if (health) {
            // The health criteria updates itself, the server keeps the scores in sync.
            return;
        }

        String value = config.getString("value", "0");
        for (Player target : Bukkit.getOnlinePlayers()) {
            objective.getScore(target.getName()).setScore(number(value, target));
        }
    }

    private Objective objective(Scoreboard board, ConfigurationSection config, Player observer, boolean health) {
        String title = text.renderLine(config.getString("title", "&c❤"), observer);
        Criteria criteria = health ? Criteria.HEALTH : Criteria.DUMMY;

        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective != null && !objective.getTrackedCriteria().equals(criteria)) {
            objective.unregister();
            objective = null;
        }

        if (objective == null) {
            objective = board.registerNewObjective(OBJECTIVE_NAME, criteria, title,
                    health ? RenderType.HEARTS : RenderType.INTEGER);
            objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
            titles.put(board, title);
        } else if (!title.equals(titles.get(board))) {
            objective.setDisplayName(title);
            titles.put(board, title);
        }
        return objective;
    }

    // Anything that is not a number counts as zero: a placeholder for a plugin that is not
    // installed should not spam the console once per player per tick.
    private int number(String raw, Player target) {
        String rendered = ChatColor.stripColor(text.renderLine(raw, target)).trim();
        try {
            return (int) Math.round(Double.parseDouble(rendered));
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    public void remove(Scoreboard board) {
        titles.remove(board);
        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective != null) {
            objective.unregister();
        }
    }
}
