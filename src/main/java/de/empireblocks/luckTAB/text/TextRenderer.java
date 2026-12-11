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

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import de.empireblocks.luckTAB.util.Afk;
import de.empireblocks.luckTAB.util.Bedrock;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

// Bukkit API only: Spigot does not ship Adventure. Component output lives in PaperText.
public final class TextRenderer {

    private static final Pattern GRADIENT_PATTERN =
            Pattern.compile("<gradient:#([A-Fa-f0-9]{6}):#([A-Fa-f0-9]{6})>(.*?)</gradient>", Pattern.DOTALL);
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern FORMAT_PATTERN = Pattern.compile("&([k-orK-OR])");

    private static final float GRADIENT_STEP = 0.03F;
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("[%{][A-Za-z0-9_]+[%}]");

    private final Plugin plugin;
    private final RankRegistry ranks;
    private final boolean placeholderApiPresent;

    private final Animations animations = new Animations();
    private final Icons icons = new Icons();
    private PackIcons packIcons;

    private volatile float gradientOffset = 0.0F;
    private volatile long tick;
    private final java.util.Map<java.util.UUID, long[]> pingCache = new java.util.concurrent.ConcurrentHashMap<>();
    // Players whose text is rendered with animations and gradients held still. Every frame
    // change on a Bedrock sidebar makes Geyser rebuild it, so they get the first frame only.
    private volatile Predicate<Player> still = player -> false;
    // Zeilen anderer Plugins und die Zaehler aus dem Netzwerk
    private volatile BiFunction<String, Player, String> extras = (text, player) -> text;

    public TextRenderer(Plugin plugin, RankRegistry ranks, boolean placeholderApiPresent) {
        this.plugin = plugin;
        this.ranks = ranks;
        this.placeholderApiPresent = placeholderApiPresent;
    }

    public void setExtras(BiFunction<String, Player, String> extras) {
        this.extras = extras;
    }

    public void advanceGradient() {
        gradientOffset = (gradientOffset + GRADIENT_STEP) % 1.0F;
    }

    public void advanceTick(long ticks) {
        tick += ticks;
    }

    public long tick() {
        return tick;
    }

    public void holdStill(Predicate<Player> still) {
        this.still = still;
    }

    public boolean isStill(Player player) {
        return still.test(player);
    }

    public float gradientOffset(Player viewer) {
        return isStill(viewer) ? 0.0F : gradientOffset;
    }

    public Animations animations() {
        return animations;
    }

    public Icons icons() {
        return icons;
    }

    public void reload() {
        animations.load(plugin.getConfig());
        icons.load(plugin.getConfig().getConfigurationSection("icons"));
        if (packIcons == null) {
            packIcons = new PackIcons(plugin, icons);
        }
        packIcons.hookItemsAdder(plugin.getConfig().getConfigurationSection("icons-auto"));
        packIcons.hookGlyphPlugins(plugin.getConfig().getConfigurationSection("icons-auto"));
        packIcons.reload(plugin.getConfig().getConfigurationSection("icons-auto"));
    }

    public float gradientOffset() {
        return gradientOffset;
    }

    public String renderLine(String raw, Player player) {
        return raw == null ? "" : parse(applyPlaceholders(raw, player));
    }

    public String renderToString(String raw, Player player) {
        return raw == null ? "" : applyPlaceholders(raw, player);
    }

