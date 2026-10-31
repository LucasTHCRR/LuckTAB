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

package de.empireblocks.luckTAB.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Brings an older config.yml up to date without throwing away what is in it. Taken over from
// ViewDistanceTweaks. It works on the text, not through the YAML API, because a parse and
// rewrite would hand back a valid file with every comment stripped out.
//
// Bukkit already falls back to the bundled values for anything the file lacks, so this does not
// change how the plugin behaves. It makes the options visible: a section nobody can see in their
// file is a setting nobody knows they can change.
public final class ConfigUpgrader {

    // Bump this whenever the bundled config.yml gains a block or an option.
    public static final int CURRENT_VERSION = 3;

    static final String VERSION_KEY = "config-version";

    // Every top-level block of the bundled file, in the order it appears there.
    static final List<String> KNOWN_BLOCKS = List.of(
            "ping-colors", "ping-icons", "icons", "icons-auto", "afk", "prefix-source", "animations", "tab-list",
            "useChatFormat", "chatFormat", "chat", "prefixes", "badges", "nametags", "below-name",
            "header-footer", "scoreboard", "bedrock");

    // Blocks whose children are the server's own names - animation names, ping thresholds. Adding
    // the bundled examples there would not fill a gap, it would add a "50" ping step to a file that
    // deliberately uses 80 and 200.
    static final Set<String> FREE_FORM = Set.of("animations", "ping-icons", "icons");

    // Options whose built-in fallback is not the bundled value. A file without them runs with
    // no name suffix and no /sidebar alias; adding the bundled lines would put the ping into
    // every tab name and claim a command another plugin may already own.
    static final Set<String> NOT_ADDED = Set.of(
            "tab-list.name-suffix", "scoreboard.toggle-command", "scoreboard.toggle-aliases");

    private static final Pattern TOP_LEVEL = Pattern.compile("^([A-Za-z0-9_-]+):.*$");
    private static final Pattern CHILD = Pattern.compile("^(\\s+)([A-Za-z0-9_-]+):.*$");

    private ConfigUpgrader() {
    }

    public record Result(List<String> added, boolean versionBumped, String failure) {

        public boolean changedAnything() {
            return !added.isEmpty() || versionBumped;
        }

        static Result nothing() {
            return new Result(List.of(), false, null);
        }

        static Result failed(String why) {
            return new Result(List.of(), false, why);
        }
    }

    public static Result upgrade(Path userConfig, String shippedYaml, int targetVersion) {
        try {
            if (!Files.isRegularFile(userConfig)) {
                return Result.nothing();
            }

            String existing = Files.readString(userConfig, StandardCharsets.UTF_8);
            Map<String, String> shippedBlocks = topLevelBlocks(shippedYaml);

            List<String> missing = new ArrayList<>();
            for (String key : KNOWN_BLOCKS) {
                if (shippedBlocks.containsKey(key) && !declaresKey(existing, key)) {
                    missing.add(key);
                }
            }

            List<String> addedKeys = new ArrayList<>(missing);
            String merged = mergeMissingChildren(existing, shippedYaml, addedKeys);

            boolean needsVersion = readVersion(existing) < targetVersion;
            if (missing.isEmpty() && !needsVersion && merged.equals(existing)) {
                return Result.nothing();
            }

            // One backup per upgrade, taken before anything is written.
            Files.copy(userConfig, userConfig.resolveSibling(userConfig.getFileName() + ".bak"),
                    StandardCopyOption.REPLACE_EXISTING);

            String newline = existing.contains("\r\n") ? "\r\n" : "\n";
            StringBuilder out = new StringBuilder(setVersion(merged, targetVersion, newline));
            if (!missing.isEmpty()) {
                if (out.charAt(out.length() - 1) != '\n') {
                    out.append(newline);
                }
                out.append(newline).append(newline);
                out.append("# ── Added by an update ───────────────────────").append(newline);
                out.append("# These blocks were missing from this file and ran on the").append(newline);
                out.append("# built-in defaults. Here they are with their comments;").append(newline);
                out.append("# move them wherever you like.").append(newline);
                for (String key : missing) {
                    out.append(newline).append(shippedBlocks.get(key).replace("\n", newline));
                    if (out.charAt(out.length() - 1) != '\n') {
                        out.append(newline);
                    }
                }
            }

            Files.writeString(userConfig, out.toString(), StandardCharsets.UTF_8);
            return new Result(addedKeys, needsVersion, null);
        } catch (IOException | RuntimeException exception) {
            // An upgrade that cannot be completed must not stop the plugin from starting on the
            // config the server already has.
            return Result.failed(exception.toString());
        }
    }

