[← Back to the front page](../../README.md) · [All guides](README.md)

# The world

The land, the villages and the roads that new worlds are made with, and how to change them.

## The land

<table>
<tr>
<td width="50%"><img src="../pictures/river.jpg" alt="A river between mountains in fall"></td>
<td width="50%"><img src="../pictures/amethyst-vale.jpg" alt="The violet trees of the Amethyst Vale"></td>
</tr>
<tr>
<td><img src="../pictures/river-mountains.jpg" alt="A river along a mountain with cherry trees"></td>
<td><img src="../pictures/dragon-blood-hills.jpg" alt="Dragon blood trees with red branches on dry hills"></td>
</tr>
</table>

- New worlds get their own terrain: mountain ranges up to about y 450 with wide valleys, rivers that join on their way to the sea and cut right through some of the mountains, tablelands and canyons, gullies and bare rock on the slopes, and 48 new biomes on top of vanilla's, from elder groves and redwood forests to karst jungles, bluebell woods and salt flats. [All of them, and the village styles →](biomes.md)
- Biomes O' Plenty is supported, not required: with it installed, a new world mixes its overworld biomes with ours on one climate map. Make the world with it from the start. Added to a world that already exists, it places its biomes its own way, in patches.
- Towns and Towers is supported, not required: with it installed, a new world also puts its villages and outposts in our biomes, and our roads link its villages and go round its towers.
- Every tree is our own. Each one is grown from a set of rules for its species, so no two are alike, and there are more than 50 kinds, from krummholz to redwoods. Saplings grow into them too.
- Dragon blood trees, wide green umbrellas on red branches, stand on their own dry and rocky hills in warm lands.
- Four kinds of giant tree stand in elder groves, sakura valleys, willow marshes and kapok jungles, up to 120 blocks tall.
- Boulders, stone arches, spires and hoodoos, and volcanoes with a crater full of lava, on land and as islands in the sea.
- Four magical biomes lie far inland: Cloudwood in white mist, Blossom Heights with giant pink trees, Moonglow Grove with lights that glow at night, and the violet Amethyst Vale.
- Dungeons, mineshafts, strongholds, temples, witch huts, ocean monuments and Nether fortresses are changed copies of [YUNG's mods](../../yungs/README.md), larger and fitted to our biomes. If you use the originals, remove them.
- Worlds you already have keep the terrain they were made with.

## Rivers through mountains

New worlds only, made in 1.74.0 or later.

<table>
<tr>
<td width="50%"><img src="../pictures/river-cave.jpg" alt="A river runs into a wide cave in a mountain"></td>
<td width="50%"><img src="../pictures/river-cave-inside.jpg" alt="Inside: glow berries, amethyst and moss above the water"></td>
</tr>
</table>

- Some rivers run into a mountain on one side and out on the other. The cave is wide and high enough for a boat all the way.
- Inside, glow berries and amethyst hang from the roof, and moss grows on the banks.
- To find one, follow a river up to where it meets mountains. Most worlds have dozens within a few thousand blocks.
- Operators can type `/season rivercave` to learn where the nearest one begins.
- Four advancements wait there, from the first cave to five mountains crossed by boat.

## Volcanoes and fire opals

<table>
<tr>
<td width="50%"><img src="../pictures/volcano.jpg" alt="A volcano with a stream of lava"></td>
<td width="50%"><img src="../pictures/fire-opal-ore.jpg" alt="Fire opal ore on the dark floor of a crater"></td>
</tr>
</table>

The second picture shows the floor of a crater with the lava taken away.

A volcano stands in many a stretch of land and sea, never within 700 blocks of the start. On the floor of its crater, under the lava, lie four to six **fire opals**. Bring Fire Resistance and a diamond pickaxe. Neither the ore nor the gem burns.

Put a piece of gear and a fire opal into a smithing table. No template is needed. The gear keeps everything it has, and gets **room for one more [rune](skills.md#runes)**. Each piece takes one opal. [Recipe](recipes.md#fire-opal)

Only volcanoes in land that was made with version 1.55.0 or later have them.

## Villages

New worlds only. How villagers behave is in [the guide about villagers](villagers.md).

<table>
<tr>
<td width="50%"><img src="../pictures/brick-village.jpg" alt="A brick village on the plains"></td>
<td width="50%"><img src="../pictures/chinese-town.jpg" alt="A Chinese town in a green valley"></td>
</tr>
</table>

- Farmsteads, hamlets, villages, towns and cities in 33 styles that suit the climate and biome they stand in, from turf houses in the tundra to Japanese villages under cherry trees. No two houses are the same.
- They follow the land: streets bend with the hills, houses stand at the height of the street, and docks reach out where a street meets water.
- Buildings keep away from each other: where a temple or a ruin would stand in a village or in another building, it is left out.
- Minecraft's own villages can be chosen instead on the world settings page.

## Roads, bridges and mines

New worlds only.

<table>
<tr>
<td width="50%"><img src="../pictures/rope-bridge.jpg" alt="A rope bridge over a gorge"></td>
<td width="50%"><img src="../pictures/mine.jpg" alt="The entrance of a mine"></td>
</tr>
</table>

- Every village has at least two roads, to two different villages, so the roads form a network across the land. An island far out at sea can be the exception. No road runs past another village.
- Roads to the same village meet on the way and share one bridge. They keep clear of large buildings and houses, and wind up to villages high in the mountains.
- Bridges cross rivers and valleys, and slab steps let you walk or ride without jumping. Roads, bridges and mines are wide and high enough for a cart from one village to the next.
- Where a mountain stands in the way, a mine goes straight through it: timbered, cobbled, overgrown or vaulted, depending on the biome, with rails, lanterns and mine carts. Where it breaks into a cave it goes on over a boardwalk.
- Long bridges cross the sea where a village has no other way to its second road.

## The Nether

New worlds only.

<table>
<tr>
<td width="50%"><img src="../pictures/molten-sea.jpg" alt="The Molten Sea"></td>
<td width="50%"><img src="../pictures/frostfire-hollow.jpg" alt="The Frostfire Hollow"></td>
</tr>
</table>

The Nether has lava seas and rivers, great halls, pillars and rock bridges, six new biomes next to Minecraft's five, giant fungi, and ruined blackstone roads with runestones. Fortresses always stand in a soul sand valley or a lava lake, and the bedrock roof stays flat and free for farms.

The new End has [its own chapter](danger.md#the-end).

## Settings for a new world

- On the world creation screen, open the **World** tab and press **Customize** to choose the build limit, mountains, slopes, rivers, continents, biomes, caves, trees, giant trees, boulders, rare buildings, village roads, the Nether, the End and season length. The choices are saved in the world as `livingseasons-world.json`.
- On a server, write `config/livingseasons-world.json` before the world is made. Without it, the first start makes the world with the defaults and leaves you the file to edit for the next one:

| Option | Default | |
|---|---|---|
| `worldTop` | 511 | The build limit, from 319 (vanilla) to 2031, rounded to a step of 16 (319, 335, 351 and so on). Mountains are scaled to fit, and stop growing at a limit of 1023. Higher limits need a stronger computer. |
| `mountainHeight`, `mountainSteepness` | 1 | How high the ranges rise and how steep their slopes are. Below 1, slopes are gentle: wide foothills rise slowly to pointed peaks. |
| `riverWidth`, `continentSize`, `biomeSize`, `caveSize` | 1 | 2 is twice as large, 0.5 half as large. |
| `treeSize` | 1 | The size of every tree. |
| `giantTrees`, `boulders`, `volcanoes` | 1 | How many there are. 0 is none. |
| `rareBuildings` | 2 | How many outposts, temples, igloos, huts, sea monuments and mansions there are. 1 is as many as in Minecraft. |
| `villages` | 1 | 1 is our own villages, 0 is Minecraft's. |
| `nether`, `end` | 1 | 1 is our own Nether or End, 0 is Minecraft's. |
| `biomesOPlenty` | 1 | What Biomes O' Plenty gives the world, if you have it: 1 its biomes on our map, 2 only its blocks in our biomes, 0 nothing. |
| `villageRoads` | true | Roads that connect villages. |
| `fallenPetals` | true | Pink petals under cherry trees. Off in worlds from 1.4.1 and older. |
| `yungsStructures` | all | Which of the remade dungeons, mineshafts, strongholds and other structures there are. An empty list is none. |
| `daysPerSeason` | 0 | Season length in this world. 0 uses the config. |

The file has a few more lines, such as `rockShapes` and `riverShapes`. They only remember which version made the land, so leave them as they are.
