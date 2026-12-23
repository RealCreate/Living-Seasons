package net.livingseasons.worldgen.nether;

import net.livingseasons.LivingSeasons;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.runes.Runestones;
import net.livingseasons.yungs.Yungs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;

/** Puts the large things of our Nether into a chunk: what grows and hangs in each biome, and the ruins with their runestones. */
public final class NetherPlacer {
	public static final ResourceKey<NoiseGeneratorSettings> LAND = ResourceKey.create(Registries.NOISE_SETTINGS, LivingSeasons.id("nether"));
	public static final ResourceKey<LootTable> CHEST = ResourceKey.create(Registries.LOOT_TABLE, LivingSeasons.id("chests/nether_ruin"));

	/** One kind of thing: at most one in each square of so many blocks, and how far it reaches from its middle. */
	private enum Thing {
		FUNGUS(31, 0.5, 18), CRYSTAL(17, 0.62, 20), CRYSTAL_ABOVE(23, 0.5, 20), TREE(15, 0.42, 14), SHARD(25, 0.62, 18), ICE(19, 0.55, 14), ICE_ABOVE(21, 0.5, 14),
		SOUL_FIRE(24, 0.5, 4), RIBS(74, 0.62, 40), COLUMNS(44, 0.62, 18), LAVA_FALL(38, 0.4, 4), CHANDELIER(52, 0.5, 9);

		final int square, reach;
		final double chance;

		Thing(int square, double chance, int reach) {
			this.square = square;
			this.chance = chance;
			this.reach = reach;
		}
	}

	private record Spot(long key, int thing, int x, int z) {
	}

	private static final int REMEMBERED = 700;
	private static final Sketch NOTHING = new Sketch(null);
	private static final Map<Spot, Sketch> DRAWN = new ConcurrentHashMap<>();

	private NetherPlacer() {
	}

	/** The land of this generator, or null if it does not make our Nether. */
	public static @Nullable NetherLand land(ChunkGenerator generator, long seed) {
		return generator instanceof NoiseBasedChunkGenerator noise && noise.generatorSettings().is(LAND) ? NetherLand.of(seed, Yungs.has(Yungs.FORTRESSES)) : null;
	}

	public static void place(WorldGenLevel level, ChunkAccess chunk, ChunkGenerator generator, boolean structures) {
		NetherLand land = land(generator, level.getSeed());
		if (land == null) {
			return;
		}
		boolean guests = generator.getBiomeSource().possibleBiomes().stream()
				.anyMatch(biome -> biome.unwrapKey().map(key -> key.identifier().getNamespace().equals("biomesoplenty")).orElse(false));
		ChunkPos at = chunk.getPos();
		int x0 = at.getMinBlockX(), z0 = at.getMinBlockZ();
		if (DRAWN.size() > REMEMBERED) {
			DRAWN.clear();
		}
		// Ruins first: what grows gives way to them.
		if (structures) {
			int far = NetherRuins.LONGEST + 8, square = NetherRuins.SQUARE;
			for (int sx = Math.floorDiv(x0 - far, square); sx <= Math.floorDiv(x0 + 15 + far, square); sx++) {
				for (int sz = Math.floorDiv(z0 - far, square); sz <= Math.floorDiv(z0 + 15 + far, square); sz++) {
					int fx = sx, fz = sz;
					ruin(land, fx, fz).place(level, at, (pos, mark) -> finish(level, land, guests, pos, mark));
				}
			}
		}
		for (Thing thing : Thing.values()) {
			int far = thing.reach, square = thing.square;
			for (int sx = Math.floorDiv(x0 - far, square); sx <= Math.floorDiv(x0 + 15 + far, square); sx++) {
				for (int sz = Math.floorDiv(z0 - far, square); sz <= Math.floorDiv(z0 + 15 + far, square); sz++) {
					int fx = sx, fz = sz;
					Spot spot = new Spot(land.key() + (guests ? 1 : 0), thing.ordinal(), sx, sz);
					Sketch sketch = DRAWN.get(spot);
					if (sketch == null) {
						sketch = draw(land, thing, fx, fz, guests);
						DRAWN.put(spot, sketch);
					}
					sketch.place(level, at, (pos, mark) -> {
					});
				}
			}
		}
	}

	private static Sketch ruin(NetherLand land, int sx, int sz) {
		Spot spot = new Spot(land.key(), -1, sx, sz);
		Sketch sketch = DRAWN.get(spot);
		if (sketch == null) {
			int[] middle = NetherRuins.find(land, sx, sz);
			sketch = NOTHING;
			if (middle != null) {
				sketch = new Sketch(land);
				NetherRuins.draw(sketch, middle[0], middle[1], middle[2]);
				sketch.finish();
			}
			DRAWN.put(spot, sketch);
		}
		return sketch;
	}

	/** Middle of the ruin in one square, for tests and maps. */
	public static int @Nullable [] ruinIn(NetherLand land, int x, int z) {
		return NetherRuins.find(land, Math.floorDiv(x, NetherRuins.SQUARE), Math.floorDiv(z, NetherRuins.SQUARE));
	}

