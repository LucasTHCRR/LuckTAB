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

import java.util.List;

import de.empireblocks.luckTAB.util.Bedrock;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

// Picks the design a player should see. A design is chosen by world, by permission and by
// platform (Java or Bedrock); the entry named "default" is the fallback when nothing else matches.
public final class Designs {

    private static final String DEFAULT_DESIGN = "default";
    private static final int WORLD_MATCH_WEIGHT = 1000;
    private static final int PERMISSION_MATCH_WEIGHT = 1000;
    private static final int PLATFORM_MATCH_WEIGHT = 1000;

    private Designs() {
    }

    public static ConfigurationSection select(ConfigurationSection designs, Player player) {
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
            int score = score(key, design, player);
            if (score > bestScore) {
                bestScore = score;
                best = design;
            }
        }
        return best;
    }

    // Integer.MIN_VALUE means "does not apply to this player".
    private static int score(String key, ConfigurationSection design, Player player) {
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

        // A design that names no world, permission or platform only applies as the fallback.
        if (!permissionDeclared && !worldMatches && !platformDeclared) {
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
        return score;
    }
}
