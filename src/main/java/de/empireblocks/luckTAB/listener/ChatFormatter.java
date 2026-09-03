package de.empireblocks.luckTAB.listener;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.text.TextRenderer;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.entity.Player;

abstract class ChatFormatter {

    static final String DEFAULT_FORMAT = "%chatPrefix%%playerName% &8» &7%message%";

    final LuckTAB plugin;

    ChatFormatter(LuckTAB plugin) {
        this.plugin = plugin;
    }

    boolean chatFormatEnabled() {
        return plugin.getConfig().getBoolean("useChatFormat", true);
    }

    String buildFormat(Player player, String messageToken) {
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
                .replace("%playerName%", nameColor + player.getName());

        format = text.plainPlaceholders(format, player);
        format = text.pingColorPlaceholder(format, player);
        if (text.placeholderApiPresent()) {
            format = PlaceholderAPI.setPlaceholders(player, format);
        }
        return format;
    }
}
