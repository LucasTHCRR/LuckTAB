# Changelog

## 4.0.0.0-RELEASE

LuckTAB passed 4,000 downloads on Modrinth, thank you all. The four digits are for that.

### Added

- Designs can have a `condition`, for example `condition: "%player_health% <= 6"`. The sidebar or
  header/footer only shows while it is true. A list works too, then all of them have to be true.
- `/lucktab announce <seconds> <text>` puts a message into every sidebar and goes back to the normal
  design afterwards. `|` starts a new line, `/lucktab announce stop` ends it early. The layout is in
  `scoreboard.announce`.
- `tab-list.sort-by` sorts players inside their rank by any placeholder, `sort-afk-last` moves AFK
  players to the end of their rank. Both need Minecraft 1.21.2 or newer.
- `/lucktab debug [player]` shows rank, team and why a design was chosen or not.
- One tab list for the whole network. With `network.enabled` the servers behind Velocity or BungeeCord
  share their players, the proxy needs no plugin. `%online_<server>%` and `%network_online%` count them.
  The rows need ProtocolLib.
- `nametags.extra-lines` shows more lines above the name, a clan for example. Needs ProtocolLib and
  does not work on Folia.
- MiniMessage colors in every text: `<red>`, `<#ff0000>`, `<bold>`, `<rainbow>` and gradients with more
  than two colors. The `&` codes stay as they are.
- `/lucktab import tab` takes over groups, header/footer, scoreboards and animations from a TAB
  config and keeps a copy of your old file.
- `LuckTabAPI` for other plugins: own prefix or suffix for a player, lines for the sidebar
  (`%lucktab_line_<id>%`), a sidebar for some seconds, announcements.
- `%lucktab_group%` works without PlaceholderAPI.
- `ping-refresh-seconds`: the shown ping stays the same for 20 seconds by default instead of jumping
  around on every update. 0 brings the old behaviour back.

### Fixed

- `tab-list.fake-entries` failed on Minecraft 1.21.9 and newer.
- config.yml upgrades added options a second time when the file held a list written with the
  dash at the key's indentation, which is how the server saves it after `/lucktab setprefix`.
  This comes with updater-api 1.7.0.

### Changed

- The update notice and `auto-update` use the same code from the updater-api.
- config.yml keeps one backup per version the file started from, `config.yml.bak-<version>`,
  next to the latest `config.yml.bak`.

Tested on Paper 1.21.11 (two servers behind Velocity, ProtocolLib 5.4.0), Paper 26.3 and Folia 1.21.11. Not tested:
Spigot, BungeeCord, and Bedrock players with the new features.

## 3.0.0-RELEASE

LuckTAB passed 3,000 downloads on Modrinth, thank you all. This release is named after that.

### Added

- Sidebar pages. A design can list `pages`, each with its own lines and optionally its own title
  and numbers, and `page-interval` (ticks) decides how long a page stays. See the example in the config.
- The sidebar on Folia. With ProtocolLib installed it is sent as packets, with the same designs,
  pages, conditional lines and `/sidebar` toggle. Name tags and below-name stay off on Folia.
- `/lucktab icons` lists every icon with its symbol (`lucktab.icons`).
- `%lucktab_icon_<name>%` is part of the PlaceholderAPI expansion now, so other plugins can use it.
- A prefix with a `:name:` that has no icon is logged once as a warning.
- `tab-list.show-only-same-world` works: players in another world are hidden from the tab list.
- `auto-update` in the config (off by default): downloads a newer version into the update folder,
  it is applied at the next restart. A release build only follows releases, a beta build both.

### Changed

- `/lucktab migrate from-luckperms` sorts the groups by their LuckPerms weight, highest first.
- Without gradients and `%anim_...%` in the config the displays refresh every 10 ticks instead of
  every 2, which costs a lot less on big servers.
- config.yml is upgraded with the VersionedUpgrader of the updater-api now. It only adds what a
  release really brought, so options you deleted stay deleted. The old `config-version` marker
  becomes `version`.
- The rank list is replaced as a whole on reload, so the chat thread never reads a half built list.

### Fixed

- Gradients written directly into `chatFormat` showed as plain text on Spigot.

