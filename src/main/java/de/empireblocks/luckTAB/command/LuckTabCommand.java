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

package de.empireblocks.luckTAB.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.migration.LuckPermsMigrator;
import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.util.Benchmark;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public final class LuckTabCommand implements TabExecutor {

    private static final List<String> SUB_COMMANDS =
            List.of("reload", "migrate", "toggle", "setprefix", "setsuffix", "benchmark", "icons");
    private static final List<String> DIRECTIONS = List.of("to-luckperms", "from-luckperms");

    private static final int ICONS_LINE_LENGTH = 90;
    private static final int PREFIX_ENTRY_PARTS = 4;
    private static final int PREFIX_FIELD = 1;
    private static final int SUFFIX_FIELD = 2;

    private final LuckTAB plugin;
    private final LuckPermsMigrator migrator;

    public LuckTabCommand(LuckTAB plugin, LuckPermsMigrator migrator) {
        this.plugin = plugin;
        this.migrator = migrator;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("lucktab.use")) {
            deny(sender);
            return true;
        }

        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> reload(sender);
            case "toggle" -> toggle(sender);
            case "benchmark" -> benchmark(sender);
            case "icons" -> icons(sender);
            case "migrate" -> migrate(sender, args.length > 1 ? args[1] : "");
            case "setprefix" -> setField(sender, args, PREFIX_FIELD, "prefix");
            case "setsuffix" -> setField(sender, args, SUFFIX_FIELD, "suffix");
            default -> sendUsage(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("lucktab.use")) {
            return List.of();
        }
        if (args.length == 1) {
            return matching(SUB_COMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("migrate")) {
            return matching(DIRECTIONS, args[1]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("setprefix") || args[0].equalsIgnoreCase("setsuffix"))) {
            return matching(groups(), args[1]);
        }
        return List.of();
    }

    private List<String> groups() {
        List<String> groups = new ArrayList<>();
        for (RankEntry entry : plugin.ranks().ranks()) {
            groups.add(entry.group());
        }
        return groups;
    }

    private List<String> matching(List<String> options, String typed) {
        String prefix = typed.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(prefix)) {
                matches.add(option);
            }
        }
        return matches;
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("lucktab.reload")) {
            deny(sender);
            return;
        }
        plugin.reload();
        sender.sendMessage(plugin.text().parse("&aLuckTAB configuration reloaded successfully."));
    }

    private void toggle(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.text().parse("&cOnly players have a scoreboard to toggle."));
            return;
        }
        if (!sender.hasPermission("lucktab.toggle")) {
            deny(sender);
            return;
        }
        plugin.toggleSidebar(player);
    }

    private void icons(CommandSender sender) {
        if (!sender.hasPermission("lucktab.icons")) {
            deny(sender);
            return;
        }

        Map<String, String> icons = plugin.text().icons().all();
        if (icons.isEmpty()) {
            sender.sendMessage(plugin.text().parse("&6LuckTAB &7- no icons defined. Add some to the icons section."));
            return;
        }

        sender.sendMessage(plugin.text().parse("&6LuckTAB &7- &f" + icons.size() + " &7icons:"));
        StringBuilder line = new StringBuilder();
        for (Map.Entry<String, String> icon : icons.entrySet()) {
            line.append("&8:&7").append(icon.getKey()).append("&8: ").append(icon.getValue()).append("&r  ");
            if (line.length() > ICONS_LINE_LENGTH) {
                sender.sendMessage(plugin.text().parse(line.toString().trim()));
                line.setLength(0);
            }
        }
        if (line.length() > 0) {
            sender.sendMessage(plugin.text().parse(line.toString().trim()));
        }
    }

    private void benchmark(CommandSender sender) {
        if (!sender.hasPermission("lucktab.benchmark")) {
            deny(sender);
            return;
        }

        Map<String, Benchmark.Sample> samples = plugin.benchmark().samples();
        if (samples.isEmpty()) {
            sender.sendMessage(plugin.text().parse("&6LuckTAB &7- no timings recorded yet."));
            return;
        }

        sender.sendMessage(plugin.text().parse("&6LuckTAB &7- update cost for &f"
                + Bukkit.getOnlinePlayers().size() + " &7players:"));
        for (Map.Entry<String, Benchmark.Sample> entry : samples.entrySet()) {
            Benchmark.Sample sample = entry.getValue();
            sender.sendMessage(plugin.text().parse(String.format(Locale.ROOT,
                    "&f%-12s &7avg &b%.1fµs &7max &b%.1fµs &7over &f%d &7runs",
                    entry.getKey(), sample.averageMicros(), sample.maxMicros(), sample.count())));
        }
    }

    // Rewrites one field of a "group;prefix;suffix;color" entry and reloads. The config is saved
    // through Bukkit, so the comments in config.yml are lost the first time this is used.
    private void setField(CommandSender sender, String[] args, int field, String label) {
        if (!sender.hasPermission("lucktab.edit")) {
            deny(sender);
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(plugin.text().parse(
                    "&6LuckTAB &7- Usage: &f/lucktab set" + label + " <group> [" + label + "]"));
            return;
        }

        String group = args[1];
        String value = args.length > 2 ? String.join(" ", List.of(args).subList(2, args.length)) : "";

        List<String> entries = new ArrayList<>(plugin.getConfig().getStringList("prefixes"));
        boolean found = false;
        for (int i = 0; i < entries.size(); i++) {
            String[] parts = entries.get(i).split(";", PREFIX_ENTRY_PARTS);
            if (parts.length < PREFIX_ENTRY_PARTS || !parts[0].trim().equalsIgnoreCase(group)) {
                continue;
            }
            parts[field] = value;
            entries.set(i, String.join(";", parts));
            found = true;
            break;
        }

        if (!found) {
            String[] parts = {group, "", "", "&7"};
            parts[field] = value;
            entries.add(String.join(";", parts));
            sender.sendMessage(plugin.text().parse("&7Group &f" + group + " &7was not listed yet and was added."));
        }

        plugin.getConfig().set("prefixes", entries);
        plugin.saveConfig();
        plugin.reload();
        sender.sendMessage(plugin.text().parse(
                "&aSet " + label + " of &f" + group + " &ato: &r" + plugin.text().parse(value)));
    }

    private void migrate(CommandSender sender, String direction) {
        if (!sender.hasPermission("lucktab.migrate")) {
            deny(sender);
            return;
        }

        if (direction.equalsIgnoreCase("to-luckperms")) {
            migrator.toLuckPerms(sender);
        } else if (direction.equalsIgnoreCase("from-luckperms")) {
            migrator.fromLuckPerms(sender);
        } else {
            sender.sendMessage(plugin.text().parse(
                    "&6LuckTAB &7- Usage: &f/lucktab migrate <to-luckperms|from-luckperms>"));
        }
    }

    private void deny(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&cYou do not have permission to use this command."));
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&6LuckTAB &7- Commands:"));
        sender.sendMessage(plugin.text().parse("&f/lucktab reload &7- Reload configuration"));
        sender.sendMessage(plugin.text().parse("&f/lucktab toggle &7- Show or hide your scoreboard"));
        sender.sendMessage(plugin.text().parse("&f/lucktab setprefix <group> <prefix> &7- Change a rank prefix"));
        sender.sendMessage(plugin.text().parse("&f/lucktab setsuffix <group> <suffix> &7- Change a rank suffix"));
        sender.sendMessage(plugin.text().parse("&f/lucktab benchmark &7- Show update timings"));
        sender.sendMessage(plugin.text().parse("&f/lucktab icons &7- List the available icons"));
        sender.sendMessage(plugin.text().parse("&f/lucktab migrate to-luckperms &7- Push prefixes to LuckPerms"));
        sender.sendMessage(plugin.text().parse("&f/lucktab migrate from-luckperms &7- Pull prefixes from LuckPerms"));
    }
}
