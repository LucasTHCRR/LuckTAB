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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.luckTAB.rank.RankEntry;
import de.empireblocks.luckTAB.text.Condition;
import de.empireblocks.luckTAB.util.Afk;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

// Sortiert die Tab-Liste innerhalb der Raenge nach einem Platzhalter. Nutzt die Listen-Reihenfolge
// des Clients (ab 1.21.2), die vor den Teams zaehlt, und laeuft deshalb auch auf Folia.
public final class TabSorter {

    public record Row(UUID id, String name, int rank, boolean afk, BigDecimal number, String text) {
    }

    private final LuckTAB plugin;
    private final boolean supported;
    private final Map<UUID, Row> rows = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> sent = new ConcurrentHashMap<>();
    private volatile boolean warned;

    public TabSorter(LuckTAB plugin) {
        this.plugin = plugin;
        this.supported = detect();
    }

    private static boolean detect() {
        try {
            Player.class.getMethod("setPlayerListOrder", int.class);
            return true;
        } catch (NoSuchMethodException exception) {
            return false;
        }
    }

    private String placeholder() {
        String value = plugin.getConfig().getString("tab-list.sort-by", "");
        return value == null ? "" : value.trim();
    }

    private boolean afkLast() {
        return plugin.getConfig().getBoolean("tab-list.sort-afk-last", false);
    }

    private boolean enabled() {
        return !placeholder().isEmpty() || afkLast();
    }

    public void update() {
        if (!enabled()) {
            if (!sent.isEmpty()) {
                sent.clear();
                rows.clear();
                plugin.forEachPlayer(player -> player.setPlayerListOrder(0));
            }
            return;
        }
        if (!supported) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("tab-list.sort-by and sort-afk-last need Minecraft 1.21.2 or newer.");
            }
            return;
        }

        // Auf Folia kommen die Werte aus dem Thread des Spielers und zaehlen ab der naechsten Runde
        plugin.forEachPlayer(this::read);

        List<Row> current = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Row row = rows.get(player.getUniqueId());
            if (row != null) {
                current.add(row);
            }
        }
        sort(current, plugin.getConfig().getBoolean("tab-list.sort-descending", true));

        // Der Client zeigt die hoechste Zahl oben
        int order = current.size();
        for (Row row : current) {
            int wanted = order--;
            Player player = Bukkit.getPlayer(row.id());
            if (player == null || Integer.valueOf(wanted).equals(sent.put(row.id(), wanted))) {
                continue;
            }
            if (plugin.scheduler().isFolia()) {
                plugin.scheduler().runAtEntity(player, () -> player.setPlayerListOrder(wanted));
            } else {
                player.setPlayerListOrder(wanted);
            }
        }
    }

    private void read(Player player) {
        RankEntry rank = plugin.ranks().cached(player);
        String placeholder = placeholder();
        String value = placeholder.isEmpty() ? "" : Condition.plain(plugin.text().renderToString(placeholder, player));
        boolean afk = afkLast() && Afk.isAfk(player);
        rows.put(player.getUniqueId(), new Row(player.getUniqueId(), player.getName(),
                rank == null ? Integer.MAX_VALUE : rank.sortOrder(), afk, Condition.number(value), value));
    }

    // Rang zuerst, dann AFK, dann der Wert. Zahlen stehen immer vor Text, leere Werte ganz hinten.
    public static void sort(List<Row> rows, boolean descending) {
        Comparator<BigDecimal> numbers = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        Comparator<String> texts = descending
                ? String.CASE_INSENSITIVE_ORDER.reversed() : String.CASE_INSENSITIVE_ORDER;
        rows.sort(Comparator.comparingInt(Row::rank)
                .thenComparing(Row::afk)
                .thenComparing(Row::number, Comparator.nullsLast(numbers))
                .thenComparing(row -> row.text().isEmpty())
                .thenComparing((a, b) -> a.number() != null ? 0 : texts.compare(a.text(), b.text()))
                .thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER));
    }

    public void forget(UUID uuid) {
        rows.remove(uuid);
        sent.remove(uuid);
    }
}
