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

package de.empireblocks.luckTAB.listener;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.update.UpdateChecker;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerConnectionListener implements Listener {

    private static final long JOIN_DELAY_TICKS = 5L;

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

        plugin.scheduler().runAtEntityLater(player, () -> {
            if (player.isOnline()) {
                plugin.refreshPlayer(player);
                plugin.worldFilter().sync(player);
            }
        }, JOIN_DELAY_TICKS);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        String name = player.getName();

        plugin.forget(player.getUniqueId());
        plugin.worldFilter().forget(player);
        if (plugin.packetSidebar() != null) {
            plugin.packetSidebar().forget(player.getUniqueId());
        }

        if (plugin.scoreboards()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.teams().removeEntryEverywhere(name), QUIT_DELAY_TICKS);
        }
    }
}
