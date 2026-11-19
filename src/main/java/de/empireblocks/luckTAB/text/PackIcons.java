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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * Finds the icons on its own: the resource pack lists every glyph in assets/minecraft/font/default.json
 * and the picture name is the icon name, so rank_owner.png becomes :rank_owner:. The pack is the one
 * from server.properties unless another URL, zip or folder is configured. The result is cached.
 */
final class PackIcons {

    private static final String FONT_PATH = "assets/minecraft/font/default.json";
    private static final long MAX_BYTES = 400L * 1024 * 1024;
    private static final long REFRESH_MILLIS = 24L * 60 * 60 * 1000;

    private final Plugin plugin;
    private final Icons icons;
    private final File cacheFile;

    PackIcons(Plugin plugin, Icons icons) {
        this.plugin = plugin;
        this.icons = icons;
        this.cacheFile = new File(plugin.getDataFolder(), "icons-cache.yml");
    }

    /** ItemsAdder knows its own font images, :name: is the same syntax it uses. Reflection keeps it optional. */
    void hookItemsAdder(ConfigurationSection auto) {
        icons.setExternal(null);
        if (auto == null || !auto.getBoolean("itemsadder", true)
                || Bukkit.getPluginManager().getPlugin("ItemsAdder") == null) {
            return;
        }
        try {
            Class<?> wrapper = Class.forName("dev.lone.itemsadder.api.FontImages.FontImageWrapper");
            java.lang.reflect.Method replace = wrapper.getMethod("replaceFontImages", String.class);
            icons.setExternal(text -> {
                try {
                    Object result = replace.invoke(null, text);
                    return result instanceof String s ? s : text;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return text;
                }
            });
            plugin.getLogger().info("ItemsAdder found, using its font images for :name: icons.");
        } catch (ReflectiveOperationException | LinkageError e) {
            plugin.getLogger().warning("ItemsAdder is installed but its font image API was not found: " + e.getMessage());
        }
    }

    /**
     * Nexo and Oraxen keep a map from glyph character to glyph id. Both are looked up by reflection
     * (the plugin object itself, then its font manager), so neither is needed to run LuckTAB.
     * They load their glyphs late, so it is read once more a few seconds after the start.
     */
    void hookGlyphPlugins(ConfigurationSection auto) {
        if (auto == null || !auto.getBoolean("nexo-oraxen", true)) {
            icons.setPlugins(Map.of());
            return;
        }
        readGlyphPlugins();
        CompletableFuture.delayedExecutor(10, java.util.concurrent.TimeUnit.SECONDS).execute(this::readGlyphPlugins);
    }

