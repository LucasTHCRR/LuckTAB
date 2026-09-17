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

import java.io.File;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

// Remembers which players turned their sidebar off. A flat file rather than the
// PersistentDataContainer: the container only exists on Paper, and the toggle has to survive
// a rejoin on Spigot too.
public final class Toggles {

    private static final String FILE_NAME = "toggles.yml";
    private static final String KEY = "sidebar-hidden";

    private final Plugin plugin;
    private final File file;
    private final Set<UUID> hidden = ConcurrentHashMap.newKeySet();

    private volatile boolean dirty;

    public Toggles(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), FILE_NAME);
    }

    public void load() {
        hidden.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        for (String raw : config.getStringList(KEY)) {
            try {
                hidden.add(UUID.fromString(raw));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Ignoring malformed UUID in " + FILE_NAME + ": " + raw);
            }
        }
    }

    public boolean hidden(UUID uuid) {
        return hidden.contains(uuid);
    }

    // Returns the new state: true when the sidebar is now visible.
    public boolean toggle(UUID uuid) {
        boolean nowVisible = hidden.remove(uuid);
        if (!nowVisible) {
            hidden.add(uuid);
        }
        dirty = true;
        return nowVisible;
    }

    public void save() {
        if (!dirty) {
            return;
        }
        dirty = false;

        YamlConfiguration config = new YamlConfiguration();
        config.set(KEY, hidden.stream().map(UUID::toString).toList());
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                throw new IOException("Cannot create " + plugin.getDataFolder());
            }
            config.save(file);
        } catch (IOException exception) {
            dirty = true;
            plugin.getLogger().log(Level.WARNING, "Could not save " + FILE_NAME, exception);
        }
    }
}
