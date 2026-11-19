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

package de.empireblocks.luckTAB.text;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Named icons from the "icons" section, e.g. a resource pack glyph for a rank. A name written as
 * :name: or %lucktab_icon_name% is replaced by its value wherever LuckTAB renders text, rank
 * prefixes and suffixes from LuckPerms included.
 */
public final class Icons {

    private static final Pattern COLON_NAME = Pattern.compile(":([A-Za-z0-9_\\-]+):");
    private static final Pattern UNRESOLVED = Pattern.compile(":([A-Za-z_][A-Za-z0-9_\\-]*):");
    private static final String PERCENT_PREFIX = "%lucktab_icon_";

    private volatile Map<String, String> manual = Map.of();
    private volatile Map<String, String> auto = Map.of();
    private volatile Map<String, String> plugins = Map.of();
    private volatile Map<String, String> icons = Map.of();
    private volatile java.util.function.UnaryOperator<String> external = text -> text;
    private final java.util.Set<String> warned = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile java.util.logging.Logger logger;

    /** Replacement from another plugin's API, applied after our own icons (ItemsAdder). */
    public void setExternal(java.util.function.UnaryOperator<String> external) {
        this.external = external == null ? text -> text : external;
    }

    public void setLogger(java.util.logging.Logger logger) {
        this.logger = logger;
    }

    public Map<String, String> all() {
        return new java.util.TreeMap<>(icons);
    }

    public String get(String name) {
        return icons.get(name.toLowerCase(Locale.ROOT));
    }

    // For rank prefixes: a :name: that stays unresolved is most likely a typo, so it is logged once
    public String applyWarn(String text) {
        String result = apply(text);
        if (result != null && logger != null && result.indexOf(':') >= 0) {
            Matcher matcher = UNRESOLVED.matcher(result);
            while (matcher.find()) {
                if (warned.add(matcher.group(1).toLowerCase(Locale.ROOT))) {
                    logger.warning("Icon :" + matcher.group(1) + ": has no definition, it stays as text. "
                            + "Add it to the icons section or check the resource pack.");
                }
            }
        }
        return result;
    }

    public void load(ConfigurationSection section) {
        warned.clear();
        Map<String, String> loaded = new HashMap<>();
        if (section != null) {
            for (String key : section.getKeys(false)) {
                loaded.put(key.toLowerCase(Locale.ROOT), section.getString(key, ""));
            }
        }
        manual = loaded;
        merge();
    }

    /** Icons found in the resource pack, the manual ones in the config win. */
    public void setAuto(Map<String, String> found) {
        auto = found;
        merge();
    }

    /** Glyphs registered by Nexo or Oraxen. */
    public void setPlugins(Map<String, String> found) {
        plugins = found;
        merge();
    }

    private void merge() {
        Map<String, String> all = new HashMap<>(auto);
        all.putAll(plugins);
        all.putAll(manual);
        icons = all;
    }

    public String apply(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        if (result.contains(PERCENT_PREFIX)) {
            for (Map.Entry<String, String> entry : icons.entrySet()) {
                result = result.replace(PERCENT_PREFIX + entry.getKey() + "%", entry.getValue());
            }
        }
        if (result.indexOf(':') >= 0) {
            Matcher matcher = COLON_NAME.matcher(result);
            StringBuilder out = new StringBuilder();
            while (matcher.find()) {
                String value = icons.get(matcher.group(1).toLowerCase(Locale.ROOT));
                matcher.appendReplacement(out, Matcher.quoteReplacement(value != null ? value : matcher.group()));
            }
            matcher.appendTail(out);
            result = out.toString();
        }
        if (result.indexOf(':') >= 0) {
            result = external.apply(result);
        }
        return result;
    }
}
