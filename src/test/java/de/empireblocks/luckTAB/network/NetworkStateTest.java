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

package de.empireblocks.luckTAB.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class NetworkStateTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    private static Roster.Entry player(UUID id, String name, String skin) {
        return new Roster.Entry(id, name, "[VIP] " + name, "vip", 3, 20, skin, skin.isEmpty() ? "" : "sig");
    }

    private static boolean feed(NetworkState state, UUID instance, String server, long stamp, List<Roster.Entry> list)
            throws IOException {
        boolean fresh = false;
        for (byte[] part : Roster.encode(instance, server, stamp, list)) {
            assertTrue(part.length < 32_000);
            fresh |= state.accept(Roster.decode(part), stamp);
        }
        return fresh;
    }

    @Test
    void bigListsAreSplitAndJoinedAgain() throws IOException {
        List<Roster.Entry> many = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            many.add(player(UUID.randomUUID(), "Player" + i, "x".repeat(1200)));
        }
        NetworkState state = new NetworkState();
        assertTrue(feed(state, A, "lobby", 1000, many));
        assertEquals(300, state.remote(id -> false).size());
        assertFalse(feed(state, A, "lobby", 2000, many));
    }

    @Test
    void skinIsKeptWhenALaterListHasNone() throws IOException {
        NetworkState state = new NetworkState();
        UUID id = UUID.randomUUID();
        feed(state, A, "lobby", 1000, List.of(player(id, "Kim", "skin")));
        feed(state, A, "lobby", 2000, List.of(player(id, "Kim", "")));
        assertEquals("skin", state.remote(x -> false).get(0).skin());
    }

    @Test
    void switchingPlayerIsCountedOnce() throws IOException {
        NetworkState state = new NetworkState();
        UUID id = UUID.randomUUID();
        feed(state, A, "lobby", 1000, List.of(player(id, "Kim", "")));
        feed(state, B, "game", 3000, List.of(player(id, "Kim", "")));
        assertEquals("game", state.locations(x -> false).get(id));
        assertEquals(1, state.remote(x -> false).size());
        assertEquals(0, state.remote(id::equals).size());
    }

    @Test
    void silentServerDropsOutButAShortHangDoesNot() throws IOException {
        NetworkState state = new NetworkState();
        feed(state, A, "lobby", 1000, List.of(player(UUID.randomUUID(), "Kim", "")));
        state.expire(16_000);
        assertEquals(1, state.remote(x -> false).size());
        state.expire(22_000);
        assertEquals(0, state.remote(x -> false).size());
    }

    @Test
    void brokenDataIsRejected() {
        assertThrows(IOException.class, () -> Roster.decode(new byte[] {1, 2, 3}));
        assertThrows(IOException.class, () -> Roster.decode(new byte[] {9}));
    }
}
