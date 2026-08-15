package de.empireblocks.luckTAB.display;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.TextRenderer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Scoreboard teams. They carry the name tag prefix above a player's head and
 * decide the order players appear in inside the tab list.
 */
public final class TeamDisplay {

    /** Prefix shared by every team this plugin creates. */
    public static final String TEAM_PREFIX = "lt_";

    private final TextRenderer text;
    private final RankRegistry ranks;

    public TeamDisplay(TextRenderer text, RankRegistry ranks) {
        this.text = text;
        this.ranks = ranks;
    }

    /** Pushes the current (animated) prefixes onto every online player's board. */
    public void updatePrefixes() {
        Map<String, String[]> rendered = new HashMap<>();
        float offset = text.gradientOffset();

        for (RankEntry entry : ranks.ranks()) {
            rendered.put(entry.teamName(), new String[] {
                    text.legacyStr(text.gradient(entry.prefix(), offset)),
                    text.legacyStr(text.gradient(entry.suffix(), offset))
            });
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

    /** Rebuilds all teams on the observer's board and sorts every online player into them. */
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

    /**
     * Sorts one player into the right team on <em>everyone else's</em> board.
     *
     * <p>Without this a joining player would only ever be sorted on their own board:
     * the players already online keep their existing boards, which never learn about
     * the newcomer, leaving them without a name tag prefix and unsorted in the tab list.
     */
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

    /** Creates every configured rank team on the board and refreshes its prefixes. */
    private void ensureTeams(Scoreboard board) {
        float offset = text.gradientOffset();
        for (RankEntry entry : ranks.ranks()) {
            Team team = board.getTeam(entry.teamName());
            if (team == null) {
                team = createTeam(board, entry.teamName());
            }
            team.setPrefix(text.legacyStr(text.gradient(entry.prefix(), offset)));
            team.setSuffix(text.legacyStr(text.gradient(entry.suffix(), offset)));
        }
    }

    /** Moves a player into the team matching their rank, removing them from the others. */
    public void assignTeam(Scoreboard board, Player target) {
        RankEntry entry = ranks.cached(target);
        if (entry == null) {
            return;
        }

        Team team = board.getTeam(entry.teamName());
        if (team == null || team.hasEntry(target.getName())) {
            return;
        }

        removeEntry(board, target.getName());
        team.addEntry(target.getName());
    }

    /** Removes a player name from every team this plugin owns on the given board. */
    public void removeEntry(Scoreboard board, String name) {
        for (Team team : new HashSet<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX) && team.hasEntry(name)) {
                team.removeEntry(name);
            }
        }
    }

    /** Removes a player name from the boards of everyone who is online. */
    public void removeEntryEverywhere(String name) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            removeEntry(player.getScoreboard(), name);
        }
    }

    /** Unregisters every team this plugin owns on the given board. */
    public void unregisterTeams(Scoreboard board) {
        for (Team team : new HashSet<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX)) {
                team.unregister();
            }
        }
    }

    private Team createTeam(Scoreboard board, String name) {
        Team team = board.registerNewTeam(name);
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        return team;
    }
}
