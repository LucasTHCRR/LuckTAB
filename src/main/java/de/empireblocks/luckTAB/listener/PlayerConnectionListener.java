package de.empireblocks.luckTAB.listener;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.update.UpdateChecker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Sets a joining player up and cleans up after they leave. */
public final class PlayerConnectionListener implements Listener {

    /** Ticks to wait after join so other plugins can finish their own setup. */
    private static final long JOIN_DELAY_TICKS = 5L;
    /** Ticks to wait after quit so the player is really gone from the player list. */
    private static final long QUIT_DELAY_TICKS = 1L;

    private final LuckTAB plugin;

    public PlayerConnectionListener(LuckTAB plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        String update = plugin.updateChecker().availableVersion();
        if (update != null && player.isOp()) {
            player.sendMessage(plugin.text().parse("&6[LuckTAB] &eNew version available: &f" + update));
            player.sendMessage(plugin.text().parse("&6[LuckTAB] &eDownload: &f" + UpdateChecker.PROJECT_URL));
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                plugin.refreshPlayer(player);
            }
        }, JOIN_DELAY_TICKS);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        String name = player.getName();

        plugin.sidebar().forget(player.getUniqueId());
        plugin.ranks().forget(player.getUniqueId());

        Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.teams().removeEntryEverywhere(name), QUIT_DELAY_TICKS);
    }
}
