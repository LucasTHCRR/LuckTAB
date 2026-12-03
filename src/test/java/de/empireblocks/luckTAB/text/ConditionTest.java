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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ConditionTest {

    private static boolean test(String condition, String value) {
        return Condition.test(condition, part -> part.replace("%x%", value));
    }

    @Test
    void comparesNumbers() {
        assertTrue(test("%x% > 5", "10"));
        assertFalse(test("%x% > 5", "5"));
        assertTrue(test("%x% >= 5", "5.0"));
        assertTrue(test("%x% = 5", "5.0"));
        assertTrue(test("%x% > 1000", "&a1,234"));
        assertFalse(test("%x% < 5", "abc"));
    }

    @Test
    void comparesText() {
        assertTrue(test("%x% = Red Team", "&cred team"));
        assertTrue(test("%x% != ", "clan"));
        assertFalse(test("%x% != ", ""));
        assertTrue(test("%x% = ", ""));
    }

    @Test
    void valueWithoutOperator() {
        assertTrue(test("%x%", "yes"));
        assertFalse(test("%x%", "no"));
        assertFalse(test("%x%", "0"));
        assertFalse(test("%x%", ""));
    }

    // Ein Operator im eingesetzten Wert darf die Bedingung nicht umbauen
    @Test
    void operatorInsideTheValueIsIgnored() {
        assertFalse(test("%x% = b", "a != b"));
    }
}