Tested on Spigot 1.21.11 (world filter, config upgrade from every older release, pages, gradient chat, `/lucktab icons`), Folia 1.21.11 with
ProtocolLib 5.4.0 (packet sidebar and pages) and Paper 26.3 with ViaVersion. Not tested: Bedrock
players on the packet sidebar and the ItemsAdder and Oraxen hooks.

## 2.9.0-RELEASE

### Added

- Icons. Write `:name:` in any line, in a LuckPerms prefix or suffix, or use `%lucktab_icon_<name>%`,
  and it turns into the configured symbol. Names without an icon stay as they are.
- Own icons in the new `icons` section of the config. They can be plain symbols with colour codes
  or the private use character of a resource pack glyph, e.g. `"\uE001"`.
- Automatic icons from the resource pack (`icons-auto`). LuckTAB reads the glyphs of the pack from
  `server.properties`, or of the `pack` you set (URL, zip or folder). The picture name is the icon
  name, so `rank_owner.png` becomes `:rank_owner:`. Only pictures with exactly one character count.
- With ItemsAdder installed its font images work as `:name:`, with Nexo or Oraxen their glyph ids.
- The config upgrader adds the new `icons` and `icons-auto` blocks to existing files.

Tested on Paper 26.3 (with ViaVersion and ViaBackwards, Java bot on 1.21.11), Folia 1.21.11 and Spigot 1.21.11. Not tested: the ItemsAdder, Nexo and Oraxen hooks and a pack loaded from a URL.

## 2.8.1-BETA

### Fixed

- With `prefix-source: luckperms` the name tag above the player still showed the prefix from the
  `prefixes` list. The name tag teams were built from that list only, so the LuckPerms prefix never
  reached them. They are now built from the prefixes LuckPerms returns for the players online.
- With `prefix-source: luckperms`, players whose LuckPerms group is missing from the `prefixes`
  list got the prefix of the last entry in that list. They now get their LuckPerms prefix as well;
  the list only decides colour and order for them, and they sort below the listed groups.
- Right after joining, before the rank was loaded, a player briefly showed the last entry of the
  `prefixes` list.

Tested on Paper 26.3 with LuckPerms on MariaDB. Not tested on Folia or Spigot.

## 2.8-RELEASE

### Added

- Geyser and Floodgate support. Bedrock players are detected through the Floodgate API, or the
  Geyser API when only Geyser is installed, and get their own treatment, set in the new `bedrock`
  section of the config:
  - `update-interval` (default 20 ticks): how often their sidebar and name tags are refreshed.
  - `animations` (default off): gradients and `%anim_...%` stay on their first frame for them.
    Every frame change made Geyser redraw the whole Bedrock sidebar.
  - `fake-entries` (default off): fake tab rows, which Geyser shows as extra players with a skin.
  - Header and footer are no longer sent to Bedrock players at all, Bedrock cannot show them.
- `platform: bedrock` or `platform: java` in a sidebar or header/footer design, so Bedrock
  players can get a layout of their own.
- `%lucktab_platform%` (`Bedrock` or `Java`), also as `%lucktab_bedrock%` (`true`/`false`) through
  PlaceholderAPI.
- config.yml is now upgraded on start and on `/lucktab reload`: blocks and options a newer version
  added are written into the existing file with their comments, and the old file is kept as
  `config.yml.bak`. Nothing that is already there is changed. Your own ping steps and animations
  get no examples mixed in, and the ping behind the tab name and the `/sidebar` alias are not
  added to a file that never had them, because without them the plugin runs without either.
  The file carries a `config-version` marker for this.

### Fixed

- LuckTAB sent far more packets than it needed to, which made Geyser lag. The sidebar title, the
  hidden numbers and the per-line number format went out on every update, ten times a second per
  player and line, even when nothing had changed; so did the header and footer, and the rank
  team prefixes on every board every two seconds. With the default config that was well over a
  hundred scoreboard packets per second per player. Geyser throttles at 20 and then rebuilds the
  Bedrock sidebar four times a second. Now each of them is only sent when it actually changed.
- The update check took the first entry of the Modrinth list and only checked whether it was the
  same text as the running version. A server on a newer build was told to update to an older one,
  and every server on a release was offered the latest beta. It now picks the highest version
  number, and a release build only looks at releases.
