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

package de.empireblocks.luckTAB.update;

import org.bukkit.Bukkit;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.updaterapi.PluginUpdates;

// auto-update: true legt eine neuere Version in den Update-Ordner, aktiv wird sie beim naechsten Start
public final class AutoUpdate {

    private AutoUpdate() {}

    public static void run(LuckTAB plugin) {
        if (!plugin.getConfig().getBoolean("auto-update", false)) {
            return;
        }
        PluginUpdates.autoUpdate(
                PluginUpdates.of("LuckTAB", "LucasTHCR", plugin.getDescription().getVersion(), plugin.jarFile(),
                                Bukkit.getUpdateFolderFile(), plugin.getLogger())
                        .contactUrl("https://paperstream.dev").modrinth("MzWKBKRk").hangar("LucasTHCR", "LuckTAB"),
                plugin.scheduler()::runAsync);
    }
}
