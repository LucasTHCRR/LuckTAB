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

package de.empireblocks.luckTAB.update;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.empireblocks.updaterapi.Versions;
import org.junit.jupiter.api.Test;

class VersionTest {

    @Test
    void fourPartVersionIsOrderedCorrectly() {
        assertTrue(Versions.isNewer("4.0.0.0-RELEASE", "3.0.0-RELEASE"));
        assertTrue(Versions.isNewer("4.0.1-RELEASE", "4.0.0.0-RELEASE"));
        assertFalse(Versions.isNewer("3.0.0-RELEASE", "4.0.0.0-RELEASE"));
    }
}
