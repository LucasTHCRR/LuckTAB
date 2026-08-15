package de.empireblocks.luckTAB;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import de.empireblocks.luckTAB.command.LuckTabCommand;
import de.empireblocks.luckTAB.display.SidebarDisplay;
import de.empireblocks.luckTAB.display.TabListDisplay;
import de.empireblocks.luckTAB.display.TeamDisplay;
import de.empireblocks.luckTAB.listener.LegacyChatListener;
import de.empireblocks.luckTAB.listener.PaperChatListener;
import de.empireblocks.luckTAB.listener.PlayerConnectionListener;
import de.empireblocks.luckTAB.migration.LuckPermsMigrator;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.update.UpdateChecker;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;

/** Tab list, name tags, sidebar and chat formatting driven by LuckPerms groups. */
public final class LuckTAB extends JavaPlugin {

    /** Ticks between gradient animation frames. */
    private static final long INTERVAL_ANIMATION = 2L;
    /** Ticks between rank cache refreshes. */
    private static final long INTERVAL_STATIC = 40L;
    private static final int BSTATS_PLUGIN_ID = 32022;

    private LuckPerms luckPerms;
    private boolean paper;

    private RankRegistry ranks;
    private TextRenderer text;
    private TabListDisplay tabList;
    private TeamDisplay teams;
    private SidebarDisplay sidebar;
    private UpdateChecker updateChecker;

    private int animationTaskId = -1;
    private int staticTaskId = -1;
    private EventSubscription<?> luckPermsSubscription;

    @Override
    public void onEnable() {
        paper = detectPaper();

        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            getLogger().severe("LuckPerms not found! Disabling LuckTAB.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        luckPerms = LuckPermsProvider.get();

        boolean placeholderApi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
        if (placeholderApi) {
            getLogger().info("PlaceholderAPI detected.");
        }

        ranks = new RankRegistry(luckPerms, getLogger());
        text = new TextRenderer(this, ranks, placeholderApi);
        tabList = new TabListDisplay(this, text, ranks);
        teams = new TeamDisplay(text, ranks);
        sidebar = new SidebarDisplay(this, text, paper);
        updateChecker = new UpdateChecker(getDescription().getVersion(), getLogger());

        saveDefaultConfig();
        ranks.load(getConfig());

        subscribeToLuckPerms();
        registerListeners();
        Objects.requireNonNull(getCommand("lucktab"))
                .setExecutor(new LuckTabCommand(this, new LuckPermsMigrator(this, luckPerms)));

        startTasks();
        new Metrics(this, BSTATS_PLUGIN_ID);
        Bukkit.getScheduler().runTaskAsynchronously(this, updateChecker::check);

        getLogger().info("LuckTAB enabled successfully.");
    }

    @Override
    public void onDisable() {
        cancelTasks();

        if (luckPermsSubscription != null) {
            luckPermsSubscription.close();
        }

        // Startup may have aborted before anything was built. Then there is nothing
        // to restore, and touching scoreboards would clobber other plugins' state.
        if (teams == null || sidebar == null) {
            return;
        }

        unregisterAllTeams();
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            player.playerListName(null);
        }

        getLogger().info("LuckTAB disabled.");
    }

    /**
     * Removes this plugin's teams from every board it could have touched, including
     * the main scoreboard. The sidebar can be disabled, in which case sorting runs
     * on the main board and would otherwise leave teams behind on every reload.
     */
    private void unregisterAllTeams() {
        Set<Scoreboard> boards = new HashSet<>();
        sidebar.boards().forEach(boards::add);
        for (Player player : Bukkit.getOnlinePlayers()) {
            Scoreboard board = player.getScoreboard();
            if (board != null) {
                boards.add(board);
            }
        }
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());

        for (Scoreboard board : boards) {
            teams.unregisterTeams(board);
        }
    }

    private boolean detectPaper() {
        try {
            Class.forName("io.papermc.paper.event.player.AsyncChatEvent");
            getLogger().info("Paper detected — full feature set enabled.");
            return true;
        } catch (ClassNotFoundException exception) {
            getLogger().warning("Running on Spigot — scoreboard lines limited to legacy colors.");
            return false;
        }
    }

    private void registerListeners() {
        Bukkit.getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        if (paper) {
            Bukkit.getPluginManager().registerEvents(new PaperChatListener(this), this);
        } else {
            Bukkit.getPluginManager().registerEvents(new LegacyChatListener(this), this);
        }
    }

    /** Refreshes a player as soon as LuckPerms recalculates their permissions. */
    private void subscribeToLuckPerms() {
        luckPermsSubscription = luckPerms.getEventBus().subscribe(this, UserDataRecalculateEvent.class, event -> {
            Player player = Bukkit.getPlayer(event.getUser().getUniqueId());
            if (player == null || !player.isOnline()) {
                return;
            }
            ranks.refresh(player);
            Bukkit.getScheduler().runTask(this, () -> refreshPlayer(player));
        });
    }

    private void startTasks() {
        cancelTasks();

        animationTaskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(this, () -> {
            text.advanceGradient();
            for (Player player : Bukkit.getOnlinePlayers()) {
                tabList.updateListName(player);
                tabList.updateHeaderFooter(player);
                sidebar.update(player);
            }
            teams.updatePrefixes();
        }, INTERVAL_ANIMATION, INTERVAL_ANIMATION);

        staticTaskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                ranks.refresh(player);
            }
        }, INTERVAL_STATIC, INTERVAL_STATIC);
    }

    private void cancelTasks() {
        if (animationTaskId != -1) {
            Bukkit.getScheduler().cancelTask(animationTaskId);
            animationTaskId = -1;
        }
        if (staticTaskId != -1) {
            Bukkit.getScheduler().cancelTask(staticTaskId);
            staticTaskId = -1;
        }
    }

    /** Rebuilds sidebar, tab list entry and team assignment for a single player. */
    public void refreshPlayer(Player player) {
        ranks.refresh(player);
        sidebar.update(player);
        tabList.updateHeaderFooter(player);
        tabList.updateListName(player);
        teams.updateSortingFor(player);
        teams.assignEverywhere(player);
    }

    /** Reloads the config and rebuilds every cached display. */
    public void reload() {
        reloadConfig();
        ranks.load(getConfig());
        startTasks();

        unregisterAllTeams();
        sidebar.clearCaches();
        ranks.clearCache();

        for (Player player : Bukkit.getOnlinePlayers()) {
            ranks.refresh(player);
            sidebar.update(player);
            tabList.updateHeaderFooter(player);
            teams.updateSortingFor(player);
        }
    }

    // ── Accessors used by listeners and commands ─────────────────────────────

    public RankRegistry ranks() {
        return ranks;
    }

    public TextRenderer text() {
        return text;
    }

    public TabListDisplay tabList() {
        return tabList;
    }

    public TeamDisplay teams() {
        return teams;
    }

    public SidebarDisplay sidebar() {
        return sidebar;
    }

    public UpdateChecker updateChecker() {
        return updateChecker;
    }

    public boolean isPaper() {
        return paper;
    }
}