    // Splits a YAML document into its top-level blocks, each carrying the comment lines written
    // directly above it.
    static Map<String, String> topLevelBlocks(String yaml) {
        Map<String, String> blocks = new LinkedHashMap<>();
        String[] lines = stripCarriageReturns(yaml.split("\n", -1));

        int i = 0;
        while (i < lines.length) {
            Matcher matcher = TOP_LEVEL.matcher(lines[i]);
            if (!matcher.matches()) {
                i++;
                continue;
            }

            String key = matcher.group(1);
            // Walk back over the comment block that introduces this key, stopping at a blank line
            // or at another key's content.
            int start = i;
            while (start > 0 && lines[start - 1].startsWith("#")) {
                start--;
            }

            int end = i + 1;
            while (end < lines.length && !TOP_LEVEL.matcher(lines[end]).matches()) {
                end++;
            }
            // Trailing comments belong to whatever comes next, not to this block.
            int stop = end;
            while (stop > i + 1 && (lines[stop - 1].isBlank() || lines[stop - 1].startsWith("#"))) {
                stop--;
            }

            blocks.put(key, String.join("\n", Arrays.copyOfRange(lines, start, stop)));
            i = end;
        }
        return blocks;
    }

    // Adds options the bundled file has inside a block the user's file already declares.
    static String mergeMissingChildren(String userYaml, String shippedYaml, List<String> addedKeys) {
        Map<String, String> shippedBlocks = topLevelBlocks(shippedYaml);
        // A file saved on Windows keeps a \r at the end of every line, and Java counts \r as a
        // line terminator, so ".*$" leaves it unconsumed and matches() fails on every line. The
        // merge would then find no blocks at all and quietly do nothing. The endings are stripped
        // for matching and put back when the file is rebuilt.
        boolean crlf = userYaml.contains("\r\n");
        String[] lines = stripCarriageReturns(userYaml.split("\n", -1));

        // Splices are collected first and applied back to front, so that an insertion never
        // shifts the line numbers of one still to be made.
        List<Integer> at = new ArrayList<>();
        List<List<String>> insert = new ArrayList<>();

        for (Map.Entry<String, int[]> block : topLevelRanges(lines).entrySet()) {
            String shipped = shippedBlocks.get(block.getKey());
            if (shipped == null || FREE_FORM.contains(block.getKey())) {
                continue;
            }

            int start = block.getValue()[0];
            int stop = block.getValue()[1];
            // A block written inline ("foo: {}" or "foo: bar") owns no child lines, and hanging
            // children off it would contradict the value already there. A trailing comment is not
            // a value, though: "tab-list:  # my note" still gets topped up.
            String afterColon = lines[start].replaceFirst("^[^:]*:", "").trim();
            if (!afterColon.isEmpty() && !afterColon.startsWith("#")) {
                continue;
            }

            Map<String, String> want = childBlocks(shipped);
            if (want.isEmpty()) {
                continue;
            }
            Map<String, String> have = childBlocks(String.join("\n", Arrays.copyOfRange(lines, start, stop)));

            // Siblings of one mapping must all sit at the same column, so bundled text indented
            // differently would not merely look odd, it would not parse.
            int targetIndent = have.isEmpty()
                    ? indentOf(want.values().iterator().next())
                    : indentOf(have.values().iterator().next());

            List<String> add = new ArrayList<>();
            for (Map.Entry<String, String> child : want.entrySet()) {
                if (have.containsKey(child.getKey()) || NOT_ADDED.contains(block.getKey() + "." + child.getKey())) {
                    continue;
                }
                addedKeys.add(block.getKey() + "." + child.getKey());
                add.add(reindent(child.getValue(), targetIndent));
            }
            if (add.isEmpty()) {
                continue;
            }

            at.add(stop);
            insert.add(add);
        }

        if (at.isEmpty()) {
            return userYaml;
        }

        List<String> out = new ArrayList<>(Arrays.asList(lines));
        for (int i = at.size() - 1; i >= 0; i--) {
            List<String> block = new ArrayList<>();
            for (String text : insert.get(i)) {
                block.add("");
                block.addAll(Arrays.asList(text.split("\n", -1)));
            }
            out.addAll(at.get(i), block);
        }
        return String.join(crlf ? "\r\n" : "\n", out);
    }

