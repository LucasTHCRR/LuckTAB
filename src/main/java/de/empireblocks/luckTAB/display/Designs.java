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

import de.empireblocks.luckTAB.text.Condition;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Bedrock;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

// Picks the design a player should see. A design is chosen by world, by permission, by
// condition and by platform (Java or Bedrock); the entry named "default" is the fallback when nothing else matches.
public final class Designs {

    private static final String DEFAULT_DESIGN = "default";
    private static final int WORLD_MATCH_WEIGHT = 1000;
    private static final int PERMISSION_MATCH_WEIGHT = 1000;
    private static final int PLATFORM_MATCH_WEIGHT = 1000;

    private static final int CONDITION_MATCH_WEIGHT = 1000;

    private Designs() {
    }

    public static ConfigurationSection select(ConfigurationSection designs, Player player, TextRenderer text) {
        if (designs == null) {
            return null;
        }

        ConfigurationSection best = null;
        int bestScore = Integer.MIN_VALUE;

        for (String key : designs.getKeys(false)) {
            ConfigurationSection design = designs.getConfigurationSection(key);
            if (design == null) {
                continue;
            }
            int score = score(key, design, player, text);
            if (score > bestScore) {
                bestScore = score;
                best = design;
            }
        }
        return best;
    }

    // Integer.MIN_VALUE means "does not apply to this player".
    private static int score(String key, ConfigurationSection design, Player player, TextRenderer text) {
        String platform = design.getString("platform", "");
        boolean platformDeclared = platform != null && !platform.isEmpty() && !platform.equalsIgnoreCase("all");
        if (platformDeclared && Bedrock.is(player) != platform.equalsIgnoreCase("bedrock")) {
            return Integer.MIN_VALUE;
        }

        String permission = design.getString("permission");
        boolean permissionDeclared = permission != null && !permission.isEmpty();
        if (permissionDeclared && !player.hasPermission(permission)) {
            return Integer.MIN_VALUE;
        }

        List<String> worlds = design.getStringList("worlds");
        boolean worldDeclared = !worlds.isEmpty();
        boolean worldMatches = worlds.contains(player.getWorld().getName())
                || (!worldDeclared && key.equals(player.getWorld().getName()));
        if (worldDeclared && !worldMatches) {
            return Integer.MIN_VALUE;
        }

        List<String> conditions = conditions(design);
        for (String condition : conditions) {
            if (!holds(condition, player, text)) {
                return Integer.MIN_VALUE;
            }
        }

        // A design that names no world, permission, condition or platform only applies as the fallback.
        if (!permissionDeclared && !worldMatches && !platformDeclared && conditions.isEmpty()) {
            return key.equals(DEFAULT_DESIGN) ? -1 : Integer.MIN_VALUE;
        }

        int score = design.getInt("priority", 0);
        if (worldMatches) {
            score += WORLD_MATCH_WEIGHT;
        }
        if (permissionDeclared) {
            score += PERMISSION_MATCH_WEIGHT;
        }
        if (platformDeclared) {
            score += PLATFORM_MATCH_WEIGHT;
        }
        if (!conditions.isEmpty()) {
            score += CONDITION_MATCH_WEIGHT;
        }
        return score;
    }

    // Eine Zeile oder eine Liste, bei einer Liste muessen alle zutreffen
    private static List<String> conditions(ConfigurationSection design) {
        if (design.isList("condition")) {
            return design.getStringList("condition");
        }
        String single = design.getString("condition", "");
        return single == null || single.isBlank() ? List.of() : List.of(single);
    }

    private static boolean holds(String condition, Player player, TextRenderer text) {
        return Condition.test(condition, part -> text.renderToString(part, player));
    }

    // Fuer /lucktab debug: jedes Design mit Punktzahl oder dem Grund, warum es ausscheidet
    public static List<String> explain(ConfigurationSection designs, Player player, TextRenderer text) {
        List<String> result = new ArrayList<>();
        if (designs == null) {
            return result;
        }
        ConfigurationSection chosen = select(designs, player, text);
        for (String key : designs.getKeys(false)) {
            ConfigurationSection design = designs.getConfigurationSection(key);
            if (design == null) {
                continue;
            }
            int score = score(key, design, player, text);
            if (chosen != null && key.equals(chosen.getName())) {
                result.add("&a" + key + " &7shown, score " + score);
            } else if (score != Integer.MIN_VALUE) {
                result.add("&e" + key + " &7matches, but score " + score + " is not the highest");
            } else {
                result.add("&c" + key + " &7" + reason(design, player, text));
            }
        }
        return result;
    }

    private static String reason(ConfigurationSection design, Player player, TextRenderer text) {
        String platform = design.getString("platform", "");
        if (platform != null && !platform.isEmpty() && !platform.equalsIgnoreCase("all")
                && Bedrock.is(player) != platform.equalsIgnoreCase("bedrock")) {
            return "other platform (" + platform + ")";
        }
        String permission = design.getString("permission", "");
        if (permission != null && !permission.isEmpty() && !player.hasPermission(permission)) {
            return "missing permission " + permission;
        }
        List<String> worlds = design.getStringList("worlds");
        if (!worlds.isEmpty() && !worlds.contains(player.getWorld().getName())) {
            return "only in " + String.join(", ", worlds);
        }
        for (String condition : conditions(design)) {
            if (!holds(condition, player, text)) {
                return "condition not met: " + condition + " &8(now: " + text.renderToString(condition, player) + "&8)";
            }
        }
        return "only used in the world of that name";
    }
}
