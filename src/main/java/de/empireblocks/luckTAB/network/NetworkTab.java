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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.util.Bedrock;
import de.empireblocks.luckTAB.util.Vanish;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

// Eine Tab-Liste fuer alle Server hinter dem Proxy. Die Server tauschen ihre Spieler direkt ueber
// den BungeeCord-Kanal aus, auf dem Proxy muss dafuer kein Plugin liegen.
public final class NetworkTab implements PluginMessageListener {

    private static final String CHANNEL = "BungeeCord";
    private static final String SUBCHANNEL = "LuckTAB";
    private static final int SEND_EVERY = 2;
    private static final int SKINS_EVERY = 15;
    private static final Pattern ONLINE = Pattern.compile("%online_([A-Za-z0-9_-]+)%");

    private final LuckTAB plugin;
    private final NetworkRows rows;
    private final UUID instance = UUID.randomUUID();
    private final NetworkState state = new NetworkState();
    private final Map<UUID, Roster.Entry> local = new ConcurrentHashMap<>();
    private final Set<UUID> skinsSent = ConcurrentHashMap.newKeySet();

    private volatile Map<String, Integer> counts = Map.of();
    private volatile boolean active;
    private volatile boolean sendSkins = true;
    private volatile String serverName = "";
    private volatile long lastWarning;
    private long round;

    // rows ist null, wenn ProtocolLib fehlt. Dann gibt es nur die Zaehler.
    public NetworkTab(LuckTAB plugin, NetworkRows rows) {
        this.plugin = plugin;
        this.rows = rows;
    }

    public void load() {
        boolean wanted = plugin.getConfig().getBoolean("network.enabled", false);
        String name = plugin.getConfig().getString("network.server-name", "");
        if (wanted && (name == null || !Roster.SERVER_NAME.matcher(name).matches())) {
            plugin.getLogger().warning("network.server-name is missing or invalid (letters, digits, _ and -)."
                    + " The network tab list stays off.");
            wanted = false;
        }
        serverName = wanted ? name : "";
        if (wanted == active) {
            return;
        }

        active = wanted;
        var messenger = Bukkit.getMessenger();
        if (wanted) {
            messenger.registerOutgoingPluginChannel(plugin, CHANNEL);
            messenger.registerIncomingPluginChannel(plugin, CHANNEL, this);
            if (rows == null) {
                plugin.getLogger().warning("network: without ProtocolLib only the online counters work.");
            }
        } else {
            messenger.unregisterOutgoingPluginChannel(plugin, CHANNEL);
            messenger.unregisterIncomingPluginChannel(plugin, CHANNEL, this);
            state.clear();
            counts = Map.of();
            removeRows();
        }
    }

    public boolean active() {
        return active;
    }

    // Alle 40 Ticks, auf Folia im globalen Thread
    public void update() {
        if (!active) {
            return;
        }
        long now = System.currentTimeMillis();
        state.expire(now);
        plugin.forEachPlayer(this::read);

        Set<UUID> online = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            online.add(player.getUniqueId());
        }
        local.keySet().retainAll(online);

        Map<String, Integer> fresh = new ConcurrentHashMap<>();
        for (String server : state.locations(online::contains).values()) {
            fresh.merge(server.toLowerCase(Locale.ROOT), 1, Integer::sum);
        }
        fresh.put(serverName.toLowerCase(Locale.ROOT), online.size());
        counts = fresh;

        if (round++ % SEND_EVERY == 0) {
            send(now);
        }
        if (rows != null && plugin.getConfig().getBoolean("network.show-players", true)) {
            List<Roster.Entry> remote = state.remote(online::contains);
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!Bedrock.is(viewer) || plugin.getConfig().getBoolean("bedrock.fake-entries", false)) {
                    rows.update(viewer, remote);
                }
            }
        } else {
            removeRows();
        }
    }

    private void read(Player player) {
        if (Vanish.isVanished(player)) {
            local.remove(player.getUniqueId());
            return;
        }
        RankEntry rank = plugin.ranks().cached(player);
        String[] skin = rows == null ? new String[] {"", ""} : rows.skinOf(player);
        local.put(player.getUniqueId(), new Roster.Entry(player.getUniqueId(), player.getName(),
                plugin.tabList().stillName(player), rank == null ? "" : rank.group(),
                rank == null ? 999 : Math.min(999, rank.sortOrder()), player.getPing(), skin[0], skin[1]));
    }

    private void send(long now) {
        Player carrier = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        if (carrier == null) {
            skinsSent.clear();
            return;
        }

        boolean all = sendSkins || round % (SEND_EVERY * SKINS_EVERY) == 1;
        sendSkins = false;
        List<Roster.Entry> entries = new ArrayList<>();
        for (Roster.Entry entry : local.values()) {
            // Skins sind gross und gehen nur an neue Server, bei neuen Spielern und ab und zu mit
            boolean withSkin = skinsSent.add(entry.id()) || all;
            entries.add(withSkin ? entry : new Roster.Entry(entry.id(), entry.name(), entry.display(), entry.group(),
                    entry.order(), entry.ping(), "", ""));
        }
        skinsSent.retainAll(local.keySet());

        try {
            List<byte[]> packets = new ArrayList<>();
            for (byte[] part : Roster.encode(instance, serverName, now, entries)) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeUTF("Forward");
                out.writeUTF("ALL");
                out.writeUTF(SUBCHANNEL);
                out.writeShort(part.length);
                out.write(part);
                packets.add(bytes.toByteArray());
            }
            for (byte[] packet : packets) {
                carrier.sendPluginMessage(plugin, CHANNEL, packet);
            }
        } catch (IOException | RuntimeException exception) {
            warn("Could not send the player list to the other servers: " + exception);
        }
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!active) {
            return;
        }
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(message));
            if (!SUBCHANNEL.equals(in.readUTF())) {
                return;
            }
            byte[] data = new byte[in.readUnsignedShort()];
            in.readFully(data);
            Roster.Part part = Roster.decode(data);
            if (part.instance().equals(instance)) {
                return;
            }
            if (part.server().equalsIgnoreCase(serverName)) {
                warn("Another server also uses network.server-name '" + serverName + "', every server needs its own.");
                return;
            }
            if (state.accept(part, System.currentTimeMillis())) {
                sendSkins = true;
            }
        } catch (IOException exception) {
            warn("Ignored a broken player list from another server: " + exception.getMessage());
        }
    }

    // Hoechstens einmal pro Minute, sonst laeuft die Konsole voll
    private void warn(String text) {
        long now = System.currentTimeMillis();
        if (now - lastWarning > 60_000L) {
            lastWarning = now;
            plugin.getLogger().warning(text);
        }
    }

    public String placeholders(String text) {
        if (!active || (!text.contains("%online_") && !text.contains("%network_online%"))) {
            return text;
        }
        Matcher matcher = ONLINE.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(result, String.valueOf(online(matcher.group(1))));
        }
        matcher.appendTail(result);
        return result.toString().replace("%network_online%", String.valueOf(total()));
    }

    public int online(String server) {
        return counts.getOrDefault(server.toLowerCase(Locale.ROOT), 0);
    }

    public int total() {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    public void forget(UUID uuid) {
        local.remove(uuid);
        if (rows != null) {
            rows.forget(uuid);
        }
    }

    // Beim Neuladen verschwinden die Teams, also muessen auch die Zeilen neu aufgebaut werden
    public void removeRows() {
        if (rows != null) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                rows.remove(viewer);
            }
        }
    }
}
