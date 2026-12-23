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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.util.Bedrock;
import de.empireblocks.luckTAB.util.Vanish;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

// Zusatzzeilen ueber dem Namen als Text-Display. Auf dem Server sitzt das Display nicht auf dem
// Spieler, sonst wuerden Teleports scheitern. Nur die Clients bekommen gesagt, dass es dort sitzt.
@SuppressWarnings("deprecation")
public final class NametagLines {

    private static final double VIEW_DISTANCE_SQUARED = 96.0 * 96.0;

    private static final class Tag {
        final TextDisplay display;
        final Set<UUID> viewers = new HashSet<>();
        String text = "";

        Tag(TextDisplay display) {
            this.display = display;
        }
    }

    private final LuckTAB plugin;
    private final Map<UUID, Tag> tags = new ConcurrentHashMap<>();

    public NametagLines(LuckTAB plugin) {
        this.plugin = plugin;
    }

    public void update() {
        List<String> lines = plugin.getConfig().getStringList("nametags.extra-lines");
        if (lines.isEmpty()) {
            clear();
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            String text = visible(player) ? render(lines, player) : "";
            if (text.isEmpty()) {
                hide(player.getUniqueId());
            } else {
                show(player, text);
            }
        }
    }

    private boolean visible(Player player) {
        return !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && !player.isSneaking()
                && !player.isInvisible() && !player.hasPotionEffect(PotionEffectType.INVISIBILITY)
                && !Vanish.isVanished(player) && !plugin.teams().hideNameTag(player);
    }

    private String render(List<String> lines, Player player) {
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            if (!plugin.text().allPlaceholdersBlank(line, player)) {
                result.add(plugin.text().renderLine(line, player));
            }
        }
        return String.join("\n", result);
    }

    private void show(Player player, String text) {
        Tag tag = tags.get(player.getUniqueId());
        Location location = player.getLocation();
        location.setPitch(0.0F);
        location.setYaw(0.0F);
        if (tag != null && (!tag.display.isValid() || !tag.display.getWorld().equals(player.getWorld()))) {
            hide(player.getUniqueId());
            tag = null;
        }
        if (tag == null) {
            tag = new Tag(spawn(location));
            tags.put(player.getUniqueId(), tag);
        } else {
            tag.display.teleport(location);
        }
        if (!text.equals(tag.text)) {
            tag.text = text;
            tag.display.setText(text);
        }

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            boolean sees = !viewer.equals(player) && !Bedrock.is(viewer) && viewer.canSee(player)
                    && viewer.getWorld().equals(player.getWorld())
                    && viewer.getLocation().distanceSquared(location) < VIEW_DISTANCE_SQUARED;
            if (sees) {
                if (tag.viewers.add(viewer.getUniqueId())) {
                    viewer.showEntity(plugin, tag.display);
                }
                mount(viewer, player, tag.display);
            } else if (tag.viewers.remove(viewer.getUniqueId())) {
                viewer.hideEntity(plugin, tag.display);
            }
        }
    }

    private TextDisplay spawn(Location location) {
        float height = (float) plugin.getConfig().getDouble("nametags.extra-lines-height", 0.5);
        return location.getWorld().spawn(location, TextDisplay.class, display -> {
            display.setPersistent(false);
            display.setVisibleByDefault(false);
            display.setBillboard(Display.Billboard.CENTER);
            display.setSeeThrough(true);
            display.setTransformation(new Transformation(new Vector3f(0.0F, height, 0.0F), new AxisAngle4f(),
                    new Vector3f(1.0F, 1.0F, 1.0F), new AxisAngle4f()));
        });
    }

    // Wird jede Runde wiederholt: Wer den Spieler gerade erst sieht, hat das Paket noch nicht
    private void mount(Player viewer, Player player, TextDisplay display) {
        List<Entity> passengers = player.getPassengers();
        int[] ids = new int[passengers.size() + 1];
        for (int i = 0; i < passengers.size(); i++) {
            ids[i] = passengers.get(i).getEntityId();
        }
        ids[passengers.size()] = display.getEntityId();
        PacketContainer packet = new PacketContainer(PacketType.Play.Server.MOUNT);
        packet.getIntegers().write(0, player.getEntityId());
        packet.getIntegerArrays().write(0, ids);
        ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, packet);
    }

    private void hide(UUID uuid) {
        Tag tag = tags.remove(uuid);
        if (tag != null) {
            tag.display.remove();
        }
    }

    public void forget(UUID uuid) {
        hide(uuid);
        tags.values().forEach(other -> other.viewers.remove(uuid));
    }

    public void clear() {
        for (UUID uuid : List.copyOf(tags.keySet())) {
            hide(uuid);
        }
    }
}
