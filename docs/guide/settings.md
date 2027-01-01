[← Back to the front page](../../README.md) · [All guides](README.md)

# Commands and settings

For players, server owners, and makers of mods and data packs.

## Commands

Everyone can use `/season`, `/skills`, `/paths`, `/challenges`, `/village` and `/namecolor`. The other commands are for operators.

| Command | What it does |
|---|---|
| `/skills [player]` | Shows levels, titles, trials and perks. Naming another player is for operators. |
| `/skills perk <skill> <perk>` | Chooses a perk at Journeyman or Master (the K screen does this too). |
| `/skills prestige <skill>` | Starts a skill at level 100 again as its next prestige. |
| `/skills upgrade <skill> <upgrade>` | Spends points on the next rank of an upgrade. |
| `/skills call` | Calls your last mount with the Whistle perk, like the H key. |
| `/skills set <player> <skill> <level> [prestige]` | Sets a skill level and passes the trials below it. |
| `/skills trial <player> <skill>` | Passes the skill's current trial. |
| `/paths` | Shows your paths, their levels and quests. |
| `/paths main <path>` | Makes it your main path (the K book does this and the next two as well). |
| `/paths gifts <path>` | Takes the gifts that wait there. |
| `/paths collect\|swap <path> <1-3>` | Collects a finished quest, or swaps one for another. |
| `/paths set <player> <path> <level>` | Sets a path level. For operators. |
| `/challenges` | Shows the three [challenges of the season](quests.md#season-challenges). `/challenges swap <1-3>` changes one, once a season. `/challenges finish <1-3>` finishes one, for operators. |
| `/namecolor <color>` | Gives your name a color that everyone sees. The button at the right of the chat does this too. |
| `/season` | Shows the season, the day, the wind and how warm you feel. |
| `/season set <spring\|summer\|fall\|winter> [day]` | Jumps to a season and day. |
| `/season wind <degrees> <strength>` | Sets the wind. 0° blows east, 90° south. Strength is 0 to 1. |
| `/village` | Shows what the village you are in thinks of you. |
| `/village reputation <player> <points>` | Sets it, from 0 to 1000. |
| `/story chapter <player> <1-10>` | Puts a player at the start of a chapter. `/story next <player>` finishes the current step. |
| `/voice <player> tell <moment>` | Lets the [voice](voice.md) tell a moment of the story. `/voice <player> forget` starts it over. |
| `/army call [warlord]` | Sends an army at you. `/army stop` ends it, `/army off` and `/army on` switch armies for everyone. |
| `/dragonwish ask [kind]` | Has the village you are in ask for a dragon. `/dragonwish stop` ends the wish, `/dragonwish heal` brings a beaten dragon back. |
| `/danger` | Shows how dangerous the place is where you stand. |
| `/season rivercave` | Shows where the nearest river runs through a mountain. |
| `/season stats <radius>` | Counts snow, ice, leaf piles, water and scorched ground around you. |

## Config

`config/livingseasons.json` is created on first launch. With [Mod Menu](other-mods.md#mod-menu-change-settings-in-the-game) you change it in the game.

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

`runestoneCost` (1) multiplies the price of trips between runestones, 0 makes them free. `bookTravelLevel` (40) is the level of Exploration from which the book travels, 0 for everyone and 101 for nobody, and `waypointTravelLevel` (60) the same for your own waypoints. `advancementStyle` (true) shows advancements and new recipes as scrolls, with our chat message and the trophy hall, `leaderboardPinned` (false) keeps the leaderboard on screen. `seasonDial` (true) shows the season dial at the top of the screen, `seasonDialPinned` (false) keeps all of it down like the J key does, and `seasonDialSize` (`medium`) is `small`, `medium` or `large`. `compassRing` (true) shows the compass ring around it. `runestonesOnMaps` (true) marks the runestones you have woken on [Xaero's World Map and JourneyMap](other-mods.md#xaeros-maps-and-journeymap-seasons-on-the-map). `distantSeasons` (true) brings the season to the far land of [Distant Horizons](other-mods.md#distant-horizons-seasons-to-the-horizon). `tradingStyle` (true) shows trading as a page of a book, off brings back Minecraft's own window or that of your resource pack. `placeTitles` (true) shows the name of a biome or dimension when you enter it. `ownMusic` (true) plays [our own songs](music.md) next to Minecraft's. `birdsong` (true) lets [birds sing](animals.md#birdsong) from the trees. `bossBars` (true) gives every boss [a bar of its own](danger.md#boss-bars) with marks for its helpers.

`dragonHatchMinutes` (20) is how long a dragon egg has to lie warm, and `dragonGrowMinutes` (120) how long a dragon takes to grow up without food.

`dangerByDistance` (true) makes mobs stronger and loot better far from spawn, `dangerDistance` (1) says how far apart the danger levels lie (2 = twice as far), `dangerStrength` (1) how much stronger mobs get (0 leaves only their armor and the loot; `cozy` difficulty halves it), `worldGrowsStronger` (true) lets the danger grow by five levels with every elder dragon a player beats, up to C, and `dangerMessages` (true) shows the line above the hotbar.

Each feature can be switched off on its own: `fallingLeafPiles`, `windDrifts`, `roofCollapse`, `steepRoofShedding`, `avalanches`, `thinIce`, `blizzards`, `winterStopsGrowth`, `meltwaterAndFloods`, `pondsDryInSummer`, `wildfires`, `burnedGroundRegrows`, `seasonalColors`, `bareTreesInWinter`, `blizzardFog`, `seasonalCrops`, `wildAnimals` ([ours](animals.md)), `wildDragons` ([those of the Overworld](dragons.md#wild-dragons)), `seasonalAnimals`, `biomeEvents`, `seasonalMobs`, `terrainEffects`.

### Runes

`config/livingseasons-runes.json`

| Option | Default | |
|---|---|---|
| `runes` | true | Off = enchanting as in Minecraft. |
| `steps` | 20 steps | Level, prestige, runes, experience and material of every step. |
| `dustPerRune` | 3 | Rune dust that stands in for a missing rune. |
| `chestRuneChance`, `chestRuneChancePerLevel` | 0.6, 0.07 | Chance of a rune in a treasure chest near the start, and how much more with every danger level. |
| `monsterRuneChance`, `monsterRuneChancePerLevel` | 0.04, 0.006 | The same for a monster you fought yourself. |
| `greaterRunesFromLevel` | 3 | The danger level where greater runes begin. |
| `greaterRuneChance` | 0.15 | How many runes are greater there. Further out it is up to three times that. |
| `mill` | 3 grinds | The coarse, the fine and the flawless grind of the rune mill: how much of the material and of the runes and dragon scales comes back in percent, and what it takes. |

### Villages

`config/livingseasons-villagers.json`. The options for home villages, workers, building and families are in [the guide about villagers](villagers.md#for-servers).

| Option | Default | |
|---|---|---|
| `reputation`, `quests`, `seasonalTrades` | true | Switch each part off. |
| `librariansSellBooks` | false | Librarians sell enchanted books again. |
| `start` | 500 | The reputation of a stranger, from 0 to 1000. |
| `distrustedFrom`, `strangerFrom`, `friendFrom`, `heroFrom` | 150, 350, 650, 900 | Where each level begins. |
| `trade`, `mostFromTradesPerDay` | 2, 20 | For every trade, and the most in a day. |
| `monster`, `mostFromMonstersPerDay` | 4, 40 | For every monster you beat near the village, and the most in a day. |
| `quest` | 30, 45, 60 | For easy, harder and master quests. |
| `amends` | 80 | For a quest that makes up for what you did. |
| `raidWon`, `villagerCured`, `rescued` | 200, 100, 80 | For a raid won, a villager cured, and someone freed from robbers. |
| `villagerHurt`, `villagerKilled`, `golemKilled`, `stolen` | -40, -160, -120, -30 | What bad deeds cost. |
| `forgivenPerDay` | 10 | What every new day brings back, up to where strangers begin. |
| `newsTravels`, `newsShare` | 1200, 0.2 | How many blocks news travels to other villages, and how much of a deed counts there. |
| `distrustedPrice`, `friendPrice`, `heroPrice` | 0.35, -0.1, -0.2 | The part of a price that is added or taken off. |
| `mostQuests`, `questDays` | 6, 2 | Quests at the same time, and days until there are new ones. |
| `questRewards` | 1 | Multiplies the skill XP and emeralds of quests. |
| `giftDays` | 3 | Days between the gifts for a hero. |
| `caravans`, `caravanMinutes` | true, 20 | Trader caravans, and the minutes between two of them near a road. |
| `caravanHelp`, `mostFromCaravan` | 10, 100 | For every monster you beat near a caravan, and the most for one trip. |
| `caravanRobbers` | 0.35 | How likely robbers attack a caravan. |
| `robberCamps`, `robberMinutes`, `mostRobberCamps` | true, 40, 6 | Robber camps, the minutes between two of them, and how many a world can have. |
| `guides`, `guidePrice` | true, 6 | Guides for hire, and their price in emeralds. |
| `guards`, `guardPrice`, `guardDays`, `mostGuards` | true, 24, 5, 2 | Guards for hire, their price, how many days they stay and how many come along. |

### Quests and armies

`config/livingseasons-quests.json` holds the [quest line, companions, soldiers and armies](quests.md): `story`, `seasonChallenges`, `soldiers`, `armies` and `villageDragons` switch each part off, `armyDays` (6), `armyWarning` (90 seconds) and `armySize` (1) shape the armies, and the rest are prices and how many can come with you.

### The Ender Dragon

`config/livingseasons-dragon.json`

| Option | Default | |
|---|---|---|
| `portalAsksForSkills` | true | The End portal asks for skills. |
| `portalStrength`, `portalToughness`, `portalExploration`, `portalEnchanting` | 30, 30, 25, 20 | The levels it asks for. |
| `hardDragon` | true | Off = the dragon of Minecraft. |
| `scalesStrength` | 45 | The weapon skill for full damage. |
| `toughness`, `toughnessPerPlayer` | 4, 3 | How many times harder it is to beat, and how much more for each further player. |
| `power`, `powerPerPlayer` | 2, 0.2 | The same for how hard it hits. |
| `strongerEachWin` | 0.15 | How much stronger each win makes the next one, for up to five wins. |
| `eggEachWin` | true | Every win leaves an egg. |

### Dragon armor and scales

`config/livingseasons-dragonarmor.json`. A step is the Dragoncraft level, how many scales, wings or shards it takes, pieces of ender amber, and experience levels. `guardPerStep` is how much each step of netherite armor keeps off, and `stepCost` makes the steps cheaper or dearer.

| Option | Default | |
|---|---|---|
| `scales`, `wings`, `shards`, `elements`, `elder`, `dust` | | The steps of [dragon armor](dragons.md#dragon-armor), wings, the seven kinds, elder gear and dust. |
| `splitLevel`, `shardsPerScale` | 10, 3 | The level to split a scale, and the shards it gives. |
| `grindLevel`, `dustPerShard` | 15, 2 | The level to grind a shard, and the dust it gives. |
| `fusionLevel` | 50 | The level for a second kind of dust in one tool. Each kind after that needs 5 more. |
| `minutesPerBrush`, `minutesPerElderBrush` | 20, 30 | Minutes until a dragon can be brushed again. |
| `elderScalesForWin`, `elderScalesPerBrush` | 16, 4 | Scales of the elder dragon for a win and for a brushing. |
| `scalesFirstDragon`, `scalesMin`, `scalesMax` | 8, 6, 9 | Scales of your first Ender Dragon, and the least and most of later ones. |
| `wingsFromFirstDragon` | true | Your first Ender Dragon always gives wings. |
| `wingsChance`, `wingsAtLatest` | 0.25, 4 | The chance of wings after that, and the win on which they come for certain. |
| `minutesPerShedScale` | 60 | Minutes in the air until a living dragon loses a scale, on average. |
| `scrollChance` | 0.1 | Chance of a Dragonsmith's Scroll in an end city chest. |
| `elytraInWorld` | false | New land and chests hold Minecraft's elytra again. |
| `guardPerElement`, `guardPerElder` | 0.01, 0.1 | How much less harm each scale of a kind, and each elder piece, lets through. |
| `elderRiseMinutes` | 10 | Minutes until elder armor can save you from death again. |
| `wingbeats`, `wingbeatRest` | 3, 160 | Wingbeats before the wings are tired, and ticks until one comes back. |
| `guard`, `guardRest` | 3, 5, 8, 12 and 40 | Arrows the wings stop, without shards and with I to III, and ticks until one comes back. |

### Season bosses

`config/livingseasons-bosses.json`: `seasonBosses` (off = the altars sleep), `power` and `toughness` (1 = as they are made), and `oncePerSeason` (off = as many wins as you have offerings).
What the steps of legendary runes take are the last three steps in `config/livingseasons-runes.json`.

### The halls

`config/livingseasons-halls.json`: `halls` (off = no new halls in new land), `refillYears` (1 = a hall fills again after a year, 0 = never), `keeperPower` and `keeperToughness` (1 = as they are made), and `maps` (off = caravans and robbers have no Torn Maps).

### The elder dragon

`config/livingseasons-elder.json` holds the elder dragon: `learnAlchemy` and `brewAlchemy` (the levels for the potion), `hideStrength` (the weapon skill for full damage), `toughness`, `toughnessPerPlayer`, `power` and `healMinutes`. For the rematch: `rematchDays` (7, 0 = always, -1 = never), and `rematchToughness` (0.15), `rematchPower` (0.08) and `rematchMost` (10), which say how much stronger it gets with every win, and for how many wins.

### Skills and tree felling

`config/livingseasons-skills.json` holds tree felling and skills: `treeFelling`, `fellingSizes` (the biggest tree in logs you can fell from level 1, 20, 40, 60 and 80), `fellingTimeAtLevel1`, `fellingTimeAtLevel100`, `skills`, `trials` (off = level straight to 100), `xpCurveMultiplier` (0.5 makes levels come twice as fast), `seasonalXpBonus`, `xpPopups`, `maxPrestige` (0 turns prestige off), `prestigeXpStep` (0.5 = each prestige asks for half the first climb more), `pointsPerPrestige`, `miningSpeedAtMax`, `combatDamageAtMax`, `extraCropChanceAtMax`, `armorProtectionAtMax`, `coldResistanceAtMax`, `luckyFindChanceAtMax`, `biteSpeedAtMax`, `twinChanceAtMax`, `moveSpeedAtMax`, `fallProtectionAtMax`, `shieldReturnAtMax`, `hungerSavingAtMax`, `mountSpeedAtMax`, `potionTimeAtMax`, `carvingSavingAtMax` (0.3) and `graftingSavingAtMax` (0.5, how much less experience carving runes and working with dragon scales takes at level 100), `mountDemands` (off = everyone may ride everything), `paths` (off = no paths), `mainPathBonus` (0.5 = the main path grows half as fast again). On a server, give players the same file as the server, or felling and mining can look slower or faster on their screen than they really are.

## For mods and data packs

A file in `data/<namespace>/livingseasons/mount_demands/` says what an animal asks of whoever wants to tame or ride it:

```json
{ "mount": "some_mod:griffin", "riding": 20, "strength": 15, "toughness": 10, "luck": 5 }
```

`mount` is an entity type or a `#tag` of them. A level you leave out is not asked for. The best level a player ever had counts, so a prestige never takes a mount away. Creative players and passengers behind another rider are always welcome.

Dragon food is in the item tags `livingseasons:dragon_food/<variety>`, and the block tag `livingseasons:warms_dragon_eggs` says what wakes an egg. `Dragons.spawnWild` makes a wild dragon that guards a place.

The extra loot by distance is in the loot tables `livingseasons:danger/fight_1` to `4` and `danger/chest_1` to `4`, one for every five danger levels. The entity tag `livingseasons:keeps_own_strength` leaves a mob out, and `livingseasons:wears_armor_further_out` gives it armor. Code can ask `Danger.level(level, pos)`, and `Fights.rewardLevel(mob)` tells a mob that was really fought from one in a farm.
