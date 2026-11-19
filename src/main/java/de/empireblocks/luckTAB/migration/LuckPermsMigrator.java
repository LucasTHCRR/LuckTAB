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

package de.empireblocks.luckTAB.migration;

import java.util.ArrayList;
import java.util.Comparator;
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

public final class LuckPermsMigrator {

    private static final int WEIGHT_TOP = 200;
    private static final int WEIGHT_STEP = 10;
    private static final int WEIGHT_MIN = 10;

    private static final int LEGACY_PRIORITY = 100;

    private final LuckTAB plugin;
    private final LuckPerms luckPerms;

    public LuckPermsMigrator(LuckTAB plugin, LuckPerms luckPerms) {
        this.plugin = plugin;
        this.luckPerms = luckPerms;
    }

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

    public void fromLuckPerms(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&6[LuckTAB] &eStarting migration from LuckPerms..."));

        luckPerms.getGroupManager().loadAllGroups()
                .thenRun(() -> plugin.scheduler().runGlobal(() -> importGroups(sender)));
    }

    private void importGroups(CommandSender sender) {
        List<String> prefixes = new ArrayList<>();
        int imported = 0;
        int skipped = 0;

        // Highest LuckPerms weight first, that is the order the prefixes list is read in
        List<Group> groups = new ArrayList<>(luckPerms.getGroupManager().getLoadedGroups());
        groups.sort(Comparator.comparingInt((Group group) -> group.getWeight().orElse(0)).reversed()
                .thenComparing(Group::getName));

        for (Group group : groups) {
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
