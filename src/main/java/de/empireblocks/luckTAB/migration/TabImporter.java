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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.configuration.ConfigurationSection;

// Uebernimmt Gruppen, Header/Footer, Scoreboards und Animationen aus der Config von TAB.
public final class TabImporter {

    private static final Pattern SHORT_GRADIENT = Pattern.compile("<#([A-Fa-f0-9]{6})>(.*?)</#([A-Fa-f0-9]{6})>");
    private static final Pattern BRACE_HEX = Pattern.compile("\\{#([A-Fa-f0-9]{6})}");
    private static final Pattern ANIMATION = Pattern.compile("%animation:([A-Za-z0-9_-]+)%");
    private static final Pattern PLACEHOLDER = Pattern.compile("%[^%\\s]+%");
    private static final Pattern CONDITION = Pattern.compile("^(.*?)(>=|<=|!=|=|<|>)(.*)$");
    private static final Pattern LAST_COLOR = Pattern.compile("(&#[A-Fa-f0-9]{6}|&[0-9a-fA-F])((?:&[k-oK-O])*)");
    private static final int MILLIS_PER_TICK = 50;

    private static final Map<String, String> PLACEHOLDERS = Map.ofEntries(
            Map.entry("%online%", "%server_online%"), Map.entry("%ping%", "%player_ping%"),
            Map.entry("%tps%", "%lucktab_tps%"), Map.entry("%mspt%", "%lucktab_mspt%"),
            Map.entry("%health%", "%player_health%"), Map.entry("%group%", "%lucktab_group%"),
            Map.entry("%displayname%", "%player_displayname%"),
            Map.entry("%luckperms-prefix%", "%lucktab_prefix%"),
            Map.entry("%luckperms-suffix%", "%lucktab_suffix%"));
    // Platzhalter, die nur TAB kennt
    private static final Set<String> TAB_ONLY = Set.of("%staffonline%", "%worldonline%", "%date%", "%time%",
            "%server%", "%bedrock%", "%vanished%");

    private final Set<String> unknown = new TreeSet<>();
    private final List<String> notes = new ArrayList<>();

    public List<String> notes() {
        List<String> result = new ArrayList<>(notes);
        if (!unknown.isEmpty()) {
            result.add("Placeholders only TAB knows, replace them yourself: " + String.join(", ", unknown));
        }
        return result;
    }

    public void run(ConfigurationSection config, ConfigurationSection groups, ConfigurationSection animations,
            ConfigurationSection target) {
        groups(config, groups, target);
        headerFooter(config.getConfigurationSection("header-footer"), target);
        scoreboards(config.getConfigurationSection("scoreboard"), target);
        animations(animations, target);
        if (config.getBoolean("layout.enabled", false)) {
            notes.add("The fixed column layout is not supported and was left out.");
        }
        if (config.getBoolean("bossbar.enabled", false)) {
            notes.add("Boss bars are not supported and were left out.");
        }
    }

