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
import java.util.WeakHashMap;
import java.util.function.Predicate;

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

    // Prefix and suffix last sent per board and team. Every setPrefix/setSuffix is a team packet
    // to the client, whether the text changed or not, and Geyser re-renders the name tag of every
    // team member on each one. Team#getPrefix is no help as a check: it hands back a re-serialized
    // string that does not always match what went in. Only touched from the main thread.
    private final Map<Scoreboard, Map<String, String[]>> sent = new WeakHashMap<>();

    public TeamDisplay(Plugin plugin, TextRenderer text, RankRegistry ranks) {
        this.plugin = plugin;
        this.text = text;
        this.ranks = ranks;
    }

    // due decides per observer whether this round reaches them - Bedrock players are refreshed
    // on their own, slower interval.
    public void updatePrefixes(Predicate<Player> due) {
        if (Bukkit.getOnlinePlayers().isEmpty()) {
            // Rendering every rank variant costs more than the rest of the tick loop together,
            // and with nobody online there is no board to write it to.
            return;
        }

        // Bedrock observers see the gradients held still, so they need a second rendering.
        Map<String, String[]> moving = null;
        Map<String, String[]> still = null;

        for (Player observer : Bukkit.getOnlinePlayers()) {
            Scoreboard board = observer.getScoreboard();
            if (board == null || !due.test(observer)) {
                continue;
            }

            Map<String, String[]> rendered;
            if (text.isStill(observer)) {
                rendered = still != null ? still : (still = renderAll(0.0F));
            } else {
                rendered = moving != null ? moving : (moving = renderAll(text.gradientOffset()));
            }
            apply(board, rendered);
        }
    }

    private Map<String, String[]> renderAll(float offset) {
        Map<String, String[]> rendered = new HashMap<>();
        for (RankEntry entry : ranks.displayRanks()) {
            rendered.putAll(variants(entry, offset));
        }
        return rendered;
    }

    private void apply(Scoreboard board, Map<String, String[]> rendered) {
        Map<String, String[]> last = sent.computeIfAbsent(board, key -> new HashMap<>());
        for (Map.Entry<String, String[]> rank : rendered.entrySet()) {
            String name = rank.getKey();
            String[] wanted = rank.getValue();

            Team team = board.getTeam(name);
            if (team == null) {
                team = createTeam(board, name);
                last.remove(name);
            }

            String[] previous = last.get(name);
            // An animated prefix on a team nobody is in would go out ten times a second for
            // nothing. It catches up on the first round after someone joins the team.
            if (previous != null && team.getSize() == 0) {
                continue;
            }
            if (previous == null || !previous[0].equals(wanted[0])) {
                team.setPrefix(wanted[0]);
            }
            if (previous == null || !previous[1].equals(wanted[1])) {
                team.setSuffix(wanted[1]);
            }
            last.put(name, wanted);
        }

        // Teams mit eigenem Prefix gehen wieder weg, sobald niemand mehr darin ist
        last.keySet().removeIf(name -> {
            if (rendered.containsKey(name)) {
                return false;
            }
            Team team = board.getTeam(name);
            if (team != null && team.getSize() > 0) {
                return false;
            }
            if (team != null) {
                team.unregister();
            }
            return true;
        });
    }

    public void updateSortingFor(Player observer) {
        Scoreboard board = observer.getScoreboard();
        if (board == null) {
            board = Bukkit.getScoreboardManager().getMainScoreboard();
        }

        ensureTeams(board, observer);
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
            ensureTeams(board, observer);
            assignTeam(board, target);
        }
    }

    private void ensureTeams(Scoreboard board, Player observer) {
        apply(board, renderAll(text.gradientOffset(observer)));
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
        sent.remove(board);
        for (Team team : new HashSet<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX)) {
                team.unregister();
            }
        }
    }

    public Team teamOrCreate(Scoreboard board, String name) {
        Team team = board.getTeam(name);
        return team != null ? team : createTeam(board, name);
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
