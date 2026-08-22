# LuckTAB

[![Chat with us on Discord](https://raw.githubusercontent.com/intergrav/devins-badges/v3/assets/cozy/social/discord-plural_vector.svg)](https://dc.gg/paperstream)

[![bStats](https://bstats.org/signatures/bukkit/LuckTAB%20by%20LucasTHCR.svg)](https://bstats.org/plugin/bukkit/LuckTAB%20by%20LucasTHCR/32022)

Tab list, name tags, sidebar and chat format, all driven by the LuckPerms group a
player is in. One `config.yml` decides what a rank looks like, and the plugin
applies that prefix everywhere at once: above the head, in the tab list, in front
of the chat message and in the sidebar.

Colors can be legacy codes, hex, or animated gradients that move on their own.
Header, footer and sidebar can differ per world.

## Requirements

- Paper or Spigot on Minecraft 1.21+
- Java 21
- [LuckPerms](https://luckperms.net) (required)
- [PlaceholderAPI](https://www.spigotmc.org/resources/6245/) (optional)

On Paper the sidebar renders through components, so hex and gradients work in every
line. On Spigot the sidebar falls back to legacy colors; everything else is the same.

## Commands

| Command | Description | Permission |
| --- | --- | --- |
| `/lucktab reload` | Reload `config.yml` and rebuild every display | `lucktab.reload` |
| `/lucktab migrate to-luckperms` | Write the configured prefixes into LuckPerms groups | `lucktab.migrate` |
| `/lucktab migrate from-luckperms` | Read the prefixes of all LuckPerms groups back into the config | `lucktab.migrate` |

All permissions default to op.

## Configuration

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
a world is used in that world, everything else falls back to `default`.

### Colors

| Syntax | Example |
| --- | --- |
| Legacy | `&a`, `&l`, `&r` |
| Hex | `&#FF5555` |
| Gradient | `<gradient:#FF0000:#FF7700>text</gradient>` |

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
| `%chatPrefix%` / `%chatSuffix%` / `%playerName%` / `%message%` | Chat format only |

With PlaceholderAPI installed, its placeholders work in every LuckTAB text as well.

## Building

```bash
mvn clean package
```

The finished jar lands in `target/LuckTAB-2.2-RELEASE.jar`. bStats is shaded and
relocated into `de.empireblocks.luckTAB.metrics`; paper-api, the LuckPerms API and
PlaceholderAPI are `provided` and stay out of the jar.

## License

GNU General Public License v3.0. See [LICENSE](LICENSE).