    private void readGlyphPlugins() {
        Map<String, String> found = new HashMap<>();
        for (String name : new String[]{"Oraxen", "Nexo"}) {
            Plugin glyphPlugin = Bukkit.getPluginManager().getPlugin(name);
            if (glyphPlugin == null || !glyphPlugin.isEnabled()) {
                continue;
            }
            try {
                Object manager = call(glyphPlugin, "fontManager", "getFontManager");
                Object map = call(manager, "getUnicodeGlyphMap");
                if (map instanceof Map<?, ?> unicode) {
                    for (Map.Entry<?, ?> entry : unicode.entrySet()) {
                        if (entry.getKey() != null && entry.getValue() != null) {
                            found.put(entry.getValue().toString().toLowerCase(Locale.ROOT), entry.getKey().toString());
                        }
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                plugin.getLogger().warning(name + " is installed but its glyph list could not be read: " + e);
            }
        }
        icons.setPlugins(found);
        if (!found.isEmpty()) {
            plugin.getLogger().info("Found " + found.size() + " glyph(s) from Nexo or Oraxen.");
        }
    }

    private static Object call(Object target, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            try {
                return target.getClass().getMethod(name).invoke(target);
            } catch (NoSuchMethodException ignored) {
                // try the next name
            }
        }
        throw new NoSuchMethodException(String.join("/", names));
    }

    void reload(ConfigurationSection auto) {
        if (auto == null || !auto.getBoolean("enabled", true)) {
            icons.setAuto(Map.of());
            return;
        }
        String source = auto.getString("pack", "");
        if (source == null || source.isBlank()) {
            try {
                source = Bukkit.getServer().getResourcePack();
            } catch (RuntimeException | LinkageError e) {
                source = "";
            }
        }
        if (source == null || source.isBlank()) {
            icons.setAuto(Map.of());
            return;
        }
        String finalSource = source.trim();

        YamlConfiguration cache = YamlConfiguration.loadConfiguration(cacheFile);
        boolean sameSource = finalSource.equals(cache.getString("source"));
        boolean remote = finalSource.startsWith("http://") || finalSource.startsWith("https://");
        if (sameSource && cache.isConfigurationSection("icons")) {
            Map<String, String> cached = new HashMap<>();
            ConfigurationSection section = cache.getConfigurationSection("icons");
            for (String key : section.getKeys(false)) cached.put(key, section.getString(key, ""));
            icons.setAuto(cached);
            // A local pack is cheap to read again, a download only after a day
            if (remote && System.currentTimeMillis() - cache.getLong("fetched") < REFRESH_MILLIS) return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                Map<String, String> found = remote ? fromUrl(finalSource) : fromFile(resolve(finalSource));
                icons.setAuto(found);
                YamlConfiguration out = new YamlConfiguration();
                out.set("source", finalSource);
                out.set("fetched", System.currentTimeMillis());
                found.forEach((k, v) -> out.set("icons." + k, v));
                out.save(cacheFile);
                plugin.getLogger().info("Found " + found.size() + " icon(s) in the resource pack.");
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not read icons from the resource pack ("
                        + finalSource + "): " + e.getMessage());
            }
        });
    }

    private File resolve(String path) {
        File file = new File(path);
        return file.isAbsolute() ? file : new File(plugin.getDataFolder(), path);
    }

    private Map<String, String> fromFile(File file) throws IOException {
        if (file.isDirectory()) {
            File font = new File(file, FONT_PATH);
            if (!font.isFile()) throw new IOException("no " + FONT_PATH + " in " + file);
            try (InputStream in = java.nio.file.Files.newInputStream(font.toPath())) {
                return parse(in);
            }
        }
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry(FONT_PATH);
            if (entry == null) throw new IOException("no " + FONT_PATH + " in the pack");
            try (InputStream in = zip.getInputStream(entry)) {
                return parse(in);
            }
        }
    }

    private Map<String, String> fromUrl(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
        connection.setConnectTimeout(15_000);
        connection.setReadTimeout(60_000);
        connection.setRequestProperty("User-Agent", "LuckTAB");
        long length = connection.getContentLengthLong();
        if (length > MAX_BYTES) throw new IOException("the pack is bigger than " + (MAX_BYTES >> 20) + " MB");
        try (ZipInputStream zip = new ZipInputStream(connection.getInputStream())) {
            ZipEntry entry;
            long read = 0;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals(FONT_PATH)) return parse(zip);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = zip.read(buffer)) > 0) {
                    read += n;
                    if (read > MAX_BYTES) throw new IOException("the pack is too big");
                }
            }
        } finally {
            connection.disconnect();
        }
        throw new IOException("no " + FONT_PATH + " in the pack");
    }

    /** One bitmap picture with exactly one character becomes an icon named like the picture. */
    static Map<String, String> parse(InputStream in) {
        Map<String, String> found = new HashMap<>();
        JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray providers = root.has("providers") ? root.getAsJsonArray("providers") : new JsonArray();
        for (JsonElement element : providers) {
            JsonObject provider = element.getAsJsonObject();
            if (!provider.has("type") || !provider.get("type").getAsString().equals("bitmap")
                    || !provider.has("file") || !provider.has("chars")) {
                continue;
            }
            StringBuilder chars = new StringBuilder();
            for (JsonElement row : provider.getAsJsonArray("chars")) chars.append(row.getAsString());
            if (chars.codePointCount(0, chars.length()) != 1) continue;
            String file = provider.get("file").getAsString();
            String name = file.substring(file.lastIndexOf('/') + 1);
            name = name.substring(name.lastIndexOf(':') + 1);
            if (name.endsWith(".png")) name = name.substring(0, name.length() - 4);
            found.putIfAbsent(name.toLowerCase(Locale.ROOT), chars.toString());
        }
        return found;
    }
}
