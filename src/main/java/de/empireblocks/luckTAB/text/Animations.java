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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

// Named frame lists from the config, used as %anim_<name>% anywhere a placeholder is allowed.
public final class Animations {

    private static final Pattern PATTERN = Pattern.compile("%anim_([A-Za-z0-9_-]+)%");
    private static final int DEFAULT_INTERVAL = 40;

    private final Map<String, Animation> animations = new LinkedHashMap<>();

    public void load(FileConfiguration config) {
        animations.clear();

        ConfigurationSection section = config.getConfigurationSection("animations");
        if (section == null) {
            return;
        }

        for (String name : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(name);
            if (entry == null) {
                continue;
            }
            List<String> frames = entry.getStringList("frames");
            if (frames.isEmpty()) {
                continue;
            }
            animations.put(name, new Animation(frames, Math.max(1, entry.getInt("interval", DEFAULT_INTERVAL))));
        }
    }

    public boolean isEmpty() {
        return animations.isEmpty();
    }

    public String apply(String text, long tick) {
        if (animations.isEmpty() || text == null || text.indexOf("%anim_") < 0) {
            return text;
        }

        Matcher matcher = PATTERN.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            Animation animation = animations.get(matcher.group(1));
            String frame = animation == null ? matcher.group(0) : animation.frame(tick);
            matcher.appendReplacement(result, Matcher.quoteReplacement(frame));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    // Frames of an animation, plus how many ticks each of them is shown.
    private record Animation(List<String> frames, int interval) {

        String frame(long tick) {
            int index = (int) Math.floorMod(tick / interval, frames.size());
            return frames.get(index);
        }
    }

    // Splits a frame list into the frames that are currently due, for header and footer blocks
    // that rotate as a whole.
    public static List<String> frameAt(List<List<String>> frames, long tick, int interval) {
        if (frames.isEmpty()) {
            return List.of();
        }
        int index = (int) Math.floorMod(tick / Math.max(1, interval), frames.size());
        return new ArrayList<>(frames.get(index));
    }
}
