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
		Masonry.mix(Blocks.DIRT_PATH, 80, Blocks.COARSE_DIRT, 14, Blocks.ROOTED_DIRT, 6),
		Masonry.mix(Blocks.COARSE_DIRT, 45, Blocks.ROOTED_DIRT, 25, Blocks.DIRT_PATH, 30)),
	/** Coarse earth and mud. */
	EARTH(Blocks.DIRT, Blocks.PACKED_MUD, Blocks.MUD_BRICK_SLAB,
		Masonry.mix(Blocks.COARSE_DIRT, 52, Blocks.PACKED_MUD, 30, Blocks.ROOTED_DIRT, 18),
		Masonry.mix(Blocks.COARSE_DIRT, 50, Blocks.DIRT_PATH, 35, Blocks.GRAVEL, 15)),
	/** Cobbles with moss between them. */
	COBBLE(Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB,
		Masonry.mix(Blocks.COBBLESTONE, 45, Blocks.ANDESITE, 23, Blocks.GRAVEL, 16, Blocks.MOSSY_COBBLESTONE, 16),
		Masonry.mix(Blocks.MOSSY_COBBLESTONE, 42, Blocks.COBBLESTONE, 33, Blocks.GRAVEL, 25)),
	SLATE(Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.COBBLED_DEEPSLATE_SLAB,
		Masonry.mix(Blocks.COBBLED_DEEPSLATE, 52, Blocks.DEEPSLATE_TILES, 28, Blocks.TUFF, 20),
		Masonry.mix(Blocks.TUFF, 40, Blocks.COBBLED_DEEPSLATE, 32, Blocks.MOSSY_COBBLESTONE, 28)),
	/** An old paved road. */
	BRICK(Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.STONE_BRICK_SLAB,
		Masonry.mix(Blocks.STONE_BRICKS, 48, Blocks.CRACKED_STONE_BRICKS, 20, Blocks.ANDESITE, 22, Blocks.STONE, 10),
		Masonry.mix(Blocks.ANDESITE, 35, Blocks.MOSSY_STONE_BRICKS, 30, Blocks.COBBLESTONE, 35)),
	/** Wooden boards laid across a mossy forest path. */
	BOARDS(Blocks.DIRT, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB,
		Masonry.mix(Blocks.DIRT_PATH, 48, Blocks.MOSSY_COBBLESTONE, 27, Blocks.COBBLESTONE, 25),
		Masonry.mix(Blocks.MOSS_BLOCK, 40, Blocks.MOSSY_COBBLESTONE, 30, Blocks.COARSE_DIRT, 30)),
	/** Trodden earth with birch boards, brown enough to stand out from the sand around it. */
	SAND(Blocks.SANDSTONE, Blocks.BIRCH_PLANKS, Blocks.BIRCH_SLAB,
		Masonry.mix(Blocks.DIRT_PATH, 40, Blocks.PACKED_MUD, 30, Blocks.COARSE_DIRT, 12, Blocks.BIRCH_PLANKS, 18),
		Masonry.mix(Blocks.PACKED_MUD, 32, Blocks.BIRCH_PLANKS, 26, Blocks.COARSE_DIRT, 24, Blocks.DIRT_PATH, 18)),
	RED_SAND(Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE_SLAB,
		Masonry.mix(Blocks.PACKED_MUD, 38, Blocks.DIRT_PATH, 26, Blocks.BIRCH_PLANKS, 18, Blocks.CUT_RED_SANDSTONE, 18),
		Masonry.mix(Blocks.PACKED_MUD, 34, Blocks.CUT_RED_SANDSTONE, 24, Blocks.BIRCH_PLANKS, 22, Blocks.TERRACOTTA, 20));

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

	/** One block of road surface. The roll is 0 to 1; the boards are the wood of the style that has them. */
	BlockState surface(boolean edges, int index, double roll, Timber boards) {
		if (this == BOARDS && !edges && Math.floorMod(index, 5) < 2 && roll < 0.85) {
			return boards.planks;
		}
		return (edges ? edge : middle)[Math.min(99, (int) (roll * 100))];
	}
}
