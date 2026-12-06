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

package de.empireblocks.luckTAB.display;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import de.empireblocks.luckTAB.text.Condition;
import org.junit.jupiter.api.Test;

class TabSorterTest {

    private static TabSorter.Row row(String name, int rank, boolean afk, String value) {
        return new TabSorter.Row(UUID.randomUUID(), name, rank, afk, Condition.number(value), value);
    }

    private static List<String> sorted(boolean descending) {
        List<TabSorter.Row> rows = new ArrayList<>(List.of(
                row("empty", 1, false, ""), row("nine", 1, false, "9"), row("text", 1, false, "abc"),
                row("ten", 1, false, "10"), row("away", 1, true, "99"), row("owner", 0, false, "1")));
        TabSorter.sort(rows, descending);
        return rows.stream().map(TabSorter.Row::name).toList();
    }

    @Test
    void rankThenAfkThenValue() {
        assertEquals(List.of("owner", "ten", "nine", "text", "empty", "away"), sorted(true));
        assertEquals(List.of("owner", "nine", "ten", "text", "empty", "away"), sorted(false));
    }
}
