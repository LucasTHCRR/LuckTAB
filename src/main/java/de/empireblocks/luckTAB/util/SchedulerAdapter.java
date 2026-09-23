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

import java.lang.reflect.Method;
import java.util.function.Consumer;
import java.util.logging.Level;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

// One scheduling surface for both server families. On Folia every call lands on the global,
// entity or async scheduler, on everything else on the classic Bukkit scheduler. Folia is
// reached reflectively so the plugin still compiles and runs against plain Spigot.
public final class SchedulerAdapter {

    public interface Task {
        void cancel();
    }

    private final Plugin plugin;
    private final boolean folia;

    private Object globalScheduler;
    private Object asyncScheduler;

    public SchedulerAdapter(Plugin plugin) {
        this.plugin = plugin;
        this.folia = detectFolia();
        if (folia) {
            this.globalScheduler = call(Bukkit.class, "getGlobalRegionScheduler");
            this.asyncScheduler = call(Bukkit.class, "getAsyncScheduler");
        }
    }

    public static boolean detectFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public boolean isFolia() {
        return folia;
    }

    public void runGlobal(Runnable runnable) {
        if (folia) {
            invoke(globalScheduler, "run", 2, plugin, consumer(runnable));
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    public Task globalTimer(Runnable runnable, long delayTicks, long periodTicks) {
        long delay = Math.max(1L, delayTicks);
        long period = Math.max(1L, periodTicks);
        if (folia) {
            Object handle = invoke(globalScheduler, "runAtFixedRate", 4, plugin, consumer(runnable), delay, period);
            return () -> invoke(handle, "cancel", 0);
        }
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, runnable, delay, period);
        return task::cancel;
    }

    // Runs on the thread owning the entity; drops the work if the entity is gone by then.
    public void runAtEntity(Entity entity, Runnable runnable) {
        if (folia) {
            invoke(call(entity, "getScheduler"), "run", 3, plugin, consumer(runnable), null);
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    public void runAtEntityLater(Entity entity, Runnable runnable, long delayTicks) {
        long delay = Math.max(1L, delayTicks);
        if (folia) {
            invoke(call(entity, "getScheduler"), "runDelayed", 4, plugin, consumer(runnable), null, delay);
        } else {
            Bukkit.getScheduler().runTaskLater(plugin, runnable, delay);
        }
    }

    public void runAsync(Runnable runnable) {
        if (folia) {
            invoke(asyncScheduler, "runNow", 2, plugin, consumer(runnable));
        } else {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, runnable);
        }
    }

    private static Consumer<Object> consumer(Runnable runnable) {
        return ignored -> runnable.run();
    }

    private Object call(Object target, String method) {
        Object owner = target instanceof Class<?> ? null : target;
        Class<?> type = target instanceof Class<?> clazz ? clazz : target.getClass();
        try {
            Method found = type.getMethod(method);
            // Folia's scheduler implementations are not public classes.
            found.setAccessible(true);
            return found.invoke(owner);
        } catch (ReflectiveOperationException exception) {
            plugin.getLogger().log(Level.WARNING, "Folia scheduler lookup failed: " + method, exception);
            return null;
        }
    }

    private Object invoke(Object target, String name, int argCount, Object... args) {
        if (target == null) {
            return null;
        }
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != argCount) {
                continue;
            }
            try {
                method.setAccessible(true);
                return method.invoke(target, args);
            } catch (ReflectiveOperationException | IllegalArgumentException exception) {
                plugin.getLogger().log(Level.WARNING, "Folia scheduler call failed: " + name, exception);
                return null;
            }
        }
        return null;
    }
}