- Tab list names were compared against `getPlayerListName()`, which does not always return the
  same string that was set. When it differed, every player's name went out to everybody on every
  update.
- An animated rank prefix went out ten times a second to all four of its teams on every board,
  even when nobody had that rank. Teams without members are skipped now and catch up as soon
  as someone joins them.
- Fake tab rows were added again for every viewer every two seconds. They are added once now and
  only a changed text is sent afterwards.
- Bedrock players saw raw line keys such as `lt_00000000_0` in the sidebar. Floodgate UUIDs all
  start with `00000000-0000-0000`, and the sidebar only used the first eight characters, so every
  Bedrock player shared the same line keys and line cache. The id now comes from the whole UUID.

## 2.7-RELEASE

### Added

- `%lucktab_tps%`, `%lucktab_tps_colored%` and `%lucktab_mspt%`, for a staff board or a footer
  without PlaceholderAPI. TPS is green from 19, yellow from 15 and red below. Both come from
  Paper; on Spigot they show `-` instead of breaking the line. Also available through the
  PlaceholderAPI expansion.

### Changed

- The Folia support from 2.6-BETA is now part of a stable release, so servers on the default
  `release` update channel get it as well.

## 2.6-BETA

### Added

- Folia support, with a reduced feature set. Folia does not allow a scoreboard per player, and
  the sidebar, name tags, tab sorting and below-name are all built on one. On Folia LuckTAB
  therefore runs tab list names, header and footer, ping icons and the chat format, and switches
  the rest off. The console says so at startup, and `/lucktab toggle` tells the player instead
  of failing. Paper, Purpur and Spigot keep the full feature set, nothing changes there.

### Changed

- All scheduling goes through one adapter that uses the global, entity and async schedulers on
  Folia and the Bukkit scheduler everywhere else. On Folia every player is updated on the thread
  that owns them.
- bStats is not started on Folia, because it schedules through the Bukkit scheduler.

## 2.5-RELEASE

### Added

- A scoreboard players can switch off. `/lucktab toggle` and a configurable alias - `/sidebar`
  and `/sb` by default - hide and show the sidebar, and the choice is written to `toggles.yml`
  so it survives a rejoin. Turn the whole thing off with `scoreboard.toggle-enabled: false`.
- Conditional scoreboard lines. A line whose placeholders all come back empty, `0` or `null`
  disappears instead of leaving a gap, so `&7Clan: &f%clan_name%` is simply not there for a
  player without a clan. Spacer lines without a placeholder always stay.
  Switch it off with `scoreboard.hide-empty-lines: false`.
- Designs by permission, not only by world. Every design under `scoreboard.designs` and
  `header-footer.designs` takes `permission`, `worlds` and `priority`, which is what a staff
  board with TPS and RAM next to a normal player board needs. Designs named after a world keep
  working as before.
- Hiding the red numbers on the right of the sidebar, and replacing them with text of your own
  through the `numbers` list. Needs Paper 1.20.4 or newer.
- Animations. `animations` holds named frame lists with their own interval, and `%anim_<name>%`
  puts the current frame anywhere a placeholder is allowed: the sidebar title, a line, the
  header, the chat format.
- Rotating header and footer. A design can carry `frames` instead of one fixed block, and the
  blocks change every `frame-interval` ticks, header and footer in step.
- AFK support for EssentialsX, CMI and Purpur. An away player gets the `[AFK]` tag in the tab
  list and above their head, and their name is grayed out. All of it is configurable under
  `afk`, and none of the three plugins is required.
- Ping icons. `ping-icons` maps a ping to a symbol, and `%lucktab_ping_icon%` prints it.
  `tab-list.name-suffix` puts free text behind the player name in the tab list.
- Static info rows in the tab list, for a Discord or store line. They are not real players, so
  they need ProtocolLib; without it `tab-list.fake-entries` is ignored.
- Name tag visibility rules. Name tags can be hidden in named worlds, while sneaking, and for
  everyone holding a permission. `nametags.visibility` and `nametags.collision` expose the two
  team options directly.
- A second line under the player name, either the health bar or a numeric placeholder.
  Minecraft renders that slot as a number plus a title, which is what `below-name` reflects.
