# HungerGames

A Hunger Games minigame plugin for Paper 1.21+, built with Java 21 and Maven.

## Build and install

Run `mvn package` from this project directory, then copy
`target/HungerGames-1.15.jar` to the server's `plugins` directory.

## Commands

- `/hg build` — save the arena center and build the cornucopia.
- `/hg setspawn` — save the arena center without building.
- `/hg start` and `/hg stop` — start or stop a match.
- `/hg lobby` — build the waiting lobby.
- `/hg structures` — build the loot structures at random spots.
- `/hg destroy` — remove them and restore the land.
- `/hg mode solo|duos` — select a match mode.
- `/hg gui` — open match settings.
- `/recipe` — view the custom smelter's pickaxe recipe.
- `/customweapon give <player> [vampire|thor|ender_bow|hermes|all]` — give a player legendary items (admin only). Omitting the last argument gives all four.

Maven needs access to the PaperMC repository to resolve the Paper API dependency.

## Arenas
Add 1, 2 or 3 to build, setspawn, start, structures and destroy (default 1). Keep arenas 350+ blocks apart.

18 structure designs; up to 9 are built per 500 blocks of border width. Structures now contain more chests.
Destroy and rebuild previously generated structures to see the new designs and chests.
Chest loot includes enchanting table ingredients, lapis, golden apples and experience bottles.

/hg start opens a vote (map, shields, team size, gear and game length). Short, Medium and Long scale the match's configured timings by 0.5x, 1x and 1.5x respectively; the countdown and weapon cooldowns are unchanged. Gear is Basic, Normal (the default) or OP and changes the weapons and armor in chests and supply drops. OP diamond armor has Protection I or II. /hg start 1-3 fixes the map. /vote reopens the menu.

## Battle royale
/br structures, then /br start (arena 4). By default there is 1 min PvP, 15 min grace, then PvP, border and nether for 15 min, then the border closes. 7 structures per 500 border width (max 15).

During a battle royale, each legendary can only be crafted once. The server announces the craft and plays a sound; the limit resets when the round ends. Click the crafting result with an empty cursor rather than shift-clicking. Automated crafters cannot craft legendaries during a round.

/lobby takes dead or waiting players to the lobby.

## Leaderboard
Ops type /leaderboard to place a floating top 10 wins board, and /leaderboard kills for a separate kills board. Use /leaderboard remove or /leaderboard remove kills to remove a board. Other players see the lists in chat. Stats are saved in `leaderboard.yml`; a team win counts for every teammate, and kills count only against opposing participants during a match. Kills begin counting with version 1.13.

Textures: install HungerGames-textures.zip (the resourcepack folder) on each client or via server.properties.

Battle royale uses arena 4 (/hg build 4), at least 600 blocks from the other arenas. /br structures builds around arena 4.

In `/hg gui`, choose Game Rules, Battle Royale, Twists, or Extras to find settings by category. Left/right click numeric settings to adjust them, and click switches to toggle them. The new Second Wind, Power Surge, Quick Hands, and Fireproof twists are off by default.

Anonymous opponents can be enabled on the main `/hg gui` screen. Install [PacketEvents](https://github.com/retrooper/packetevents/releases) and [LibsDisguises](https://github.com/libraryaddict/LibsDisguises/releases) first and restart. During a match, opponents appear under anonymous names with shuffled participant skins; teammates see each other normally. Player-head drops are disabled in this mode. This is a cosmetic game feature, not a privacy or security guarantee: other plugins, player-written messages, and client protocol metadata can reveal identities.

Extras (all off by default): death lightning, player heads, starter kit, night vision, double hearts, no hunger, auto smelt, kill streak messages, final 3 glow and winner fireworks. The main screen also has a Legendaries switch that turns legendary crafting, powers and `/customweapon` on or off.

The Ender Bow's corrected appearance requires the updated `HungerGames-textures.zip` resource pack on clients.
