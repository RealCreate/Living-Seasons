# Changelog

Each `## <version>` section becomes the description of that version's GitHub release.
To release: bump `version` in `gradle.properties`, add a section here with the same version, and push to `main`.

## Unreleased

- **Living Worlds terrain** (new worlds only, a built-in data pack you can switch off on the world creation screen):
  - Taller mountains, with peaks above y 300. The world now reaches y 383.
  - Wide rivers at sea level that cut through mountain ranges in deep valleys. Some rivers are much wider than others, and not every valley has one.
  - Bigger cheese caves and thicker cave layers. Vanilla underground structures are unchanged.
  - New biomes: Alpine Meadow, Maple Woods, Highland Taiga, Golden Steppe, Red Canyons and Glacier, plus three cave biomes: Fungal Caves, Frost Caves and Underground Jungle.
  - New tree shapes: tall alpine spruces, wide maples and twisted canyon acacias.
  - Boulders of mossy cobblestone, mountain stone and sandstone in forests, hills, mountains and deserts.
  - Villages, temples, outposts and other vanilla structures still spawn in the new biomes that match them.
- Height cooling eases off above about y 190, so mid-height slopes get seasons and only the highest peaks keep snow all summer.

## 1.0.1

- Winter snow lies as an even blanket now. Falling snow settles into lower spots next to it instead of staying exactly where it lands.
- Trees shelter the forest floor from the wind, so snow there no longer gets scoured into patches.
- Only walls, houses and hills build up deep wind drifts. Sheltered spots no longer collect extra-deep snow from normal snowfall.
- Bare trees keep a lighter dusting of snow on their branches.

## 1.0.0

First release, for Minecraft 26.4.1 (Fabric).

- Four seasons that cycle through the year (7 in-game days each by default).
- Higher ground is colder: fall colors start on the mountain tops and roll down the slopes, and snow comes to the peaks first.
- Every deciduous tree changes color (yellow, orange, red, brown), drops falling-leaf particles and goes bare in winter.
- Fallen leaves pile up in layers, and the wind drifts them against walls deep enough to land in.
- Nothing grows outside in winter (crops, stems, berries, cocoa, saplings). Greenhouses with a roof still work.
- Snow stacks up to 8 layers, and wind drifts up to 3 blocks deep. Snow falls through bare trees to the forest floor.
- Flat roofs cave in under 8 layers of snow. Steep stair roofs shed their snow off the eaves.
- Wind direction matters: the windward side is scoured bare and the lee side gets buried.
- Blizzards: whiteout fog, freezing damage and hunger drains twice as fast.
- Torches, lanterns and fires keep snow away.
- Lakes freeze from the shore inward. Thin ice cracks and breaks if you sprint on it, and thick ice holds boats.
- Avalanches: a pile more than 2 layers taller than its neighbour slides. A snowball can set off a loaded slope, and tree trunks stop the slide.
- Spring sun melts sunlit snow first while shadows keep theirs. Meltwater fills hollows and rivers flood their banks.
- Summer heat dries small ponds and yellows the grass. Dry lightning starts wildfires that spread downwind until they reach water.
- Burned ground turns to scorched earth that regrows trees faster than anywhere else.
- Chunks you weren't near catch up on the seasons they missed when you come back.
- `/season` commands for operators and a config file at `config/livingseasons.json`.
