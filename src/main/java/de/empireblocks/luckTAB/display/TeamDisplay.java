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

public final class TeamDisplay {

    public static final String TEAM_PREFIX = "lt_";

    private final TextRenderer text;
    private final RankRegistry ranks;

    public TeamDisplay(TextRenderer text, RankRegistry ranks) {
        this.text = text;
        this.ranks = ranks;
    }

    public void updatePrefixes() {
        Map<String, String[]> rendered = new HashMap<>();
        float offset = text.gradientOffset();

        for (RankEntry entry : ranks.ranks()) {
            rendered.put(entry.teamName(), new String[] {
                    text.parse(text.gradient(entry.prefix(), offset)),
                    text.parse(text.gradient(entry.suffix(), offset))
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
            Team team = board.getTeam(entry.teamName());
            if (team == null) {
                team = createTeam(board, entry.teamName());
            }
            team.setPrefix(text.parse(text.gradient(entry.prefix(), offset)));
            team.setSuffix(text.parse(text.gradient(entry.suffix(), offset)));
        }
    }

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
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
        return team;
    }
}
