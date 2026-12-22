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
	OAK(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_TRAPDOOR),
	BIRCH(Blocks.BIRCH_PLANKS, Blocks.BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG, Blocks.BIRCH_FENCE, Blocks.BIRCH_FENCE_GATE, Blocks.BIRCH_SLAB, Blocks.BIRCH_STAIRS, Blocks.BIRCH_TRAPDOOR),
	DARK_OAK(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_FENCE_GATE, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_TRAPDOOR),
	JUNGLE(Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_FENCE_GATE, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_TRAPDOOR),
	SPRUCE(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_FENCE_GATE, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_TRAPDOOR),
	ACACIA(Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_FENCE, Blocks.ACACIA_FENCE_GATE, Blocks.ACACIA_SLAB, Blocks.ACACIA_STAIRS, Blocks.ACACIA_TRAPDOOR);

	final BlockState planks;
	final BlockState log;
	final BlockState stripped;
	final Block fence;
	final Block gate;
	final BlockState slab;
	/** A slab in the upper half of its block. */
	final BlockState topSlab;
	final Block stairs;
	final Block trapdoor;

	Timber(Block planks, Block log, Block stripped, Block fence, Block gate, Block slab, Block stairs, Block trapdoor) {
		this.planks = planks.defaultBlockState();
		this.log = log.defaultBlockState();
		this.stripped = stripped.defaultBlockState();
		this.fence = fence;
		this.gate = gate;
		this.slab = slab.defaultBlockState();
		this.topSlab = this.slab.setValue(SlabBlock.TYPE, SlabType.TOP);
		this.stairs = stairs;
		this.trapdoor = trapdoor;
	}

	/** Wood that suits the biome. The roll, 0 to 1, picks between the kinds that do. */
	static Timber in(Holder<Biome> biome, double roll) {
		if (biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS)) {
			return roll < 0.3 ? ACACIA : roll < 0.7 ? OAK : DARK_OAK;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return JUNGLE;
		}
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f) {
			return roll < 0.65 ? SPRUCE : DARK_OAK;
		}
		return roll < 0.4 ? OAK : roll < 0.65 ? DARK_OAK : roll < 0.85 ? SPRUCE : BIRCH;
	}

	/** A darker or lighter wood that goes with this one, for frames against decks. */
	Timber partner() {
		return switch (this) {
			case OAK, JUNGLE -> SPRUCE;
			case BIRCH, ACACIA -> DARK_OAK;
			case DARK_OAK, SPRUCE -> OAK;
		};
	}

	BlockState beam(Direction.Axis axis) {
		return log.setValue(RotatedPillarBlock.AXIS, axis);
	}

	BlockState strippedBeam(Direction.Axis axis) {
		return stripped.setValue(RotatedPillarBlock.AXIS, axis);
	}
}
