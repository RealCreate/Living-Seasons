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

`runestoneCost` (1) multiplies the price of trips between runestones, 0 makes them free. `bookTravelLevel` (40) is the level of Exploration from which the book travels, 0 for everyone and 101 for nobody, and `waypointTravelLevel` (60) the same for your own waypoints. `advancementStyle` (true) shows advancements and new recipes as scrolls, with our chat message and the trophy hall, `leaderboardPinned` (false) keeps the leaderboard on screen. `seasonDial` (true) shows the season dial at the top of the screen, `seasonDialPinned` (false) keeps all of it down like the J key does, and `seasonDialSize` (`medium`) is `small`, `medium` or `large`. `compassRing` (true) shows the compass ring around it. `runestonesOnMaps` (true) marks the runestones you have woken on [Xaero's World Map and JourneyMap](other-mods.md#xaeros-maps-and-journeymap-seasons-on-the-map). `tradingStyle` (true) shows trading as a page of a book, off brings back Minecraft's own window or that of your resource pack. `placeTitles` (true) shows the name of a biome or dimension when you enter it.

`dragonHatchMinutes` (20) is how long a dragon egg has to lie warm, and `dragonGrowMinutes` (120) how long a dragon takes to grow up without food.

`dangerByDistance` (true) makes mobs stronger and loot better far from spawn, `dangerDistance` (1) says how far apart the danger levels lie (2 = twice as far), `dangerStrength` (1) how much stronger mobs get (0 leaves only their armor and the loot; `cozy` difficulty halves it), and `dangerMessages` (true) shows the line above the hotbar.

Each feature can be switched off on its own: `fallingLeafPiles`, `windDrifts`, `roofCollapse`, `steepRoofShedding`, `avalanches`, `thinIce`, `blizzards`, `winterStopsGrowth`, `meltwaterAndFloods`, `pondsDryInSummer`, `wildfires`, `burnedGroundRegrows`, `seasonalColors`, `bareTreesInWinter`, `blizzardFog`, `seasonalCrops`, `seasonalAnimals`, `biomeEvents`, `seasonalMobs`, `terrainEffects`.

`config/livingseasons-runes.json` holds the runes: `runes` (off = enchanting as in Minecraft), `steps` (level, prestige, runes, experience and material of every step), `dustPerRune`, and the chances to find runes and greater runes.

`config/livingseasons-villagers.json` holds the villages: `reputation`, `quests` and `seasonalTrades` switch each part off, `librariansSellBooks` (false) brings the enchanted books back, and the rest are the numbers: where each level begins, what every deed is worth, prices and rewards.

`config/livingseasons-quests.json` holds the [quest line, companions, soldiers and armies](quests.md): `story`, `seasonChallenges`, `soldiers`, `armies` and `villageDragons` switch each part off, `armyDays` (6), `armyWarning` (90 seconds) and `armySize` (1) shape the armies, and the rest are prices and how many can come with you.

`config/livingseasons-dragon.json` holds the ender dragon: `portalAsksForSkills` and the four `portal…` levels, `hardDragon` (off = the dragon of Minecraft), `scalesStrength` (the weapon skill for full damage), `toughness`, `toughnessPerPlayer`, `power`, `powerPerPlayer`, `strongerEachWin` and `eggEachWin`.

`config/livingseasons-elder.json` holds the elder dragon: `learnAlchemy` and `brewAlchemy` (the levels for the potion), `hideStrength` (the weapon skill for full damage), `toughness`, `toughnessPerPlayer`, `power` and `healMinutes`. For the rematch: `rematchDays` (7, 0 = always, -1 = never), and `rematchToughness` (0.15), `rematchPower` (0.08) and `rematchMost` (10), which say how much stronger it gets with every win, and for how many wins.

`config/livingseasons-skills.json` holds tree felling and skills: `treeFelling`, `fellingSizes` (the biggest tree in logs you can fell from level 1, 20, 40, 60 and 80), `fellingTimeAtLevel1`, `fellingTimeAtLevel100`, `skills`, `trials` (off = level straight to 100), `xpCurveMultiplier` (0.5 makes levels come twice as fast), `seasonalXpBonus`, `xpPopups`, `maxPrestige` (0 turns prestige off), `prestigeXpStep` (0.5 = each prestige asks for half the first climb more), `pointsPerPrestige`, `miningSpeedAtMax`, `combatDamageAtMax`, `extraCropChanceAtMax`, `armorProtectionAtMax`, `coldResistanceAtMax`, `luckyFindChanceAtMax`, `biteSpeedAtMax`, `twinChanceAtMax`, `moveSpeedAtMax`, `fallProtectionAtMax`, `shieldReturnAtMax`, `hungerSavingAtMax`, `mountSpeedAtMax`, `potionTimeAtMax`, `mountDemands` (off = everyone may ride everything), `paths` (off = no paths), `mainPathBonus` (0.5 = the main path grows half as fast again). On a server, give players the same file as the server, or felling and mining can look slower or faster on their screen than they really are.

## For mods and data packs

A file in `data/<namespace>/livingseasons/mount_demands/` says what an animal asks of whoever wants to tame or ride it:

```json
{ "mount": "some_mod:griffin", "riding": 20, "strength": 15, "toughness": 10, "luck": 5 }
```

`mount` is an entity type or a `#tag` of them. A level you leave out is not asked for. The best level a player ever had counts, so a prestige never takes a mount away. Creative players and passengers behind another rider are always welcome.

Dragon food is in the item tags `livingseasons:dragon_food/<variety>`, and the block tag `livingseasons:warms_dragon_eggs` says what wakes an egg. `Dragons.spawnWild` makes a wild dragon that guards a place.

The extra loot by distance is in the loot tables `livingseasons:danger/fight_1` to `4` and `danger/chest_1` to `4`, one for every five danger levels. The entity tag `livingseasons:keeps_own_strength` leaves a mob out, and `livingseasons:wears_armor_further_out` gives it armor. Code can ask `Danger.level(level, pos)`, and `Fights.rewardLevel(mob)` tells a mob that was really fought from one in a farm.
