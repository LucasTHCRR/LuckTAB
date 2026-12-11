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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Uebersetzt die Farb- und Format-Tags aus MiniMessage in &-Codes, damit sie auch auf Spigot gehen.
// Unbekannte Tags bleiben als Text stehen.
public final class MiniTags {

    private static final Pattern TAG = Pattern.compile("<(/?)(#[A-Fa-f0-9]{6}|[A-Za-z_]+)((?::[#A-Za-z0-9_.!-]+)*)>");
    private static final Pattern CODE = Pattern.compile("[&\u00a7]([0-9a-fk-orA-FK-OR])|&(#[A-Fa-f0-9]{6})");
    private static final Pattern HEX = Pattern.compile("#[A-Fa-f0-9]{6}");

    private static final Map<String, String> COLORS = Map.ofEntries(
            Map.entry("black", "0"), Map.entry("dark_blue", "1"), Map.entry("dark_green", "2"),
            Map.entry("dark_aqua", "3"), Map.entry("dark_red", "4"), Map.entry("dark_purple", "5"),
            Map.entry("gold", "6"), Map.entry("gray", "7"), Map.entry("grey", "7"),
            Map.entry("dark_gray", "8"), Map.entry("dark_grey", "8"), Map.entry("blue", "9"),
            Map.entry("green", "a"), Map.entry("aqua", "b"), Map.entry("red", "c"),
            Map.entry("light_purple", "d"), Map.entry("yellow", "e"), Map.entry("white", "f"));
    private static final int[] RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
    private static final Map<String, String> FORMATS = Map.ofEntries(
            Map.entry("bold", "l"), Map.entry("b", "l"), Map.entry("italic", "o"), Map.entry("i", "o"),
            Map.entry("em", "o"), Map.entry("underlined", "n"), Map.entry("u", "n"),
            Map.entry("strikethrough", "m"), Map.entry("st", "m"),
            Map.entry("obfuscated", "k"), Map.entry("obf", "k"));

    private static final class Frame {
        final String name;
        String color;
        String formats;

        Frame(String name, String color, String formats) {
            this.name = name;
            this.color = color;
            this.formats = formats;
        }

        String codes() {
            return (color.isEmpty() ? "&r" : color) + formats;
        }
    }

    private MiniTags() {
    }

    public static String convert(String text, float offset) {
        if (text == null || text.indexOf('<') < 0) {
            return text;
        }
        Deque<Frame> stack = new ArrayDeque<>();
        stack.push(new Frame("", "", ""));
        StringBuilder out = new StringBuilder();
        Matcher matcher = TAG.matcher(text);
        int from = 0;

        while (matcher.find(from)) {
            append(out, text.substring(from, matcher.start()), stack.peek());
            from = matcher.end();

            boolean closing = !matcher.group(1).isEmpty();
            String name = name(matcher.group(2));
            String[] arguments = matcher.group(3).isEmpty() ? new String[0] : matcher.group(3).substring(1).split(":");
            Frame top = stack.peek();

            if (name.equals("reset")) {
                while (stack.size() > 1) {
                    stack.pop();
                }
                stack.peek().color = "";
                stack.peek().formats = "";
                out.append("&r");
            } else if (name.equals("gradient") || name.equals("rainbow")) {
                List<Integer> colors = name.equals("rainbow") ? List.of() : colors(arguments);
                if (closing || colors == null) {
                    if (!closing) {
                        out.append(matcher.group());
                    }
                    continue;
                }
                Matcher end = Pattern.compile("</" + name + ">", Pattern.CASE_INSENSITIVE).matcher(text);
                int innerEnd = end.find(from) ? end.start() : text.length();
                paint(out, text.substring(from, innerEnd), colors, top.formats, offset);
                boolean closed = innerEnd < text.length();
                from = closed ? end.end() : innerEnd;
                if (closed) {
                    out.append(top.codes());
                }
            } else if (closing) {
                if (known(name) && contains(stack, name)) {
                    while (!stack.pop().name.equals(name)) {
                        // innere, nicht geschlossene Tags enden mit
                    }
                    out.append(stack.peek().codes());
                } else if (!known(name)) {
                    out.append(matcher.group());
                }
            } else if (FORMATS.containsKey(name)) {
                String code = "&" + FORMATS.get(name);
                stack.push(new Frame(name, top.color, top.formats + code));
                out.append(code);
            } else {
                String color = name.equals("color") ? (arguments.length == 0 ? null : code(arguments[0])) : code(name);
                if (color == null) {
                    out.append(matcher.group());
                    continue;
                }
                Frame frame = new Frame(name, color, top.formats);
                stack.push(frame);
                out.append(frame.codes());
            }
        }
        append(out, text.substring(from), stack.peek());
        return out.toString();
    }

