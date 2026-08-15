package de.empireblocks.luckTAB.command;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.migration.LuckPermsMigrator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** Handles {@code /lucktab reload} and {@code /lucktab migrate}. */
public final class LuckTabCommand implements CommandExecutor {

    private final LuckTAB plugin;
    private final LuckPermsMigrator migrator;

    public LuckTabCommand(LuckTAB plugin, LuckPermsMigrator migrator) {
        this.plugin = plugin;
        this.migrator = migrator;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("lucktab")) {
            return false;
        }
        if (!sender.hasPermission("lucktab.reload")) {
            sender.sendMessage(plugin.text().parse("&cYou do not have permission to use this command."));
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("migrate")) {
            migrate(sender, args[1]);
            return true;
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reload();
            sender.sendMessage(plugin.text().parse("&aLuckTAB configuration reloaded successfully."));
            return true;
        }

        sendUsage(sender);
        return true;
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
                    "&6LuckTAB &7— Usage: &f/lucktab migrate <to-luckperms|from-luckperms>"));
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(plugin.text().parse("&6LuckTAB &7— Commands:"));
        sender.sendMessage(plugin.text().parse("&f/lucktab reload &7— Reload configuration"));
        sender.sendMessage(plugin.text().parse("&f/lucktab migrate to-luckperms &7— Push prefixes to LuckPerms"));
        sender.sendMessage(plugin.text().parse("&f/lucktab migrate from-luckperms &7— Pull prefixes from LuckPerms"));
    }
}
