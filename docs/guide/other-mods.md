[← Back to the front page](../../README.md) · [All guides](README.md)

# Other mods

Living Seasons runs without any of these. If you have one, the two work together.

## Mod Menu: change settings in the game

With [Mod Menu](https://modrinth.com/mod/modmenu), open **Mods**, choose Living Seasons and press the settings button. Everything in `config/livingseasons.json` is there, and pointing at an option says what it does and what it normally is.

<p align="center"><img src="../pictures/settings.jpg" alt="The settings screen of Living Seasons" width="640"></p>

- It also opens while you play. Most changes count at once.
- On someone else's server, only what you see is yours to change. The server decides the rest.
- Skills, villages, runes, dragons and quests have files of their own. The button at the bottom opens their folder. [All settings](settings.md#config)

## Sodium and Iris: speed and shaders

[Sodium](https://modrinth.com/mod/sodium) makes the game faster, and [Iris](https://modrinth.com/mod/iris) adds shaders. Fall colors, bare winter trees, dragon breath, glowing runes and burning armor all show with both.

## Jade: what am I looking at?

[Jade](https://modrinth.com/mod/jade) shows a small box about whatever you point at. It hangs below the season dial.

<p align="center"><img src="../pictures/jade.jpg" alt="Jade with a frost dragon, a villager, carrots out of season and a warm dragon egg" width="100%"></p>

- **Dragons:** their variety and how far they have grown.
- **Dragon eggs:** cold, warm or ready to hatch.
- **Villagers:** their name, their work and how good they are at it, whether they are the mayor, and how they feel.
- **Crops and saplings:** too cold to grow, in season, or out of season and which seasons they like.

Each part has a switch in Jade's own settings. The elder dragon stays hidden from those who can't see it.

## Xaero's maps and JourneyMap: seasons on the map

The land on your map changes with the seasons: forests turn yellow and red in fall and stand bare in winter, and the grass dries.

<p align="center"><img src="../pictures/maps.jpg" alt="The same land on Xaero's World Map in summer, fall and winter" width="100%"></p>

- Works with [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap), [Xaero's World Map](https://modrinth.com/mod/xaeros-world-map) and [JourneyMap](https://modrinth.com/mod/journeymap).
- **Runestones** you have woken are marked with their names: on Xaero's World Map, if you have the minimap too, and on both maps of JourneyMap. Switch it off with `runestonesOnMaps` or the settings button.
- JourneyMap draws land again when you are near. Far away places keep the season you last saw there.

## Distant Horizons: seasons to the horizon

[Distant Horizons](https://modrinth.com/mod/distanthorizons) draws the land far beyond your render distance. With it, the seasons go all the way to the horizon.

<p align="center"><img src="../pictures/distant.jpg" alt="The same far land in spring, summer, fall and winter" width="100%"></p>

- **Colors:** far forests turn yellow and red in fall and stand bare in winter, and the grass dries in summer.
- **Snow and ice** come and go with the season, the height and the climate. Land you explored in winter is green again in summer.
- The far land is drawn again about once a day as the year goes on.
- Nothing is saved, and every player's own game does it, so it also works on servers.
- Switch it off with `distantSeasons` or the settings button. Without Distant Horizons nothing changes.
- Far land from before this version has strips without trees. To make it new, close the game and delete `DistantHorizons.sqlite` in the world's `dimensions/minecraft/overworld/data` folder. Only the far picture is in there, not your world.

## Inventory Profiles Next and Mouse Tweaks: sorting and dragging

[Inventory Profiles Next](https://modrinth.com/mod/inventory-profiles-next) and [Mouse Tweaks](https://modrinth.com/mod/mouse-tweaks) work in backpacks, carts, ships, the Vault and the Ledger. Nothing gets lost or doubled.

- They leave the filters of pipes and coffers alone, so what you wrote down there stays as it is.

## Carry On: pick things up

[Carry On](https://modrinth.com/mod/carry-on) lets you carry a cask with everything in it, a warm dragon egg or a young dragon.

- **Stay where they are:** runestones, rune gates, pipes, the Vault, the Ledger, the strongboxes of the halls, carts, ships, cages, lights and wreaths, guards, robbers, bosses and keepers.

## Lootr: loot for everybody

With [Lootr](https://modrinth.com/mod/lootr), every player finds their own loot in a chest.

- **Robber camps** still pack up and leave with their chests.
- **The treasure sense** leaves out chests that you have already opened. Your friends are still led to them.
- **Stealing from a village** still counts, by what you take out.
- **The strongboxes of the halls** already have a share for every player, so they stay as they are.

## More

- **JEI and REI** show every recipe of ours and where to find the rest. [More](start.md#look-up-any-item-rei-and-jei)
- **WTHIT** names our blocks and animals, but covers the season dial. Jade tells you more and hangs below it.
- **AppleSkin** shows how much the Lumen Fruit feeds you.
- **Biomes O' Plenty** mixes its biomes with ours in new worlds. [More](world.md)
- **Towns and Towers**: its villages and outposts stand in our biomes, and our roads link them.
- **YUNG's mods**: remove the originals of the ones we include, [listed here](../../yungs/README.md#what-is-in-here). Both cannot run together.
