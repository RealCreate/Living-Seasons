package net.livingseasons.worldgen.roads;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What a road is made of: a trodden middle, and rougher edges. Picked to suit the ground and biome it crosses. */
enum RoadStyle {
	/** A dirt path with coarse dirt along the edges. */
	DIRT(Blocks.DIRT, Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB,
		mix(Blocks.DIRT_PATH, 80, Blocks.COARSE_DIRT, 14, Blocks.ROOTED_DIRT, 6),
		mix(Blocks.COARSE_DIRT, 45, Blocks.ROOTED_DIRT, 25, Blocks.DIRT_PATH, 30)),
	/** Coarse earth and mud. */
	EARTH(Blocks.DIRT, Blocks.PACKED_MUD, Blocks.MUD_BRICK_SLAB,
		mix(Blocks.COARSE_DIRT, 52, Blocks.PACKED_MUD, 30, Blocks.ROOTED_DIRT, 18),
		mix(Blocks.COARSE_DIRT, 50, Blocks.DIRT_PATH, 35, Blocks.GRAVEL, 15)),
	/** Cobbles with moss between them. */
	COBBLE(Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB,
		mix(Blocks.COBBLESTONE, 45, Blocks.ANDESITE, 23, Blocks.GRAVEL, 16, Blocks.MOSSY_COBBLESTONE, 16),
		mix(Blocks.MOSSY_COBBLESTONE, 42, Blocks.COBBLESTONE, 33, Blocks.GRAVEL, 25)),
	SLATE(Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_SLAB,
		mix(Blocks.COBBLED_DEEPSLATE, 52, Blocks.DEEPSLATE_TILES, 28, Blocks.TUFF, 20),
		mix(Blocks.TUFF, 40, Blocks.COBBLED_DEEPSLATE, 32, Blocks.MOSSY_COBBLESTONE, 28)),
	/** An old paved road. */
	BRICK(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB,
		mix(Blocks.STONE_BRICKS, 48, Blocks.CRACKED_STONE_BRICKS, 20, Blocks.ANDESITE, 22, Blocks.STONE, 10),
		mix(Blocks.ANDESITE, 35, Blocks.MOSSY_STONE_BRICKS, 30, Blocks.COBBLESTONE, 35)),
	/** Wooden boards laid across a mossy forest path. */
	BOARDS(Blocks.DIRT, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB,
		mix(Blocks.DIRT_PATH, 48, Blocks.MOSSY_COBBLESTONE, 27, Blocks.COBBLESTONE, 25),
		mix(Blocks.MOSS_BLOCK, 40, Blocks.MOSSY_COBBLESTONE, 30, Blocks.COARSE_DIRT, 30)),
	SAND(Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_SLAB,
		mix(Blocks.SMOOTH_SANDSTONE, 88, Blocks.SANDSTONE, 12),
		mix(Blocks.SANDSTONE, 40, Blocks.CUT_SANDSTONE, 22, Blocks.BIRCH_PLANKS, 22, Blocks.SMOOTH_SANDSTONE, 16)),
	RED_SAND(Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE_SLAB,
		mix(Blocks.SMOOTH_RED_SANDSTONE, 85, Blocks.RED_SANDSTONE, 15),
		mix(Blocks.RED_SANDSTONE, 40, Blocks.CUT_RED_SANDSTONE, 30, Blocks.TERRACOTTA, 30));

	/** Goes under the road where the ground is too low. */
	final BlockState fill;
	/** Goes under a slab, where a dirt path would turn back into dirt. */
	final BlockState solid;
	final BlockState slab;
	private final BlockState[] middle;
	private final BlockState[] edge;

	RoadStyle(Block fill, Block solid, Block slab, BlockState[] middle, BlockState[] edge) {
		this.fill = fill.defaultBlockState();
		this.solid = solid.defaultBlockState();
		this.slab = slab.defaultBlockState();
		this.middle = middle;
		this.edge = edge;
	}

	/** A list of 100 blocks, from pairs of block and share. */
	private static BlockState[] mix(Object... parts) {
		BlockState[] out = new BlockState[100];
		int at = 0;
		for (int i = 0; i < parts.length; i += 2) {
			for (int n = (Integer) parts[i + 1]; n > 0; n--) {
				out[at++] = ((Block) parts[i]).defaultBlockState();
			}
		}
		if (at != 100) {
			throw new IllegalStateException("Shares add up to " + at);
		}
		return out;
	}

	/** The style for a stretch of road. The roll, 0 to 1, is the same for the whole stretch. */
	static RoadStyle on(BlockState ground, Holder<Biome> biome, double roll) {
		if (ground.is(Blocks.SAND) || ground.is(Blocks.SANDSTONE)) {
			return SAND;
		}
		if (ground.is(Blocks.RED_SAND) || ground.is(Blocks.RED_SANDSTONE) || ground.getBlock().getDescriptionId().contains("terracotta")) {
			return RED_SAND;
		}
		boolean cold = biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f;
		if (ground.is(Blocks.STONE) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.ANDESITE) || ground.is(Blocks.DIORITE)
				|| ground.is(Blocks.GRANITE) || ground.is(Blocks.CALCITE) || ground.is(Blocks.TUFF) || ground.is(Blocks.DEEPSLATE)) {
			return roll < 0.45 ? COBBLE : roll < 0.75 ? SLATE : BRICK;
		}
		if (biome.is(BiomeTags.IS_SAVANNA)) {
			return roll < 0.7 ? EARTH : DIRT;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return roll < 0.4 ? BOARDS : roll < 0.7 ? COBBLE : DIRT;
		}
		if (cold) {
			return roll < 0.35 ? BOARDS : roll < 0.65 ? DIRT : roll < 0.85 ? SLATE : COBBLE;
		}
		boolean forest = biome.is(BiomeTags.IS_FOREST);
		return roll < 0.38 ? DIRT : roll < 0.55 ? EARTH : roll < 0.75 ? COBBLE : roll < 0.88 ? forest ? BOARDS : BRICK : BRICK;
	}

	/** One block of road surface. The roll is 0 to 1. */
	BlockState surface(boolean edges, int index, double roll) {
		if (this == BOARDS && !edges && Math.floorMod(index, 5) < 2 && roll < 0.85) {
			return Blocks.SPRUCE_PLANKS.defaultBlockState();
		}
		return (edges ? edge : middle)[Math.min(99, (int) (roll * 100))];
	}
}
