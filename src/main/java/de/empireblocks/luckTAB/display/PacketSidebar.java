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

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.reflect.StructureModifier;
import com.comphenix.protocol.wrappers.WrappedChatComponent;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.text.PaperText;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Toggles;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;

// The sidebar on Folia, where Bukkit scoreboards are not allowed: the same designs, pages and
// conditional lines, sent as packets through ProtocolLib. Only the sidebar, no name tags.
public final class PacketSidebar {

    private static final String OBJECTIVE = "lucktab_pkt";
    private static final int MODE_CREATE = 0;
    private static final int MODE_REMOVE = 1;
    private static final int SLOT_SIDEBAR = 1;

    private final LuckTAB plugin;
    private final TextRenderer text;
    private final SidebarDisplay designs;
    private final Toggles toggles;
    private final ProtocolManager manager = ProtocolLibrary.getProtocolManager();
    private final Map<UUID, List<String>> shown = new ConcurrentHashMap<>();
    private final Object blankFormat;

    public PacketSidebar(LuckTAB plugin, TextRenderer text, SidebarDisplay designs, Toggles toggles) {
        this.plugin = plugin;
        this.text = text;
        this.designs = designs;
        this.toggles = toggles;
        this.blankFormat = blankFormat();
    }

    private static Object blankFormat() {
        try {
            Class<?> type = Class.forName("net.minecraft.network.chat.numbers.BlankFormat");
            Field field = type.getField("INSTANCE");
            return field.get(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    public void update(Player player) {
        ConfigurationSection design = designs.design(player);
        if (design == null || toggles.hidden(player.getUniqueId())) {
            remove(player);
            return;
        }

        boolean hideNumbers = plugin.getConfig().getBoolean("scoreboard.hide-numbers", true);
        List<String> lines = designs.visibleLines(design, player);
        List<String> state = new ArrayList<>();
        state.add(text.renderLine(design.getString("title", "&6&lServer"), player));
        state.addAll(lines);

        List<String> before = shown.get(player.getUniqueId());
        if (state.equals(before)) {
            return;
        }

        // A changed line count means a new objective, a plain change only resends the scores
        if (before == null || before.size() != state.size()) {
            send(player, objective(MODE_REMOVE, state.get(0), hideNumbers));
            send(player, objective(MODE_CREATE, state.get(0), hideNumbers));
            send(player, display());
        } else if (!state.get(0).equals(before.get(0))) {
            send(player, objective(2, state.get(0), hideNumbers));
        }
        for (int i = 0; i < lines.size(); i++) {
            if (before == null || before.size() != state.size() || !lines.get(i).equals(before.get(i + 1))) {
                send(player, score(i, lines.size() - i, lines.get(i), hideNumbers));
            }
        }
        shown.put(player.getUniqueId(), state);
    }

    public void remove(Player player) {
        if (shown.remove(player.getUniqueId()) != null) {
            send(player, objective(MODE_REMOVE, "", false));
        }
    }

    public void forget(UUID uuid) {
        shown.remove(uuid);
    }

    private PacketContainer objective(int mode, String title, boolean hideNumbers) {
        PacketContainer packet = manager.createPacket(PacketType.Play.Server.SCOREBOARD_OBJECTIVE);
        packet.getStrings().write(0, OBJECTIVE);
        packet.getIntegers().write(0, mode);
        packet.getChatComponents().write(0, component(title));
        if (hideNumbers && blankFormat != null) {
            writeOptional(packet, 0, blankFormat);
        }
        return packet;
    }

    private PacketContainer display() {
        PacketContainer packet = manager.createPacket(PacketType.Play.Server.SCOREBOARD_DISPLAY_OBJECTIVE);
        packet.getStrings().write(0, OBJECTIVE);
        StructureModifier<Integer> numbers = packet.getIntegers();
        if (numbers.size() > 0) {
            numbers.write(0, SLOT_SIDEBAR);
        } else {
            writeSlot(packet);
        }
        return packet;
    }

    // 1.20.2 and later: the slot is an enum of its own
    private void writeSlot(PacketContainer packet) {
        try {
            Class<?> type = Class.forName("net.minecraft.world.scores.DisplaySlot");
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object sidebar = Enum.valueOf((Class<Enum>) type, "SIDEBAR");
            packet.getModifier().withType(type).write(0, sidebar);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().warning("Sidebar slot could not be set: " + e.getMessage());
        }
    }

    private PacketContainer score(int index, int value, String line, boolean hideNumbers) {
        PacketContainer packet = manager.createPacket(PacketType.Play.Server.SCOREBOARD_SCORE);
        packet.getStrings().write(0, "lt_line_" + index);
        packet.getStrings().write(1, OBJECTIVE);
        packet.getIntegers().write(0, value);
        writeOptional(packet, 0, component(line).getHandle());
        if (hideNumbers && blankFormat != null) {
            writeOptional(packet, 1, blankFormat);
        }
        return packet;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void writeOptional(PacketContainer packet, int index, Object value) {
        StructureModifier<Optional> optionals = packet.getModifier().withType(Optional.class);
        if (optionals.size() > index) {
            optionals.write(index, Optional.of(value));
        }
    }

    private WrappedChatComponent component(String legacy) {
        return WrappedChatComponent.fromJson(GsonComponentSerializer.gson().serialize(PaperText.component(legacy)));
    }

    private void send(Player player, PacketContainer packet) {
        try {
            manager.sendServerPacket(player, packet);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Sidebar packet failed: " + e.getMessage());
        }
    }
}
