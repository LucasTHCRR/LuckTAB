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

package de.empireblocks.luckTAB.display;

import java.util.ArrayList;
import java.util.EnumSet;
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
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedGameProfile;
import de.empireblocks.luckTAB.text.TextRenderer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

// Static info rows in the tab list. There is no Bukkit API for them - the client only shows what
// the player info packet contains - so this needs ProtocolLib. Without it the feature stays off
// and the rest of the plugin is unaffected. Loading this class on a server without ProtocolLib
// throws NoClassDefFoundError, so every caller has to check LuckTAB#hasProtocolLib first.
@SuppressWarnings("deprecation")
public final class FakeTabEntries {

    public static final String TEAM_TOP = "lt_000A_fake";
    public static final String TEAM_BOTTOM = "lt_999Z_fake";

    private static final int NAME_LIMIT = 16;

    private final Plugin plugin;
    private final TextRenderer text;

    // One stable profile per slot, so a refresh updates the existing row instead of stacking up
    // a new one next to it.
    private final Map<Integer, WrappedGameProfile> profiles = new ConcurrentHashMap<>();

    public FakeTabEntries(Plugin plugin, TextRenderer text) {
        this.plugin = plugin;
        this.text = text;
    }

    private ConfigurationSection config() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("tab-list.fake-entries");
        return section != null && section.getBoolean("enabled", false) ? section : null;
    }

    public boolean enabled() {
        return config() != null;
    }

    public void update(Player viewer, Scoreboard board) {
        ConfigurationSection config = config();
        if (config == null) {
            return;
        }

        List<String> entries = config.getStringList("entries");
        boolean top = "top".equalsIgnoreCase(config.getString("position", "bottom"));
        String teamName = top ? TEAM_TOP : TEAM_BOTTOM;
        ensureTeam(board, teamName);

        List<PlayerInfoData> data = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            WrappedGameProfile profile = profiles.computeIfAbsent(i, this::profile);
            String rendered = text.renderLine(entries.get(i), viewer);

            Team team = board.getTeam(teamName);
            if (team != null && !team.hasEntry(profile.getName())) {
                team.addEntry(profile.getName());
            }
            data.add(new PlayerInfoData(profile, config.getInt("ping", 0),
                    EnumWrappers.NativeGameMode.SURVIVAL, WrappedChatComponent.fromLegacyText(rendered)));
        }

        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO);
        packet.getPlayerInfoActions().write(0, EnumSet.of(
                EnumWrappers.PlayerInfoAction.ADD_PLAYER,
                EnumWrappers.PlayerInfoAction.UPDATE_LISTED,
                EnumWrappers.PlayerInfoAction.UPDATE_LATENCY,
                EnumWrappers.PlayerInfoAction.UPDATE_DISPLAY_NAME));
        packet.getPlayerInfoDataLists().write(1, data);
        send(viewer, packet);
    }

    public void remove(Player viewer) {
        if (profiles.isEmpty()) {
            return;
        }

        List<UUID> uuids = new ArrayList<>();
        for (WrappedGameProfile profile : profiles.values()) {
            uuids.add(profile.getUUID());
        }

        PacketContainer packet = new PacketContainer(PacketType.Play.Server.PLAYER_INFO_REMOVE);
        packet.getUUIDLists().write(0, uuids);
        send(viewer, packet);
    }

    private void send(Player viewer, PacketContainer packet) {
        try {
            ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not send the tab list info rows. Disable tab-list.fake-entries if this repeats.",
                    exception);
        }
    }

    // The profile name is what the client matches against scoreboard teams, so it has to be
    // stable, unique and within the 16 character name limit.
    private WrappedGameProfile profile(int index) {
        String name = ("!LT" + index);
        if (name.length() > NAME_LIMIT) {
            name = name.substring(0, NAME_LIMIT);
        }
        return new WrappedGameProfile(UUID.nameUUIDFromBytes(("LuckTAB:" + index).getBytes()), name);
    }

    private void ensureTeam(Scoreboard board, String name) {
        if (board.getTeam(name) == null) {
            board.registerNewTeam(name);
        }
    }

    public void clear() {
        profiles.clear();
    }
}
