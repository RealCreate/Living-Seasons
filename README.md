# Living Seasons

A Fabric mod that gives the whole Minecraft world real seasons. Mountains turn first, leaves pile up, snow drifts, roofs cave in, lakes freeze, slopes avalanche, spring floods the rivers and summer lightning starts wildfires.

![Fall](docs/fall.png)
![Winter](docs/winter.png)
![Blizzard](docs/blizzard.png)
![Spring melt](docs/spring.png)

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) for **Minecraft 26.4.1**.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) in your `mods` folder.
3. Download the latest `living-seasons-*.jar` from the [Releases](../../releases) page and put it in `mods` too.

The mod is needed on the server. Players need it on the client too, to see the seasonal colors, bare trees and blizzard fog. It needs Java 25, which the official launcher already uses for 26.4.1.

## Features

**The year**
- Spring, summer, fall and winter, 7 in-game days each by default.
- Higher ground is colder. Fall colors start on the mountain tops and roll down the slopes, and the first snow comes to the peaks.
- Wind has a direction and strength that change with the weather.

**Fall**
- Every deciduous tree changes color (oak, birch, dark oak, cherry, azalea and more), in yellows, oranges, reds and browns.
- Falling-leaf particles, and leaves that pile up on the ground in layers.
- The wind drifts leaf piles against walls, deep enough to land in.

**Winter**
- Trees go bare. Snow falls through the branches to the forest floor.
- Nothing grows outside: crops, melons, pumpkins, berries, cocoa and saplings wait for spring. A greenhouse with a roof still works.
- Snow stacks up to 8 layers, and wind drifts up to 3 blocks deep.
- Flat roofs break under 8 layers of snow. Steep stair roofs dump their snow off the eaves, right by the front door.
- The windward side of a wall is scoured bare and the lee side gets buried.
- Blizzards: whiteout fog, freezing damage and hunger that drains twice as fast.
- Torches, lanterns, campfires and fire keep snow away.
- Lakes freeze from the shore inward. Thin ice cracks and breaks if you sprint or land on it. Thick ice holds boats.
- Avalanches: a pile more than 2 layers taller than its neighbour slides downhill. After a week of storms a slope can be one layer from letting go, and a thrown snowball sets it off. Tree trunks stop the slide.

**Spring**
- The sun melts sunlit snow first. Shadows keep their snow for longer.
- Meltwater fills hollows and an avalanche pile can become a pond. Rivers flood their banks and recede again.
- Fresh green leaves and grass.

**Summer**
- Small ponds dry up and the grass turns yellow.
- Dry lightning starts wildfires that spread downwind until they reach water.
- Burned ground turns into scorched earth, which regrows trees faster than anywhere else.

**Every biome, every season**
- Body temperature with a thermometer next to the hotbar. Biome, season, height, time of day, weather, wind, shade, water, fires and clothing all count. Leather keeps you warm, water cools you down, stew warms you up.
- Cold makes you hungry, slow and frosty. Heat makes you hungry, weak and dizzy. On `survival` difficulty you can freeze to death or die of heatstroke.
- Crops have their own seasons, everything grows faster in spring, and the fall harvest gives extra.
- Spring twins, thick winter coats (extra wool and leather), bees that stay home in winter, and herds that leave frozen land.
- Desert: spring bloom, sandstorms, scorching summer days, cold nights, stronger husks in summer.
- Savanna: dry season with yellow grass and grass fires, wet season that refills the water holes.
- Jungle and swamp: summer monsoon floods and mud.
- Mushrooms after wet days in forests, morning mist in spring and fall, foggy autumn swamps, and rare snow on the badlands.
- Seasonal mobs: winter undead and wolf packs, fall spiders and swamp slimes, winter drowned, and summer dolphins, turtles and salmon.
- Deep snow slows you down without leather boots, thin mountain air makes you hungry, and winter storms rock and capsize boats.

## Performance

The mod is built to be light on the game and on your PC:
- It hooks into the game's own weather tick, so it only looks at a couple of random columns per loaded chunk each tick, the same budget vanilla uses for snow and ice.
- Chunks you weren't near catch up on the seasons they missed when they load, a few chunks per tick.
- Avalanches run from a queue with a fixed step budget per tick.
- On the client, seasonal colors only rebuild chunk meshes when the color actually changes (96 steps per year).

All of these budgets can be tuned in the config.

## Commands

Everyone can use `/season`. The other commands are for operators.

| Command | What it does |
|---|---|
| `/season` | Shows the season, the day, the wind and how warm you feel. |
| `/season set <spring\|summer\|fall\|winter> [day]` | Jumps to a season and day. |
| `/season wind <degrees> <strength>` | Sets the wind. 0° blows east, 90° south. Strength is 0 to 1. |
| `/season stats <radius>` | Counts snow, ice, leaf piles, water and scorched ground around you. |

## Config

`config/livingseasons.json` is created on first launch.

| Option | Default | |
|---|---|---|
| `daysPerSeason` | 7 | Length of each season in in-game days. |
| `surfaceUpdatesPerTick` | 2 | Columns updated per chunk weather tick. Lower is lighter. |
| `maxSnowLayers` | 8 | Normal snowfall depth limit. |
| `maxDriftLayers` | 24 | Depth limit for wind drifts. |
| `catchUpChunksPerTick` | 3 | How many returning chunks catch up per tick. |
| `avalancheStepsPerTick` | 48 | Avalanche work per tick. |
| `dryLightningChancePerHour` | 0.04 | Chance of a dry lightning strike near a player per in-game hour in a hot summer. |
| `leafParticleMultiplier` | 6.0 | How many more falling-leaf particles there are in fall. |
| `difficulty` | `normal` | `cozy`: the world changes but you never feel cold or heat. `normal`: temperature slows you down and makes you hungry. `survival`: extreme cold and heat can kill you. |

Each feature can be switched off on its own: `fallingLeafPiles`, `windDrifts`, `roofCollapse`, `steepRoofShedding`, `avalanches`, `thinIce`, `blizzards`, `winterStopsGrowth`, `meltwaterAndFloods`, `pondsDryInSummer`, `wildfires`, `burnedGroundRegrows`, `seasonalColors`, `bareTreesInWinter`, `blizzardFog`, `seasonalCrops`, `seasonalAnimals`, `biomeEvents`, `seasonalMobs`, `terrainEffects`.

## Building

```
./gradlew build
```

The jar ends up in `build/libs/`. You need JDK 25.

`./gradlew runClientGameTest` starts the game, walks a world through the seasons and saves screenshots to `build/run/clientGameTest/screenshots`.

## Releases

Every push to `main` is built by GitHub Actions. When `version` in `gradle.properties` has not been released yet, the workflow publishes a release named after the mod and Minecraft versions (for example `Living Seasons 1.0.0 for Minecraft 26.4.1`), with the jar attached and that version's section of [CHANGELOG.md](CHANGELOG.md) as the description.

To make a release:
1. Bump `version` in `gradle.properties`.
2. Add a `## <version>` section to `CHANGELOG.md` saying what changed.
3. Push to `main`.

## License

MIT