    // Every top-level key in the document, mapped to {firstLine, lineAfterItsContent}.
    static Map<String, int[]> topLevelRanges(String[] lines) {
        Map<String, int[]> ranges = new LinkedHashMap<>();
        int i = 0;
        while (i < lines.length) {
            Matcher matcher = TOP_LEVEL.matcher(lines[i]);
            if (!matcher.matches()) {
                i++;
                continue;
            }
            int end = i + 1;
            while (end < lines.length && !TOP_LEVEL.matcher(lines[end]).matches()) {
                end++;
            }
            // Trailing blanks and comments introduce whatever comes next, so the block's own
            // content ends before them - which is also where anything added to it belongs.
            int stop = end;
            while (stop > i + 1 && (lines[stop - 1].isBlank() || lines[stop - 1].strip().startsWith("#"))) {
                stop--;
            }
            ranges.put(matcher.group(1), new int[] {i, stop});
            i = end;
        }
        return ranges;
    }

    // The direct children of one block, each with the comment lines above it. "Direct" means at
    // the shallowest indentation the block uses; anything deeper travels along inside its parent.
    static Map<String, String> childBlocks(String blockText) {
        Map<String, String> children = new LinkedHashMap<>();
        String[] lines = blockText.split("\n", -1);

        int depth = Integer.MAX_VALUE;
        for (String line : lines) {
            Matcher matcher = CHILD.matcher(line);
            if (matcher.matches()) {
                depth = Math.min(depth, matcher.group(1).length());
            }
        }
        if (depth == Integer.MAX_VALUE) {
            return children;
        }

        int i = 0;
        while (i < lines.length) {
            Matcher matcher = CHILD.matcher(lines[i]);
            if (!matcher.matches() || matcher.group(1).length() != depth) {
                i++;
                continue;
            }

            int start = i;
            while (start > 0 && lines[start - 1].strip().startsWith("#")) {
                start--;
            }

            int end = i + 1;
            while (end < lines.length) {
                Matcher next = CHILD.matcher(lines[end]);
                if (next.matches() && next.group(1).length() == depth) {
                    break;
                }
                end++;
            }
            int stop = end;
            while (stop > i + 1 && (lines[stop - 1].isBlank() || lines[stop - 1].strip().startsWith("#"))) {
                stop--;
            }

            children.put(matcher.group(2), String.join("\n", Arrays.copyOfRange(lines, start, stop)));
            i = end;
        }
        return children;
    }

    private static String[] stripCarriageReturns(String[] lines) {
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].endsWith("\r")) {
                lines[i] = lines[i].substring(0, lines[i].length() - 1);
            }
        }
        return lines;
    }

    private static int indentOf(String text) {
        for (String line : text.split("\n", -1)) {
            if (line.isBlank() || line.strip().startsWith("#")) {
                continue;
            }
            return line.length() - line.stripLeading().length();
        }
        return 2;
    }

    private static String reindent(String text, int indent) {
        int shift = indent - indentOf(text);
        if (shift == 0) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            if (out.length() > 0) {
                out.append('\n');
            }
            if (line.isBlank()) {
                out.append(line);
            } else if (shift > 0) {
                out.append(" ".repeat(shift)).append(line);
            } else {
                int drop = Math.min(-shift, line.length() - line.stripLeading().length());
                out.append(line.substring(drop));
            }
        }
        return out.toString();
    }

    // Whether the document sets this key at the top level, ignoring commented-out copies.
    static boolean declaresKey(String yaml, String key) {
        return Pattern.compile("^" + Pattern.quote(key) + ":", Pattern.MULTILINE).matcher(yaml).find();
    }

    static int readVersion(String yaml) {
        Matcher matcher = Pattern.compile("^" + VERSION_KEY + ":\\s*(\\d+)", Pattern.MULTILINE).matcher(yaml);
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : 1;
    }

    // Replaces the version marker, or puts one at the top when the file predates it.
    static String setVersion(String yaml, int version, String newline) {
        Matcher matcher = Pattern.compile("^" + VERSION_KEY + ":[ \\t]*\\d+[^\\r\\n]*", Pattern.MULTILINE).matcher(yaml);
        if (matcher.find()) {
            return matcher.replaceFirst(Matcher.quoteReplacement(VERSION_KEY + ": " + version));
        }
        return VERSION_KEY + ": " + version + newline + yaml;
    }
}
