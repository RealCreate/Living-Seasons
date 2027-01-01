[← Back to the front page](../../README.md) · [All guides](README.md)

# Building and releasing

For developers.

## Building

```
./gradlew build              # for the newest Minecraft (set by `mc` in gradle.properties)
./gradlew build -Pmc=26.4.1  # for one version: any file in versions/
```

The jar ends up in `build/libs/`. You need JDK 25.

The versions in `versions/paused/` are not built or released for now. Move a file back to `versions/` to pick it up again, and give it the versions of the item viewers as in the others.

Each file in `versions/` names a Minecraft version, the Fabric API to build against and its version group. Almost all code is shared. The few things Minecraft changed between versions (command arguments, block sounds, the falling-leaf and fog-color hooks, the HUD callback) live in `src/compat/<group>`, where every group has the same classes (`Compat`, `ClientCompat`, `LeafFallMixin`, `FogColorMixin`, `TestCompat`). Vanilla blocks and mobs that only exist in some versions are looked up by id.

`./gradlew runClientGameTest` starts the game, walks a world through the seasons and saves screenshots to `build/run/clientGameTest/screenshots`. With `LS_SMOKE=1` it only runs a quick check that every mixin applies and that fall and winter work, which is handy with `-Pmc=<version>`.

### Item viewers

JEI and REI show our special recipes through `client/viewers`. Both are only there to compile against (versions in `versions/`), nothing of theirs goes into the jar, and the mod runs without them.

- Plain crafting recipes need nothing, both find those by themselves.
- A new way to make something: add a page in `Pages`.
- A new item without a recipe: add a line in `Sources` and a text `livingseasons.viewer.from.<name>`.
- Something drawn outside the window of a container screen: `Beside`.

`ViewersTest` fails when one of our items has no recipe and no text. Run it once for each viewer, with a folder that holds the viewer and what it needs:

```
JAVA_TOOL_OPTIONS=-Dfabric.addMods=<folder> LS_SMOKE=1 LS_ONLY=ViewersTest ./gradlew runClientGameTest
```

### Other mods

Mod Menu, Sodium, Jade, Xaero's maps and JourneyMap are compiled against in the same way, and none of them is needed to run.

- **A new setting** in `SeasonsConfig` also needs a place in `client/settings/SettingsScreen` and the texts `livingseasons.settings.<field>` and `.tip`. `SettingsTest` fails without them.
- **Sodium** builds the chunks with its own code, so whatever changes in `SectionCompilerMixin` also has to happen in `client/mixin/sodium`. Those mixins do nothing when a new Sodium has moved its code, so look at the pictures of `RenderersTest` after an update of Sodium. It takes a shader pack in `LS_SHADER=<file>` when Iris is there too.
- **The voice** comes from `tools/voices`: `lines.txt` has every word, `record.py` speaks it (Python 3.11, a few minutes per moment without a graphics card), `build.py` makes the sounds, the subtitles and their times. `VoiceTest` needs a sound device, or `ALSOFT_DRIVERS=null`.
- **Music** comes from `tools/music`: `calm.py` has the songs of the lands, `battle.py` the battles, `songs.py` the theme and the narrator. `build.sh` records them. `MusicTest` needs a sound device, or `ALSOFT_DRIVERS=null`.
- **Boss bars** are drawn by `tools/bars/build_bars.py`. A new boss needs a picture there, its name in `client/bars/BossBars`, and for its helpers a mark in `bars/Helper`. `BarsTest` checks them on a server, `BossTest` and `HallTest` with `LS_PART=bars` take pictures in a fight.
- **Jade** shows the lines from `client/jade`. `JadeTest` takes pictures of them.
- **Xaero's maps and JourneyMap** get their colors from `client/mixin/maps` and their runestones from `client/maps`. `MapsTest` takes pictures of either, with `LS_PART=land` of a real world.

## Releases

Every pull request is built for every Minecraft version in `versions/`. Every push to `main` is built by GitHub Actions too, and when `version` in `gradle.properties` has not been released yet, the workflow publishes a release named after the mod and Minecraft versions (for example `Living Seasons 1.4.0 for Minecraft 26.4.1`), with one jar per Minecraft version group attached and that version's section of [CHANGELOG.md](../../CHANGELOG.md) as the description.

To make a release:
1. Bump `version` in `gradle.properties`.
2. Add a `## <version>` section to `CHANGELOG.md` saying what changed.
3. Push to `main`.

## The wiki

The [wiki](https://github.com/RealCreate/Living-Seasons/wiki) is made from `docs/guide`. Change a page there, and every push to `main` brings the wiki up to date by itself. Changes made to these pages on the wiki itself are overwritten; pages you add there yourself stay.

- **A new feature** goes into the page it belongs to, with pictures in `docs/pictures`.
- **A new page** needs a line in `docs/guide/README.md`, which is the wiki's first page and its menu. The text of that link is the page's name.
- `python3 tools/wiki/build.py <folder>` writes the wiki into a folder. It stops when a link or picture leads nowhere, or when a page, a biome, an option or a crafting recipe is missing from the guide. Every pull request is checked the same way.

## Performance

The mod is built to be light on the game and on your PC:
- It hooks into the game's own weather tick, so it only looks at a couple of random columns per loaded chunk each tick, the same budget vanilla uses for snow and ice.
- Chunks you weren't near catch up on the seasons they missed when they load, a few chunks per tick.
- Avalanches run from a queue with a fixed step budget per tick.
- On the client, seasonal colors only rebuild chunk meshes when the color actually changes (96 steps per year).

- Skills only count when something happens (a block breaks, a mob dies, a hit lands), plus one check every 10 seconds for blizzards and distance run. Treasure Sense looks for chests around players who chose it every 5 seconds. Tree felling scans a tree once when you start chopping it.

All of these budgets can be tuned in the config.