    public String buildMultiline(List<String> lines, Player player) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            result.append(renderLine(lines.get(i), player));
            if (i < lines.size() - 1) {
                result.append('\n');
            }
        }
        return result.toString();
    }

    private String applyPlaceholders(String raw, Player player) {
        boolean hold = isStill(player);
        String text = animations.apply(raw, hold ? 0L : tick);
        text = plainPlaceholders(text, player);
        text = pingColorPlaceholder(text, player);
        if (placeholderApiPresent) {
            text = PlaceholderAPI.setPlaceholders(player, text);
        }
        text = rankPlaceholders(text, player);
        text = icons.apply(text);
        return gradient(text, hold ? 0.0F : gradientOffset);
    }

    public String plainPlaceholders(String text, Player player) {
        String result = extras.apply(text, player).replace("%player%", player.getName())
                .replace("%world%", player.getWorld().getName())
                .replace("%server_online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("%server_max_players%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%player_ping%", String.valueOf(ping(player)));

        if (result.contains("%lucktab_tps") || result.contains("%lucktab_mspt%")) {
            result = serverLoadPlaceholders(result);
        }
        if (result.contains("%lucktab_ping_icon%")) {
            result = result.replace("%lucktab_ping_icon%", pingIcon(ping(player)));
        }
        if (result.contains("%lucktab_afk%")) {
            result = result.replace("%lucktab_afk%", Afk.isAfk(player) ? afkTag() : "");
        }
        if (result.contains("%lucktab_platform%")) {
            result = result.replace("%lucktab_platform%", Bedrock.is(player) ? "Bedrock" : "Java");
        }
        if (result.contains("%lucktab_badges%")) {
            result = result.replace("%lucktab_badges%", ranks.badges(player));
        }
        return result;
    }

    public String afkTag() {
        return plugin.getConfig().getString("afk.tag", "&7[AFK] ");
    }

    // Highest configured threshold that is still at or above the ping wins, so the icons read
    // top-down from "best connection" to "worst".
    public String pingIcon(int ping) {
        ConfigurationSection icons = plugin.getConfig().getConfigurationSection("ping-icons");
        if (icons == null) {
            return "";
        }

        Map<Integer, String> sorted = new TreeMap<>();
        for (String key : icons.getKeys(false)) {
            try {
                sorted.put(Integer.parseInt(key), icons.getString(key, ""));
            } catch (NumberFormatException exception) {
                plugin.getLogger().warning("Ignoring non-numeric ping-icons key: " + key);
            }
        }

        String icon = "";
        for (Map.Entry<Integer, String> entry : sorted.entrySet()) {
            icon = entry.getValue();
            if (ping <= entry.getKey()) {
                return icon;
            }
        }
        return icon;
    }

    // A line counts as empty when nothing but formatting is left, or when the only value it
    // carries is a zero or the literal "null" that a placeholder returned.
    public static boolean isBlankValue(String rendered) {
        if (rendered == null) {
            return true;
        }
        String plain = ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', rendered)).trim();
        return plain.isEmpty() || plain.equals("0") || plain.equalsIgnoreCase("null");
    }

    public static boolean hasPlaceholder(String raw) {
        return raw != null && PLACEHOLDER_PATTERN.matcher(raw).find();
    }

    // True when the line carries placeholders and every one of them renders to nothing, a zero or
    // "null". Each placeholder is rendered on its own, so that "Clan: %clan_name%" disappears for
    // a player without a clan instead of leaving a stray "Clan:" behind. A line that still has one
    // placeholder with a value - "Ping: %player_ping% | Clan: %clan_name%" - stays.
    public boolean allPlaceholdersBlank(String raw, Player player) {
        if (raw == null) {
            return false;
        }

        Matcher matcher = PLACEHOLDER_PATTERN.matcher(raw);
        boolean found = false;
        while (matcher.find()) {
            found = true;
            if (!isBlankValue(renderLine(matcher.group(), player))) {
                return false;
            }
        }
        return found;
    }

    // TPS and MSPT come from Paper. On Spigot the methods do not exist, and the placeholders
    // render as "-" instead of breaking the line.
    public String serverLoadPlaceholders(String text) {
        double tps = tps();
        double mspt = mspt();
        String tpsText = tps < 0 ? "-" : String.format(Locale.ROOT, "%.1f", Math.min(tps, 20.0));
        String msptText = mspt < 0 ? "-" : String.format(Locale.ROOT, "%.1f", mspt);
        String tpsColor = tps < 0 ? "&7" : (tps >= 19.0 ? "&a" : (tps >= 15.0 ? "&e" : "&c"));
        return text.replace("%lucktab_tps_colored%", tpsColor + tpsText)
                .replace("%lucktab_tps%", tpsText)
                .replace("%lucktab_mspt%", msptText);
    }

    private static double tps() {
        try {
            return Bukkit.getServer().getTPS()[0];
        } catch (NoSuchMethodError | UnsupportedOperationException e) {
            return -1;
        }
    }

    private static double mspt() {
        try {
            return Bukkit.getServer().getAverageTickTime();
        } catch (NoSuchMethodError | UnsupportedOperationException e) {
            return -1;
        }
    }

    // Ping nur alle paar Sekunden neu lesen, sonst springt die Anzeige bei jedem Update
    public int ping(Player player) {
        long now = System.currentTimeMillis();
        long refresh = Math.max(0L, plugin.getConfig().getLong("ping-refresh-seconds", 20L)) * 1000L;
        long[] entry = pingCache.get(player.getUniqueId());
        if (entry != null && now - entry[0] < refresh) {
            return (int) entry[1];
        }
        int value = player.getPing();
        pingCache.put(player.getUniqueId(), new long[] {now, value});
        if (pingCache.size() > 512) {
            pingCache.entrySet().removeIf(e -> now - e.getValue()[0] > 600_000L);
        }
        return value;
    }

    public String pingColorPlaceholder(String text, Player player) {
        if (!text.contains("%lucktab_ping_colored%")) {
            return text;
        }
        int ping = ping(player);
        int good = plugin.getConfig().getInt("ping-colors.good", 50);
        int medium = plugin.getConfig().getInt("ping-colors.medium", 100);
        String color = ping <= good ? "&a" : (ping <= medium ? "&e" : "&c");
        return text.replace("%lucktab_ping_colored%", color + ping + "ms");
    }

    public String rankPlaceholders(String text, Player player) {
        RankEntry entry = ranks.cached(player);
        String prefix = entry != null ? gradient(entry.prefix(), gradientOffset(player)) : "";
        String suffix = entry != null ? gradient(entry.suffix(), gradientOffset(player)) : "";
        String color = entry != null ? entry.color() : "";
        String group = entry != null ? entry.group() : "default";

        return text.replace("%lucktab_rank%", prefix)
                .replace("%lucktab_prefix%", prefix)
                .replace("%lucktab_suffix%", suffix)
                .replace("%lucktab_color%", color)
                .replace("%lucktab_group%", group)
                .replace("%lucktab_rank_display%", prefix + color + group + suffix);
    }

    public boolean placeholderApiPresent() {
        return placeholderApiPresent;
    }

    public String parse(String text) {
        return hexToLegacy(text);
    }

    public String gradient(String text, float offset) {
        if (text == null) {
            return "";
        }
        if (text.indexOf('<') < 0) {
            return text;
        }
        if (!text.contains("<gradient:")) {
            return MiniTags.convert(text, offset);
        }

        Matcher matcher = GRADIENT_PATTERN.matcher(text);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String from = matcher.group(1);
            String to = matcher.group(2);
            String inner = matcher.group(3);

            String formats = collectFormatCodes(inner);
            String plain = inner.replaceAll("<[^>]+>", "")
                    .replaceAll("&#[A-Fa-f0-9]{6}", "")
                    .replaceAll("&[0-9a-fk-orA-FK-OR]", "");

            if (plain.isEmpty()) {
                matcher.appendReplacement(result, "");
                continue;
            }
            matcher.appendReplacement(result,
                    Matcher.quoteReplacement(colorize(plain, formats, from, to, offset)));
        }

        matcher.appendTail(result);
        return MiniTags.convert(result.toString(), offset);
    }

    private String colorize(String plain, String formats, String from, String to, float offset) {
        int r1 = hex(from, 0);
        int g1 = hex(from, 2);
        int b1 = hex(from, 4);
        int r2 = hex(to, 0);
        int g2 = hex(to, 2);
        int b2 = hex(to, 4);

        int length = plain.length();
        StringBuilder out = new StringBuilder();

        for (int i = 0; i < length; i++) {
            float position = ((float) i / (float) Math.max(length - 1, 1) + offset) % 1.0F;
            float factor = (float) ((Math.sin(position * Math.PI * 2.0) + 1.0) / 2.0);
            int r = clamp((int) (r1 + factor * (r2 - r1)));
            int g = clamp((int) (g1 + factor * (g2 - g1)));
            int b = clamp((int) (b1 + factor * (b2 - b1)));
            out.append(String.format("&#%02X%02X%02X", r, g, b)).append(formats).append(plain.charAt(i));
        }
        return out.toString();
    }

    private String collectFormatCodes(String inner) {
        StringBuilder formats = new StringBuilder();
        Matcher matcher = FORMAT_PATTERN.matcher(inner);
        while (matcher.find()) {
            formats.append("&").append(matcher.group(1));
        }
        return formats.toString();
    }

    public String hexToLegacy(String text) {
        if (text == null) {
            return "";
        }

        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder result = new StringBuilder();

        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder replacement = new StringBuilder("§x");
            for (int i = 0; i < hex.length(); i++) {
                replacement.append('§').append(hex.charAt(i));
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement.toString()));
        }

        matcher.appendTail(result);
        return ChatColor.translateAlternateColorCodes('&', result.toString());
    }

    private int hex(String value, int position) {
        return Integer.parseInt(value.substring(position, position + 2), 16);
    }

    private int clamp(int value) {
        return Math.min(255, Math.max(0, value));
    }
}
