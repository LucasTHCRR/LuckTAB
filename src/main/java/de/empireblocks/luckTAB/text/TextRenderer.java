package de.empireblocks.luckTAB.text;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.rank.RankRegistry;
import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Turns configured strings into finished text: placeholders, animated gradients,
 * hex colors and finally either an Adventure {@link Component} or a legacy string.
 */
public final class TextRenderer {

    private static final Pattern GRADIENT_PATTERN =
            Pattern.compile("<gradient:#([A-Fa-f0-9]{6}):#([A-Fa-f0-9]{6})>(.*?)</gradient>", Pattern.DOTALL);
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern FORMAT_PATTERN = Pattern.compile("&([k-orK-OR])");

    /** How far the gradient animation advances per animation tick. */
    private static final float GRADIENT_STEP = 0.03F;

    /** Reads config text, where colors are written with {@code &}. */
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    /**
     * Writes text for APIs that still take legacy strings, such as
     * {@link org.bukkit.scoreboard.Team#setPrefix(String)}. Those expect section signs;
     * serializing with {@code &} makes the client print the codes verbatim.
     */
    private final LegacyComponentSerializer section = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private final Plugin plugin;
    private final RankRegistry ranks;
    private final boolean placeholderApiPresent;

    private volatile float gradientOffset = 0.0F;

    public TextRenderer(Plugin plugin, RankRegistry ranks, boolean placeholderApiPresent) {
        this.plugin = plugin;
        this.ranks = ranks;
        this.placeholderApiPresent = placeholderApiPresent;
    }

    public void advanceGradient() {
        gradientOffset = (gradientOffset + GRADIENT_STEP) % 1.0F;
    }

    public float gradientOffset() {
        return gradientOffset;
    }

    // ── Rendering ────────────────────────────────────────────────────────────

    /** Renders a line and returns it as a component (Paper path). */
    public Component renderLine(String raw, Player player) {
        if (raw == null) {
            return Component.empty();
        }
        return parse(applyPlaceholders(raw, player));
    }

    /** Renders a line but keeps the raw color codes, so callers can diff it cheaply. */
    public String renderToString(String raw, Player player) {
        return raw == null ? "" : applyPlaceholders(raw, player);
    }

    /** Renders a line into a legacy string with section signs (Spigot path). */
    public String renderLegacyLine(String raw, Player player) {
        return raw == null ? "" : hexToLegacy(applyPlaceholders(raw, player));
    }

    /** Joins several config lines into one component separated by newlines. */
    public Component buildComponent(List<String> lines, Player player) {
        Component result = Component.empty();
        for (int i = 0; i < lines.size(); i++) {
            result = result.append(renderLine(lines.get(i), player));
            if (i < lines.size() - 1) {
                result = result.append(Component.newline());
            }
        }
        return result;
    }

    private String applyPlaceholders(String raw, Player player) {
        String text = plainPlaceholders(raw, player);
        text = pingColorPlaceholder(text, player);
        if (placeholderApiPresent) {
            text = PlaceholderAPI.setPlaceholders(player, text);
        }
        text = rankPlaceholders(text, player);
        return gradient(text, gradientOffset);
    }

    // ── Placeholders ─────────────────────────────────────────────────────────

    public String plainPlaceholders(String text, Player player) {
        return text.replace("%player%", player.getName())
                .replace("%world%", player.getWorld().getName())
                .replace("%server_online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("%server_max_players%", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("%player_ping%", String.valueOf(player.getPing()));
    }

    public String pingColorPlaceholder(String text, Player player) {
        if (!text.contains("%lucktab_ping_colored%")) {
            return text;
        }
        int ping = player.getPing();
        int good = plugin.getConfig().getInt("ping-colors.good", 50);
        int medium = plugin.getConfig().getInt("ping-colors.medium", 100);
        String color = ping <= good ? "&a" : (ping <= medium ? "&e" : "&c");
        return text.replace("%lucktab_ping_colored%", color + ping + "ms");
    }

    public String rankPlaceholders(String text, Player player) {
        RankEntry entry = ranks.cached(player);
        String prefix = entry != null ? gradient(entry.prefix(), gradientOffset) : "";
        String suffix = entry != null ? gradient(entry.suffix(), gradientOffset) : "";
        String color = entry != null ? entry.color() : "";
        String group = entry != null ? entry.group() : "default";

        return text.replace("%lucktab_rank%", prefix)
                .replace("%lucktab_prefix%", prefix)
                .replace("%lucktab_suffix%", suffix)
                .replace("%lucktab_color%", color)
                .replace("%lucktab_rank_display%", prefix + color + group + suffix);
    }

    public boolean placeholderApiPresent() {
        return placeholderApiPresent;
    }

    // ── Colors ───────────────────────────────────────────────────────────────

    /** Deserializes legacy and hex color codes into a component. */
    public Component parse(String text) {
        return text != null && !text.isEmpty() ? legacy.deserialize(text) : Component.empty();
    }

    /** Converts config text into a section-sign string suitable for team prefixes. */
    public String legacyStr(String text) {
        return section.serialize(parse(text));
    }

    /**
     * Expands {@code <gradient:#RRGGBB:#RRGGBB>…</gradient>} into per-character hex
     * codes. The {@code offset} shifts the color wave and drives the animation.
     */
    public String gradient(String text, float offset) {
        if (text == null) {
            return "";
        }
        if (text.isEmpty() || !text.contains("<gradient:")) {
            return text;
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
        return result.toString();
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

    /** Converts {@code &#RRGGBB} into the {@code §x§R§R§G§G§B§B} format Spigot understands. */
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
