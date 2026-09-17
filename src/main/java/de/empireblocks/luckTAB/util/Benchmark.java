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

package de.empireblocks.luckTAB.util;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

// Rolling timings for the update tasks, read back by /lucktab benchmark.
public final class Benchmark {

    private static final int WINDOW = 200;

    private final Map<String, Sample> samples = new ConcurrentHashMap<>();

    public void record(String section, long nanos) {
        samples.computeIfAbsent(section, key -> new Sample()).add(nanos);
    }

    public Map<String, Sample> samples() {
        return samples;
    }

    public void reset() {
        samples.clear();
    }

    public static final class Sample {

        private final AtomicLong count = new AtomicLong();
        private final AtomicLong total = new AtomicLong();
        private final AtomicLong max = new AtomicLong();

        void add(long nanos) {
            // Halve the window once it is full so the average follows the current load instead of
            // averaging over the whole uptime.
            if (count.get() >= WINDOW) {
                count.set(count.get() / 2);
                total.set(total.get() / 2);
                max.set(0L);
            }
            count.incrementAndGet();
            total.addAndGet(nanos);
            max.accumulateAndGet(nanos, Math::max);
        }

        public long count() {
            return count.get();
        }

        public double averageMicros() {
            long samples = count.get();
            return samples == 0L ? 0.0D : total.get() / (double) samples / 1000.0D;
        }

        public double maxMicros() {
            return max.get() / 1000.0D;
        }
    }
}
