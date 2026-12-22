package net.livingseasons.worldgen.roads;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The stone that a bridge is built of. Worn: mostly one block, with a few others mixed in. */
enum Masonry {
	BRICK(Blocks.STONE_BRICK_WALL, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICKS, Blocks.ANDESITE, Blocks.CRACKED_STONE_BRICKS, Blocks.COBBLESTONE),
	MOSSY(Blocks.MOSSY_STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE),
	SLATE(Blocks.DEEPSLATE_BRICK_WALL, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.DEEPSLATE_BRICKS, Blocks.COBBLED_DEEPSLATE, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.TUFF),
	SAND(Blocks.SANDSTONE_WALL, Blocks.SMOOTH_SANDSTONE_SLAB, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.SANDSTONE),
	RED_SAND(Blocks.RED_SANDSTONE_WALL, Blocks.SMOOTH_RED_SANDSTONE_SLAB, Blocks.SMOOTH_RED_SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE, Blocks.RED_SANDSTONE);

	final Block wall;
	final BlockState slab;
	private final BlockState main;
	private final BlockState second;
	private final BlockState third;
	private final BlockState fourth;

	Masonry(Block wall, Block slab, Block main, Block second, Block third, Block fourth) {
		this.wall = wall;
		this.slab = slab.defaultBlockState();
		this.main = main.defaultBlockState();
		this.second = second.defaultBlockState();
		this.third = third.defaultBlockState();
		this.fourth = fourth.defaultBlockState();
	}

	BlockState block(double roll) {
		return roll < 0.62 ? main : roll < 0.80 ? second : roll < 0.92 ? third : fourth;
	}

	boolean canOvergrow() {
		return this == BRICK || this == MOSSY;
	}

	static Masonry in(Holder<Biome> biome, double roll) {
		if (biome.is(BiomeTags.IS_BADLANDS)) {
			return RED_SAND;
		}
		float temperature = biome.value().getBaseTemperature();
		if (temperature >= 1.5f && !biome.is(BiomeTags.IS_SAVANNA)) {
			return SAND;
		}
		if (biome.is(BiomeTags.IS_SAVANNA)) {
			return roll < 0.5 ? SAND : BRICK;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return MOSSY;
		}
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || temperature < 0.3f) {
			return roll < 0.45 ? SLATE : BRICK;
		}
		return roll < 0.5 ? MOSSY : BRICK;
	}
}
