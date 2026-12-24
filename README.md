# Living Seasons

A Fabric mod that gives the whole Minecraft world real seasons. Mountains turn first, leaves pile up, snow drifts, roofs cave in, lakes freeze, slopes avalanche, spring floods the rivers and summer lightning starts wildfires.

![Fall](docs/fall.png)
![Winter](docs/winter.png)
![Blizzard](docs/blizzard.png)
![Spring melt](docs/spring.png)

## Install

Living Seasons runs on **Minecraft 26.4 and 26.4.1**. For 26.1 to 26.3, version 1.3.1 is the last one for now.

1. Install [Fabric Loader](https://fabricmc.net/use/) for your Minecraft version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for that version in your `mods` folder.
3. From the latest release on the [Releases](../../releases) page, download the jar for your Minecraft version and put it in `mods` too:

| Minecraft | Jar |
|---|---|
| 26.4, 26.4.1 | `living-seasons-<version>+26.4-26.4.1.jar` |

The mod is needed on the server. Players need it on the client too, to see the seasonal colors, bare trees and blizzard fog. It needs Java 25, which the official launcher already uses for 26.x.

Updating Minecraft is safe: swap in the jar for the new version and your world carries on. The mod's blocks, saved seasons and player data are stored the same way on every version.

## Features

**Our own villages** (new worlds only)
- Hamlets, villages and towns in 33 styles that suit the climate and biome they stand in, from turf houses in the tundra to Japanese villages under cherry trees. No two houses are the same.
- They follow the land: streets bend with the hills, houses stand at the height of the street, and docks reach out where a street meets water.
- Minecraft's own villages can be chosen instead on the world settings page.

**Roads between villages** (new worlds only)
- Every village is linked to its neighbours all around by worn paths, so the roads form a network across the land. No road runs past another village.
- Roads to the same village meet on the way and share one bridge. They keep clear of large buildings and houses, and wind up to villages high in the mountains.
- Bridges cross rivers and valleys, and slab steps let you walk or ride without jumping. Roads, bridges and mines are wide and high enough for a cart from one village to the next.
- Where a mountain stands in the way, a mine goes straight through it: timbered, cobbled, overgrown or vaulted, depending on the biome, with rails, lanterns and mine carts. Where it breaks into a cave it goes on over a boardwalk.
- Where the land allows no sensible route, there is no road.

**Carts and caravans**
- Craft a cart from planks, a chest, sticks and iron. Lead tame horses, donkeys, mules or llamas to it and click the cart to harness them. Then sit on the bench and drive with the usual keys. A road is a quarter faster than open ground, and driving trains your Riding skill.
- Five levels, built in the cart's own book while the load stays where it is:

| | Slots | Animals | Seats |
|---|---|---|---|
| Handcart (also pulled by hand) | 27 | 1 | 1 |
| Farm Cart | 54 | 1 | 2 |
| Wagon | 81 | 2 | 2 |
| Merchant's Wagon | 108 | 2 | 3 |
| Grand Wagon | 162 | 2 | 4 |

- **Make it yours**: any planks, a cloth roof in two colors and five patterns or a little wooden house, lanterns, fittings from iron to netherite, and a name. Painting is free.
- **Caravans**: click a cart with a lead and it comes along behind you. Click another cart next and it is hitched on behind that one, as many as you like.
- **The load is safe.** A cart breaks only by hand and only when it is empty. No monster, fire or explosion hurts it, and it waits for you with its animals when you leave the game.
- Sneak and click opens the book, or your inventory key while you sit on it. Sneak and click an animal with an empty hand to let it go.

**The year**
- Spring, summer, fall and winter, 7 in-game days each by default.
- A golden dial shows the season, the day, the time of day and the season that comes next. It is tucked in at the top of the screen with only the day showing, comes down at sunrise, turns its wheel to the new day and goes back up. Press J to keep it down. The wheel has as many days as you set in the config. Boss bars move below it.

  ![The season dial](docs/season-dial.png)

- Higher ground is colder. Fall colors start on the mountain tops and roll down the slopes, and the first snow comes to the peaks.
- Wind has a direction and strength that change with the weather.

**Fall**
- Every tree changes color, on Minecraft's own leaf textures or your resource pack's. Oak, birch, dark oak, cherry, azalea, pale oak and poplar each have their own fall colors. Spruce, jungle, acacia and mangrove shift color but stay green.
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
- The sea stays open: only polar oceans have ice. Rivers freeze in taiga and snowy land, and stay open for boats elsewhere.
- Coasts and swamps have mild winters, and the tropics never see snow.
- Water in farms, channels and fountains stays open: running water and water on built blocks never freezes. Iron golems also appear on snow and fallen leaves.
- Lakes freeze from the shore inward. Thin ice cracks and breaks if you sprint or land on it. Thick ice holds boats.
- Avalanches: a pile more than 2 layers taller than its neighbour slides downhill. After a week of storms a slope can be one layer from letting go, and a thrown snowball sets it off. Tree trunks stop the slide.

**Spring**
- The sun melts sunlit snow first. Shadows keep their snow for longer.
- Meltwater fills hollows and an avalanche pile can become a pond. Rivers flood their banks and recede again.
- Fresh green leaves and grass.

**Summer**
- Snowy plains and snowy taiga thaw for a few weeks. Glaciers and high peaks stay white.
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

**A new world**
- New worlds get their own terrain: mountain ranges up to about y 450 with wide valleys, rivers that cut right through them, tablelands and canyons, and 44 new biomes on top of vanilla's, from elder groves and redwood forests to karst jungles, bluebell woods and salt flats.
- Biomes O' Plenty is supported, not required: with it installed, a new world mixes its overworld biomes with ours on one climate map. Make the world with it from the start. Added to a world that already exists, it places its biomes its own way, in patches.
- Towns and Towers is supported, not required: with it installed, a new world also puts its villages and outposts in our biomes, and our roads link its villages and go round its towers.
- Every tree is our own. Each one is grown from a set of rules for its species, so no two are alike, and there are about 50 kinds, from krummholz to redwoods. Saplings grow into them too.
- Four kinds of giant tree stand in elder groves, sakura valleys, willow marshes and kapok jungles, up to 120 blocks tall.
- Boulders, stone arches, spires and hoodoos.
- The Nether is new too: lava seas and rivers, great halls, pillars and rock bridges, six new biomes next to Minecraft's five, giant fungi, and ruined blackstone roads with runestones. Fortresses always stand in a soul sand valley or a lava lake, and the bedrock roof stays flat and free for farms.
- Worlds you already have keep the terrain they were made with.
- On the world creation screen, open the **World** tab and press **Customize** to choose the build limit, mountains, slopes, rivers, continents, biomes, caves, trees, giant trees, boulders, rare buildings, village roads and season length. The choices are saved in the world as `livingseasons-world.json`.
- On a server, write `config/livingseasons-world.json` before the world is made. Without it, the first start makes the world with the defaults and leaves you the file to edit for the next one:

| Option | Default | |
|---|---|---|
| `worldTop` | 511 | The build limit, from 319 (vanilla) to 2031, rounded to a step of 16 (319, 335, 351 and so on). Mountains are scaled to fit, and stop growing at a limit of 1023. Higher limits need a stronger computer. |
| `mountainHeight`, `mountainSteepness` | 1 | How high the ranges rise and how steep their slopes are. |
| `riverWidth`, `continentSize`, `biomeSize`, `caveSize` | 1 | 2 is twice as large, 0.5 half as large. |
| `treeSize` | 1 | The size of every tree. |
| `giantTrees`, `boulders` | 1 | How many there are. 0 is none. |
| `villages` | 1 | 1 is our own villages, 0 is Minecraft's. |
| `nether` | 1 | 1 is our own Nether, 0 is Minecraft's. |
| `villageRoads` | true | Roads that connect villages. |
| `fallenPetals` | true | Pink petals under cherry trees. Off in worlds from 1.4.1 and older. |
| `daysPerSeason` | 0 | Season length in this world. 0 uses the config. |

**Runestones**

![Runestones in fall](docs/runestones.png)

- Carved standing stones that take you from one to another. Touch one to wake it, touch it again for the travel map, pick a stone and stand still for two seconds. Your mount and animals on a lead come along, and land where all of them fits; a mount that flies can also arrive in the air above the stone.
- New worlds have them from the start: a Great Runestone on every village square, and a wayshrine where one road joins another. The travel map draws the roads.
- The runes glow in the color of the season. Ivy climbs the stones, blooms in spring and turns red in fall, and snow lies on them where it is freezing.

| | Made of | Trips | Reach |
|---|---|---|---|
| Runestone | 5 stone bricks, 2 obsidian, amethyst shard, ender pearl | full price | everywhere |
| Great Runestone | a runestone, 3 stone bricks, 2 amethyst blocks, 2 diamonds, eye of ender | half price | everywhere |
| Wayshrine | 4 stone bricks, 2 amethyst shards, lantern | half price | 1,500 blocks |
| Rune Tablet | 2 smooth stone, 4 gold ingots, 2 amethyst shards, eye of ender | 1.5 times the price, from anywhere | everywhere, then rests 5 minutes |

- Use other stone instead of stone bricks for 11 more looks: mossy, frosted, sandstone, red sandstone, deepslate, blackstone, basalt, crimson, warped, end stone and purpur.
- A trip costs one experience level for about 600 blocks, 15 at most, and 8 to another dimension. The Exploration skill lowers that by up to 60%.
- The travel map shows only land you have been near. Drag to move it, scroll to zoom. The quill gives a stone of yours a new name.

![Travel map](docs/travel-map.png)

**Tree felling**
- Chop the bottom log of a natural tree with an axe and the whole tree comes down, logs, leaves, saplings and apples. A big tree is real work, but its many branches come down with the trunk: 100 logs take as long as chopping 40.
- It works on every tree: ours, Minecraft's, those of other mods, dead trees without leaves and the giant fungi of the Nether. In a dense forest only the tree you chop falls, with perhaps a few twigs of its neighbours.
- You grow into it. At Woodcutting level 1 you can fell trees of up to 160 logs, enough for oaks, birches and spruces. Level 20 brings that to 350 logs, level 40 to 800, level 60 to 1500 and level 80 to 3000. From Prestige I every tree comes down in one go, even the giants with thousands of logs. A tree that is still too big loses one log at a time and tells you what you need.
- Big trees take a few seconds to fall, from the top down, and their wood lies in stacks at the stump.
- Your Woodcutting level makes it faster: 1.5 times as long at level 1, down to 0.3 times at level 100.
- Sneak to break just one log. Log houses and logs without natural leaves are never felled.

**Runes**

![The book of the rune table](docs/rune-table.png)

Runes take the place of random enchanting. The enchanting table is now a rune table: you pick the rune, so nothing is left to luck.

- **Find runes** in treasure chests, from monsters you fight yourself, and in trial chambers. Wherever loot would hold an enchanted book, of Minecraft, a data pack or another mod, you find its runes instead. Enchanted books you already have can be right-clicked to take the runes out. Each rune is one enchantment. The further from the start, the more you find. Greater runes begin about 2700 blocks out.
- **Carve them** into gear at the rune table, one step at a time. Every step takes runes, experience levels, and material that a farm can make: iron and gold first, whole blocks of them later.
- **Up to XX.** Sharpness, Smite, Bane of Arthropods, Power, Impaling and Density go up to XX. Protection and Efficiency go up to X: they stay as strong as before at IV and V, and then give more health (6 hearts for a full set at X) and reach (2 blocks at X). Unbreaking, Sweeping Edge and Respiration also go up to X, Fortune, Looting and some others up to V. The rest ends where it always did.
- **Better gear holds more runes**: leather, wood and stone 2, copper and iron 3, gold 4, diamond 5, netherite 7, everything else 5. Scrape a rune off to make room. It does not come back.
- **More runes together.** Protection, Fire, Blast and Projectile Protection can share a piece of armor, and Sharpness, Smite and Bane of Arthropods a sword or axe. Each takes its own place. Protection of all kinds together still keeps off 80% of a hit at most, as in Minecraft.
- **Trial chambers** are the only place with runes of Wind Burst, Density and Breach. Ominous vaults always hold a greater rune, also close to the start.
- **Missing a rune?** Crush others in the crafting grid. 3 rune dust stand in for any rune, and 3 greater rune dust for any greater one. Only the first rune of Wind Burst, Density and Breach has to be a real one.
- Your **Enchanting** level opens the steps:

| Steps | Needs | Takes |
|---|---|---|
| I to III | Enchanting 1, 5, 12 | 1 to 3 runes, iron and gold ingots |
| IV and V | Enchanting 25, 40 | 4 to 5 runes, 4 blocks of iron or gold |
| VI to X | Enchanting 50, 62, 75, 88, 100 | 1 to 5 greater runes, 8 to 16 blocks, diamond blocks for X |
| XI to XX | two steps for every prestige | 5 to 10 greater runes, 24 to 64 blocks, netherite for XX |

- Gear that is already enchanted keeps everything and can be carved further. Anvils still repair and rename, but put no books on gear and no longer make V out of two times IV.

**Skills**

![Skills screen](docs/skills-screen.png)

- 21 skills in four chapters, each from level 1 to 100. Crafts: Woodcutting, Mining, Digging, Farming, Fishing and Husbandry. Combat: Swords, Axes, Spears, Maces, Tridents and Archery (bows and crossbows). Adventure: Agility, Toughness (armor), Shields and Riding. Lore: Enchanting, Alchemy, Exploration, Luck and Dragoncraft. They belong to you, not to an item, and stay when a tool breaks or you die.
- XP comes from the work itself, and harder work pays more: big trees more than small ones, diamond ore more than stone, strong mobs more than weak ones, a chest in an end city more than one in a village.
- Every level makes you a little better: faster felling, mining and digging (up to +60%), more extra crops (up to 40%), more damage with every weapon (up to +40%), less damage in armor (up to -15%), much less cold damage (up to -50%), quicker bites (up to +60%), more twins (up to 40%), faster movement (up to +15%) with less fall damage (up to -50%), lucky finds in treasure chests (up to 75%), blocked damage that strikes the attacker (up to 40%), less hunger from everything you do (up to -40%), faster mounts (up to +30%), and longer good effects from the potions you drink (up to +50%).
- **Luck** gives you a chance of an extra find in every treasure chest, barrel, chest minecart and vault: the best of what that chest could have held, so the loot still fits the place. It works with chests from data packs and other mods too. Only the player who opens the chest first counts.
- **Exploration** pays for seeing new things: a biome you have not been in, a village, temple or other structure, and every new stretch of land. Each pays once, and the chat says what you discovered.
- **Alchemy** grows with every bottle you brew: awkward potions a little, potions with an effect more, lingering ones most. A brew counts for whoever put the ingredient in by hand. What hoppers bring in counts for nobody, so automatic brewers work exactly as in Minecraft.
- **Riding** grows with every block you ride, on any animal you steer: horses, camels, pigs, striders, happy ghasts, and mounts of other mods.
- **Proud mounts.** Dragons and other great beasts can ask for skills before they let you tame or ride them: Riding, Strength (your best weapon skill), Toughness and Luck. If you are not ready, a parchment slides in from the right edge and shows what you have and what is missing. Vanilla animals ask for nothing. Mods and data packs decide, see [For mods and data packs](#for-mods-and-data-packs).
- **Luck** also saves food: at level 100, half of what you feed a wild horse or proud mount is not used up.

![A mount that asks for more](docs/mount-card.png)

- Each skill earns bonus XP in its season: Woodcutting in winter (firewood), Farming, Archery, Exploration and Alchemy in fall (harvest, hunting, clear skies, roots and berries), Digging, Fishing and Agility in summer, Husbandry, Luck and Riding in spring, Toughness and Enchanting in winter.
- **Trials.** Every 20 levels a skill stops until you pass its trial, which gives you the next title: Apprentice, Journeyman, Expert, Master, and Grandmaster at level 100.

| Skill | Trials (levels 20, 40, 60, 80) |
|---|---|
| Woodcutting | Fell 3 kinds of tree · Fell 10 trees in winter · Fell a big tree of 40+ logs · Fell 6 kinds of tree |
| Mining | Mine 20 iron ore · Mine 5 diamond ore · Mine 500 blocks below y 0 · Mine 4 ancient debris |
| Digging | Dig 64 gravel · Shovel 200 snow · Dig 64 clay · Dig 64 soul sand or soul soil |
| Farming | Harvest 4 kinds of crop · Harvest 64 crops in fall · Harvest 100 melons or pumpkins · Harvest 64 nether wart |
| Swords | Slay 10 skeletons · Slay 5 endermen · Slay 10 blazes or wither skeletons · Slay a warden, wither, elder guardian or ender dragon |
| Archery | 10 hits from 24+ blocks · Hit 5 flying mobs · 10 hits from 40+ blocks · 10 kills from 40+ blocks |
| Toughness | 2 minutes in blizzards in armor · Take 200 damage in armor · Survive a hit of 15+ · 20 minutes in blizzards in armor |
| Fishing | Catch 3 kinds of fish · Catch 20 fish in winter · Fish up 5 treasures · Catch 15 pufferfish or tropical fish |
| Husbandry | Breed 3 kinds of animal · Breed 20 animals in spring · Tame 3 kinds of animal · Breed 8 kinds of animal |
| Agility | Run 5000 blocks · Survive a fall of 12+ blocks · Swim 1000 blocks · Survive a fall of 30+ blocks |
| Luck | Open treasure chests in 3 kinds of places · 5 in nether fortresses or bastions · 5 in ancient cities or trial chambers · 3 in end cities |
| Axes | Slay 10 zombies · Slay 10 pillagers or vindicators · Slay 5 piglin brutes · Slay 3 ravagers |
| Spears | Slay 10 spiders · Slay 10 creepers · Slay 10 monsters while riding · Slay 10 hoglins or zoglins |
| Maces | Land 10 smash attacks · Smash from 10+ blocks up · Slay 10 breezes · Smash from 40+ blocks up |
| Tridents | Slay 10 drowned · 10 hits from 15+ blocks · Slay 10 guardians · Slay an elder guardian |
| Shields | Block 20 attacks · Block 30 arrows · Block 5 creeper explosions · Block 5 hits from ravagers |
| Exploration | Discover 8 biomes · Find 5 kinds of structures · Discover 5 biomes outside the Overworld · Discover 40 biomes |
| Riding | Ride 3000 blocks · Slay 10 monsters while riding · Ride 5 kinds of animal · Ride 3000 blocks in the Nether or the End |
| Enchanting | Carve 5 different runes · Carve a rune in every season · Carve 3 runes that are worth step V or more · Carve 5 times with greater runes |
| Dragoncraft | Graft scales onto 4 kinds of armor · Fly 10000 blocks on your own wings · Stop 50 arrows with your wings · Defeat the Ender Dragon 8 times |
| Alchemy | Brew 4 different potions · Make 12 potions stronger or longer · Brew 8 different potions · Brew 12 lingering potions |

- **Perks.** At Journeyman and at Master you choose one of two perks:

| Skill | Journeyman | Master |
|---|---|---|
| Woodcutting | Log Carrier (logs go into your inventory) or Replanter (the tree's own sapling plants itself on the stump, also for other mods' trees) | Clean Cut (half the axe wear) or Giant Slayer (trees of 30+ logs fall 40% faster) |
| Mining | Vein Miner (mines the rest of the ore vein, sneak for one) or Prospector (10% double ore) | Deep Delver (+30% speed below y 0) or Gold Rush (Haste after mining ore) |
| Digging | Treasure Hunter (flint, bones, nuggets, emeralds) or Snow Plough (+50% on snow, sand, gravel) | Archaeologist (more and better treasure) or Wide Shovel (clears snow 3 by 3) |
| Farming | Replant (replants from your seeds) or Green Thumb (nearby crops grow a stage) | Harvest Moon (an extra crop every fall harvest) or Bumper Crop (+20% extra crop chance) |
| Swords | Critical Strike (15% for +50% damage) or Lifesteal (heal 10% of damage) | Executioner (+50% on enemies below 30% health) or Guardian (-15% damage while holding a sword) |
| Archery | Arrow Retrieval (half your hitting arrows come back) or Steady Aim (+30% from 24+ blocks) | Pinning Shot (slows targets) or Headhunter (15% for double damage) |
| Toughness | Winter Coat (-30% cold damage) or Thick Skin (-8% damage in armor) | Iron Will (-25% damage below 4 hearts) or Second Wind (fast healing below 3 hearts, every 5 minutes) |
| Fishing | Double Catch (20% chance of two) or Treasure Angler (treasure twice as often in open water) | Ice Fisher (bites 50% faster in winter) or Salvager (1 in 20 catches adds shipwreck treasure) |
| Husbandry | Butcher (one more of each drop) or Shepherd (2 more wool) | Nursery (babies grow up twice as fast) or Loyal Pack (pets deal +50% damage and take half) |
| Agility | Soft Landing (no damage from falls up to 8 blocks) or Mountain Goat (walk up whole blocks) | Dodge (12% chance to avoid an attack) or Marathon (sprinting costs half the hunger) |
| Luck | Treasure Sense (sparks lead you to unopened chests within 24 blocks) or Lucky Strike (10% double monster drops) | Jackpot (1 in 10 chests adds end city or bastion treasure) or Nine Lives (survive a deadly blow every 20 minutes) |
| Axes | Cleave (30% of the damage to monsters next to the target) or Frenzy (Strength after a kill) | Armor Breaker (+30% against armor) or Crippling Blow (weakens the target) |
| Spears | Cavalry (+40% while riding) or First Strike (+40% on unhurt enemies) | Momentum (Speed II after a kill) or Phalanx (-20% damage from the front) |
| Maces | Featherweight (half fall damage while holding a mace) or Heavy Handed (staggers the target) | Meteor (+30% on smash attacks) or Aftershock (smash attacks hurt monsters within 4 blocks) |
| Tridents | Sea Hunter (+30% in water or rain) or Harpoon (pulls what it hits toward you) | Thunderhead (15% chance of lightning, in any weather) or Tidewalker (breathe underwater and swim fast) |
| Shields | Bulwark (-10% damage while carrying a shield) or Shield Bash (throws the attacker back) | Rally (blocking heals half a heart) or Arrow Catcher (blocked arrows go into your inventory) |
| Exploration | Pathfinder (20% faster on roads) or Fresh Eyes (+50% XP in every skill for 5 minutes after a discovery) | Trailblazer (a discovery heals you and gives Speed) or Cave Eyes (see in the dark underground) |
| Riding | Horse Whisperer (wild horses, donkeys and mules trust you at once) or War Mount (your mount takes 40% less damage) | Whistle (press H to call your last mount from anywhere in the dimension, once a minute) or Good Care (your mount heals while you ride) |
| Enchanting | Fine Grinder (a missing rune takes 1 rune dust less) or Thrifty Carver (a third less iron, gold and other material) | Deep Carver (everything holds one more rune) or Rune Finder (find runes half again as often) |
| Dragoncraft | Scale Saver (a quarter fewer scales and shards) or Deep Lungs (the roar rests half as long) | Strong Pinions (one more wingbeat) or Unbroken Guard (your wings stop 4 more arrows) |
| Alchemy | Quick Boil (what you put in yourself brews twice as fast) or Bottomless Flask (1 in 4 potions you drink stays full) | Frugal Brewer (30% chance to keep the ingredient) or Iron Stomach (harmful effects wear off in half the time) |

- **Prestige.** A skill at level 100 can start again at level 1, up to Prestige V. You keep the bonus, the perks and the trials you passed. Levels take 1.5 times the XP in Prestige I, up to 3.5 times in Prestige V.

![Toughness in Prestige III, with its upgrades](docs/prestige.png)

- **Upgrades.** Every prestige gives 2 points for that skill's three upgrades, for good. Each has three ranks, which cost 1, 1 and 2 points. Everything costs 12 and five prestiges give 10, so you choose. Every skill has Mastery, which makes what its level gives you 10 / 20 / 30% stronger, and two of its own:

| Skill | Upgrades (values at rank I / II / III) |
|---|---|
| Woodcutting | **Long Arms**: Reach 0.5 / 1 / 1.5 blocks further with an axe. **Golden Bough**: 3 / 6 / 9% chance of a golden apple from a tree you fell. |
| Mining | **Long Haft**: Reach 0.5 / 1 / 1.5 blocks further with a pickaxe. **Rich Seam**: 5 / 10 / 15% chance that an ore drops twice. |
| Digging | **Sure Step**: Soul sand, honey and other slow ground slow you 33 / 67 / 100% less. **Buried Riches**: 0.5 / 1 / 1.5% chance to dig up treasure from soil, sand and gravel. |
| Farming | **Hearty**: 1 / 2 / 3 more hearts. **Golden Harvest**: 1 / 2 / 3% chance of a golden carrot from every harvest. |
| Fishing | **Deep Breath**: Your breath lasts 100 / 200 / 300% longer underwater. **Full Creel**: 10 / 20 / 30% chance to pull up two instead of one. |
| Husbandry | **Companion**: Your pets deal 15 / 30 / 45% more damage and take that much less. **Plenty**: 10 / 20 / 30% chance that an animal you slay drops everything twice. |
| Swords | **Quick Blade**: Swing a sword 5 / 10 / 15% faster. **Wide Sweep**: Sweeping hits deal 20 / 40 / 60% of your damage on top. |
| Axes | **Heavy Swing**: Swing an axe 6 / 12 / 18% faster. **Bloodlust**: Slaying something with an axe heals 0.5 / 1 / 1.5 hearts. |
| Spears | **Charge**: Move 5 / 10 / 15% faster while holding a spear. **Firm Grip**: Enemies hit you back 25 / 50 / 75% less far while you hold a spear. |
| Maces | **Skyfall**: Fall 3 / 6 / 9 blocks further unhurt while holding a mace. **Stunner**: 8 / 16 / 24% chance that a mace hit stuns for 2 seconds. |
| Tridents | **Sea Legs**: Water slows you 25 / 50 / 75% less while you hold a trident. **Salt in the Wound**: Tridents deal 10 / 20 / 30% more damage to anyone wet. |
| Archery | **Stalker**: Move 5 / 10 / 15% faster while holding a bow or crossbow. **Hunter's Mark**: What you hit glows through walls for 3 / 6 / 9 seconds. |
| Exploration | **Quiet Traveler**: Monsters notice you from 15 / 30 / 45% less far. **Tales to Tell**: Every discovery gives 25 / 50 / 75 experience points. |
| Agility | **Spring Heels**: Jump 8 / 16 / 24% stronger. **Cat's Paws**: Sneak 50 / 100 / 150% faster. |
| Luck | **Gem Eye**: 3 / 6 / 9% chance of an emerald from a monster you slay. **Charmed**: 3 / 6 / 9% chance that an attack misses you. |
| Toughness | **Stone Blood**: 2 / 4 / 6 absorption hearts that come back after 30 seconds without damage. **Fireproof**: Fire and lava hurt you 33 / 67 / 100% less. |
| Shields | **Braced**: Hits push you 25 / 50 / 75% less far while you carry a shield. **Plated**: 1 / 2 / 3 more armor while you carry a shield. |
| Riding | **High Leap**: Your mount jumps 8 / 16 / 24% stronger. **Barding**: 2 / 4 / 6 more armor for the animal you ride. |
| Enchanting | **Steady Hand**: 8 / 16 / 24% chance that carving does not use up the runes. **Keen Eye**: 5 / 10 / 15% more chance that a rune you find is a greater one. |
| Dragoncraft | **Tailwind**: Every wingbeat is 10 / 20 / 30% stronger. **Wrath**: The roar deals 2 / 4 / 6 hearts of damage. |
| Alchemy | **Vigor**: Every potion you drink also heals 1 / 2 / 3 hearts. **Spare Bottle**: 10 / 20 / 30% chance that a brew you started gives one more potion. |

- Press **K** for the skills screen: levels, XP bars, trials and perk choices. XP shows above the hotbar as you work, and tool and armor tooltips show your level.

## Villages

![Your reputation when you enter a village](docs/village-card.png)

**Reputation.** Every village has its own opinion of you. When you enter one, a parchment with its name and your bar slides in at the left edge and away again, and it comes back when something changes. Everyone starts in the middle, as a Stranger.

| Level | From | What it means |
|---|---|---|
| Outlaw | 0 | Nobody trades with you, and the village's golems attack. |
| Distrusted | 150 | A third more to pay. The only quests are those that make up for what you did. |
| Stranger | 350 | Minecraft's own prices, and simple quests. |
| Friend | 650 | A tenth off, goods of the season, and bigger quests. |
| Hero | 900 | A fifth off, the best quests, and a gift every few days. |

- **Up**: quests, trades, beating monsters in the village, winning a raid, curing a zombie villager.
- **Down**: hurting or killing villagers, killing the village's golem, taking from the village's chests. What you put into a chest yourself stays yours.
- Villages nearby hear a fifth of it. Below Stranger, every day forgives a little, and a quest makes up for more.
- Minecraft's own discounts, such as for curing, come on top.
- **Your farms and trading halls are left alone.** Only villages that the world made have an opinion. Golems you built, and golems in a farm, don't count.

**Quests.** Every villager with a job is a master of it. Click the scroll at the top of the trading page to see their quests, which pay emeralds, skill XP, reputation and sometimes more. New ones come every two days. Press V for your quests and all villages you know.

![The quests of a master](docs/village-quests.png)

![Trading](docs/trading.png)

**Trading** has a page of the same book, with your reputation and the way to the quests at its top.

**Librarians are rune carvers.** They sell no enchanted books any more. Their quests give rune dust and runes instead.

**Goods of the season.** Friends of a village find something extra in the trades, different for every job and season: berries in spring, honey and stew in winter.

![A caravan at a village square](docs/caravan.png)

**Trader caravans.** Where villages are joined by roads, traders travel them in a cart with two llamas and two guards, and a parchment tells you where one comes from and where it goes.

- They sell goods from the lands they came through, most from the last one: blue ice and snow from the cold, cactus and terracotta from the desert, cherry wood from the blossom lands. They pay well for what the next village lacks.
- A caravan drives into the village, rests at the square for some minutes, waits for the morning if it is late, and goes on to another village. Click the trader to trade, on the road too: the cart stops for you.
- **Robbers** sometimes attack on the way. The guards get off and fight. Beat monsters near a caravan, and once it arrives you get a gift and the village thinks better of you. Hurting the trader, the guards or the llamas does the opposite.
- They come on top of Minecraft's own wandering trader, who is as he always was. The game rule that turns him off turns caravans off too.
- `config/livingseasons-villagers.json`: `caravans`, `caravanMinutes`, `caravanRobbers`. Operators can call one with `/caravan`.

**Guides and guards for hire.** People you can take along, once a village thinks well of you.

![A guide on the road and two hired guards](docs/hiring.png)

- **Guides.** A friend of a village can buy a guide contract from its cartographer for 6 emeralds. Use it near a road, and a guide with a lantern walks ahead to the closest village you haven't been to. They wait when you fall behind, and go home once you are there.
- **Guards.** Heroes can buy guard contracts from weaponsmiths and armorers for 24 emeralds. A guard follows you for 5 days and fights the monsters around you. Two can come along at once. Click one to have them wait, and again to go on.
- `config/livingseasons-villagers.json`: `guides`, `guidePrice`, `guards`, `guardPrice`, `guardDays`, `mostGuards`.

## Danger by distance

The further you go from the world's spawn point, the stronger the mobs and the better the loot. Around spawn everything is as in the game itself. Works in worlds you already have.

![Mobs at danger III, VII, XII and XX](docs/danger.png)

| Danger | Blocks from spawn | A mob takes | It hits | Its armor |
|---|---|---|---|---|
| none | up to 600 | as many hits as always | as hard as always | as always |
| I | 600 | 1.1 times | 1.1 times | some copper |
| V | 2,700 | 1.6 times | 1.35 times | iron |
| X | 6,450 | 2.3 times | 1.7 times | diamond |
| XV | 11,450 | 2.9 times | 2.05 times | netherite |
| XX | 17,700 and beyond | 3.5 times | 2.4 times | full diamond and netherite |

- A line above the hotbar tells you when the danger changes, and `/danger` shows it at any time. In the Nether a block counts for eight, and danger starts at II. In the End it starts at V.
- **Fights pay.** Mobs you beat out there drop more of their usual things, sometimes a treasure, and sometimes a worn, enchanted piece of the armor they wear.
- **Chests too.** Every treasure chest holds more the further out it stands, in villages, dungeons and the structures of other mods alike.
- **Farms work as in the game itself, everywhere.** A mob only gets strong once you fight it, and only if it is free to fight. Its health never changes, and falls, lava, fire, drowning, golems and other mobs hurt it as always. A mob in a killing chamber, in a minecart, in a crowd, or that a fall, fire or golem has already hurt stays normal and drops its normal loot. So does every mob in a place where you beat 24 in the last 20 minutes.
- The wither and the warden keep their own strength, and the ender dragon has [its own rules](#the-ender-dragon).

## The ender dragon

- **The way in.** The twelfth eye of an End portal settles only for a player with Strength 30 (the best weapon skill), Toughness 30, Exploration 25 and Enchanting 20. A lit portal is open to everyone, and creative players need nothing.
- **Crystals.** While any crystal stands, the dragon takes a quarter of the damage. A crystal breaks at the third blow, one more for each further player up to six.
- **Stages.** At two thirds and one third of its health it calls crystals back, roars for phantoms and adds attacks. It heals only up to where the stage began, and only that far if everybody leaves.
- **Attacks.** Void strikes mark a ring on the ground before they burst and go through armor, but not through Protection. Gusts run along the ground from the perched dragon, so jump. Fireball volleys come from the second stage on, charges in the third.
- **Groups and wins.** Each further player adds three quarters of its first toughness and a tenth to its hits. Each win adds 15% to the next dragon, up to Ender Dragon V.
- **Rewards.** Everyone who fought and is still online gets dragon scales, two or more greater runes, and experience in their best weapon and Toughness. Each win leaves a dragon egg.

## The End

New worlds have a new End. The main island is Minecraft's own, with its dragon and its enderman farms. The rest begins about 850 blocks out.

| Land | What it is like |
|---|---|
| Chorus Wilds | Pink glowing trees over violet moss, with chorus plants between them |
| Starlit Meadows | Blue terraces full of starblooms, and calm |
| Crystal Crags | Banded cliffs with hollows and giant crystals. The sanctums stand here |
| Dragon Spires | Dark needles of rock, with dragon nests on the tallest |
| Amber Grove | A golden forest. Amber runs from its oldest trees |
| Drifting Isles | Hundreds of small islands with hanging lumen vines |
| End Highlands | As you know them, with chorus plants |

- **Star shards** are the money here. Void stalkers and shardlings drop them, and villagers of the End pay with them.
- **Skyrays** are peaceful. Each lumen fruit buys a ride of a minute and a half: they fly where you look, jump goes up.
- **The Star Compass** points to the next place you have not been shown. Elders sell it, and it lies in many chests.
- **The Crystal Colossus** wakes when you lay four star shards on the altar of a crystal sanctum. Move when it raises its arms, stay out of the blue rings, and break the shardlings when it hides behind its shield. Only the first one of each sanctum carries ender amber and a Gale Heart for certain.
- **Ender amber** is rare on purpose. An elder sells you one piece for every fifteen trades you make with the people of the End.

"The End" on the world settings page brings Minecraft's own End back.

## Your own dragon

![All seven varieties of dragon in the air](docs/dragons.png)

The egg that the Ender Dragon leaves behind is a real egg now.

1. **Wake it.** Stand the dragon egg on a lit campfire or a magma block. Its cracks begin to glow, and after 20 minutes it is ready. Touch it, and your dragon hatches.
2. **Feed it.** A dragon grows by itself in about two hours of play, and faster with food. What it eats most while it grows decides what it becomes, and with it its colors, its glow and its breath:

| Variety | Food | Breath |
|---|---|---|
| Void | ender pearls, eyes of ender, chorus fruit | lifts enemies off the ground |
| Ember | magma cream, blaze rods and powder, fire charges | burns |
| Frost | snowballs and ice | freezes and slows |
| Bloom | flowers, berries, honey | poisons, and heals the rider |
| Sun | golden apples and carrots, glistering melon, gold nuggets | makes enemies glow and weakens them |
| Soul | bones, soul sand and soil, wither roses, ghast tears | withers |
| Tide | fish, kelp, prismarine | throws enemies back |

   Meat feeds it without changing it. A **morsel** counts as much as eight ordinary meals, and five morsels of one kind turn even a grown dragon.

3. **Earn it.** A grown dragon takes a saddle, and asks for Riding 35, Strength 30, Toughness 30 and Luck 15 before it carries you.
4. **Fly.** It flies where you look. Jump takes it up, sneak takes it down, and `R` breathes. A dive wins speed. A friend can sit behind you. After growing up it keeps growing, slowly, up to the size of the Ender Dragon.

- On its own it follows you, also through the air, and fights what you fight. Its breath spares animals, villagers, pets and friends. Click it with sneak to let it sit.
- **You never lose it.** A dragon that falls goes back into its egg, and the egg comes to you with its name, size, variety and saddle, even if you were not in the game. It hatches again in five minutes. Only its owner can hatch it, and it survives fire, time and the void.

## The elder dragon

![The elder dragon in flight, with its crown of seven crystals](docs/elder-dragon.png)

There is one more dragon, older than all others: the first one, with the powers of all seven varieties. Every world has exactly one. It is larger than the Ender Dragon, it sleeps far out in the End, and no eye can see it.

1. **Collect seven memories.** Each variety remembers a piece of the way. Give your own grown dragon a star shard to hear it, defeat a wild one, or find memories in the chests of the End. All seven together make the **Elder Chart**.
2. **Follow the chart.** Used in the End, it shows the direction and the distance, more than 5000 blocks from the main island. Used again under the lair, it carries you up.
3. **Brew the potion.** The recipe stands on the back of the chart, and takes Alchemy level 60 to read. An Awkward Potion with ender amber becomes the **Potion of Elder Sight**, if you have level 75. It lasts eight minutes. Without it you only hear something breathe.
4. **Wake it** with the chart at the altar, and beat it. The fight has eight stages: one for each of the seven powers, then all of them at once. Every attack shows itself before it hits, and the pillars of the lair are there for a reason.
5. **Ride it.** It bows to whoever beats it, and leaves a horn that calls it from anywhere. It asks for Riding 50, Strength 45, Toughness 45 and Luck 25. The sprint key makes it race, `R` is its breath and `G` fires seven bolts at once.

- **Nobody comes too late.** On a server the same dragon can be challenged by everyone who finds it. Each winner becomes its friend and gets a horn.
- It cannot die at your side. When it falls it heals in the sky, and hears the horn again after ten minutes.

## Dragon armor

![Dragon armor at level III, with its wings](docs/dragon-armor.png)

Everyone who helps to defeat the Ender Dragon gets **dragon scales**, and now and then its **wings** (at the latest from every fourth dragon). Living dragons lose a scale about once in an hour of flying. A **dragon forge** puts them on the armor you already have. It keeps its runes and its name, and diamond can still become netherite.

1. **Learn it.** Dragoncraft is a skill of its own, and it starts with a **Dragonsmith's Scroll**, which can be read only in the End. End city chests hold one now and then.
2. **Scales onto armor**, in three levels (Dragoncraft 1, 15 and 40). Every level makes the armor stronger, and each piece can do something:

| Piece | I | II | III |
|---|---|---|---|
| Helmet | Endermen stay calm | See in the dark | Sneak to see monsters through walls |
| Chestplate | +1 heart | +2 hearts | +3 hearts |
| Leggings | -30% harm from fire and lava | -60% | -90% |
| Boots | -30% harm from falls | -60% | None, and landing throws monsters back |

   All four pieces together shrug off dragon's breath, and roar when you are in danger: monsters are thrown back and weakened, and you get strength and speed.

3. **Shards.** From level 10 a scale splits into three shards.
4. **Wings onto armor** (level 20). They go on a chestplate with scales, and on nothing else. They are folded on your back and open when you fly. Jump in flight to beat them, three times before they need a rest. Look up, sneak and jump to take off from the ground, and keep jump held to go straight into a glide. Folded they stop arrows from behind, and while you sneak they wrap around you and stop them from every side. In flight they guard nothing.
5. **Shards onto wings**, in three levels (30, 45 and 60): they stop 5, 8 and 12 arrows in a row instead of 3, and soften blows. At III the arrows fly back.

What holds it all together is **Ender Amber** from the End. In worlds with Minecraft's own End it lies in some chests of end cities. All numbers are in `config/livingseasons-dragonarmor.json`.

## Advancements

![The Chronicle, open at Ruins and Roads](docs/chronicle.png)

426 advancements in 14 chapters, each with a reward that fits it. Many are about going out to see the world:

- **The Wide World**: Minecraft's own lands and seas, how far you got from the center of the world, and how many regions (512 by 512 blocks) you walked in.
- **Ruins and Roads**: villages, ruins, dungeons and giant trees, and the roads and bridges between villages. Stand in or next to a place and it counts, the same place once.
- **Fur and Feather**: look at animals through a spyglass, from up to 128 blocks away, or ride them.
- **The Treasury** and **The Workshop**: music discs, sherds, armor trims and rare finds that you carried, and what you made from them.

How it works:

- Press **L**, or Advancements in the pause menu, for the Chronicle, a book with every chapter: coins are deeds, shields are feats, stars are legends. Point at a seal to read what it takes and what it gives. Chapters of Minecraft and of data packs come after ours.
- Hold **Tab** for the leaderboard: 1 renown for a deed, 3 for a feat, 10 for a legend. Pin it in the Chronicle, under Hall of Renown, to keep it on screen.
- The Far Lands chapter, the giant trees and the roads need a world with our terrain, The Working Hands needs skills switched on, and those about being cold or hot need a `difficulty` other than `cozy`.
- The list is `tools/advancements/list.txt`. After a change, run `tools/advancements/build_advancements.py`.

## Performance

The mod is built to be light on the game and on your PC:
- It hooks into the game's own weather tick, so it only looks at a couple of random columns per loaded chunk each tick, the same budget vanilla uses for snow and ice.
- Chunks you weren't near catch up on the seasons they missed when they load, a few chunks per tick.
- Avalanches run from a queue with a fixed step budget per tick.
- On the client, seasonal colors only rebuild chunk meshes when the color actually changes (96 steps per year).

- Skills only count when something happens (a block breaks, a mob dies, a hit lands), plus one check every 10 seconds for blizzards and distance run. Treasure Sense looks for chests around players who chose it every 5 seconds. Tree felling scans a tree once when you start chopping it.

All of these budgets can be tuned in the config.

## Commands

Everyone can use `/season`, `/skills` and `/village`. The other commands are for operators.

| Command | What it does |
|---|---|
| `/skills [player]` | Shows levels, titles, trials and perks. Naming another player is for operators. |
| `/skills perk <skill> <perk>` | Chooses a perk at Journeyman or Master (the K screen does this too). |
| `/skills prestige <skill>` | Starts a skill at level 100 again as its next prestige. |
| `/skills upgrade <skill> <upgrade>` | Spends points on the next rank of an upgrade. |
| `/skills call` | Calls your last mount with the Whistle perk, like the H key. |
| `/skills set <player> <skill> <level> [prestige]` | Sets a skill level and passes the trials below it. |
| `/skills trial <player> <skill>` | Passes the skill's current trial. |
| `/season` | Shows the season, the day, the wind and how warm you feel. |
| `/season set <spring\|summer\|fall\|winter> [day]` | Jumps to a season and day. |
| `/season wind <degrees> <strength>` | Sets the wind. 0° blows east, 90° south. Strength is 0 to 1. |
| `/village` | Shows what the village you are in thinks of you. |
| `/village reputation <player> <points>` | Sets it, from 0 to 1000. |
| `/danger` | Shows how dangerous the place is where you stand. |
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

`runestoneCost` (1) multiplies the price of trips between runestones, 0 makes them free. `advancementStyle` (true) shows advancements and new recipes as scrolls, with our chat message and the Chronicle, `leaderboardPinned` (false) keeps the leaderboard on screen. `seasonDial` (true) shows the season dial at the top of the screen, `seasonDialPinned` (false) keeps all of it down like the J key does, and `seasonDialSize` (`medium`) is `small`, `medium` or `large`. `tradingStyle` (true) shows trading as a page of a book, off brings back Minecraft's own window or that of your resource pack. `placeTitles` (true) shows the name of a biome or dimension when you enter it.

`dragonHatchMinutes` (20) is how long a dragon egg has to lie warm, and `dragonGrowMinutes` (120) how long a dragon takes to grow up without food.

`dangerByDistance` (true) makes mobs stronger and loot better far from spawn, `dangerDistance` (1) says how far apart the danger levels lie (2 = twice as far), `dangerStrength` (1) how much stronger mobs get (0 leaves only their armor and the loot; `cozy` difficulty halves it), and `dangerMessages` (true) shows the line above the hotbar.

Each feature can be switched off on its own: `fallingLeafPiles`, `windDrifts`, `roofCollapse`, `steepRoofShedding`, `avalanches`, `thinIce`, `blizzards`, `winterStopsGrowth`, `meltwaterAndFloods`, `pondsDryInSummer`, `wildfires`, `burnedGroundRegrows`, `seasonalColors`, `bareTreesInWinter`, `blizzardFog`, `seasonalCrops`, `seasonalAnimals`, `biomeEvents`, `seasonalMobs`, `terrainEffects`.

`config/livingseasons-runes.json` holds the runes: `runes` (off = enchanting as in Minecraft), `steps` (level, prestige, runes, experience and material of every step), `dustPerRune`, and the chances to find runes and greater runes.

`config/livingseasons-villagers.json` holds the villages: `reputation`, `quests` and `seasonalTrades` switch each part off, `librariansSellBooks` (false) brings the enchanted books back, and the rest are the numbers: where each level begins, what every deed is worth, prices and rewards.

`config/livingseasons-dragon.json` holds the ender dragon: `portalAsksForSkills` and the four `portal…` levels, `hardDragon` (off = the dragon of Minecraft), `scalesStrength` (the weapon skill for full damage), `toughness`, `toughnessPerPlayer`, `power`, `powerPerPlayer`, `strongerEachWin` and `eggEachWin`.

`config/livingseasons-elder.json` holds the elder dragon: `learnAlchemy` and `brewAlchemy` (the levels for the potion), `hideStrength` (the weapon skill for full damage), `toughness`, `toughnessPerPlayer`, `power` and `healMinutes`.

`config/livingseasons-skills.json` holds tree felling and skills: `treeFelling`, `fellingSizes` (the biggest tree in logs you can fell from level 1, 20, 40, 60 and 80), `fellingTimeAtLevel1`, `fellingTimeAtLevel100`, `skills`, `trials` (off = level straight to 100), `xpCurveMultiplier` (0.5 makes levels come twice as fast), `seasonalXpBonus`, `xpPopups`, `maxPrestige` (0 turns prestige off), `prestigeXpStep` (0.5 = each prestige asks for half the first climb more), `pointsPerPrestige`, `miningSpeedAtMax`, `combatDamageAtMax`, `extraCropChanceAtMax`, `armorProtectionAtMax`, `coldResistanceAtMax`, `luckyFindChanceAtMax`, `biteSpeedAtMax`, `twinChanceAtMax`, `moveSpeedAtMax`, `fallProtectionAtMax`, `shieldReturnAtMax`, `hungerSavingAtMax`, `mountSpeedAtMax`, `potionTimeAtMax`, `mountDemands` (off = everyone may ride everything). On a server, give players the same file as the server, or felling and mining can look slower or faster on their screen than they really are.

## For mods and data packs

A file in `data/<namespace>/livingseasons/mount_demands/` says what an animal asks of whoever wants to tame or ride it:

```json
{ "mount": "some_mod:griffin", "riding": 20, "strength": 15, "toughness": 10, "luck": 5 }
```

`mount` is an entity type or a `#tag` of them. A level you leave out is not asked for. The best level a player ever had counts, so a prestige never takes a mount away. Creative players and passengers behind another rider are always welcome.

Dragon food is in the item tags `livingseasons:dragon_food/<variety>`, and the block tag `livingseasons:warms_dragon_eggs` says what wakes an egg. `Dragons.spawnWild` makes a wild dragon that guards a place.

The extra loot by distance is in the loot tables `livingseasons:danger/fight_1` to `4` and `danger/chest_1` to `4`, one for every five danger levels. The entity tag `livingseasons:keeps_own_strength` leaves a mob out, and `livingseasons:wears_armor_further_out` gives it armor. Code can ask `Danger.level(level, pos)`, and `Fights.rewardLevel(mob)` tells a mob that was really fought from one in a farm.

## Building

```
./gradlew build              # for the newest Minecraft (set by `mc` in gradle.properties)
./gradlew build -Pmc=26.4    # for another version: any file in versions/
```

The jar ends up in `build/libs/`. You need JDK 25.

The versions in `versions/paused/` are not built or released for now. Move a file back to `versions/` to pick it up again.

Each file in `versions/` names a Minecraft version, the Fabric API to build against and its version group. Almost all code is shared. The few things Minecraft changed between versions (command arguments, block sounds, the falling-leaf and fog-color hooks, the HUD callback) live in `src/compat/<group>`, where every group has the same classes (`Compat`, `ClientCompat`, `LeafFallMixin`, `FogColorMixin`, `TestCompat`). Vanilla blocks and mobs that only exist in some versions are looked up by id.

`./gradlew runClientGameTest` starts the game, walks a world through the seasons and saves screenshots to `build/run/clientGameTest/screenshots`. With `LS_SMOKE=1` it only runs a quick check that every mixin applies and that fall and winter work, which is handy with `-Pmc=<version>`.

## Releases

Every pull request is built for every Minecraft version in `versions/`. Every push to `main` is built by GitHub Actions too, and when `version` in `gradle.properties` has not been released yet, the workflow publishes a release named after the mod and Minecraft versions (for example `Living Seasons 1.4.0 for Minecraft 26.4 to 26.4.1`), with one jar per Minecraft version group attached and that version's section of [CHANGELOG.md](CHANGELOG.md) as the description.

To make a release:
1. Bump `version` in `gradle.properties`.
2. Add a `## <version>` section to `CHANGELOG.md` saying what changed.
3. Push to `main`.

## License

MIT, except the folder [`yungs`](yungs) and the boulder shapes in `src/main/resources/data/livingseasons/boulders`. Those are from [Huge Rock/Boulder Pack v2](https://www.planetminecraft.com/project/huge-rock-boulder-pack-25-shapes-in-5-styles-at-6-different-sizes/) by Dannypan, made from 3D models by ashkan.fancy, under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). They were changed, see `CREDITS.txt` there.

The folder `yungs` holds changed copies of [YUNG's mods](https://github.com/YUNG-GANG/YUNGs-Mods) by YUNGNICKYOUNG and Acarii, under the [LGPL-3.0](yungs/LICENSE). They are a jar of their own inside ours. [What was changed](yungs/README.md).
