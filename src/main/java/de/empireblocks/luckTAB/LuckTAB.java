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

package de.empireblocks.luckTAB;

import java.io.File;
import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;

import de.empireblocks.luckTAB.command.LuckTabCommand;
import de.empireblocks.luckTAB.command.ToggleCommand;
import de.empireblocks.luckTAB.config.ConfigHistory;
import de.empireblocks.luckTAB.display.Announcements;
import de.empireblocks.luckTAB.display.BelowNameDisplay;
import de.empireblocks.luckTAB.display.FakeTabEntries;
import de.empireblocks.luckTAB.display.SidebarDisplay;
import de.empireblocks.luckTAB.display.TabListDisplay;
import de.empireblocks.luckTAB.display.TabSorter;
import de.empireblocks.luckTAB.display.TeamDisplay;
import de.empireblocks.luckTAB.hook.LuckTabExpansion;
import de.empireblocks.luckTAB.listener.LegacyChatListener;
import de.empireblocks.luckTAB.listener.PaperChatListener;
import de.empireblocks.luckTAB.listener.PlayerConnectionListener;
import de.empireblocks.luckTAB.listener.PlayerStateListener;
import de.empireblocks.luckTAB.display.NametagLines;
import de.empireblocks.luckTAB.display.PacketSidebar;
import de.empireblocks.luckTAB.display.WorldTabFilter;
import de.empireblocks.luckTAB.migration.LuckPermsMigrator;
import de.empireblocks.luckTAB.network.NetworkRows;
import de.empireblocks.luckTAB.network.NetworkTab;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.update.AutoUpdate;
import de.empireblocks.luckTAB.update.UpdateChecker;
import de.empireblocks.luckTAB.util.Afk;
import de.empireblocks.luckTAB.util.Bedrock;
import de.empireblocks.luckTAB.util.Benchmark;
import de.empireblocks.luckTAB.util.SchedulerAdapter;
import de.empireblocks.luckTAB.util.Toggles;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.event.EventSubscription;
import net.luckperms.api.event.user.UserDataRecalculateEvent;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

@SuppressWarnings("deprecation")
public final class LuckTAB extends JavaPlugin {

    private static final long INTERVAL_ANIMATION = 2L;
    private static final long INTERVAL_PLAIN = 10L;

    private static final long INTERVAL_STATIC = 40L;
    private static final long INTERVAL_NAMETAG_LINES = 10L;
    private static final int BSTATS_PLUGIN_ID = 32022;
    private static final long DEFAULT_BEDROCK_INTERVAL = 20L;

    private static final Pattern CUSTOM_LINE = Pattern.compile("%lucktab_line_([A-Za-z0-9_]+)%");

    private LuckPerms luckPerms;
    private boolean paper;
    private boolean componentScores;
    private boolean numberFormats;
    private boolean protocolLib;
    // Folia refuses per-player scoreboards, so sidebar, name tags and below-name stay off there.
    private boolean scoreboards;

    // Bedrock players joining through Geyser. Geyser turns every scoreboard packet into a rebuild
    // of the Bedrock sidebar or name tags, so they are refreshed less often.
    private long bedrockInterval = DEFAULT_BEDROCK_INTERVAL;
    private boolean bedrockAnimations;
    private boolean bedrockFakeEntries;

    private RankRegistry ranks;
    private TextRenderer text;
    private TabListDisplay tabList;
    private TeamDisplay teams;
    private SidebarDisplay sidebar;
    private BelowNameDisplay belowName;
    private FakeTabEntries fakeEntries;
    private UpdateChecker updateChecker;
    private Toggles toggles;
    private Benchmark benchmark;
    private SchedulerAdapter scheduler;
    private WorldTabFilter worldFilter;
    private Announcements announcements;
    private TabSorter tabSorter;
    private NetworkTab network;
    private NametagLines nametagLines;
    private final Map<UUID, Map<String, String>> customLines = new ConcurrentHashMap<>();
    private PacketSidebar packetSidebar;

    private SchedulerAdapter.Task animationTask;
    private long animationInterval = INTERVAL_ANIMATION;
    private SchedulerAdapter.Task staticTask;
    private EventSubscription<?> luckPermsSubscription;

