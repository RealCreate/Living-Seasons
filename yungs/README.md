# YUNG's structures for Living Seasons

Changed copies of ten of YUNG's mods and of the library they need, moved to Minecraft 26.4 and fitted to Living Seasons worlds. They are built into a jar of their own that lies inside the Living Seasons jar.

**All credit for the structures goes to YUNGNICKYOUNG (YUNG) and Acarii.** The originals are at [github.com/YUNG-GANG/YUNGs-Mods](https://github.com/YUNG-GANG/YUNGs-Mods); if you play without Living Seasons, use those. This copy is not made or supported by them, so please report problems with it here and not there.

## License

Everything in this folder is under the GNU Lesser General Public License, version 3 only, like the originals: see [LICENSE](LICENSE) (LGPL) and [COPYING](COPYING) (GPL, which the LGPL refers to). The rest of the Living Seasons repository is MIT.

You may swap this part for your own version. Change something here, run `./gradlew :yungs:jar`, and replace the `living-seasons-yungs` jar in `META-INF/jars` of the Living Seasons jar, or put yours in the mods folder with a higher `yungs_version` in `gradle.properties`.

## What is in here

Copied from commit `fa2cd2c9ca7db4d5ef1642bbaf0199a037519563` (branch 26.1.2) in December 2026.

| Folder | Original |
| --- | --- |
| `api` | YUNG's API |
| `dungeons` | YUNG's Better Dungeons |
| `mineshafts` | YUNG's Better Mineshafts |
| `strongholds` | YUNG's Better Strongholds |
| `jungle_temples` | YUNG's Better Jungle Temples |
| `desert_temples` | YUNG's Better Desert Temples |
| `witch_huts` | YUNG's Better Witch Huts |
| `ocean_monuments` | YUNG's Better Ocean Monuments |
| `fortresses` | YUNG's Better Nether Fortresses |
| `end_island` | YUNG's Better End Island |
| `extras` | YUNG's Extras |
| `titles` | Traveler's Titles |
| `shared` | New for Living Seasons: starts all of them, and decides which the running world has |

## What was changed

In all of them:

- Moved from Minecraft 26.1.2 to 26.4: renamed classes, codecs in place of type objects, new JSON for loot tables, advancements, processors and features, and all structure files upgraded to the 26.4 format.
- Only the Fabric side is left. The config screens and files (Cloth Config) are gone; the original default values stay.
- Whether a structure exists, and whether it takes the place of a vanilla one, is decided per world (`shared`, class `Yungs`) and not by a config or by data packs. Worlds that were made without them, and worlds without the Living Worlds terrain, keep their vanilla structures.
- Biome tags also name the Living Seasons biomes, and use the common `c:` tags so that biomes of other mods are found.

And in single ones:

- **Mineshafts:** pieces only look at blocks in the chunk that is being made. The original also read chunks further away, which filled the log with thousands of warnings.
- **Desert temples:** the advancement for a cleared temple is written differently, for the new format.
- **Ocean monuments:** they stand at one fixed height, and the dome on the roof is left out, so that everything is under water.
- **Fortresses:** the vanilla fortress is passed over while the game picks a structure, so bastions stay as common as they were.
- **End island:** every change to the dragon fight steps aside in worlds without it. Its additional data is attached to the level without making the fight twice. The first dragon waits until the search for an old exit portal is over: whoever reached the tower before that was treated as if the dragon had been killed already. Support for the Endergetic Expansion is left out. `/end_island reset forceNewPortalPos true` is `/end_island reset force_new_portal_position`.
- **Extras:** the features are not added to biomes any more, which would have changed the random numbers of other features. Living Seasons places them itself (`WildRuins`), and keeps them away from roads and villages.
- **Titles:** drawn in the letters of the Living Seasons books with a golden rule, below the season dial. They also show in thick forests. Waystones support, commands and most settings are left out.

## Copying a newer version

1. `python3 yungs/tools/port.py <checkout of YUNGs-Mods> YUNGs-Better-Mineshafts mineshafts` copies a mod and does the mechanical edits.
2. Fix what does not compile (`./gradlew :yungs:compileJava`).
3. `python3 yungs/tools/data.py mineshafts` converts the data and upgrades the structure files. It needs `JAVA_HOME`.
4. Add the mod to `Yungs` and to `shared/resources/fabric.mod.json`, and raise `yungs_version`.
5. Run the tests: `LS_ONLY=YungsStructuresTest ./gradlew runClientGameTest` finds and checks every structure in a new world (`LS_YUNGS=mineshaft,stronghold` for some of them), `EndIslandTest` plays the dragon fight, `WildRuinsTest` looks at the extras, and `PlaceTitlesTest` at the titles.
