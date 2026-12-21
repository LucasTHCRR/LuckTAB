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

package de.empireblocks.luckTAB.network;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.PlayerInfoData;
import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.util.Profiles;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

// Zeigt Spieler von anderen Servern als Zeilen in der Tab-Liste. Nur laden, wenn ProtocolLib da ist.
// Die Zeilen haben eine eigene UUID, damit sie dem echten Spieler beim Serverwechsel nicht in die
// Quere kommen.
public final class NetworkRows {

    private final LuckTAB plugin;
    private final Map<UUID, Map<UUID, Roster.Entry>> shown = new ConcurrentHashMap<>();
    private boolean skinsBroken;

    public NetworkRows(LuckTAB plugin) {
        this.plugin = plugin;
    }

    static UUID rowId(UUID player) {
        return UUID.nameUUIDFromBytes(("LuckTAB:network:" + player).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    String[] skinOf(Player player) {
        try {
            return Profiles.skinOf(player);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            skinWarning(exception);
        }
        return new String[] {"", ""};
    }

    void update(Player viewer, List<Roster.Entry> remote) {
        Map<UUID, Roster.Entry> before = shown.computeIfAbsent(viewer.getUniqueId(), id -> new ConcurrentHashMap<>());
        Map<UUID, Roster.Entry> now = new HashMap<>();
        List<PlayerInfoData> added = new ArrayList<>();
        List<PlayerInfoData> changed = new ArrayList<>();
        List<Roster.Entry> gone = new ArrayList<>();

        for (Roster.Entry entry : remote) {
            now.put(entry.id(), entry);
            Roster.Entry old = before.get(entry.id());
            if (old == null) {
                added.add(row(entry));
            } else if (!old.skin().equals(entry.skin()) || !old.name().equals(entry.name())) {
                gone.add(old);
                added.add(row(entry));
            } else if (!old.display().equals(entry.display()) || old.ping() != entry.ping()) {
                changed.add(row(entry));
            }
            if (plugin.scoreboards()) {
                sort(viewer, entry);
            }
        }
        for (Roster.Entry entry : before.values()) {
            if (!now.containsKey(entry.id())) {
                gone.add(entry);
                if (plugin.scoreboards()) {
                    unsort(viewer, entry);
                }
            }
        }
        before.keySet().retainAll(now.keySet());
        before.putAll(now);

        sendRemove(viewer, gone);
        if (!added.isEmpty()) {
            send(viewer, info(added, EnumSet.of(EnumWrappers.PlayerInfoAction.ADD_PLAYER,
                    EnumWrappers.PlayerInfoAction.UPDATE_LISTED, EnumWrappers.PlayerInfoAction.UPDATE_LATENCY,
                    EnumWrappers.PlayerInfoAction.UPDATE_DISPLAY_NAME)));
        }
        if (!changed.isEmpty()) {
            send(viewer, info(changed, EnumSet.of(EnumWrappers.PlayerInfoAction.UPDATE_LATENCY,
                    EnumWrappers.PlayerInfoAction.UPDATE_DISPLAY_NAME)));
        }
    }

    // Ueber die Rang-Teams stehen die Zeilen zwischen den eigenen Spielern desselben Rangs
    private void sort(Player viewer, Roster.Entry entry) {
        Scoreboard board = viewer.getScoreboard();
        String name = new de.empireblocks.luckTAB.rank.RankEntry(entry.group(), "", "", "", entry.order()).teamName();
        Team team = plugin.teams().teamOrCreate(board, name);
        if (!team.hasEntry(entry.name()) && Bukkit.getPlayerExact(entry.name()) == null) {
            plugin.teams().removeEntry(board, entry.name());
            team.addEntry(entry.name());
        }
    }

    private void unsort(Player viewer, Roster.Entry entry) {
        if (Bukkit.getPlayerExact(entry.name()) == null) {
            plugin.teams().removeEntry(viewer.getScoreboard(), entry.name());
        }
    }

    private PlayerInfoData row(Roster.Entry entry) {
        return Profiles.row(rowId(entry.id()), entry.name(), entry.skin(), entry.signature(), entry.ping(),
                entry.display());
    }

    private void skinWarning(Throwable cause) {
        if (!skinsBroken) {
            skinsBroken = true;
            plugin.getLogger().warning("network: skins of players on other servers cannot be shown: " + cause);
        }
    }

    private PacketContainer info(List<PlayerInfoData> rows, EnumSet<EnumWrappers.PlayerInfoAction> actions) {
        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
        packet.getPlayerInfoActions().write(0, actions);
        packet.getPlayerInfoDataLists().write(1, rows);
        return packet;
    }

    private void sendRemove(Player viewer, List<Roster.Entry> gone) {
        if (gone.isEmpty()) {
            return;
        }
        List<UUID> ids = new ArrayList<>();
        gone.forEach(entry -> ids.add(rowId(entry.id())));
        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO_REMOVE);
        packet.getUUIDLists().write(0, ids);
        send(viewer, packet);
    }

    void remove(Player viewer) {
        Map<UUID, Roster.Entry> before = shown.remove(viewer.getUniqueId());
        if (before == null || before.isEmpty()) {
            return;
        }
        sendRemove(viewer, new ArrayList<>(before.values()));
        if (plugin.scoreboards()) {
            before.values().forEach(entry -> unsort(viewer, entry));
        }
    }

    void forget(UUID viewer) {
        shown.remove(viewer);
    }

    private void send(Player viewer, PacketContainer packet) {
        try {
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING, "Could not send the network tab list rows.", exception);
        }
    }
}
