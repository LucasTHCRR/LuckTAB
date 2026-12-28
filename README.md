<div align="center">

[![Discord](https://img.shields.io/badge/Discord-dc.gg%2Fpaperstream-5865F2?style=flat-square&logo=discord&logoColor=white)](https://dc.gg/paperstream)
[![Release](https://img.shields.io/modrinth/v/lucktab?style=flat-square&label=release&color=00AF5C)](https://modrinth.com/plugin/lucktab/versions)
[![Downloads](https://img.shields.io/modrinth/dt/lucktab?style=flat-square&label=downloads&color=00AF5C)](https://modrinth.com/plugin/lucktab)
[![Servers](https://img.shields.io/bstats/servers/32022?style=flat-square&label=servers&color=1E90FF)](https://bstats.org/plugin/bukkit/LuckTAB%20by%20LucasTHCR/32022)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square)](https://www.gnu.org/licenses/gpl-3.0.txt)

[![Built with Java 21](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/built-with/java21_vector.svg)](https://adoptium.net/)
[![Available for Paper](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/supported/paper_vector.svg)](https://papermc.io/)
[![Available for Purpur](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/supported/purpur_vector.svg)](https://purpurmc.org/)
[![Available for Spigot](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/supported/spigot_vector.svg)](https://www.spigotmc.org/)
[![Available for Bukkit](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/supported/bukkit_vector.svg)](https://dev.bukkit.org/)

[![Chat with us on Discord](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/social/discord-plural_vector.svg)](https://dc.gg/paperstream)
[![Available on Codeberg](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/available/codeberg_vector.svg)](https://codeberg.org/LucasTHCR/LuckTAB)

</div>

[![bStats](https://bstats.org/signatures/bukkit/LuckTAB%20by%20LucasTHCR.svg)](https://bstats.org/plugin/bukkit/LuckTAB%20by%20LucasTHCR/32022)

# LuckTAB

Tab list, name tags, sidebar and chat format, all driven by the LuckPerms group a
player is in. One `config.yml` decides what a rank looks like, and the plugin
applies that prefix everywhere at once: above the head, in the tab list, in front
of the chat message and in the sidebar.

Colors can be legacy codes, hex, or animated gradients that move on their own.
Header, footer and sidebar can differ per world and per permission, players can
switch their sidebar off, and lines that have nothing to say disappear on their own.

Full documentation is in the [wiki](https://codeberg.org/LucasTHCR/LuckTAB/wiki).

## Requirements

- Paper or Spigot on Minecraft 1.21+
- Java 21
- [LuckPerms](https://luckperms.net) (required)
- [PlaceholderAPI](https://www.spigotmc.org/resources/6245/) (optional)
- [ProtocolLib](https://www.spigotmc.org/resources/1997/) (optional, for the
  static info rows, players of other servers, extra name tag lines and the sidebar on Folia)
- EssentialsX, CMI or Purpur (optional, for the AFK tag)
- Geyser or Floodgate (optional, for Bedrock players)

On Paper the sidebar renders through components, so hex and gradients work in every
line. On Spigot the sidebar falls back to legacy colors; everything else is the same.

Bedrock players joining through Geyser are recognized through the Floodgate or Geyser API.
Geyser rebuilds the Bedrock sidebar on every change it receives, so the `bedrock` section of
the config gives them a slower update rate (once per second by default) and holds animations
still for them. They can also get their own sidebar and header/footer design with
`platform: bedrock`.

## Commands

| Command | Description | Permission |
| --- | --- | --- |
| `/lucktab reload` | Reload `config.yml` and rebuild every display | `lucktab.reload` |
| `/lucktab toggle`, `/sidebar`, `/sb` | Show or hide your own sidebar, remembered across rejoins | `lucktab.toggle` |
| `/lucktab setprefix <group> <prefix>` | Change a rank prefix in game and reload | `lucktab.edit` |
| `/lucktab setsuffix <group> <suffix>` | Change a rank suffix in game and reload | `lucktab.edit` |
| `/lucktab icons` | List the available icons | `lucktab.icons` |
| `/lucktab announce <seconds> <text>` | Show a message in every sidebar, a pipe character starts a new line, `stop` ends it | `lucktab.announce` |
| `/lucktab debug [player]` | Rank, team and why a design was chosen | `lucktab.debug` |
| `/lucktab benchmark` | What the updates cost, in microseconds per section | `lucktab.benchmark` |
| `/lucktab import tab` | Take over groups, header/footer, scoreboards and animations from TAB | `lucktab.migrate` |
| `/lucktab migrate to-luckperms` | Write the configured prefixes into LuckPerms groups | `lucktab.migrate` |
| `/lucktab migrate from-luckperms` | Read the prefixes of all LuckPerms groups back into the config | `lucktab.migrate` |

All permissions default to op, except `lucktab.toggle`, which everyone has.

`setprefix` and `setsuffix` save `config.yml` through Bukkit, which drops the
comments in it. The alias of the toggle command is configurable and is registered
at startup, so changing it needs a restart rather than a reload.

## Configuration

When a new version adds options, they are written into your existing `config.yml` on the next
start, with their comments. Your values stay as they are, and the previous file is kept as
`config.yml.bak`.

Ranks are one line each, in the order they should appear in the tab list. Top is
highest:

```yaml
prefixes:
  - "owner;<gradient:#FF0000:#FF7700>[Owner] </gradient>;;&#FF7700"
  - "admin;&#FF5555[Admin] &7;;&#FF5555"
  - "vip;&6[VIP] &7;;&6"
  - "default;&7[Player] &7;;&7"
```

The format is `luckperms_group;prefix;suffix;namecolor`. A player who is in none of
the listed groups gets the last entry.

`prefix-source` decides where prefixes come from. With `lucktab` they are read from
the config above, with `luckperms` the prefix and suffix come from the group meta in
LuckPerms and only the sort order and name color stay with the config. The two
`migrate` commands move the data between both sides, so switching does not mean
typing everything again.

`header-footer` and `scoreboard` each hold a `designs` section. A section named after
a world is used in that world, everything else falls back to `default`. A design can
also pick itself by permission, which is what a staff board next to a player board
needs:

```yaml
scoreboard:
  designs:
    staff:
      permission: lucktab.staff
      priority: 10
      title: "&c&lStaff"
      lines:
        - "&7TPS: &f%server_tps_1%"
```

A `condition` works the same way. This one takes over while a player is low on health:

```yaml
scoreboard:
  designs:
    low_health:
      condition: "%player_health% <= 6"
      priority: 20
      title: "&c&lCareful"
      lines:
        - "&7Health: &c%player_health%"
```

Operators are `=`, `!=`, `>`, `>=`, `<` and `<=` with a space on both sides.

`tab-list.sort-by` sorts the players inside a rank by a placeholder, on Minecraft 1.21.2 and newer.

Lines whose placeholders all come back empty, `0` or `null` are dropped instead of
leaving a gap, so `&7Clan: &f%clan_name%` is simply not there for a player without a
clan. Empty spacer lines always stay.

`animations` holds named frame lists, and `%anim_<name>%` prints the current frame
anywhere a placeholder is allowed. A header and footer design can carry `frames`
instead of one fixed block and rotate through them.

### Several servers

`network` puts the players of all servers behind Velocity or BungeeCord into one tab list. LuckTAB
goes on every server, each gets its own `server-name`, and the proxy needs nothing. Only use it when
players can join through the proxy only.

```yaml
network:
  enabled: true
  server-name: lobby
```

An empty server cannot report anything, so its last player can stay in the list for up to 20 seconds.

### For developers

`LuckTabAPI` shows a player a sidebar for a while, then their normal one comes back:

```java
LuckTabAPI.showSidebar(player, "&6&lRound 3", List.of("&7Kills: &f5"), 10);
LuckTabAPI.setPrefix(player, "<rainbow>[Winner]</rainbow> ");
LuckTabAPI.setLine(player, "job", "&7Job: &fMiner"); // %lucktab_line_job% in the config
```

### Colors

| Syntax | Example |
| --- | --- |
| Legacy | `&a`, `&l`, `&r` |
| Hex | `&#FF5555` |
| Gradient | `<gradient:#FF0000:#FF7700>text</gradient>` |
| MiniMessage | `<red>`, `<#FF5555>`, `<bold>`, `<rainbow>text</rainbow>` |

Gradients animate: the color wave shifts a little every two ticks, so a prefix
slowly cycles through its range.

### Placeholders

| Placeholder | Meaning |
| --- | --- |
| `%player%` | Player name |
| `%world%` | Current world |
| `%server_online%` | Online player count |
| `%server_max_players%` | Slot count |
| `%player_ping%` | Ping as a plain number |
| `%lucktab_ping_colored%` | Ping, green/yellow/red by the thresholds in `ping-colors` |
| `%lucktab_rank%` / `%lucktab_prefix%` | The rank prefix |
| `%lucktab_suffix%` | The rank suffix |
| `%lucktab_color%` | The name color of the rank |
| `%lucktab_rank_display%` | Prefix, color, group name and suffix in one |
| `%lucktab_ping_icon%` | Ping symbol from the `ping-icons` section |
| `%lucktab_icon_<name>%` | Icon from the `icons` section or the resource pack (`:name:` works too in LuckTAB lines and prefixes) |
| `%lucktab_tps%` | Server TPS with one decimal (Paper, `-` on Spigot) |
| `%lucktab_tps_colored%` | TPS, green from 19, yellow from 15, red below |
| `%lucktab_mspt%` | Average milliseconds per tick (Paper) |
| `%lucktab_afk%` | The AFK tag, empty while the player is active |
| `%lucktab_badges%` | Badges for every group the player is in |
| `%lucktab_platform%` | `Bedrock` for Geyser/Floodgate players, otherwise `Java` |
| `%anim_<name>%` | Current frame of an animation |
| `%chatPrefix%` / `%chatSuffix%` / `%chatBadges%` / `%playerName%` / `%message%` | Chat format only |

With PlaceholderAPI installed, its placeholders work in every LuckTAB text as well.
LuckTAB registers its own expansion in return, so other plugins can read
`%lucktab_prefix%`, `%lucktab_rank_display%`, `%lucktab_badges%` and the rest; append
`_plain` for a version without colors. That is also how DiscordSRV picks up the ranks
for its chat bridge: put the placeholder into the DiscordSRV message format.

## Building

```bash
mvn clean package
```

The finished jar lands in `target/LuckTAB-2.5-RELEASE.jar`. bStats is shaded and
relocated into `de.empireblocks.luckTAB.metrics`; paper-api, the LuckPerms API and
PlaceholderAPI are `provided` and stay out of the jar.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).
