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
import de.empireblocks.luckTAB.text.PaperText;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

public final class PaperChatListener extends ChatFormatter implements Listener {

    public PaperChatListener(LuckTAB plugin) {
        super(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!chatFormatEnabled()) {
            return;
        }

        Player sender = event.getPlayer();
        String[] parts = formatParts(sender, "");
        Component before = component(parts[0]);
        Component after = component(parts[2]);
        Component name = PaperText.interactive(render(parts[1]),
                hoverText(sender), clickAction(), clickValue(sender));

        Component prefix = before.append(name).append(after);
        event.renderer((source, sourceDisplayName, message, viewer) -> prefix.append(mentions(message, sender)));
    }

    // Mentions are applied to the plain text of the message: the highlight has to replace part of
    // the message, and rewriting a styled component in place would drop the styling anyway.
    private Component mentions(Component message, Player sender) {
        String plain = PaperText.plain(message);
        String highlighted = applyMentions(plain, sender);
        return plain.equals(highlighted) ? message : PaperText.component(highlighted);
    }

    private Component component(String raw) {
        return PaperText.component(render(raw));
    }

    private String render(String raw) {
        return plugin.text().parse(plugin.text().gradient(raw, plugin.text().gradientOffset()));
    }
}
