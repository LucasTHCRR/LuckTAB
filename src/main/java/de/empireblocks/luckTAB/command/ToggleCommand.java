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

package de.empireblocks.luckTAB.command;

import java.util.List;

import de.empireblocks.luckTAB.LuckTAB;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

// The standalone alias for /lucktab toggle, registered under whatever name the config gives it.
public final class ToggleCommand extends Command {

    private final LuckTAB plugin;

    public ToggleCommand(LuckTAB plugin, String name, List<String> aliases) {
        super(name, "Show or hide the scoreboard", "/" + name, aliases);
        this.plugin = plugin;
        setPermission("lucktab.toggle");
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        // A Command that is not a PluginCommand has to test its own permission: the command map
        // only calls execute().
        if (!testPermission(sender)) {
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.text().parse("&cOnly players have a scoreboard to toggle."));
            return true;
        }
        plugin.toggleSidebar(player);
        return true;
    }
}
