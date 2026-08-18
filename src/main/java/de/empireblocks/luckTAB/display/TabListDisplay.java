package de.empireblocks.luckTAB.display;

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Vanish;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** Header, footer and the per-player display name shown in the tab list. */
public final class TabListDisplay {

    private final Plugin plugin;
    private final TextRenderer text;
    private final RankRegistry ranks;

    public TabListDisplay(Plugin plugin, TextRenderer text, RankRegistry ranks) {
        this.plugin = plugin;
        this.text = text;
        this.ranks = ranks;
    }

    /** Sends the header and footer design for the world the player is currently in. */
    public void updateHeaderFooter(Player player) {
        if (Vanish.isVanished(player)) {
            return;
        }

        ConfigurationSection headerFooter = plugin.getConfig().getConfigurationSection("header-footer");
        if (headerFooter == null || !headerFooter.getBoolean("enabled", true)) {
            return;
        }

        ConfigurationSection designs = headerFooter.getConfigurationSection("designs");
        if (designs == null) {
            return;
        }

        ConfigurationSection design = designs.getConfigurationSection(player.getWorld().getName());
        if (design == null) {
            design = designs.getConfigurationSection("default");
        }
        if (design == null) {
            return;
        }

        player.sendPlayerListHeaderAndFooter(
                text.buildComponent(design.getStringList("header"), player),
                text.buildComponent(design.getStringList("footer"), player));
    }

    /** Applies prefix, name color and suffix to the player's tab list entry. */
    public void updateListName(Player player) {
        if (Vanish.isVanished(player)) {
            player.playerListName(null);
            return;
        }

        RankEntry entry = ranks.cached(player);
        if (entry == null) {
            return;
        }

        float offset = text.gradientOffset();
        String raw = text.gradient(entry.prefix(), offset)
                + entry.colorOrReset()
                + player.getName()
                + text.gradient(entry.suffix(), offset);

        Component name = text.parse(raw);
        if (!name.equals(player.playerListName())) {
            player.playerListName(name);
        }
    }
}
