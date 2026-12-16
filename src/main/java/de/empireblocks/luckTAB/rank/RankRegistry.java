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

package de.empireblocks.luckTAB.rank;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;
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
    private static final int BADGE_ENTRY_PARTS = 2;

    private final LuckPerms luckPerms;
    private final Logger logger;

    // Replaced as a whole on reload, so the chat thread never reads a half filled map
    private volatile Map<String, RankEntry> ranks = Map.of();
    private volatile Map<String, String> badges = Map.of();
    private final Map<UUID, RankEntry> cache = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> groupCache = new ConcurrentHashMap<>();
    // Prefix und Suffix aus der API, je null wenn nicht gesetzt
    private final Map<UUID, String[]> overrides = new ConcurrentHashMap<>();
    private volatile UnaryOperator<String> iconizer = text -> text;
    private volatile String badgeSeparator = "";
    private volatile String prefixSource = "lucktab";

    public RankRegistry(LuckPerms luckPerms, Logger logger) {
        this.luckPerms = luckPerms;
        this.logger = logger;
    }

    public void load(FileConfiguration config) {
        Map<String, RankEntry> newRanks = new LinkedHashMap<>();
        Map<String, String> newBadges = new LinkedHashMap<>();
        prefixSource = config.getString("prefix-source", "lucktab").toLowerCase();

        int order = 0;
        for (String entry : config.getStringList("prefixes")) {
            String[] parts = entry.split(";", PREFIX_ENTRY_PARTS);
            if (parts.length < PREFIX_ENTRY_PARTS) {
                logger.warning("Malformed prefix entry (expected group;prefix;suffix;color): " + entry);
                continue;
            }
            newRanks.put(parts[0].trim(),
                    new RankEntry(parts[0].trim(), parts[1].trim(), parts[2].trim(), parts[3].trim(), order++));
        }

        badgeSeparator = config.getString("badges.separator", "");
        for (String entry : config.getStringList("badges.groups")) {
            String[] parts = entry.split(";", BADGE_ENTRY_PARTS);
            if (parts.length < BADGE_ENTRY_PARTS) {
                logger.warning("Malformed badge entry (expected group;badge): " + entry);
                continue;
            }
            newBadges.put(parts[0].trim(), parts[1].trim());
        }
        ranks = Collections.unmodifiableMap(newRanks);
        badges = Collections.unmodifiableMap(newBadges);
    }

    // Badges for every group a player is in, in the order they are listed in the config, so that
    // a player with more than one group shows all of them and not just the primary one.
    public String badges(Player player) {
        if (badges.isEmpty()) {
            return "";
        }

        List<String> groups = groupCache.get(player.getUniqueId());
        if (groups == null) {
            groups = groupsOf(player);
        }

        StringBuilder result = new StringBuilder();
        for (Map.Entry<String, String> badge : badges.entrySet()) {
            if (!groups.contains(badge.getKey())) {
                continue;
            }
            if (result.length() > 0) {
                result.append(badgeSeparator);
            }
            result.append(badge.getValue());
        }
        return result.toString();
    }

    public List<String> groupsOf(Player player) {
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());
        if (user == null) {
            return List.of();
        }

        List<String> groups = new ArrayList<>();
        groups.add(user.getPrimaryGroup());
        for (InheritanceNode node : user.getNodes(NodeType.INHERITANCE)) {
            if (!groups.contains(node.getGroupName())) {
                groups.add(node.getGroupName());
            }
        }
        groupCache.put(player.getUniqueId(), groups);
        return groups;
    }

    public Collection<RankEntry> ranks() {
        return ranks.values();
    }

    // The ranks the name tag teams are built from. With prefix-source luckperms these are the
    // entries resolved for online players, so the teams carry the LuckPerms prefix and not the
    // one from the prefixes list.
    public Collection<RankEntry> displayRanks() {
        if (!SOURCE_LUCKPERMS.equals(prefixSource)) {
            if (overrides.isEmpty()) {
                return ranks.values();
            }
            List<RankEntry> all = new ArrayList<>(ranks.values());
            cache.values().stream().filter(RankEntry::personal).forEach(all::add);
            return all;
        }
        Map<String, RankEntry> byTeam = new LinkedHashMap<>();
        for (RankEntry entry : cache.values()) {
            byTeam.putIfAbsent(entry.teamName(), entry);
        }
        return byTeam.values();
    }

    public RankEntry byGroup(String group) {
        return ranks.get(group);
    }

    public RankEntry cached(Player player) {
        RankEntry entry = cache.get(player.getUniqueId());
        return entry != null ? entry : lookup(player);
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

    public void override(Player player, String prefix, String suffix) {
        if (prefix == null && suffix == null) {
            overrides.remove(player.getUniqueId());
        } else {
            overrides.put(player.getUniqueId(), new String[] {prefix, suffix});
        }
        refresh(player);
    }

    public String[] overrideOf(Player player) {
        return overrides.getOrDefault(player.getUniqueId(), new String[2]).clone();
    }

    public RankEntry lookup(Player player) {
        RankEntry entry = rankOf(player);
        String[] own = overrides.get(player.getUniqueId());
        if (entry == null || own == null) {
            return entry;
        }
        String key = String.format("%08x", player.getUniqueId().hashCode());
        return iconize(new RankEntry(entry.group(), own[0] != null ? own[0] : entry.prefix(),
                own[1] != null ? own[1] : entry.suffix(), entry.color(), entry.sortOrder(), key));
    }

    private RankEntry rankOf(Player player) {
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());
        if (user == null) {
            return fallback();
        }

        Set<String> groups = new HashSet<>(groupsOf(player));

        RankEntry best = highestOf(groups);
        if (!SOURCE_LUCKPERMS.equals(prefixSource)) {
            return iconize(best != null ? best : fallback());
        }

        // With prefix-source luckperms the prefix always comes from LuckPerms, even for groups
        // missing from the prefixes list; that list then only decides colour and sort order.
        if (best == null) {
            RankEntry last = fallback();
            String color = last != null ? last.color() : "&7";
            best = new RankEntry(user.getPrimaryGroup(), "", "", color, ranks.size());
        }
        CachedMetaData meta = user.getCachedData().getMetaData();
        String prefix = meta.getPrefix() != null ? meta.getPrefix() : "";
        String suffix = meta.getSuffix() != null ? meta.getSuffix() : "";
        return iconize(new RankEntry(best.group(), prefix, suffix, best.color(), best.sortOrder()));
    }

    /** Lets :name: icons in prefixes and suffixes turn into their configured symbol. */
    public void setIconizer(UnaryOperator<String> iconizer) {
        this.iconizer = iconizer;
    }

    private RankEntry iconize(RankEntry entry) {
        if (entry == null) {
            return null;
        }
        return new RankEntry(entry.group(), iconizer.apply(entry.prefix()), iconizer.apply(entry.suffix()),
                entry.color(), entry.sortOrder(), entry.teamKey());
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
        groupCache.remove(uuid);
        overrides.remove(uuid);
    }

    public void clearCache() {
        cache.clear();
        groupCache.clear();
    }
}
