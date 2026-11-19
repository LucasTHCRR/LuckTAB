package de.empireblocks.luckTAB.display;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.util.Vanish;

// tab-list.show-only-same-world: players in another world are hidden from the tab list. Only the
// pairs LuckTAB hid itself are shown again, so a vanish plugin keeps its own hidden players.
public final class WorldTabFilter {

    private final LuckTAB plugin;
    private final Map<UUID, Set<UUID>> hidden = new ConcurrentHashMap<>();

    public WorldTabFilter(LuckTAB plugin) {
        this.plugin = plugin;
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("tab-list.show-only-same-world", false);
    }

    public void syncAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            sync(player);
        }
    }

    public void sync(Player player) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.equals(player)) {
                apply(player, other);
                apply(other, player);
            }
        }
    }

    public void forget(Player player) {
        hidden.remove(player.getUniqueId());
        hidden.values().forEach(set -> set.remove(player.getUniqueId()));
    }

    private void apply(Player viewer, Player target) {
        plugin.scheduler().runAtEntity(viewer, () -> {
            if (!viewer.isOnline() || !target.isOnline()) {
                return;
            }
            boolean shouldHide = enabled() && !viewer.getWorld().equals(target.getWorld())
                    && !Vanish.isVanished(target);
            Set<UUID> mine = hidden.computeIfAbsent(viewer.getUniqueId(), id -> ConcurrentHashMap.newKeySet());
            if (shouldHide && mine.add(target.getUniqueId())) {
                viewer.hidePlayer(plugin, target);
            } else if (!shouldHide && mine.remove(target.getUniqueId())) {
                viewer.showPlayer(plugin, target);
            }
        });
    }

    // Everything LuckTAB hid becomes visible again, used when the option is switched off
    public void release() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Set<UUID> mine = new HashSet<>(hidden.getOrDefault(viewer.getUniqueId(), Set.of()));
            for (UUID id : mine) {
                Player target = Bukkit.getPlayer(id);
                if (target != null) {
                    apply(viewer, target);
                }
            }
        }
    }
}
