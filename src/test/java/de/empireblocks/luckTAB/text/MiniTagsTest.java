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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MiniTagsTest {

    private static String convert(String text) {
        return MiniTags.convert(text, 0.0F);
    }

    @Test
    void colorsAndFormats() {
        assertEquals("&cHi", convert("<red>Hi"));
        assertEquals("&#FF0000Hi", convert("<#ff0000>Hi"));
        assertEquals("&6&lHi&6 you", convert("<gold><bold>Hi</bold> you"));
        assertEquals("&7a &cb&7 c", convert("&7a <red>b</red> c"));
        assertEquals("&aHi", convert("<color:green>Hi"));
    }

    @Test
    void unknownTagsAndPlainTextStay() {
        assertEquals("a <3 b", convert("a <3 b"));
        assertEquals("<click:run_command>x", convert("<click:run_command>x"));
        assertEquals("%x% <= 5", convert("%x% <= 5"));
    }

    @Test
    void rainbowAndGradientColorEveryLetter() {
        String rainbow = convert("<rainbow>abc</rainbow>!");
        assertTrue(rainbow.matches("(&#[0-9A-F]{6}[abc]){3}&r!"), rainbow);
        String gradient = convert("<gradient:red:blue:#00ff00>&lab</gradient>");
        assertTrue(gradient.matches("(&#[0-9A-F]{6}&l[ab]){2}&r"), gradient);
        assertFalse(convert("<rainbow>open").contains("<"));
    }
}
