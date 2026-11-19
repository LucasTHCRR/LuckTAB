package de.empireblocks.luckTAB.update;

import java.util.Set;

import org.bukkit.Bukkit;

import de.empireblocks.luckTAB.LuckTAB;
import de.empireblocks.updaterapi.AutoUpdater;
import de.empireblocks.updaterapi.UpdaterAPI;
import de.empireblocks.updaterapi.provider.HangarProvider;
import de.empireblocks.updaterapi.provider.ModrinthProvider;

// auto-update: true legt eine neuere Version in den Update-Ordner, aktiv wird sie beim naechsten Start
public final class AutoUpdate {

    private static final String MODRINTH_ID = "MzWKBKRk";

    private AutoUpdate() {}

    public static void run(LuckTAB plugin) {
        if (!plugin.getConfig().getBoolean("auto-update", false)) {
            return;
        }

        String version = plugin.getDescription().getVersion();
        String agent = "LucasTHCR/LuckTAB/" + version + " (https://paperstream.dev)";
        // Ein Release-Build sieht nur Releases, ein Beta-Build auch Betas
        Set<String> types = version.toUpperCase().endsWith("-RELEASE") ? Set.of("release") : Set.of("release", "beta");

        plugin.scheduler().runAsync(() -> {
            try {
                UpdaterAPI api = UpdaterAPI.builder(version, agent)
                        .addProvider(new ModrinthProvider(MODRINTH_ID, agent))
                        .addProvider(new HangarProvider("LucasTHCR", "LuckTAB", agent))
                        .minecraftVersion(Bukkit.getBukkitVersion().split("-")[0])
                        .acceptedTypes(types)
                        .logger(plugin.getLogger())
                        .build();
                AutoUpdater updater = new AutoUpdater(api, agent);
                AutoUpdater.Result result = updater.checkAndStage(plugin.jarFile(), Bukkit.getUpdateFolderFile());
                updater.logResult(result, plugin.getLogger(), "LuckTAB");
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Auto update failed: " + e.getMessage());
            }
        });
    }
}
