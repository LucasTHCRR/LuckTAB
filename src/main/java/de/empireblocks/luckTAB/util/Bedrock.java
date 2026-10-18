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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

// Tells Bedrock players that join through Geyser or Floodgate apart from Java players. Floodgate
// is asked first, Geyser second, both through reflection so neither is a compile dependency. The
// answer never changes during a session, so it is looked up once per player.
public final class Bedrock {

    private static final Map<UUID, Boolean> CACHE = new ConcurrentHashMap<>();

    private static volatile Object floodgate;
    private static volatile Method floodgateCheck;
    private static volatile Object geyser;
    private static volatile Method geyserCheck;

    private Bedrock() {
    }

    // Returns the name of the API that was found, or null when neither is installed or the
    // Bedrock handling is switched off in the config.
    public static String resolve(boolean enabled) {
        CACHE.clear();
        floodgate = null;
        floodgateCheck = null;
        geyser = null;
        geyserCheck = null;
        if (!enabled) {
            return null;
        }

        if (Bukkit.getPluginManager().getPlugin("floodgate") != null) {
            try {
                Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                floodgate = api.getMethod("getInstance").invoke(null);
                floodgateCheck = api.getMethod("isFloodgatePlayer", UUID.class);
            } catch (ReflectiveOperationException | LinkageError exception) {
                floodgate = null;
            }
        }

        if (Bukkit.getPluginManager().getPlugin("Geyser-Spigot") != null) {
            try {
                Class<?> api = Class.forName("org.geysermc.geyser.api.GeyserApi");
                geyser = api.getMethod("api").invoke(null);
                geyserCheck = api.getMethod("isBedrockPlayer", UUID.class);
            } catch (ReflectiveOperationException | LinkageError exception) {
                geyser = null;
            }
        }

        if (floodgate != null) {
            return geyser != null ? "Floodgate and Geyser" : "Floodgate";
        }
        return geyser != null ? "Geyser" : null;
    }

    public static boolean available() {
        return floodgate != null || geyser != null;
    }

    public static boolean is(Player player) {
        if (!available()) {
            return false;
        }
        return CACHE.computeIfAbsent(player.getUniqueId(), Bedrock::lookup);
    }

    private static boolean lookup(UUID uuid) {
        return ask(floodgate, floodgateCheck, uuid) || ask(geyser, geyserCheck, uuid);
    }

    private static boolean ask(Object api, Method check, UUID uuid) {
        if (api == null || check == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(check.invoke(api, uuid));
        } catch (ReflectiveOperationException | RuntimeException exception) {
            return false;
        }
    }

    public static void forget(UUID uuid) {
        CACHE.remove(uuid);
    }
}