    private void groups(ConfigurationSection config, ConfigurationSection groups, ConfigurationSection target) {
        List<String> order = new ArrayList<>();
        for (String type : config.getStringList("scoreboard-teams.sorting-types")) {
            if (type.toUpperCase(Locale.ROOT).startsWith("GROUPS:")) {
                for (String group : type.substring("GROUPS:".length()).split("[,|]")) {
                    if (!group.isBlank()) {
                        order.add(group.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }
        }

        Map<String, ConfigurationSection> found = new LinkedHashMap<>();
        for (String key : groups.getKeys(false)) {
            ConfigurationSection group = groups.getConfigurationSection(key);
            if (group != null && !key.equalsIgnoreCase("per-world") && !key.equalsIgnoreCase("per-server")) {
                found.put(key.equals("_DEFAULT_") ? "default" : key.toLowerCase(Locale.ROOT), group);
            }
        }
        for (String group : found.keySet()) {
            if (!order.contains(group)) {
                order.add(order.contains("default") ? order.indexOf("default") : order.size(), group);
            }
        }

        ConfigurationSection fallback = found.get("default");
        if (fallback != null && prefix(fallback).contains("%luckperms-prefix%")) {
            target.set("prefix-source", "luckperms");
            notes.add("Prefixes come from LuckPerms, as they did in TAB (prefix-source: luckperms).");
        } else if (!found.isEmpty()) {
            target.set("prefix-source", "lucktab");
        }

        List<String> entries = new ArrayList<>();
        for (String group : order) {
            ConfigurationSection section = found.getOrDefault(group, fallback);
            String prefix = section == null ? "" : prefix(section);
            String suffix = section == null ? "" : section.getString("tabsuffix", section.getString("tagsuffix", ""));
            // Den Prefix aus LuckPerms liefert die prefix-source, hier braucht es nur Farbe und Reihenfolge
            prefix = text(prefix.replace("%luckperms-prefix%", ""));
            suffix = text(suffix.replace("%luckperms-suffix%", ""));
            if (group.contains(";") || prefix.contains(";") || suffix.contains(";")) {
                notes.add("Group " + group + " was skipped, a ; is not possible in a prefix.");
                continue;
            }
            String color = lastColor(prefix);
            // Leerzeichen am Ende gehen beim Einlesen verloren, ein Farbcode dahinter haelt sie
            if (prefix.endsWith(" ")) {
                prefix += color;
            }
            if (suffix.startsWith(" ")) {
                suffix = "&r" + suffix;
            }
            entries.add(group + ";" + prefix + ";" + suffix + ";" + color);
        }
        if (!entries.isEmpty()) {
            target.set("prefixes", entries);
        }
        if (groups.isConfigurationSection("per-world")) {
            notes.add("Prefixes per world are not supported and were left out.");
        }
    }

    private static String prefix(ConfigurationSection group) {
        return group.getString("tabprefix", group.getString("tagprefix", ""));
    }

    private static String lastColor(String prefix) {
        Matcher matcher = LAST_COLOR.matcher(prefix);
        String color = "&7";
        while (matcher.find()) {
            color = matcher.group(1) + matcher.group(2);
        }
        return color;
    }

    private void headerFooter(ConfigurationSection source, ConfigurationSection target) {
        if (source == null) {
            return;
        }
        target.set("header-footer.enabled", source.getBoolean("enabled", true));
        ConfigurationSection designs = source.getConfigurationSection("designs");
        if (designs == null) {
            // aeltere TAB-Versionen ohne Designs
            if (source.isList("header") || source.isList("footer")) {
                target.set("header-footer.designs", null);
                target.set("header-footer.designs.default.header", texts(source.getStringList("header")));
                target.set("header-footer.designs.default.footer", texts(source.getStringList("footer")));
            }
            return;
        }
        copyDesigns(designs, target, "header-footer.designs", (from, path) -> {
            target.set(path + ".header", texts(from.getStringList("header")));
            target.set(path + ".footer", texts(from.getStringList("footer")));
        });
    }

    private void scoreboards(ConfigurationSection source, ConfigurationSection target) {
        if (source == null || source.getConfigurationSection("scoreboards") == null) {
            return;
        }
        target.set("scoreboard.enabled", source.getBoolean("enabled", false));
        copyDesigns(source.getConfigurationSection("scoreboards"), target, "scoreboard.designs", (from, path) -> {
            target.set(path + ".title", text(from.getString("title", "")));
            List<String> lines = new ArrayList<>();
            List<String> numbers = new ArrayList<>();
            boolean right = false;
            for (String line : from.getStringList("lines")) {
                int split = line.indexOf("||");
                lines.add(text(split < 0 ? line : line.substring(0, split)));
                numbers.add(split < 0 ? "" : text(line.substring(split + 2)));
                right |= split >= 0;
            }
            target.set(path + ".lines", lines);
            if (right) {
                target.set(path + ".numbers", numbers);
            }
        });
    }

    private interface Copy {
        void to(ConfigurationSection from, String path);
    }

    // TAB nimmt das erste passende Design, LuckTAB das mit der hoechsten Punktzahl
    private void copyDesigns(ConfigurationSection designs, ConfigurationSection target, String path, Copy copy) {
        target.set(path, null);
        int priority = designs.getKeys(false).size() * 10;
        for (String key : designs.getKeys(false)) {
            ConfigurationSection design = designs.getConfigurationSection(key);
            if (design == null) {
                continue;
            }
            String condition = design.getString("display-condition", "");
            if (condition.isBlank()) {
                copy.to(design, path + ".default");
                return;
            }
            String name = path + "." + key.replaceAll("[^A-Za-z0-9_-]", "_");
            if (condition(condition, target, name, key)) {
                target.set(name + ".priority", priority);
                copy.to(design, name);
            } else {
                target.set(name, null);
            }
            priority -= 10;
        }
    }

    private boolean condition(String raw, ConfigurationSection target, String path, String key) {
        if (raw.contains("|") || !raw.matches(".*[=<>].*") && !raw.startsWith("permission:")) {
            notes.add("Design " + key + " was skipped, its condition is not supported: " + raw);
            return false;
        }
        List<String> conditions = new ArrayList<>();
        for (String part : raw.split(";")) {
            String single = part.trim();
            Matcher matcher = CONDITION.matcher(single);
            if (single.startsWith("permission:")) {
                target.set(path + ".permission", single.substring("permission:".length()));
            } else if (single.startsWith("%player-version-id%")) {
                notes.add("Design " + key + ": the check for the client version was left out.");
            } else if (single.startsWith("%bedrock%=")) {
                target.set(path + ".platform", single.endsWith("true") ? "bedrock" : "java");
            } else if (matcher.matches() && !matcher.group(1).matches(".*[|\\-<]$")) {
                conditions.add(text(matcher.group(1).trim()) + " " + matcher.group(2) + " " + text(matcher.group(3).trim()));
            } else {
                notes.add("Design " + key + " was skipped, its condition is not supported: " + raw);
                return false;
            }
        }
        if (!conditions.isEmpty()) {
            target.set(path + ".condition", conditions.size() == 1 ? conditions.get(0) : conditions);
        } else if (!target.isSet(path + ".permission") && !target.isSet(path + ".platform")) {
            target.set(path + ".platform", "java");
        }
        return true;
    }

    private void animations(ConfigurationSection source, ConfigurationSection target) {
        if (source == null) {
            return;
        }
        for (String key : source.getKeys(false)) {
            List<String> texts = source.getStringList(key + ".texts");
            if (texts.isEmpty() || !key.matches("[A-Za-z0-9_-]+")) {
                continue;
            }
            target.set("animations." + key + ".interval",
                    Math.max(1, source.getInt(key + ".change-interval", 1000) / MILLIS_PER_TICK));
            target.set("animations." + key + ".frames", texts(texts));
        }
    }

    private List<String> texts(List<String> lines) {
        List<String> result = new ArrayList<>();
        for (String line : lines) {
            result.add(text(line));
        }
        return result;
    }

    String text(String raw) {
        String text = SHORT_GRADIENT.matcher(raw).replaceAll("<gradient:#$1:#$3>$2</gradient>");
        text = BRACE_HEX.matcher(text).replaceAll("&#$1");
        text = ANIMATION.matcher(text).replaceAll("%anim_$1%");
        for (Map.Entry<String, String> entry : PLACEHOLDERS.entrySet()) {
            text = text.replace(entry.getKey(), entry.getValue());
        }
        Matcher matcher = PLACEHOLDER.matcher(text);
        while (matcher.find()) {
            String placeholder = matcher.group();
            if (TAB_ONLY.contains(placeholder) || placeholder.contains("-") && !placeholder.contains("_")
                    || placeholder.startsWith("%condition:")) {
                unknown.add(placeholder);
            }
        }
        return text;
    }
}
