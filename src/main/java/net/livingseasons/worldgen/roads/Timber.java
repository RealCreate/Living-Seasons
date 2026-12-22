package net.livingseasons.worldgen.roads;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/** A kind of wood for bridges, fences and lamp posts. */
enum Timber {
	OAK(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_SLAB),
	BIRCH(Blocks.BIRCH_PLANKS, Blocks.BIRCH_LOG, Blocks.BIRCH_FENCE, Blocks.BIRCH_SLAB),
	DARK_OAK(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_SLAB),
	JUNGLE(Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_LOG, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_SLAB),
	SPRUCE(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_SLAB),
	ACACIA(Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.ACACIA_FENCE, Blocks.ACACIA_SLAB);

	final BlockState planks;
	final BlockState log;
	final Block fence;
	final BlockState slab;
	/** A slab in the upper half of its block. */
	final BlockState topSlab;

	Timber(Block planks, Block log, Block fence, Block slab) {
		this.planks = planks.defaultBlockState();
		this.log = log.defaultBlockState();
		this.fence = fence;
		this.slab = slab.defaultBlockState();
		this.topSlab = this.slab.setValue(SlabBlock.TYPE, SlabType.TOP);
	}

	/** Wood that suits the biome. The roll, 0 to 1, picks between the kinds that do. */
	static Timber in(Holder<Biome> biome, double roll) {
		if (biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS)) {
			return ACACIA;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return JUNGLE;
		}
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f) {
			return roll < 0.65 ? SPRUCE : DARK_OAK;
		}
		return roll < 0.4 ? OAK : roll < 0.65 ? DARK_OAK : roll < 0.85 ? SPRUCE : BIRCH;
	}

	BlockState beam(Direction.Axis axis) {
		return log.setValue(RotatedPillarBlock.AXIS, axis);
	}
}
