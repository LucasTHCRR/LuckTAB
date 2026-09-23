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

package de.empireblocks.luckTAB.listener;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.text.TextRenderer;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

abstract class ChatFormatter {

    static final String DEFAULT_FORMAT = "%chatPrefix%%playerName% &8» &7%message%";
    static final String NAME_TOKEN = "%playerName%";

    private static final Pattern MENTION_PATTERN = Pattern.compile("@([A-Za-z0-9_]{3,16})");

    final LuckTAB plugin;

    ChatFormatter(LuckTAB plugin) {
        this.plugin = plugin;
    }

    boolean chatFormatEnabled() {
        return plugin.getConfig().getBoolean("useChatFormat", true);
    }

    String buildFormat(Player player, String messageToken) {
        String[] parts = formatParts(player, messageToken);
        return parts[0] + parts[1] + parts[2];
    }

    // The format split into the part before the player name, the name itself and the rest. The
    // hover card and the click action are attached to the middle part only.
    String[] formatParts(Player player, String messageToken) {
        TextRenderer text = plugin.text();
        float offset = text.gradientOffset();

        RankEntry rank = plugin.ranks().cachedOrLookup(player);
        String prefix = rank != null ? text.gradient(rank.prefix(), offset) : "";
        String suffix = rank != null ? text.gradient(rank.suffix(), offset) : "";
        String nameColor = rank != null ? rank.colorOrReset() : "&r";

        String format = plugin.getConfig().getString("chatFormat", DEFAULT_FORMAT);
        format = format.replace("%message%", messageToken)
                .replace("%chatPrefix%", prefix)
                .replace("%chatSuffix%", suffix)
                .replace("%chatBadges%", plugin.ranks().badges(player));

        format = resolve(format, player);

        int index = format.indexOf(NAME_TOKEN);
        if (index < 0) {
            return new String[] {format, "", ""};
        }
        return new String[] {
                format.substring(0, index),
                nameColor + player.getName(),
                format.substring(index + NAME_TOKEN.length())
        };
    }

    private String resolve(String format, Player player) {
        TextRenderer text = plugin.text();
        String resolved = text.animations().apply(format, text.tick());
        resolved = text.plainPlaceholders(resolved, player);
        resolved = text.pingColorPlaceholder(resolved, player);
        if (text.placeholderApiPresent()) {
            resolved = PlaceholderAPI.setPlaceholders(player, resolved);
        }
        return resolved;
    }

    ConfigurationSection chat() {
        return plugin.getConfig().getConfigurationSection("chat");
    }

    String hoverText(Player player) {
        ConfigurationSection chat = chat();
        if (chat == null) {
            return "";
        }
        List<String> lines = chat.getStringList("hover");
        return lines.isEmpty() ? "" : plugin.text().renderLine(String.join("\n", lines), player);
    }

    String clickAction() {
        ConfigurationSection chat = chat();
        return chat == null ? "" : chat.getString("click.action", "suggest_command");
    }

    String clickValue(Player player) {
        ConfigurationSection chat = chat();
        if (chat == null) {
            return "";
        }
        String value = chat.getString("click.value", "");
        return value == null || value.isEmpty() ? "" : value.replace("%player%", player.getName());
    }

    // Highlights every "@name" that belongs to an online player and pings that player once. Only
    // the highlight itself is colorized, so the rest of the message stays exactly as typed and a
    // player cannot smuggle color codes in through it.
    String applyMentions(String message, Player sender) {
        ConfigurationSection chat = chat();
        if (chat == null || !chat.getBoolean("mentions.enabled", true)) {
            return message;
        }

        String permission = chat.getString("mentions.permission", "");
        if (permission != null && !permission.isEmpty() && !sender.hasPermission(permission)) {
            return message;
        }

        String format = chat.getString("mentions.format", "&e@%player%&r");
        Matcher matcher = MENTION_PATTERN.matcher(message);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            Player target = findOnline(matcher.group(1));
            if (target == null) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(matcher.group(0)));
                continue;
            }
            notifyMentioned(target, chat);
            matcher.appendReplacement(result, Matcher.quoteReplacement(
                    plugin.text().hexToLegacy(format.replace("%player%", target.getName()))));
        }

        matcher.appendTail(result);
        return result.toString();
    }

    private Player findOnline(String name) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return online;
            }
        }
        return null;
    }

    // Chat events are asynchronous, playing a sound is not, so the ping goes back onto the main
    // thread.
    private void notifyMentioned(Player target, ConfigurationSection chat) {
        String sound = chat.getString("mentions.sound", "ENTITY_EXPERIENCE_ORB_PICKUP");
        if (sound == null || sound.isEmpty()) {
            return;
        }

        float volume = (float) chat.getDouble("mentions.volume", 1.0D);
        float pitch = (float) chat.getDouble("mentions.pitch", 1.0D);
        plugin.scheduler().runAtEntity(target, () -> playSound(target, sound, volume, pitch));
    }

    @SuppressWarnings("deprecation")
    private void playSound(Player target, String sound, float volume, float pitch) {
        if (!target.isOnline()) {
            return;
        }
        try {
            target.playSound(target.getLocation(),
                    Sound.valueOf(sound.toUpperCase(Locale.ROOT)), volume, pitch);
        } catch (IllegalArgumentException exception) {
            // Sound names move between Minecraft versions; fall back to the string overload,
            // which passes the key straight to the client.
            target.playSound(target.getLocation(), sound.toLowerCase(Locale.ROOT), volume, pitch);
        }
    }
}