- Hover cards and click actions on the player name in chat, and `@Name` mentions that highlight
  the name and play a sound for the player who was named. Hover and click are Paper only,
  mentions work everywhere.
- Badges for the groups that did not win the prefix. `badges.groups` maps a group to a symbol,
  and `%lucktab_badges%` or `%chatBadges%` prints all of them.
- `/lucktab setprefix <group> <prefix>` and `/lucktab setsuffix <group> <suffix>` change a rank
  in game and reload right away. Note that this rewrites `config.yml` through Bukkit, which
  drops the comments in it.
- `/lucktab benchmark` reports what the updates cost, in microseconds, per section.
- A PlaceholderAPI expansion. Other plugins can read `%lucktab_prefix%`, `%lucktab_rank_display%`,
  `%lucktab_badges%` and the rest, each also with a `_plain` variant without colors. This is how
  DiscordSRV picks up the ranks for its chat bridge: put the placeholder into the DiscordSRV
  message format.

### Changed

- `lucktab.use` is granted to everyone now, so that `/lucktab toggle` is usable without op.
  Every subcommand still checks its own permission, and the new ones are `lucktab.toggle`
  (everyone), `lucktab.edit` and `lucktab.benchmark` (op).
- Name tags and tab list sorting are re-checked every two seconds instead of only on join,
  because AFK state and name tag visibility change on their own.

## 2.4-RELEASE

### Fixed

- LuckTAB never started on Spigot. The text renderer, the tab list and the sidebar were
  written against Adventure and Paper-only methods, and Spigot ships neither, so `onEnable`
  died with a `NoClassDefFoundError` before the command executor was registered. The command
  itself stayed registered, which is why `/lucktab reload` and `/lucktab migrate` answered
  with nothing but the `/lucktab <reload|migrate>` usage line from `plugin.yml` while the
  tab list, name tags and sidebar stayed empty. Rendering now runs on the Bukkit API with
  legacy color codes on every server, and the Adventure calls are isolated in a class that
  is only loaded on Paper.
- A failing start no longer leaves the plugin half enabled. Spigot keeps a plugin marked as
  enabled when `onEnable` throws, so the broken state was silent apart from one line in the
  log. Startup errors now disable the plugin and say so.
- `/lucktab` required `lucktab.reload` for every subcommand, including the migration and the
  help output. It checks `lucktab.use` now, and `lucktab.reload` only where it reloads.

### Added

- Tab completion for `/lucktab`, for the subcommands and for the migration directions.

## 2.2-RELEASE

### Fixed

- Name tags showed the raw color codes. The prefix above a player's head read
  `&7[Player]` instead of a gray `[Player]`. Team prefixes were serialized with the
  same `&` character that is used to read the config, but `Team#setPrefix` expects
  section signs and hands anything else straight to the client as text. Output now
  goes through a separate serializer.
- Players who joined a running server were never sorted into a rank team on anyone
  else's scoreboard. Only the board of the joining player was rebuilt, so everyone
  already online saw the newcomer without a name tag prefix and unsorted in the tab
  list until the next reload or the next LuckPerms recalculation.
- Tab list sorting broke with more than ten ranks. The client sorts by team name, and
  `lt_10_` sorts between `lt_1_` and `lt_2_`. The sort order in the team name is now
  zero padded.
- Two groups with long, similar names could end up sharing a team. Team names are cut
  to 16 characters, which turned `lt_0_supermoderator` and `lt_0_supermoderatoren`
  into the same name, so both ranks shared one prefix. The padded sort order now sits
  in front of the group name and keeps every rank apart before the cut.
- Rank teams stayed registered when the plugin was disabled. With the sidebar turned
  off, sorting runs on the main scoreboard, so every reload left another set of teams
  behind. They are removed from every board on shutdown now, not just on
  `/lucktab reload`.

### Changed

- Split into one class per feature area: ranks, text rendering, tab list, teams,
  sidebar, chat, migration and update check.
- `lucktab.use`, the permission the command itself is registered with, is declared in
  `plugin.yml` instead of being an undeclared name that silently defaulted to op.
- `plugin.yml` takes its version from the build. The two had drifted apart, with the
  pom still on 1.7 while the plugin reported 2.1.
