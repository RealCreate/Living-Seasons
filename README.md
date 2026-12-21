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

**Tree felling**
- Chop the bottom log of a natural tree with an axe and the whole tree comes down, logs, leaves, saplings and apples. It takes about as long as chopping every log, so a big tree is real work.
- Higher axe ranks and the **Timber** enchantment (I to III, for axes, from the enchanting table, books and trading) make it faster: a Novice needs 1.5 times as long as chopping every log, a Master with Timber III about a quarter.
- Sneak to break just one log. Log houses and logs without natural leaves are never felled.

**Ranks**
- Every tool type and your armor has its own rank: Novice, Apprentice, Journeyman, Expert and Master. Ranks belong to you, not to the item, so they stay when a tool breaks or you die.
- You rank up by doing the work:

| Track | Mission | Goals | Perk per rank |
|---|---|---|---|
| Axe | Fell trees | 10, 50, 150, 400 | Faster felling, +10% speed on other wood |
| Pickaxe | Mine stone (1 point) and ore (10 points) | 500, 2500, 8000, 20000 | +10% mining speed |
| Shovel | Dig dirt, sand, gravel, snow | 300, 1500, 5000, 12000 | +10% digging speed |
| Hoe | Harvest ripe crops | 50, 250, 800, 2000 | +10% chance of an extra crop (with a hoe in hand) |
| Sword | Slay hostile mobs with a sword | 25, 100, 300, 800 | +10% sword damage |
| Bow | Hit with arrows (shots from 24+ blocks count 3) | 20, 100, 300, 800 | +10% arrow damage |
| Armor | Take damage while wearing 2+ armor pieces, brave blizzards | 150, 750, 2500, 6000 | -3% damage taken, -15% freezing damage |

- `/ranks` shows your ranks, progress and perks. A tool's tooltip shows your rank for it.

## Performance

The mod is built to be light on the game and on your PC:
- It hooks into the game's own weather tick, so it only looks at a couple of random columns per loaded chunk each tick, the same budget vanilla uses for snow and ice.
- Chunks you weren't near catch up on the seasons they missed when they load, a few chunks per tick.
- Avalanches run from a queue with a fixed step budget per tick.
- On the client, seasonal colors only rebuild chunk meshes when the color actually changes (96 steps per year).

- Ranks only count when something happens (a block breaks, a mob dies, a hit lands), plus one check every 10 seconds for players in a blizzard. Tree felling scans a tree once when you start chopping it.

All of these budgets can be tuned in the config.

## Commands

`/ranks` is for everyone. The rest are operator only.

| Command | What it does |
|---|---|
| `/ranks [player]` | Shows ranks, mission progress and perks. |
| `/ranks set <player> <track> <0-4>` | Sets a rank (0 Novice to 4 Master). |
| `/season` | Shows the season, the day and the wind. |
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

Each feature can be switched off on its own: `fallingLeafPiles`, `windDrifts`, `roofCollapse`, `steepRoofShedding`, `avalanches`, `thinIce`, `blizzards`, `winterStopsGrowth`, `meltwaterAndFloods`, `pondsDryInSummer`, `wildfires`, `burnedGroundRegrows`, `seasonalColors`, `bareTreesInWinter`, `blizzardFog`.

`config/livingseasons-skills.json` holds tree felling and ranks: `treeFelling`, `maxTreeLogs`, `fellingTimeByRank` (felling time per rank, as a multiple of chopping each log), `timberTimePerLevel`, `ranks`, `missionGoalMultiplier` (0.5 makes every rank come twice as fast), `toolBonusPerRank`, `armorProtectionPerRank`, `armorColdResistPerRank`, `hoeExtraCropChancePerRank`. On a server, give players the same file as the server, or felling can look slower or faster on their screen than it really is.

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
