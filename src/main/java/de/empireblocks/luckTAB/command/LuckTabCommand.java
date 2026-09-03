package de.empireblocks.luckTAB.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.migration.LuckPermsMigrator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

public final class LuckTabCommand implements TabExecutor {

    private static final List<String> SUB_COMMANDS = List.of("reload", "migrate");
    private static final List<String> DIRECTIONS = List.of("to-luckperms", "from-luckperms");

    private final LuckTAB plugin;
    private final LuckPermsMigrator migrator;

    public LuckTabCommand(LuckTAB plugin, LuckPermsMigrator migrator) {
        this.plugin = plugin;
        this.migrator = migrator;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("lucktab.use")) {
            sender.sendMessage(plugin.text().parse("&cYou do not have permission to use this command."));
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("migrate")) {
            migrate(sender, args[1]);
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reload(sender);
            return true;
        }

        sendUsage(sender);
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
        return List.of();
    }

    private List<String> matching(List<String> options, String typed) {
        String prefix = typed.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(prefix)) {
                matches.add(option);
            }
        }
        return matches;
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("lucktab.reload")) {
            sender.sendMessage(plugin.text().parse("&cYou do not have permission to use this command."));
            return;
        }
        plugin.reload();
        sender.sendMessage(plugin.text().parse("&aLuckTAB configuration reloaded successfully."));
    }

    private void migrate(CommandSender sender, String direction) {
        if (!sender.hasPermission("lucktab.migrate")) {
            sender.sendMessage(plugin.text().parse("&cYou do not have permission to use this command."));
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

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&6LuckTAB &7- Commands:"));
        sender.sendMessage(plugin.text().parse("&f/lucktab reload &7- Reload configuration"));
        sender.sendMessage(plugin.text().parse("&f/lucktab migrate to-luckperms &7- Push prefixes to LuckPerms"));
        sender.sendMessage(plugin.text().parse("&f/lucktab migrate from-luckperms &7- Pull prefixes from LuckPerms"));
    }
}
