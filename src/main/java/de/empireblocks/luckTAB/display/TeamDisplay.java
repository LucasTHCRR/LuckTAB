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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Afk;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class TeamDisplay {

    public static final String TEAM_PREFIX = "lt_";

    private final Plugin plugin;
    private final TextRenderer text;
    private final RankRegistry ranks;

    public TeamDisplay(Plugin plugin, TextRenderer text, RankRegistry ranks) {
        this.plugin = plugin;
        this.text = text;
        this.ranks = ranks;
    }

    public void updatePrefixes() {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            // Rendering every rank variant costs more than the rest of the tick loop together,
            // and with nobody online there is no board to write it to.
            return;
        }

        Map<String, String[]> rendered = new HashMap<>();
        float offset = text.gradientOffset();

        for (RankEntry entry : ranks.ranks()) {
            rendered.putAll(variants(entry, offset));
        }

        for (Player observer : Bukkit.getOnlinePlayers()) {
            Scoreboard board = observer.getScoreboard();
            if (board == null) {
                continue;
            }

            for (Map.Entry<String, String[]> rank : rendered.entrySet()) {
                Team team = board.getTeam(rank.getKey());
                if (team == null) {
                    team = createTeam(board, rank.getKey());
                }
                if (!team.getPrefix().equals(rank.getValue()[0])) {
                    team.setPrefix(rank.getValue()[0]);
                }
                if (!team.getSuffix().equals(rank.getValue()[1])) {
                    team.setSuffix(rank.getValue()[1]);
                }
            }
        }
    }

    public void updateSortingFor(Player observer) {
        Scoreboard board = observer.getScoreboard();
        if (board == null) {
            board = Bukkit.getScoreboardManager().getMainScoreboard();
        }

        ensureTeams(board);
        for (Player target : Bukkit.getOnlinePlayers()) {
            assignTeam(board, target);
        }
    }

    public void assignEverywhere(Player target) {
        for (Player observer : Bukkit.getOnlinePlayers()) {
            Scoreboard board = observer.getScoreboard();
            if (board == null) {
                continue;
            }
            ensureTeams(board);
            assignTeam(board, target);
        }
    }

    private void ensureTeams(Scoreboard board) {
        float offset = text.gradientOffset();
        for (RankEntry entry : ranks.ranks()) {
            for (Map.Entry<String, String[]> variant : variants(entry, offset).entrySet()) {
                Team team = board.getTeam(variant.getKey());
                if (team == null) {
                    team = createTeam(board, variant.getKey());
                }
                team.setPrefix(variant.getValue()[0]);
                team.setSuffix(variant.getValue()[1]);
            }
        }
    }

    // One rank becomes up to four teams: visible, name tag hidden, away, and both. The away
    // variants carry the AFK tag in front of the rank prefix.
    private Map<String, String[]> variants(RankEntry entry, float offset) {
        String prefix = text.parse(text.gradient(entry.prefix(), offset));
        String suffix = text.parse(text.gradient(entry.suffix(), offset));
        String afkPrefix = text.parse(text.afkTag()) + prefix;

        Map<String, String[]> variants = new HashMap<>();
        for (boolean hidden : new boolean[] {false, true}) {
            for (boolean afk : new boolean[] {false, true}) {
                variants.put(entry.teamName(hidden, afk),
                        new String[] {afk ? afkPrefix : prefix, suffix});
            }
        }
        return variants;
    }

    public void assignTeam(Scoreboard board, Player target) {
        RankEntry entry = ranks.cached(target);
        if (entry == null) {
            return;
        }

        String wanted = entry.teamName(hideNameTag(target), showAfk(target));
        Team team = board.getTeam(wanted);
        if (team == null || team.hasEntry(target.getName())) {
            return;
        }

        removeEntry(board, target.getName());
        team.addEntry(target.getName());
    }

    // Name tags disappear in the listed worlds, while sneaking, and for anyone holding the
    // configured permission.
    public boolean hideNameTag(Player target) {
        ConfigurationSection nametags = plugin.getConfig().getConfigurationSection("nametags");
        if (nametags == null) {
            return false;
        }

        if (nametags.getStringList("hidden-worlds").contains(target.getWorld().getName())) {
            return true;
        }
        if (nametags.getBoolean("hide-on-sneak", false) && target.isSneaking()) {
            return true;
        }

        String permission = nametags.getString("hidden-permission", "");
        return !permission.isEmpty() && target.hasPermission(permission);
    }

    public boolean showAfk(Player target) {
        return plugin.getConfig().getBoolean("afk.name-tag", true)
                && plugin.getConfig().getBoolean("afk.enabled", true)
                && Afk.isAfk(target);
    }

    public void removeEntry(Scoreboard board, String name) {
        for (Team team : new HashSet<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX) && team.hasEntry(name)) {
                team.removeEntry(name);
            }
        }
    }

    public void removeEntryEverywhere(String name) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            removeEntry(player.getScoreboard(), name);
        }
    }

    public void unregisterTeams(Scoreboard board) {
        for (Team team : new HashSet<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX)) {
                team.unregister();
            }
        }
    }

    private Team createTeam(Scoreboard board, String name) {
        Team team = board.registerNewTeam(name);
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, isHiddenTeam(name)
                ? Team.OptionStatus.NEVER
                : option("nametags.visibility", Team.OptionStatus.ALWAYS));
        team.setOption(Team.Option.COLLISION_RULE, option("nametags.collision", Team.OptionStatus.NEVER));
        return team;
    }

    private boolean isHiddenTeam(String name) {
        // "lt_003b_vip" - the marker sits right behind the zero padded sort order. 'b' and 'd'
        // are the two variants with a hidden name tag.
        char marker = name.length() > 6 ? name.charAt(6) : 'a';
        return marker == 'b' || marker == 'd';
    }

    private Team.OptionStatus option(String path, Team.OptionStatus fallback) {
        String value = plugin.getConfig().getString(path, "");
        if (value == null || value.isEmpty()) {
            return fallback;
        }
        try {
            return Team.OptionStatus.valueOf(value.toUpperCase(Locale.ROOT).replace("-", "_"));
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Unknown value for " + path + ": " + value
                    + " (expected ALWAYS, NEVER, FOR_OTHER_TEAMS or FOR_OWN_TEAM)");
            return fallback;
        }
    }
}
