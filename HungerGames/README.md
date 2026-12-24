# HungerGames

A Hunger Games minigame plugin for Paper 1.21+, built with Java 21 and Maven.

## Build and install

Run `mvn package` from this project directory, then copy
`target/HungerGames-1.4.jar` to the server's `plugins` directory.

## Commands

- `/hg build` — save the arena center and build the cornucopia.
- `/hg setspawn` — save the arena center without building.
- `/hg start` and `/hg stop` — start or stop a match.
- `/hg lobby` — build the waiting lobby.
- `/hg structures` — build the loot structures at random spots.
- `/hg destroy` — remove them and restore the land.
- `/hg mode solo|duos` — select a match mode.
- `/hg gui` — open match settings.
- `/team invite|accept <player>` and `/team leave` — manage duo teams.
- `/recipe` — view the custom smelter's pickaxe recipe.

Maven needs access to the PaperMC repository to resolve the Paper API dependency.

## Arenas
Add 1, 2 or 3 to build, setspawn, start, structures and destroy (default 1). Keep arenas 350+ blocks apart.

15 structure designs; the number built is border-start x 6 / 500 (500 wide = 6).

/hg start opens a 20s vote (map, shields, gear). /hg start 1-3 fixes the map. /vote reopens the menu.
