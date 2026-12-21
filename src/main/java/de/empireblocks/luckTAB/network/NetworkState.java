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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

// Was die anderen Server zuletzt gemeldet haben. Ein Server ohne Spieler kann nichts schicken,
// deshalb faellt seine Liste nach einer Weile von selbst weg.
final class NetworkState {

    // Gemeldet wird alle 4 Sekunden, ein kurzer Haenger darf niemanden aus der Liste werfen
    static final long TIMEOUT_MILLIS = 20_000L;

    private record Server(UUID instance, long stamp, long seen, Map<UUID, Roster.Entry> players) {
    }

    private record Pending(UUID instance, long stamp, List<Roster.Entry>[] parts) {
    }

    private final Map<String, Server> servers = new LinkedHashMap<>();
    private final Map<String, Pending> pending = new HashMap<>();
    private final Map<UUID, String[]> skins = new HashMap<>();

    // true, wenn der Server neu ist und die eigenen Skins braucht
    @SuppressWarnings("unchecked")
    synchronized boolean accept(Roster.Part part, long now) {
        Server known = servers.get(part.server());
        if (known != null && known.instance().equals(part.instance()) && part.stamp() <= known.stamp()) {
            return false;
        }
        Pending waiting = pending.get(part.server());
        if (waiting == null || waiting.stamp() != part.stamp() || !waiting.instance().equals(part.instance())
                || waiting.parts().length != part.count()) {
            waiting = new Pending(part.instance(), part.stamp(), new List[part.count()]);
            pending.put(part.server(), waiting);
        }
        waiting.parts()[part.index()] = part.entries();
        for (List<Roster.Entry> entries : waiting.parts()) {
            if (entries == null) {
                return false;
            }
        }

        pending.remove(part.server());
        Map<UUID, Roster.Entry> players = new LinkedHashMap<>();
        for (List<Roster.Entry> entries : waiting.parts()) {
            for (Roster.Entry entry : entries) {
                if (!entry.skin().isEmpty()) {
                    skins.put(entry.id(), new String[] {entry.skin(), entry.signature()});
                }
                players.put(entry.id(), entry);
            }
        }
        servers.put(part.server(), new Server(part.instance(), part.stamp(), now, players));
        return known == null || !known.instance().equals(part.instance());
    }

    synchronized void expire(long now) {
        servers.values().removeIf(server -> now - server.seen() > TIMEOUT_MILLIS);
        pending.keySet().removeIf(name -> !servers.containsKey(name)
                && now - pending.get(name).stamp() > TIMEOUT_MILLIS);
        Set<UUID> online = new HashSet<>();
        servers.values().forEach(server -> online.addAll(server.players().keySet()));
        skins.keySet().retainAll(online);
    }

    // Beim Serverwechsel steht ein Spieler kurz auf zwei Listen, dann zaehlt die neueste
    synchronized Map<UUID, String> locations(Predicate<UUID> local) {
        Map<UUID, String> where = new LinkedHashMap<>();
        Map<UUID, Long> newest = new HashMap<>();
        servers.forEach((name, server) -> {
            for (UUID id : server.players().keySet()) {
                if (!local.test(id) && server.seen() >= newest.getOrDefault(id, Long.MIN_VALUE)) {
                    newest.put(id, server.seen());
                    where.put(id, name);
                }
            }
        });
        return where;
    }

    synchronized List<Roster.Entry> remote(Predicate<UUID> local) {
        List<Roster.Entry> result = new ArrayList<>();
        locations(local).forEach((id, name) -> {
            Roster.Entry entry = servers.get(name).players().get(id);
            String[] skin = skins.getOrDefault(id, new String[] {"", ""});
            result.add(new Roster.Entry(id, entry.name(), entry.display(), entry.group(), entry.order(), entry.ping(),
                    skin[0], skin[1]));
        });
        return result;
    }

    synchronized void clear() {
        servers.clear();
        pending.clear();
        skins.clear();
    }
}
