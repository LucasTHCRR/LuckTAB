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

package de.empireblocks.luckTAB.migration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class TabImporterTest {

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    @Test
    void takesOverGroupsDesignsAndAnimations() throws Exception {
        YamlConfiguration config = yaml("""
                header-footer:
                  enabled: true
                  designs:
                    nether:
                      display-condition: "%world%=nether;%health%>=5"
                      header: ["Hot"]
                      footer: []
                    default:
                      header: ["<#FFFFFF>Hi</#FFFF00>", "%animation:web%"]
                      footer: ["%ping% %memory-used%"]
                scoreboard-teams:
                  sorting-types: ["GROUPS:owner,default"]
                scoreboard:
                  enabled: true
                  scoreboards:
                    java:
                      display-condition: "%player-version-id%>=765;%bedrock%=false"
                      title: "T"
                      lines: ["Online||%online%", "plain"]
                    other:
                      title: "O"
                      lines: ["x"]
                """);
        YamlConfiguration groups = yaml("""
                _DEFAULT_:
                  tabprefix: "&7"
                Owner:
                  tabprefix: "&c[Owner] "
                VIP:
                  tabprefix: "&6[VIP] &e"
                """);
        YamlConfiguration animations = yaml("web:\n  change-interval: 200\n  texts: ['a', 'b']\n");
        YamlConfiguration target = yaml("scoreboard:\n  designs:\n    default:\n      title: old\n");

        TabImporter importer = new TabImporter();
        importer.run(config, groups, animations, target);

        assertEquals(List.of("owner;&c[Owner] &c;;&c", "vip;&6[VIP] &e;;&e", "default;&7;;&7"),
                target.getStringList("prefixes"));
        assertEquals(List.of("%world% = nether", "%player_health% >= 5"),
                target.getStringList("header-footer.designs.nether.condition"));
        assertEquals("<gradient:#FFFFFF:#FFFF00>Hi</gradient>",
                target.getStringList("header-footer.designs.default.header").get(0));
        assertEquals("%anim_web%", target.getStringList("header-footer.designs.default.header").get(1));
        assertEquals(4, target.getInt("animations.web.interval"));
        assertEquals("java", target.getString("scoreboard.designs.java.platform"));
        assertFalse(target.isSet("scoreboard.designs.java.condition"));
        assertEquals(List.of("%server_online%", ""), target.getStringList("scoreboard.designs.java.numbers"));
        assertEquals("O", target.getString("scoreboard.designs.default.title"));
        assertTrue(importer.notes().toString().contains("%memory-used%"));
    }
}
