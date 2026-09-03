package de.empireblocks.luckTAB.rank;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public final class RankRegistry {

    private static final String SOURCE_LUCKPERMS = "luckperms";
    private static final int PREFIX_ENTRY_PARTS = 4;

    private final LuckPerms luckPerms;
    private final Logger logger;

    private final Map<String, RankEntry> ranks = new LinkedHashMap<>();
    private final Map<UUID, RankEntry> cache = new ConcurrentHashMap<>();
    private volatile String prefixSource = "lucktab";

    public RankRegistry(LuckPerms luckPerms, Logger logger) {
        this.luckPerms = luckPerms;
        this.logger = logger;
    }

    public void load(FileConfiguration config) {
        ranks.clear();
        prefixSource = config.getString("prefix-source", "lucktab").toLowerCase();

        int order = 0;
        for (String entry : config.getStringList("prefixes")) {
            String[] parts = entry.split(";", PREFIX_ENTRY_PARTS);
            if (parts.length < PREFIX_ENTRY_PARTS) {
                logger.warning("Malformed prefix entry (expected group;prefix;suffix;color): " + entry);
                continue;
            }
            ranks.put(parts[0].trim(),
                    new RankEntry(parts[0].trim(), parts[1].trim(), parts[2].trim(), parts[3].trim(), order++));
        }
    }

    public Collection<RankEntry> ranks() {
        return ranks.values();
    }

    public RankEntry byGroup(String group) {
        return ranks.get(group);
    }

    public RankEntry cached(Player player) {
        RankEntry entry = cache.get(player.getUniqueId());
        return entry != null ? entry : fallback();
    }

    public RankEntry cachedOrLookup(Player player) {
        RankEntry entry = cache.get(player.getUniqueId());
        return entry != null ? entry : lookup(player);
    }

    public void refresh(Player player) {
        RankEntry entry = lookup(player);
        if (entry != null) {
            cache.put(player.getUniqueId(), entry);
        }
    }

    public RankEntry lookup(Player player) {
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());
        if (user == null) {
            return fallback();
        }

        Set<String> groups = new HashSet<>();
        groups.add(user.getPrimaryGroup());
        for (InheritanceNode node : user.getNodes(NodeType.INHERITANCE)) {
            groups.add(node.getGroupName());
        }

        RankEntry best = highestOf(groups);
        if (best == null) {
            return fallback();
        }
        if (!SOURCE_LUCKPERMS.equals(prefixSource)) {
            return best;
        }

        CachedMetaData meta = user.getCachedData().getMetaData();
        String prefix = meta.getPrefix() != null ? meta.getPrefix() : "";
        String suffix = meta.getSuffix() != null ? meta.getSuffix() : "";
        return new RankEntry(best.group(), prefix, suffix, best.color(), best.sortOrder());
    }

    private RankEntry highestOf(Set<String> groups) {
        RankEntry best = null;
        for (RankEntry entry : ranks.values()) {
            if (groups.contains(entry.group()) && (best == null || entry.sortOrder() < best.sortOrder())) {
                best = entry;
            }
        }
        return best;
    }

    public RankEntry fallback() {
        RankEntry last = null;
        for (RankEntry entry : ranks.values()) {
            last = entry;
        }
        return last;
    }

    public void forget(UUID uuid) {
        cache.remove(uuid);
    }

    public void clearCache() {
        cache.clear();
    }
}
