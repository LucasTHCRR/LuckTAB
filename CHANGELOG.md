# Changelog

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
