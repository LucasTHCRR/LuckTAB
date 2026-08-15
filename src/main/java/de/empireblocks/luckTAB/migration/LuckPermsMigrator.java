package de.empireblocks.luckTAB.migration;

import java.util.ArrayList;
import java.util.List;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.PrefixNode;
import net.luckperms.api.node.types.SuffixNode;
import net.luckperms.api.node.types.WeightNode;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

/** Moves prefixes and suffixes between the plugin config and LuckPerms group meta. */
public final class LuckPermsMigrator {

    /** Weight given to the highest rank; every following rank drops by {@link #WEIGHT_STEP}. */
    private static final int WEIGHT_TOP = 200;
    private static final int WEIGHT_STEP = 10;
    private static final int WEIGHT_MIN = 10;
    /** Priority used by older versions, cleared alongside the current one. */
    private static final int LEGACY_PRIORITY = 100;

    private final LuckTAB plugin;
    private final LuckPerms luckPerms;

    public LuckPermsMigrator(LuckTAB plugin, LuckPerms luckPerms) {
        this.plugin = plugin;
        this.luckPerms = luckPerms;
    }

    /** Writes the configured prefixes into the matching LuckPerms groups. */
    public void toLuckPerms(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&6[LuckTAB] &eStarting migration to LuckPerms..."));

        int success = 0;
        int failed = 0;

        for (RankEntry entry : new ArrayList<>(plugin.ranks().ranks())) {
            Group group = luckPerms.getGroupManager().getGroup(entry.group());
            if (group == null) {
                sender.sendMessage(plugin.text().parse("&c[LuckTAB] Group not found in LuckPerms: &f" + entry.group()));
                failed++;
                continue;
            }

            int weight = Math.max(WEIGHT_MIN, WEIGHT_TOP - entry.sortOrder() * WEIGHT_STEP);
            clearManagedNodes(group, weight);

            if (!entry.prefix().isEmpty()) {
                group.data().add(PrefixNode.builder(entry.prefix(), weight).build());
            }
            if (!entry.suffix().isEmpty()) {
                group.data().add(SuffixNode.builder(entry.suffix(), weight).build());
            }
            group.data().add(WeightNode.builder(weight).build());
            luckPerms.getGroupManager().saveGroup(group);

            sender.sendMessage(plugin.text().parse("&a[LuckTAB] Migrated: &f" + entry.group()
                    + " &7weight: &e" + weight
                    + " &7prefix: &f" + entry.prefix()
                    + (entry.suffix().isEmpty() ? "" : " &7suffix: &f" + entry.suffix())));
            success++;
        }

        sender.sendMessage(plugin.text().parse(
                "&6[LuckTAB] &eMigration complete! &a" + success + " &esucceeded, &c" + failed + " &efailed."));
        sender.sendMessage(plugin.text().parse(
                "&6[LuckTAB] &eTip: Set &fprefix-source: luckperms &ein config.yml and reload."));
    }

    private void clearManagedNodes(Group group, int weight) {
        group.data().clear(node -> node.getType() == NodeType.PREFIX && node.getValue()
                && (((PrefixNode) node).getPriority() == weight
                || ((PrefixNode) node).getPriority() == LEGACY_PRIORITY));
        group.data().clear(node -> node.getType() == NodeType.SUFFIX && node.getValue()
                && (((SuffixNode) node).getPriority() == weight
                || ((SuffixNode) node).getPriority() == LEGACY_PRIORITY));
    }

    /** Reads the prefixes of all LuckPerms groups back into the config. */
    public void fromLuckPerms(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&6[LuckTAB] &eStarting migration from LuckPerms..."));

        luckPerms.getGroupManager().loadAllGroups()
                .thenRun(() -> Bukkit.getScheduler().runTask(plugin, () -> importGroups(sender)));
    }

    private void importGroups(CommandSender sender) {
        List<String> prefixes = new ArrayList<>();
        int imported = 0;
        int skipped = 0;

        for (Group group : luckPerms.getGroupManager().getLoadedGroups()) {
            String prefix = group.getCachedData().getMetaData().getPrefix();
            if (prefix == null || prefix.isEmpty()) {
                sender.sendMessage(plugin.text().parse("&7[LuckTAB] Skipped (no prefix): &f" + group.getName()));
                skipped++;
                continue;
            }

            String rawSuffix = group.getCachedData().getMetaData().getSuffix();
            String suffix = rawSuffix != null ? rawSuffix : "";
            RankEntry existing = plugin.ranks().byGroup(group.getName());
            String color = existing != null ? existing.color() : "&7";

            prefixes.add(group.getName() + ";" + prefix + ";" + suffix + ";" + color);
            sender.sendMessage(plugin.text().parse(
                    "&a[LuckTAB] Imported: &f" + group.getName() + " &7prefix: &f" + prefix));
            imported++;
        }

        plugin.getConfig().set("prefixes", prefixes);
        plugin.saveConfig();
        plugin.ranks().load(plugin.getConfig());

        sender.sendMessage(plugin.text().parse("&6[LuckTAB] &eMigration complete! &a" + imported
                + " &eimported, &7" + skipped + " &eskipped (no prefix)."));
        sender.sendMessage(plugin.text().parse("&6[LuckTAB] &eConfig saved. Use &f/lucktab reload &eto apply."));
    }
}
