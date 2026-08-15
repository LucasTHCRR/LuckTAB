package de.empireblocks.luckTAB.listener;

import de.empireblocks.luckTAB.LuckTAB;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Formats chat through Paper's component-based renderer, keeping the message intact. */
public final class PaperChatListener extends ChatFormatter implements Listener {

    public PaperChatListener(LuckTAB plugin) {
        super(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!chatFormatEnabled()) {
            return;
        }

        String format = buildFormat(event.getPlayer(), "");
        Component prefix = plugin.text().parse(plugin.text().gradient(format, plugin.text().gradientOffset()));

        event.renderer((source, sourceDisplayName, message, viewer) -> prefix.append(message));
    }
}
