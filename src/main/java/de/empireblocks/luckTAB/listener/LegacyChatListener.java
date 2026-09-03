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

        String format = buildFormat(event.getPlayer(), MESSAGE_SENTINEL);
        format = plugin.text().hexToLegacy(format);
        event.setFormat(format.replace(MESSAGE_SENTINEL, "%2$s"));
    }
}