	private static Sketch draw(NetherLand land, Thing thing, int sx, int sz, boolean guests) {
		SplittableRandom r = new SplittableRandom(NetherNoise.hash(land.key() + 40 + thing.ordinal(), sx, sz));
		int x = sx * thing.square + r.nextInt(thing.square), z = sz * thing.square + r.nextInt(thing.square);
		if (r.nextDouble() > thing.chance) {
			return NOTHING;
		}
		NetherLand.Column c = land.column(x, z);
		NetherKind kind = NetherKind.of(c, guests);
		boolean wanted = kind != null && switch (thing) {
			case FUNGUS -> kind == NetherKind.CRIMSON_FOREST || kind == NetherKind.WARPED_FOREST || kind == NetherKind.DUSK_FOREST;
			case CRYSTAL, CRYSTAL_ABOVE -> kind == NetherKind.CRYSTAL_GROVE;
			case TREE -> kind == NetherKind.ASH_WASTE;
			case SHARD -> kind == NetherKind.OBSIDIAN_CRAGS;
			case ICE, ICE_ABOVE, SOUL_FIRE -> kind == NetherKind.FROSTFIRE_HOLLOW;
			case RIBS -> kind == NetherKind.SOUL_SAND_VALLEY;
			case COLUMNS, LAVA_FALL -> kind == NetherKind.MOLTEN_SEA;
			case CHANDELIER -> kind == NetherKind.NETHER_WASTES || kind == NetherKind.CRIMSON_FOREST || kind == NetherKind.OBSIDIAN_CRAGS || kind == NetherKind.ASH_WASTE;
		};
		// Fortresses and bastions keep their space.
		if (!wanted || c.fort() > (thing == Thing.LAVA_FALL ? 0.6 : 0.25) || land.forts.nearBastion(x, z, 64)) {
			return NOTHING;
		}
		// A ruin can be seen, instead of standing below some giant fungus.
		int[] ruin = ruinIn(land, x, z);
		if (ruin != null && Math.hypot(x - ruin[0], z - ruin[2]) < 12 + Math.min(thing.reach, 14)) {
			return NOTHING;
		}
		Sketch s = new Sketch(land);
		if (thing == Thing.COLUMNS) {
			NetherThings.columns(s, r, x, z);
			return s.finish();
		}
		if (thing == Thing.LAVA_FALL) {
			if (land.solid(x, NetherLand.LAVA, z) || land.solid(x, NetherLand.LAVA - 2, z)) {
				return NOTHING;
			}
			NetherThings.lavaFall(s, r, x, z);
			return s.finish();
		}
		if (thing == Thing.RIBS) {
			NetherThings.ribs(s, r, x, z);
			return s.finish();
		}
		int ground = land.ground(x, z, 9);
		if (ground < NetherLand.LAVA) {
			return NOTHING;
		}
		int ceiling = land.ceiling(x, ground + 1, z), room = ceiling - ground;
		switch (thing) {
			case FUNGUS -> {
				boolean dusk = kind == NetherKind.DUSK_FOREST, warped = dusk ? r.nextBoolean() : kind == NetherKind.WARPED_FOREST;
				NetherThings.fungus(s, r, x, z, ground, room, warped, dusk != warped);
			}
			case CRYSTAL -> NetherThings.crystals(s, r, x, z, ground, room, false);
			case CRYSTAL_ABOVE -> NetherThings.crystals(s, r, x, z, ceiling, room, true);
			case TREE -> NetherThings.charredTree(s, r, x, z, ground, room);
			case SHARD -> NetherThings.shards(s, r, x, z, ground, room);
			case ICE -> NetherThings.ice(s, r, x, z, ground, room, false);
			case ICE_ABOVE -> NetherThings.ice(s, r, x, z, ceiling, room, true);
			case SOUL_FIRE -> NetherThings.soulFire(s, r, x, z, ground);
			case CHANDELIER -> NetherThings.chandelier(s, r, x, z, ceiling, room);
			default -> {
			}
		}
		return s.finish();
	}

	/** The parts of a ruin that hold data. */
	private static void finish(WorldGenLevel level, NetherLand land, boolean guests, BlockPos pos, String mark) {
		if (mark.equals("chest")) {
			level.setBlock(pos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
			RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos, CHEST);
			return;
		}
		NetherKind kind = NetherKind.of(land.column(pos.getX(), pos.getZ()), guests);
		RuneRock rock = switch (kind) {
			case CRIMSON_FOREST -> RuneRock.CRIMSON;
			case WARPED_FOREST, SOUL_SAND_VALLEY, FROSTFIRE_HOLLOW -> RuneRock.WARPED;
			case BASALT_DELTAS, ASH_WASTE, MOLTEN_SEA -> RuneRock.BASALT;
			case DUSK_FOREST -> (pos.getX() & 1) == 0 ? RuneRock.CRIMSON : RuneRock.WARPED;
			case null, default -> RuneRock.BLACKSTONE;
		};
		RuneKind size = RuneKind.GREAT;
		BlockState stone = Runestones.BLOCKS.get(size).get(rock).defaultBlockState();
		for (int part = 0; part < size.height; part++) {
			BlockPos p = pos.above(part);
			level.setBlock(p, stone.setValue(RunestoneBlock.PART, part), Block.UPDATE_CLIENTS);
			if (part > 0) {
				// Only the lowest block keeps data, but the generator reserves some for every block of the kind.
				level.getChunk(p).removeBlockEntity(p);
			}
		}
	}
}
