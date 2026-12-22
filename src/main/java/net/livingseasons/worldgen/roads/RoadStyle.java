package net.livingseasons.worldgen.roads;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What a road is made of, picked from the ground it crosses so that it matches the villages there. */
enum RoadStyle {
	DIRT(Blocks.DIRT, Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB),
	STONE(Blocks.COBBLESTONE, Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB),
	SAND(Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_SLAB),
	RED_SAND(Blocks.RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE, Blocks.SMOOTH_RED_SANDSTONE_SLAB);

	/** Goes under the road where the ground is too low. */
	final BlockState fill;
	/** Goes under a slab, where a dirt path would turn back into dirt. */
	final BlockState solid;
	final BlockState slab;

	RoadStyle(Block fill, Block solid, Block slab) {
		this.fill = fill.defaultBlockState();
		this.solid = solid.defaultBlockState();
		this.slab = slab.defaultBlockState();
	}

	static RoadStyle on(BlockState ground) {
		if (ground.is(Blocks.SAND) || ground.is(Blocks.SANDSTONE)) {
			return SAND;
		}
		if (ground.is(Blocks.RED_SAND) || ground.is(Blocks.RED_SANDSTONE) || ground.getBlock().getDescriptionId().contains("terracotta")) {
			return RED_SAND;
		}
		if (ground.is(Blocks.STONE) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.ANDESITE) || ground.is(Blocks.DIORITE)
				|| ground.is(Blocks.GRANITE) || ground.is(Blocks.CALCITE) || ground.is(Blocks.TUFF) || ground.is(Blocks.DEEPSLATE)) {
			return STONE;
		}
		return DIRT;
	}

	/** One block of worn road surface. The roll is 0 to 1. */
	BlockState surface(double roll) {
		return switch (this) {
			case DIRT -> (roll < 0.88 ? Blocks.DIRT_PATH : roll < 0.95 ? Blocks.GRAVEL : roll < 0.98 ? Blocks.PACKED_MUD : Blocks.COBBLESTONE).defaultBlockState();
			case STONE -> (roll < 0.50 ? Blocks.GRAVEL : roll < 0.78 ? Blocks.COBBLESTONE : roll < 0.90 ? Blocks.ANDESITE : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
			case SAND -> (roll < 0.70 ? Blocks.SMOOTH_SANDSTONE : roll < 0.88 ? Blocks.SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState();
			case RED_SAND -> (roll < 0.70 ? Blocks.SMOOTH_RED_SANDSTONE : roll < 0.88 ? Blocks.RED_SANDSTONE : Blocks.CUT_RED_SANDSTONE).defaultBlockState();
		};
	}
}