    // Merkt sich &-Codes im Text, damit nach einem schliessenden Tag die richtige Farbe zurueckkommt
    private static void append(StringBuilder out, String plain, Frame frame) {
        Matcher matcher = CODE.matcher(plain);
        while (matcher.find()) {
            if (matcher.group(2) != null) {
                frame.color = "&" + matcher.group(2);
                frame.formats = "";
                continue;
            }
            char code = Character.toLowerCase(matcher.group(1).charAt(0));
            if (code == 'r') {
                frame.color = "";
                frame.formats = "";
            } else if (code >= 'k' && code <= 'o') {
                frame.formats += "&" + code;
            } else {
                frame.color = "&" + code;
                frame.formats = "";
            }
        }
        out.append(plain);
    }

    private static String name(String raw) {
        String name = raw.toLowerCase(Locale.ROOT);
        return name.equals("c") || name.equals("colour") ? "color" : name;
    }

    private static boolean known(String name) {
        return name.equals("color") || FORMATS.containsKey(name) || code(name) != null;
    }

    private static boolean contains(Deque<Frame> stack, String name) {
        for (Frame frame : stack) {
            if (frame.name.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String code(String color) {
        if (HEX.matcher(color).matches()) {
            return "&" + color.toUpperCase(Locale.ROOT);
        }
        String code = COLORS.get(color.toLowerCase(Locale.ROOT));
        return code == null ? null : "&" + code;
    }

    // null, wenn eine Farbe unbekannt ist
    private static List<Integer> colors(String[] arguments) {
        List<Integer> colors = new ArrayList<>();
        for (String argument : arguments) {
            String code = COLORS.get(argument.toLowerCase(Locale.ROOT));
            if (HEX.matcher(argument).matches()) {
                colors.add(Integer.parseInt(argument.substring(1), 16));
            } else if (code != null) {
                colors.add(RGB[Integer.parseInt(code, 16)]);
            } else {
                return null;
            }
        }
        if (colors.isEmpty()) {
            return List.of(0xFFFFFF, 0x000000);
        }
        return colors.size() == 1 ? List.of(colors.get(0), colors.get(0)) : colors;
    }

    private static void paint(StringBuilder out, String inner, List<Integer> colors, String outerFormats, float offset) {
        StringBuilder formats = new StringBuilder(outerFormats);
        Matcher tags = TAG.matcher(inner);
        while (tags.find()) {
            String format = FORMATS.get(name(tags.group(2)));
            if (format != null && tags.group(1).isEmpty()) {
                formats.append('&').append(format);
            }
        }
        Matcher codes = CODE.matcher(inner);
        while (codes.find()) {
            if (codes.group(1) != null && "klmno".indexOf(Character.toLowerCase(codes.group(1).charAt(0))) >= 0) {
                formats.append('&').append(codes.group(1));
            }
        }

        int[] letters = CODE.matcher(TAG.matcher(inner).replaceAll("")).replaceAll("").codePoints().toArray();
        for (int i = 0; i < letters.length; i++) {
            float position = (float) i / Math.max(1, letters.length) + offset;
            int rgb = colors.isEmpty()
                    ? java.awt.Color.HSBtoRGB(position, 1.0F, 1.0F) & 0xFFFFFF
                    : between(colors, position % 1.0F);
            out.append(String.format("&#%06X", rgb)).append(formats).appendCodePoint(letters[i]);
        }
    }

    // Laeuft hin und zurueck, damit die Animation keinen Sprung hat
    private static int between(List<Integer> colors, float position) {
        float there = position < 0.5F ? position * 2.0F : 2.0F - position * 2.0F;
        float scaled = there * (colors.size() - 1);
        int index = Math.min(colors.size() - 2, (int) scaled);
        float part = scaled - index;
        int a = colors.get(index);
        int b = colors.get(index + 1);
        int rgb = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int from = a >> shift & 0xFF;
            int to = b >> shift & 0xFF;
            rgb |= Math.round(from + (to - from) * part) << shift;
        }
        return rgb;
    }
}
