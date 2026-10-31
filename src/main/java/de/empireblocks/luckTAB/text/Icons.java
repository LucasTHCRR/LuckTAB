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
    private static final String PERCENT_PREFIX = "%lucktab_icon_";

    private volatile Map<String, String> manual = Map.of();
    private volatile Map<String, String> auto = Map.of();
    private volatile Map<String, String> plugins = Map.of();
    private volatile Map<String, String> icons = Map.of();
    private volatile java.util.function.UnaryOperator<String> external = text -> text;

    /** Replacement from another plugin's API, applied after our own icons (ItemsAdder). */
    public void setExternal(java.util.function.UnaryOperator<String> external) {
        this.external = external == null ? text -> text : external;
    }

    public void load(ConfigurationSection section) {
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
