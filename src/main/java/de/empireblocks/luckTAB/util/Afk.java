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

package de.empireblocks.luckTAB.util;

import java.lang.reflect.Method;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

// AFK state from whatever is installed. Every provider is reached by reflection so that none of
// them becomes a compile or runtime dependency: a server without EssentialsX, CMI or Purpur just
// reports "not AFK".
public final class Afk {

    private static Method essentialsGetUser;
    private static Method essentialsUserIsAfk;
    private static Method cmiGetUser;
    private static Method cmiUserIsAfk;
    private static Method purpurIsAfk;
    private static boolean resolved;

    private Afk() {
    }

    public static synchronized void resolve() {
        essentialsGetUser = null;
        essentialsUserIsAfk = null;
        cmiGetUser = null;
        cmiUserIsAfk = null;
        purpurIsAfk = null;
        resolved = true;

        resolveEssentials();
        resolveCmi();
        resolvePurpur();
    }

    private static void resolveEssentials() {
        Object essentials = Bukkit.getPluginManager().getPlugin("Essentials");
        if (essentials == null) {
            return;
        }
        try {
            essentialsGetUser = essentials.getClass().getMethod("getUser", Player.class);
            essentialsUserIsAfk = essentialsGetUser.getReturnType().getMethod("isAfk");
        } catch (ReflectiveOperationException exception) {
            essentialsGetUser = null;
            essentialsUserIsAfk = null;
        }
    }

    private static void resolveCmi() {
        if (Bukkit.getPluginManager().getPlugin("CMI") == null) {
            return;
        }
        try {
            Class<?> api = Class.forName("com.Zrips.CMI.PlayerManager");
            Class<?> instance = Class.forName("com.Zrips.CMI.CMI");
            cmiGetUser = api.getMethod("getUser", Player.class);
            cmiUserIsAfk = cmiGetUser.getReturnType().getMethod("isAfk");
            // Touch the singleton class so a shaded or renamed CMI fails here, not later.
            instance.getMethod("getInstance");
        } catch (ReflectiveOperationException exception) {
            cmiGetUser = null;
            cmiUserIsAfk = null;
        }
    }

    private static void resolvePurpur() {
        try {
            purpurIsAfk = Player.class.getMethod("isAfk");
        } catch (NoSuchMethodException exception) {
            purpurIsAfk = null;
        }
    }

    public static boolean isAfk(Player player) {
        if (!resolved) {
            resolve();
        }
        return essentialsAfk(player) || cmiAfk(player) || purpurAfk(player);
    }

    private static boolean essentialsAfk(Player player) {
        if (essentialsGetUser == null || essentialsUserIsAfk == null) {
            return false;
        }
        try {
            Object plugin = Bukkit.getPluginManager().getPlugin("Essentials");
            Object user = essentialsGetUser.invoke(plugin, player);
            return user != null && Boolean.TRUE.equals(essentialsUserIsAfk.invoke(user));
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }

    private static boolean cmiAfk(Player player) {
        if (cmiGetUser == null || cmiUserIsAfk == null) {
            return false;
        }
        try {
            Class<?> cmi = Class.forName("com.Zrips.CMI.CMI");
            Object instance = cmi.getMethod("getInstance").invoke(null);
            Object manager = cmi.getMethod("getPlayerManager").invoke(instance);
            Object user = cmiGetUser.invoke(manager, player);
            return user != null && Boolean.TRUE.equals(cmiUserIsAfk.invoke(user));
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }

    private static boolean purpurAfk(Player player) {
        if (purpurIsAfk == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(purpurIsAfk.invoke(player));
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }
}