    @Override
    public void onEnable() {
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            getLogger().severe("LuckPerms not found! Disabling LuckTAB.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        // Throwable, not Exception: a missing server class fails with NoClassDefFoundError. An
        // aborted onEnable leaves the command registered without its executor, and then every
        // /lucktab only prints the usage line from plugin.yml.
        try {
            setup();
        } catch (Throwable throwable) {
            getLogger().log(Level.SEVERE, "LuckTAB failed to start, disabling.", throwable);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        getLogger().info("LuckTAB enabled successfully.");
    }

    private void setup() {
        scheduler = new SchedulerAdapter(this);
        scoreboards = !scheduler.isFolia();
        if (!scoreboards) {
            getLogger().warning("Folia detected - Folia has no per-player scoreboards, so the sidebar,"
                    + " name tags, tab sorting and below-name are disabled. Tab list names,"
                    + " header/footer and chat format stay active.");
        }
        paper = detectPaper();
        componentScores = paper && detectComponentScores();
        numberFormats = paper && detectNumberFormats();
        protocolLib = detectProtocolLib();
        luckPerms = LuckPermsProvider.get();

        boolean placeholderApi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
        if (placeholderApi) {
            getLogger().info("PlaceholderAPI detected.");
        }

        saveDefaultConfig();
        upgradeConfigFile();
        reloadConfig();

        benchmark = new Benchmark();
        toggles = new Toggles(this);
        toggles.load();

        ranks = new RankRegistry(luckPerms, getLogger());
        text = new TextRenderer(this, ranks, placeholderApi);
        text.icons().setLogger(getLogger());
        ranks.setIconizer(text.icons()::applyWarn);
        tabList = new TabListDisplay(this, text, ranks);
        worldFilter = new WorldTabFilter(this);
        teams = new TeamDisplay(this, text, ranks);
        announcements = new Announcements(this);
        tabSorter = new TabSorter(this);
        sidebar = new SidebarDisplay(this, text, toggles, announcements, componentScores, numberFormats);
        belowName = new BelowNameDisplay(this, text);
        updateChecker = new UpdateChecker(getDescription().getVersion(), getLogger());
        if (protocolLib && scoreboards) {
            fakeEntries = new FakeTabEntries(this, text);
        }
        if (protocolLib && !scoreboards && paper) {
            packetSidebar = new PacketSidebar(this, text, sidebar, toggles);
            getLogger().info("ProtocolLib found - the sidebar is sent as packets on Folia.");
        }

        network = new NetworkTab(this, protocolLib ? new NetworkRows(this) : null);
        if (protocolLib && scoreboards) {
            nametagLines = new NametagLines(this);
        } else if (!getConfig().getStringList("nametags.extra-lines").isEmpty()) {
            getLogger().warning("nametags.extra-lines needs ProtocolLib and does not work on Folia.");
        }
        text.setExtras((line, player) -> network.placeholders(customLines(line, player)));

        ranks.load(getConfig());
        text.reload();
        Afk.resolve();
        loadBedrock(true);
        network.load();

        registerCommand();
        registerToggleAlias();
        registerExpansion(placeholderApi);
        subscribeToLuckPerms();
        registerListeners();

        startTasks();
        // bStats submits through Bukkit.getScheduler(), which Folia does not have.
        if (!scheduler.isFolia()) {
            new Metrics(this, BSTATS_PLUGIN_ID);
        }
        scheduler.runAsync(updateChecker::check);
        AutoUpdate.run(this);
    }

    // Tops up config.yml with whatever a newer build added, before it is read.
    private void upgradeConfigFile() {
        ConfigHistory.upgrade(new File(getDataFolder(), "config.yml").toPath(), this::getResource, getLogger());
    }

    private void loadBedrock(boolean announce) {
        boolean enabled = getConfig().getBoolean("bedrock.enabled", true);
        bedrockInterval = Math.max(INTERVAL_ANIMATION,
                getConfig().getLong("bedrock.update-interval", DEFAULT_BEDROCK_INTERVAL));
        bedrockAnimations = getConfig().getBoolean("bedrock.animations", false);
        bedrockFakeEntries = getConfig().getBoolean("bedrock.fake-entries", false);

        String api = Bedrock.resolve(enabled);
        text.holdStill(player -> !bedrockAnimations && Bedrock.is(player));
        if (announce && api != null) {
            getLogger().info(api + " detected - Bedrock players get their sidebar and name tags every "
                    + bedrockInterval + " ticks" + (bedrockAnimations ? "." : ", without animations."));
        }
    }

    private void registerCommand() {
        PluginCommand command = getCommand("lucktab");
        if (command == null) {
            throw new IllegalStateException("Command 'lucktab' is not registered in plugin.yml");
        }
        LuckTabCommand executor = new LuckTabCommand(this, new LuckPermsMigrator(this, luckPerms));
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    // The toggle alias is whatever the config calls it, so it cannot come from plugin.yml. It is
    // registered once at startup: the command map has no reliable way to drop a command again.
    private void registerToggleAlias() {
        if ((!scoreboards && packetSidebar == null) || !getConfig().getBoolean("scoreboard.toggle-enabled", true)) {
            return;
        }

        String name = getConfig().getString("scoreboard.toggle-command", "");
        if (name == null || name.isEmpty()) {
            return;
        }

        List<String> aliases = getConfig().getStringList("scoreboard.toggle-aliases");
        try {
            commandMap().register(getDescription().getName().toLowerCase(),
                    new ToggleCommand(this, name, aliases));
            getLogger().info("Registered scoreboard toggle command /" + name + ".");
        } catch (ReflectiveOperationException exception) {
            getLogger().log(Level.WARNING,
                    "Could not register the /" + name + " alias. /lucktab toggle still works.", exception);
        }
    }

    private CommandMap commandMap() throws ReflectiveOperationException {
        Field field = Bukkit.getServer().getPluginManager().getClass().getDeclaredField("commandMap");
        field.setAccessible(true);
        return (CommandMap) field.get(Bukkit.getServer().getPluginManager());
    }

    private void registerExpansion(boolean placeholderApi) {
        if (!placeholderApi) {
            return;
        }
        try {
            new LuckTabExpansion(this).register();
            getLogger().info("Registered the %lucktab_...% PlaceholderAPI expansion.");
        } catch (Throwable throwable) {
            getLogger().log(Level.WARNING, "Could not register the PlaceholderAPI expansion.", throwable);
        }
    }

    @Override
    public void onDisable() {
        cancelTasks();

        if (luckPermsSubscription != null) {
            luckPermsSubscription.close();
        }
        if (toggles != null) {
            toggles.save();
        }

        // Folia has no scoreboards to reset, and at shutdown no thread owns the players anymore.
        if (teams == null || sidebar == null || !scoreboards) {
            return;
        }

        if (network != null) {
            network.removeRows();
        }
        if (nametagLines != null) {
            nametagLines.clear();
        }
        unregisterAllTeams();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (fakeEntries != null) {
                fakeEntries.remove(player);
            }
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            player.setPlayerListName(null);
        }

        getLogger().info("LuckTAB disabled.");
    }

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

    // Paper ships Adventure and the async chat event, Spigot ships neither.
    private boolean detectPaper() {
        try {
            Class.forName("io.papermc.paper.event.player.AsyncChatEvent");
            Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
            getLogger().info(scoreboards ? "Paper detected - full feature set enabled." : "Paper API detected.");
            return true;
        } catch (ClassNotFoundException exception) {
            getLogger().info("Spigot detected - using legacy color codes.");
            return false;
        }
    }

    // Component scoreboard lines only exist on newer Paper builds.
    private boolean detectComponentScores() {
        try {
            Score.class.getMethod("customName", Class.forName("net.kyori.adventure.text.Component"));
            return true;
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            getLogger().info("Scoreboard lines fall back to team prefixes on this server version.");
            return false;
        }
    }

    // Hiding or replacing the red numbers needs the number format API of Paper 1.20.4 and newer.
    private boolean detectNumberFormats() {
        try {
            Objective.class.getMethod("numberFormat",
                    Class.forName("io.papermc.paper.scoreboard.numbers.NumberFormat"));
            return true;
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            getLogger().info("Sidebar numbers cannot be hidden on this server version.");
            return false;
        }
    }

    private boolean detectProtocolLib() {
        if (Bukkit.getPluginManager().getPlugin("ProtocolLib") == null) {
            return false;
        }
        try {
            Class.forName("com.comphenix.protocol.ProtocolLibrary");
            getLogger().info("ProtocolLib detected - tab list info rows available.");
            return true;
        } catch (ClassNotFoundException exception) {
            return false;
        }
    }

    private void registerListeners() {
        Bukkit.getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PlayerStateListener(this), this);
        if (paper) {
            Bukkit.getPluginManager().registerEvents(new PaperChatListener(this), this);
        } else {
            Bukkit.getPluginManager().registerEvents(new LegacyChatListener(this), this);
        }
    }

    private void subscribeToLuckPerms() {
        luckPermsSubscription = luckPerms.getEventBus().subscribe(this, UserDataRecalculateEvent.class, event -> {
            Player player = Bukkit.getPlayer(event.getUser().getUniqueId());
            if (player == null || !player.isOnline()) {
                return;
            }
            ranks.refresh(player);
            scheduler.runAtEntity(player, () -> refreshPlayer(player));
        });
    }

    // Gradients and %anim_% need the fast tick. Without them the ping and
    // the counters are all that changes, and they do not need ten renders per second.
    private long chooseAnimationInterval() {
        String config = getConfig().saveToString();
        boolean animated = config.contains("<gradient") || config.contains("<rainbow") || config.contains("%anim_");
        return animated ? INTERVAL_ANIMATION : INTERVAL_PLAIN;
    }

    private void startTasks() {
        cancelTasks();
        animationInterval = chooseAnimationInterval();

        if (!scoreboards) {
            startFoliaTasks();
            return;
        }

        animationTask = scheduler.globalTimer(() -> {
            text.advanceGradient();
            text.advanceTick(animationInterval);
            boolean bedrockRound = text.tick() % bedrockInterval < animationInterval;
            Predicate<Player> due = player -> bedrockRound || !Bedrock.is(player);

            long start = System.nanoTime();
            for (Player player : Bukkit.getOnlinePlayers()) {
                tabList.updateListName(player);
                tabList.updateHeaderFooter(player);
            }
            long afterTab = System.nanoTime();

            for (Player player : Bukkit.getOnlinePlayers()) {
                if (due.test(player)) {
                    sidebar.update(player);
                }
            }
            long afterSidebar = System.nanoTime();

            teams.updatePrefixes(due);
            if (nametagLines != null && text.tick() % INTERVAL_NAMETAG_LINES < animationInterval) {
                nametagLines.update();
            }

            benchmark.record("tab-list", afterTab - start);
            benchmark.record("sidebar", afterSidebar - afterTab);
            benchmark.record("name-tags", System.nanoTime() - afterSidebar);
        }, animationInterval, animationInterval);

        staticTask = scheduler.globalTimer(() -> {
            long start = System.nanoTime();
            for (Player player : Bukkit.getOnlinePlayers()) {
                ranks.refresh(player);
                // AFK and name tag visibility change on their own, so every board is walked here
                // instead of only on join. One pass per observer, not one per target.
                teams.updateSortingFor(player);
                if (belowName.enabled()) {
                    belowName.update(player, sidebar.board(player));
                }
                if (showFakeEntries(player)) {
                    fakeEntries.update(player, sidebar.board(player));
                }
            }
            toggles.save();
            tabSorter.update();
            network.update();
            benchmark.record("periodic", System.nanoTime() - start);
        }, INTERVAL_STATIC, INTERVAL_STATIC);
    }

    // On Folia a player may only be touched from the region thread that owns them, so the global
    // tick advances the animation and hands each player's update to that player's own scheduler.
    private void startFoliaTasks() {
        animationTask = scheduler.globalTimer(() -> {
            text.advanceGradient();
            text.advanceTick(animationInterval);
            for (Player player : Bukkit.getOnlinePlayers()) {
                scheduler.runAtEntity(player, () -> {
                    long start = System.nanoTime();
                    tabList.updateListName(player);
                    tabList.updateHeaderFooter(player);
                    benchmark.record("tab-list", System.nanoTime() - start);
                    if (packetSidebar != null) {
                        packetSidebar.update(player);
                    }
                });
            }
        }, animationInterval, animationInterval);

        staticTask = scheduler.globalTimer(() -> {
            long start = System.nanoTime();
            for (Player player : Bukkit.getOnlinePlayers()) {
                ranks.refresh(player);
            }
            tabSorter.update();
            network.update();
            benchmark.record("periodic", System.nanoTime() - start);
        }, INTERVAL_STATIC, INTERVAL_STATIC);
    }

    private void cancelTasks() {
        if (animationTask != null) {
            animationTask.cancel();
            animationTask = null;
        }
        if (staticTask != null) {
            staticTask.cancel();
            staticTask = null;
        }
    }

    // Inline on a classic server; on Folia each player goes to the thread that owns them.
    public void forEachPlayer(Consumer<Player> action) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (scheduler.isFolia()) {
                scheduler.runAtEntity(player, () -> action.accept(player));
            } else {
                action.accept(player);
            }
        }
    }

    public void refreshPlayer(Player player) {
        ranks.refresh(player);
        if (!scoreboards) {
            tabList.updateHeaderFooter(player);
            tabList.updateListName(player);
            return;
        }
        sidebar.update(player);
        tabList.updateHeaderFooter(player);
        tabList.updateListName(player);
        teams.updateSortingFor(player);
        teams.assignEverywhere(player);
        if (belowName.enabled()) {
            belowName.update(player, sidebar.board(player));
        }
        if (showFakeEntries(player)) {
            fakeEntries.update(player, sidebar.board(player));
        }
    }

    // Geyser turns every fake row into a player list entry with a skin of its own, so Bedrock
    // players only get them when the config asks for it.
    private boolean showFakeEntries(Player player) {
        return fakeEntries != null && fakeEntries.enabled() && (bedrockFakeEntries || !Bedrock.is(player));
    }

    public void forget(UUID uuid) {
        sidebar.forget(uuid);
        ranks.forget(uuid);
        tabList.forget(uuid);
        announcements.clear(uuid);
        tabSorter.forget(uuid);
        customLines.remove(uuid);
        network.forget(uuid);
        if (nametagLines != null) {
            nametagLines.forget(uuid);
        }
        if (fakeEntries != null) {
            fakeEntries.forget(uuid);
        }
        Bedrock.forget(uuid);
    }

    public void toggleSidebar(Player player) {
        if (!scoreboards && packetSidebar == null) {
            player.sendMessage(text.parse("&cThe scoreboard is not available on Folia without ProtocolLib."));
            return;
        }
        boolean visible = toggles.toggle(player.getUniqueId());
        toggles.save();
        if (scoreboards) {
            sidebar.update(player);
        } else {
            packetSidebar.update(player);
        }
        player.sendMessage(text.parse(visible
                ? getConfig().getString("scoreboard.toggle-message-shown", "&aScoreboard shown.")
                : getConfig().getString("scoreboard.toggle-message-hidden", "&7Scoreboard hidden.")));
    }

    public void reload() {
        upgradeConfigFile();
        reloadConfig();
        ranks.load(getConfig());
        text.reload();
        Afk.resolve();
        loadBedrock(false);
        network.load();
        network.removeRows();
        if (nametagLines != null) {
            nametagLines.clear();
        }
        tabList.clearCaches();
        startTasks();
        worldFilter.syncAll();

        if (!scoreboards) {
            ranks.clearCache();
            forEachPlayer(this::refreshPlayer);
            return;
        }

        unregisterAllTeams();
        sidebar.clearCaches();
        ranks.clearCache();
        if (fakeEntries != null) {
            fakeEntries.clear();
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            ranks.refresh(player);
            sidebar.update(player);
            tabList.updateHeaderFooter(player);
            teams.updateSortingFor(player);
            if (!belowName.enabled()) {
                belowName.remove(sidebar.board(player));
            }
        }
    }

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

    public Toggles toggles() {
        return toggles;
    }

    public Benchmark benchmark() {
        return benchmark;
    }

    public boolean isPaper() {
        return paper;
    }

    public boolean scoreboards() {
        return scoreboards;
    }

    public java.io.File jarFile() {
        return getFile();
    }

    public PacketSidebar packetSidebar() {
        return packetSidebar;
    }

    public Announcements announcements() {
        return announcements;
    }

    public NetworkTab network() {
        return network;
    }

    // Zeilen aus der API, im Text als %lucktab_line_<id>%. Nicht gesetzt heisst leer.
    public void setCustomLine(Player player, String id, String line) {
        if (line == null) {
            Map<String, String> own = customLines.get(player.getUniqueId());
            if (own != null) {
                own.remove(id);
            }
        } else {
            customLines.computeIfAbsent(player.getUniqueId(), key -> new ConcurrentHashMap<>()).put(id, line);
        }
    }

    public String customLine(Player player, String id) {
        return customLines.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(id, "");
    }

    private String customLines(String line, Player player) {
        if (!line.contains("%lucktab_line_")) {
            return line;
        }
        return CUSTOM_LINE.matcher(line).replaceAll(match ->
                Matcher.quoteReplacement(customLine(player, match.group(1))));
    }

    public WorldTabFilter worldFilter() {
        return worldFilter;
    }

    public SchedulerAdapter scheduler() {
        return scheduler;
    }
}
