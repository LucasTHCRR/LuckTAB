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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

// Die Spielerliste eines Servers als Paket. Grosse Listen werden auf mehrere Teile verteilt,
// weil eine Plugin-Nachricht hoechstens 32 KB haben darf.
public final class Roster {

    static final int VERSION = 1;
    static final int MAX_PART_BYTES = 28_000;
    static final int MAX_PARTS = 256;
    static final Pattern SERVER_NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final Pattern PLAYER_NAME = Pattern.compile("[^\\s\\p{Cntrl}]{1,16}");
    private static final int MAX_TEXT = 8_000;

    // skin und signature sind leer, wenn sie in dieser Runde nicht mitgeschickt wurden
    public record Entry(UUID id, String name, String display, String group, int order, int ping,
                        String skin, String signature) {
    }

    public record Part(UUID instance, String server, long stamp, int index, int count, List<Entry> entries) {
    }

    private Roster() {
    }

    static List<byte[]> encode(UUID instance, String server, long stamp, List<Entry> entries) throws IOException {
        List<byte[]> rows = new ArrayList<>();
        for (Entry entry : entries) {
            byte[] row = row(entry);
            if (row.length <= MAX_PART_BYTES) {
                rows.add(row);
            }
        }

        List<List<byte[]>> parts = new ArrayList<>();
        parts.add(new ArrayList<>());
        int size = 0;
        for (byte[] row : rows) {
            if (size + row.length > MAX_PART_BYTES) {
                parts.add(new ArrayList<>());
                size = 0;
            }
            parts.get(parts.size() - 1).add(row);
            size += row.length;
        }

        List<byte[]> result = new ArrayList<>();
        int count = Math.min(MAX_PARTS, parts.size());
        for (int i = 0; i < count; i++) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(VERSION);
            writeId(out, instance);
            out.writeUTF(server);
            out.writeLong(stamp);
            out.writeShort(i);
            out.writeShort(count);
            out.writeShort(parts.get(i).size());
            for (byte[] row : parts.get(i)) {
                out.write(row);
            }
            result.add(bytes.toByteArray());
        }
        return result;
    }

    private static byte[] row(Entry entry) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        writeId(out, entry.id());
        out.writeUTF(entry.name());
        out.writeUTF(entry.display().length() > MAX_TEXT ? entry.name() : entry.display());
        out.writeUTF(entry.group());
        out.writeInt(entry.order());
        out.writeInt(entry.ping());
        out.writeUTF(entry.skin());
        out.writeUTF(entry.signature());
        return bytes.toByteArray();
    }

    static Part decode(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        int version = in.readUnsignedByte();
        if (version != VERSION) {
            throw new IOException("unknown format " + version + ", all servers need the same LuckTAB version");
        }
        UUID instance = readId(in);
        String server = in.readUTF();
        long stamp = in.readLong();
        int index = in.readUnsignedShort();
        int count = in.readUnsignedShort();
        if (!SERVER_NAME.matcher(server).matches() || count < 1 || count > MAX_PARTS || index >= count) {
            throw new IOException("broken header");
        }

        int size = in.readUnsignedShort();
        List<Entry> entries = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            Entry entry = new Entry(readId(in), in.readUTF(), in.readUTF(), in.readUTF(), in.readInt(), in.readInt(),
                    in.readUTF(), in.readUTF());
            if (PLAYER_NAME.matcher(entry.name()).matches()) {
                entries.add(entry);
            }
        }
        return new Part(instance, server, stamp, index, count, entries);
    }

    private static void writeId(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readId(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
