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

// teamKey ist sonst die Gruppe. Ein Spieler mit eigenem Prefix aus der API braucht ein eigenes Team.
public record RankEntry(String group, String prefix, String suffix, String color, int sortOrder, String teamKey) {

    private static final int MAX_TEAM_NAME_LENGTH = 16;

    public RankEntry(String group, String prefix, String suffix, String color, int sortOrder) {
        this(group, prefix, suffix, color, sortOrder, group);
    }

    public boolean personal() {
        return !teamKey.equals(group);
    }

    public String teamName() {
        return teamName(false, false);
    }

    // Mirror teams for players whose name tag is hidden or who are away. They carry the same rank
    // prefix, plus NAME_TAG_VISIBILITY NEVER or the AFK tag. The marker sits behind the sort
    // order, so a player in a mirror team still sorts inside their own rank block.
    public String teamName(boolean hidden, boolean afk) {
        return teamName(marker(hidden, afk));
    }

    private static char marker(boolean hidden, boolean afk) {
        if (afk) {
            return hidden ? 'd' : 'c';
        }
        return hidden ? 'b' : 'a';
    }

    // The marker is part of the sort block, not of the group name: a group literally called
    // "hidden" would otherwise produce the same team name as the hidden mirror of another group.
    private String teamName(char marker) {
        String name = ("lt_" + String.format("%03d", sortOrder) + marker + "_" + teamKey)
                .replaceAll("[^a-zA-Z0-9_]", "");
        return name.length() > MAX_TEAM_NAME_LENGTH ? name.substring(0, MAX_TEAM_NAME_LENGTH) : name;
    }

    public String colorOrReset() {
        return color.isEmpty() ? "&r" : color;
    }
}
