package de.empireblocks.luckTAB.listener;

import de.empireblocks.luckTAB.LuckTAB;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

/**
 * Formats chat on Spigot, where the format is a {@link String#format} pattern.
 *
 * <p>The message is swapped out for a sentinel first so that a {@code %} inside the
 * rank prefix or a placeholder value can never be mistaken for a format specifier.
 */
@SuppressWarnings("deprecation") // AsyncPlayerChatEvent is the only chat hook Spigot offers
public final class LegacyChatListener extends ChatFormatter implements Listener {

    /** Contains NUL bytes so it cannot collide with anything a player can type. */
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
