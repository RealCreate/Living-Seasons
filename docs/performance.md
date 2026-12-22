# Performance

Changing blocks, players and maps has to happen on the server thread. Working things out does not, so slow calculations go
to Minecraft's background threads (`Util.backgroundExecutor()`), and only the result comes back.

- `MapSketches`: the coastlines on treasure maps. Looking up a biome in land that does not exist yet takes 0.1 to 0.2 ms with our
  terrain, and a map needs 16384 of them. Use a lookup from `Compat.biomeLookup` for many biomes: it remembers the layers
  of the last place. `level.getBiome` does not, outside loaded chunks.
  Before 26.3 Minecraft asked at height 0, in the caves, so maps lost their coastlines. We always ask at sea level.
- `StructureCheckMixin`: skips a disk read for each chunk that cannot have the structure that is searched for.
- `CatchUp`: brings chunks up to date with the season when they load. The chunk next to it may not be there yet, and touching a
  block in it makes the game wait until it is. So changes there don't notify the blocks around them, and there is a time limit per tick.

## Measuring

`LS_SMOKE=1 LS_ONLY=PerformanceTest ./gradlew runClientGameTest` times treasure maps, each season, and land catching up. It prints
how long ticks take and which of our methods the time goes to. `LS_PART` picks one part: `maps`, `seasons` or `return`.
Compare with the same run on `main`, with nothing else running.
