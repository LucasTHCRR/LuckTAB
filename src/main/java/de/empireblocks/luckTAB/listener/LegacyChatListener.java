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

import de.empireblocks.luckTAB.LuckTAB;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

@SuppressWarnings("deprecation")
public final class LegacyChatListener extends ChatFormatter implements Listener {

    private static final String MESSAGE_SENTINEL = "\0MSG\0";

    public LegacyChatListener(LuckTAB plugin) {
        super(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        if (!chatFormatEnabled()) {
            return;
        }

        String message = applyMentions(event.getMessage(), event.getPlayer());
        if (!message.equals(event.getMessage())) {
            event.setMessage(message);
        }

        String format = buildFormat(event.getPlayer(), MESSAGE_SENTINEL);
        format = gradientsAround(format);
        format = plugin.text().hexToLegacy(format);
        event.setFormat(format.replace(MESSAGE_SENTINEL, "%2$s"));
    }

    // Gradients written straight into chatFormat, with the message kept out of the colouring
    private String gradientsAround(String format) {
        String[] parts = format.split(java.util.regex.Pattern.quote(MESSAGE_SENTINEL), -1);
        for (int i = 0; i < parts.length; i++) {
            parts[i] = plugin.text().gradient(parts[i], plugin.text().gradientOffset());
        }
        return String.join(MESSAGE_SENTINEL, parts);
    }
}
