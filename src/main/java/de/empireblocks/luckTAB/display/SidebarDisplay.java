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

import de.empireblocks.luckTAB.text.PaperText;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Toggles;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

@SuppressWarnings("deprecation")
public final class SidebarDisplay {

    private static final String OBJECTIVE_NAME = "lucktab_sidebar";
    private static final String ROW_TEAM_PREFIX = "lt_row_";

    private static final int LEGACY_PREFIX_LIMIT = 64;

    private final Plugin plugin;
    private final TextRenderer text;
    private final Toggles toggles;
    private final boolean componentScores;
    private final boolean numberFormats;

    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> lineKeys = new ConcurrentHashMap<>();
    private final Map<String, String> lineCache = new ConcurrentHashMap<>();

    public SidebarDisplay(Plugin plugin, TextRenderer text, Toggles toggles,
            boolean componentScores, boolean numberFormats) {
        this.plugin = plugin;
        this.text = text;
        this.toggles = toggles;
        this.componentScores = componentScores;
        this.numberFormats = numberFormats;
    }

    private ConfigurationSection design(Player player) {
        ConfigurationSection sidebar = plugin.getConfig().getConfigurationSection("scoreboard");
        if (sidebar == null || !sidebar.getBoolean("enabled", true)) {
            return null;
        }

        ConfigurationSection designs = sidebar.getConfigurationSection("designs");
        if (designs == null) {
            return sidebar;
        }
        return Designs.select(designs, player);
    }

    // The board a player's name tags live on. It exists even while the sidebar is switched off,
    // because the rank teams are registered on it.
    public Scoreboard board(Player player) {
        return boards.computeIfAbsent(player.getUniqueId(),
                id -> Bukkit.getScoreboardManager().getNewScoreboard());
    }

    public void update(Player player) {
        Scoreboard board = board(player);

        ConfigurationSection design = design(player);
        if (design == null || toggles.hidden(player.getUniqueId())) {
            hide(board, player);
            return;
        }

        List<String> configLines = visibleLines(design, player);
        int total = configLines.size();
        String sid = shortId(player.getUniqueId());

        Objective objective = objective(board, design, player, total, sid);
        List<String> keys = keys(player.getUniqueId(), total, sid);
        List<String> numbers = design.getStringList("numbers");

        for (int i = 0; i < total; i++) {
            String key = keys.get(i);
            Score score = objective.getScore(key);
            score.setScore(total - i);
            applyNumberFormat(score, numbers, i);
            if (componentScores) {
                updateComponentLine(score, key, configLines.get(i));
            } else {
                updateLegacyLine(board, key, sid, i, configLines.get(i));
            }
        }

        removeSurplusLines(board, keys, total, sid);
        player.setScoreboard(board);
    }

    // Conditional lines: a line that carries a placeholder and renders to nothing, to a zero or to
    // "null" is dropped entirely instead of leaving a gap. Lines without a placeholder - the empty
    // spacer rows - always stay.
    private List<String> visibleLines(ConfigurationSection design, Player player) {
        boolean hideEmpty = design.getBoolean("hide-empty-lines",
                plugin.getConfig().getBoolean("scoreboard.hide-empty-lines", true));

        List<String> rendered = new ArrayList<>();
        for (String raw : design.getStringList("lines")) {
            String line = text.renderLine(raw, player);
            if (hideEmpty && text.allPlaceholdersBlank(raw, player)) {
                continue;
            }
            rendered.add(line);
        }
        return rendered;
    }

    private void hide(Scoreboard board, Player player) {
        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective != null) {
            objective.unregister();
        }
        lineKeys.remove(player.getUniqueId());
        String sid = shortId(player.getUniqueId());
        lineCache.entrySet().removeIf(entry -> entry.getKey().contains(sid));
        player.setScoreboard(board);
    }

    private void applyNumberFormat(Score score, List<String> numbers, int index) {
        if (!numberFormats) {
            return;
        }
        if (index < numbers.size()) {
            PaperText.fixedNumber(score, text.parse(numbers.get(index)));
        } else {
            PaperText.blankNumber(score);
        }
    }

    private Objective objective(Scoreboard board, ConfigurationSection design, Player player, int total, String sid) {
        String title = text.renderLine(design.getString("title", "&6&lServer"), player);

        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            objective = board.registerNewObjective(OBJECTIVE_NAME, Criteria.DUMMY, title, RenderType.INTEGER);
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            if (!componentScores) {
                for (int i = 0; i < total; i++) {
                    objective.getScore(lineKey(sid, i)).setScore(total - i);
                }
            }
        } else {
            objective.setDisplayName(title);
        }

        if (numberFormats && hideNumbers(design)) {
            PaperText.hideNumbers(objective);
        }
        return objective;
    }

    private boolean hideNumbers(ConfigurationSection design) {
        return design.getBoolean("hide-numbers",
                plugin.getConfig().getBoolean("scoreboard.hide-numbers", true));
    }

    private List<String> keys(UUID uuid, int total, String sid) {
        List<String> keys = lineKeys.computeIfAbsent(uuid, id -> {
            List<String> created = new ArrayList<>();
            for (int i = 0; i < total; i++) {
                created.add(lineKey(sid, i));
            }
            return created;
        });

        while (keys.size() < total) {
            keys.add(lineKey(sid, keys.size()));
        }
        return keys;
    }

    private void updateComponentLine(Score score, String key, String rendered) {
        if (rendered.equals(lineCache.get(key))) {
            return;
        }
        lineCache.put(key, rendered);
        PaperText.scoreName(score, rendered);
    }

    private void updateLegacyLine(Scoreboard board, String key, String sid, int index, String rendered) {
        if (rendered.equals(lineCache.get(key))) {
            return;
        }
        lineCache.put(key, rendered);

        String teamId = ROW_TEAM_PREFIX + sid + "_" + index;
        Team team = board.getTeam(teamId);
        if (team == null) {
            team = board.registerNewTeam(teamId);
        }

        String prefix = rendered;
        if (prefix.length() > LEGACY_PREFIX_LIMIT) {
            prefix = prefix.substring(0, LEGACY_PREFIX_LIMIT);
        }
        team.setPrefix(prefix);
        team.setSuffix("");
        if (!team.hasEntry(key)) {
            team.addEntry(key);
        }
    }

    private void removeSurplusLines(Scoreboard board, List<String> keys, int total, String sid) {
        for (int i = total; i < keys.size(); i++) {
            lineCache.remove(keys.get(i));
            if (!componentScores) {
                Team team = board.getTeam(ROW_TEAM_PREFIX + sid + "_" + i);
                if (team != null) {
                    team.unregister();
                }
            }
            board.resetScores(keys.get(i));
        }
        if (keys.size() > total) {
            keys.subList(total, keys.size()).clear();
        }
    }

    public void forget(UUID uuid) {
        boards.remove(uuid);
        lineKeys.remove(uuid);
        String sid = shortId(uuid);
        lineCache.entrySet().removeIf(entry -> entry.getKey().contains(sid));
    }

    public void clearCaches() {
        lineKeys.clear();
        lineCache.clear();
    }

    public Iterable<Scoreboard> boards() {
        return boards.values();
    }

    private String lineKey(String sid, int index) {
        return "lt_" + sid + "_" + index;
    }

    private String shortId(UUID uuid) {
        return uuid.toString().replace("-", "").substring(0, 8);
    }
}
