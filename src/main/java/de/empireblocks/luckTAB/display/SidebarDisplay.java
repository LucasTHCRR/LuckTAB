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
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import de.empireblocks.luckTAB.text.PaperText;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Toggles;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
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

    private static final int MIN_PAGE_TICKS = 20;
    private static final int DEFAULT_PAGE_TICKS = 200;

    private static final String OBJECTIVE_NAME = "lucktab_sidebar";
    private static final String ROW_TEAM_PREFIX = "lt_row_";

    private static final int LEGACY_PREFIX_LIMIT = 64;

    private final Plugin plugin;
    private final TextRenderer text;
    private final Toggles toggles;
    private final Announcements announcements;
    private final boolean componentScores;
    private final boolean numberFormats;

    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> lineKeys = new ConcurrentHashMap<>();
    private final Map<String, String> lineCache = new ConcurrentHashMap<>();
    private final Map<UUID, String> shortIds = new ConcurrentHashMap<>();
    // What each client was last sent. Title, number format and team prefix setters send a packet
    // on every call, even when nothing changed, and Geyser rebuilds the whole Bedrock sidebar on
    // each of them - so nothing is set again unless it differs from this.
    private final Map<UUID, String> titles = new ConcurrentHashMap<>();
    private final Map<String, String> numberCache = new ConcurrentHashMap<>();
    private final Set<UUID> numbersHidden = ConcurrentHashMap.newKeySet();

    public SidebarDisplay(Plugin plugin, TextRenderer text, Toggles toggles, Announcements announcements,
            boolean componentScores, boolean numberFormats) {
        this.plugin = plugin;
        this.text = text;
        this.toggles = toggles;
        this.announcements = announcements;
        this.componentScores = componentScores;
        this.numberFormats = numberFormats;
    }

    ConfigurationSection design(Player player) {
        ConfigurationSection sidebar = plugin.getConfig().getConfigurationSection("scoreboard");
        if (sidebar == null || !sidebar.getBoolean("enabled", true)) {
            return null;
        }

        ConfigurationSection announced = announcements.view(player);
        if (announced != null) {
            return announced;
        }

        ConfigurationSection designs = sidebar.getConfigurationSection("designs");
        if (designs == null) {
            return page(sidebar);
        }
        return page(Designs.select(designs, player, text));
    }

    // A design with "pages" shows one page after the other. The current page is laid over the design,
    // so a page only has to name what differs: its lines, and optionally its title and numbers.
    private ConfigurationSection page(ConfigurationSection design) {
        if (design == null) {
            return null;
        }
        List<Map<?, ?>> pages = design.getMapList("pages");
        if (pages.isEmpty()) {
            return design;
        }

        int interval = Math.max(MIN_PAGE_TICKS, design.getInt("page-interval", DEFAULT_PAGE_TICKS));
        Map<?, ?> current = pages.get((int) ((text.tick() / interval) % pages.size()));

        MemoryConfiguration view = new MemoryConfiguration();
        for (String key : design.getKeys(false)) {
            if (!key.equals("pages") && !key.equals("lines")) {
                view.set(key, design.get(key));
            }
        }
        for (Map.Entry<?, ?> entry : current.entrySet()) {
            view.set(String.valueOf(entry.getKey()), entry.getValue());
        }
        return view;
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
            // Only sends when the value changes.
            score.setScore(total - i);
            applyNumberFormat(score, key, numbers, i);
            if (componentScores) {
                updateComponentLine(score, key, configLines.get(i));
            } else {
                updateLegacyLine(board, key, sid, i, configLines.get(i));
            }
        }

        removeSurplusLines(board, keys, total, sid);
        show(player, board);
    }

    private void show(Player player, Scoreboard board) {
        if (player.getScoreboard() != board) {
            player.setScoreboard(board);
        }
    }

    // Conditional lines: a line that carries a placeholder and renders to nothing, to a zero or to
    // "null" is dropped entirely instead of leaving a gap. Lines without a placeholder - the empty
    // spacer rows - always stay.
    List<String> visibleLines(ConfigurationSection design, Player player) {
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
        dropState(player.getUniqueId());
        show(player, board);
    }

    private void dropState(UUID uuid) {
        lineKeys.remove(uuid);
        titles.remove(uuid);
        numbersHidden.remove(uuid);
        String own = lineKey(shortId(uuid), "");
        lineCache.keySet().removeIf(key -> key.startsWith(own));
        numberCache.keySet().removeIf(key -> key.startsWith(own));
    }

    private void applyNumberFormat(Score score, String key, List<String> numbers, int index) {
        if (!numberFormats) {
            return;
        }
        // A NUL can never come out of a rendered line, so it stands for the blank format.
        String wanted = index < numbers.size() ? text.parse(numbers.get(index)) : "\0";
        if (wanted.equals(numberCache.put(key, wanted))) {
            return;
        }
        if (index < numbers.size()) {
            PaperText.fixedNumber(score, wanted);
        } else {
            PaperText.blankNumber(score);
        }
    }

    private Objective objective(Scoreboard board, ConfigurationSection design, Player player, int total, String sid) {
        String title = text.renderLine(design.getString("title", "&6&lServer"), player);

        UUID uuid = player.getUniqueId();
        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            // A fresh objective starts without any of the state that was sent for the old one.
            dropState(uuid);
            objective = board.registerNewObjective(OBJECTIVE_NAME, Criteria.DUMMY, title, RenderType.INTEGER);
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            titles.put(uuid, title);
            if (!componentScores) {
                for (int i = 0; i < total; i++) {
                    objective.getScore(lineKey(sid, i)).setScore(total - i);
                }
            }
        } else if (!title.equals(titles.get(uuid))) {
            objective.setDisplayName(title);
            titles.put(uuid, title);
        }

        if (numberFormats && hideNumbers(design) && numbersHidden.add(uuid)) {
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
        if (!team.hasEntry(key)) {
            team.addEntry(key);
        }
    }

    private void removeSurplusLines(Scoreboard board, List<String> keys, int total, String sid) {
        for (int i = total; i < keys.size(); i++) {
            lineCache.remove(keys.get(i));
            numberCache.remove(keys.get(i));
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
        dropState(uuid);
        shortIds.remove(uuid);
    }

    public void clearCaches() {
        lineKeys.clear();
        lineCache.clear();
        titles.clear();
        numberCache.clear();
        numbersHidden.clear();
    }

    public Iterable<Scoreboard> boards() {
        return boards.values();
    }

    private String lineKey(String sid, Object index) {
        return "lt_" + sid + "_" + index;
    }

    // Floodgate hands every Bedrock player a UUID that starts with 00000000-0000-0000, so the
    // leading characters alone gave all of them the same line keys and one shared line cache.
    // The id is derived from the whole UUID and steps past ids that are already taken.
    private String shortId(UUID uuid) {
        return shortIds.computeIfAbsent(uuid, id -> {
            int seed = id.hashCode();
            String candidate = String.format("%08x", seed);
            while (shortIds.containsValue(candidate)) {
                candidate = String.format("%08x", ++seed);
            }
            return candidate;
        });
    }
}
