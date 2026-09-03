package de.empireblocks.luckTAB.display;

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.text.TextRenderer;
import de.empireblocks.luckTAB.util.Vanish;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

@SuppressWarnings("deprecation")
public final class TabListDisplay {

    private final Plugin plugin;
    private final TextRenderer text;
    private final RankRegistry ranks;

    public TabListDisplay(Plugin plugin, TextRenderer text, RankRegistry ranks) {
        this.plugin = plugin;
        this.text = text;
        this.ranks = ranks;
    }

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

        player.setPlayerListHeaderFooter(
                text.buildMultiline(design.getStringList("header"), player),
                text.buildMultiline(design.getStringList("footer"), player));
    }

    public void updateListName(Player player) {
        if (Vanish.isVanished(player)) {
            player.setPlayerListName(null);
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

        String name = text.parse(raw);
        if (!name.equals(player.getPlayerListName())) {
            player.setPlayerListName(name);
        }
    }
}
