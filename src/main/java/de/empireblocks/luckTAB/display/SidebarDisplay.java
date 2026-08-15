package de.empireblocks.luckTAB.display;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import de.empireblocks.luckTAB.text.TextRenderer;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.RenderType;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * The sidebar scoreboard.
 *
 * <p>Every player gets their own board. Lines are identified by a stable entry key
 * built from the player's UUID; on Paper the visible text lives in the score's custom
 * name, on Spigot it is pushed through a per-row team prefix instead.
 */
public final class SidebarDisplay {

    private static final String OBJECTIVE_NAME = "lucktab_sidebar";
    private static final String ROW_TEAM_PREFIX = "lt_row_";
    /** Spigot caps a team prefix at 64 characters. */
    private static final int LEGACY_PREFIX_LIMIT = 64;

    private final Plugin plugin;
    private final TextRenderer text;
    private final boolean paper;

    private final Map<UUID, Scoreboard> boards = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> lineKeys = new ConcurrentHashMap<>();
    private final Map<String, String> lineCache = new ConcurrentHashMap<>();

    public SidebarDisplay(Plugin plugin, TextRenderer text, boolean paper) {
        this.plugin = plugin;
        this.text = text;
        this.paper = paper;
    }

    /** The design for the player's world, or {@code null} if the sidebar is disabled. */
    private ConfigurationSection design(Player player) {
        ConfigurationSection sidebar = plugin.getConfig().getConfigurationSection("scoreboard");
        if (sidebar == null || !sidebar.getBoolean("enabled", true)) {
            return null;
        }

        ConfigurationSection designs = sidebar.getConfigurationSection("designs");
        if (designs == null) {
            return sidebar;
        }

        ConfigurationSection world = designs.getConfigurationSection(player.getWorld().getName());
        return world != null ? world : designs.getConfigurationSection("default");
    }

    public void update(Player player) {
        ConfigurationSection design = design(player);
        if (design == null) {
            return;
        }

        Scoreboard board = boards.computeIfAbsent(player.getUniqueId(),
                id -> Bukkit.getScoreboardManager().getNewScoreboard());

        List<String> configLines = design.getStringList("lines");
        int total = configLines.size();
        String sid = shortId(player.getUniqueId());

        Objective objective = objective(board, design, player, total, sid);
        List<String> keys = keys(player.getUniqueId(), total, sid);

        for (int i = 0; i < total; i++) {
            String key = keys.get(i);
            Score score = objective.getScore(key);
            score.setScore(total - i);
            if (paper) {
                updatePaperLine(score, key, configLines.get(i), player);
            } else {
                updateLegacyLine(board, key, sid, i, configLines.get(i), player);
            }
        }

        removeSurplusLines(board, keys, total, sid);
        player.setScoreboard(board);
    }

    private Objective objective(Scoreboard board, ConfigurationSection design, Player player, int total, String sid) {
        Component title = text.renderLine(design.getString("title", "&6&lServer"), player);

        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective != null) {
            objective.displayName(title);
            return objective;
        }

        objective = board.registerNewObjective(OBJECTIVE_NAME, "dummy", title, RenderType.INTEGER);
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        if (!paper) {
            for (int i = 0; i < total; i++) {
                objective.getScore(lineKey(sid, i)).setScore(total - i);
            }
        }
        return objective;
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

    private void updatePaperLine(Score score, String key, String raw, Player player) {
        String rendered = text.renderToString(raw, player);
        if (rendered.equals(lineCache.get(key))) {
            return;
        }
        lineCache.put(key, rendered);
        score.customName(text.parse(rendered));
    }

    private void updateLegacyLine(Scoreboard board, String key, String sid, int index, String raw, Player player) {
        String rendered = text.renderLegacyLine(raw, player);
        if (rendered.equals(lineCache.get(key))) {
            return;
        }
        lineCache.put(key, rendered);

        String teamId = ROW_TEAM_PREFIX + sid + "_" + index;
        Team team = board.getTeam(teamId);
        if (team == null) {
            team = board.registerNewTeam(teamId);
        }

        if (rendered.length() > LEGACY_PREFIX_LIMIT) {
            rendered = rendered.substring(0, LEGACY_PREFIX_LIMIT);
        }
        team.setPrefix(rendered);
        team.setSuffix("");
        if (!team.hasEntry(key)) {
            team.addEntry(key);
        }
    }

    /** Drops lines that a shorter design no longer needs. */
    private void removeSurplusLines(Scoreboard board, List<String> keys, int total, String sid) {
        for (int i = total; i < keys.size(); i++) {
            lineCache.remove(keys.get(i));
            if (!paper) {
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

    /** The boards handed out so far, used when cleaning up teams on reload. */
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
