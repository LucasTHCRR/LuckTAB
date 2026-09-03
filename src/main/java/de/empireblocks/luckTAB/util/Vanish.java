package de.empireblocks.luckTAB.util;

import org.bukkit.entity.Player;

public final class Vanish {

    private Vanish() {
    }

    public static boolean isVanished(Player player) {
        return player.hasMetadata("vanished")
                && player.getMetadata("vanished").stream().anyMatch(value -> value.asBoolean());
    }
}
