package net.livingseasons.runes;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.material.MapColor;

/** What a runestone is hewn from. */
public enum RuneRock {
	STONE("stone", MapColor.STONE, BlockSoundSets.STONE),
	MOSSY("mossy", MapColor.STONE, BlockSoundSets.STONE),
	FROSTED("frosted", MapColor.ICE, BlockSoundSets.STONE),
	SANDSTONE("sandstone", MapColor.SAND, BlockSoundSets.STONE),
	RED_SANDSTONE("red_sandstone", MapColor.COLOR_ORANGE, BlockSoundSets.STONE),
	DEEPSLATE("deepslate", MapColor.DEEPSLATE, BlockSoundSets.DEEPSLATE),
	BLACKSTONE("blackstone", MapColor.COLOR_BLACK, BlockSoundSets.STONE),
	BASALT("basalt", MapColor.COLOR_BLACK, BlockSoundSets.BASALT),
	CRIMSON("crimson", MapColor.NETHER, BlockSoundSets.NETHER_BRICKS),
	WARPED("warped", MapColor.WARPED_STEM, BlockSoundSets.NETHER_BRICKS),
	END_STONE("end_stone", MapColor.SAND, BlockSoundSets.STONE),
	PURPUR("purpur", MapColor.COLOR_MAGENTA, BlockSoundSets.STONE);

	public final String id;
	final MapColor color;
	final ResourceKey<BlockSoundSet> sound;

	RuneRock(String id, MapColor color, ResourceKey<BlockSoundSet> sound) {
		this.id = id;
		this.color = color;
		this.sound = sound;
	}

	/** What people carve a stone from in a biome of the Overworld. */
	public static RuneRock of(Holder<Biome> biome, double roll) {
		String path = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		if (path.contains("volcanic")) {
			return BASALT;
		}
		return switch (LandSketch.kind(biome)) {
			case LandSketch.DESERT, LandSketch.BEACH -> SANDSTONE;
			case LandSketch.BADLANDS -> RED_SANDSTONE;
			case LandSketch.SNOW -> FROSTED;
			case LandSketch.JUNGLE, LandSketch.SWAMP -> MOSSY;
			case LandSketch.MOUNTAIN -> biome.value().getBaseTemperature() < 0.15f ? FROSTED : roll < 0.4 ? DEEPSLATE : STONE;
			case LandSketch.CONIFER -> biome.value().getBaseTemperature() < 0.15f ? FROSTED : roll < 0.5 ? MOSSY : STONE;
			case LandSketch.FOREST -> roll < 0.5 ? MOSSY : STONE;
			default -> STONE;
		};
	}

	/** What the ground around an old stone is paved with. */
	public Block floor() {
		return switch (this) {
			case MOSSY -> Blocks.MOSSY_STONE_BRICKS;
			case SANDSTONE -> Blocks.CUT_SANDSTONE;
			case RED_SANDSTONE -> Blocks.CUT_RED_SANDSTONE;
			case DEEPSLATE -> Blocks.DEEPSLATE_TILES;
			case BLACKSTONE -> Blocks.POLISHED_BLACKSTONE_BRICKS;
			case BASALT -> Blocks.SMOOTH_BASALT;
			case CRIMSON -> Blocks.RED_NETHER_BRICKS;
			case WARPED -> Blocks.NETHER_BRICKS;
			case END_STONE -> Blocks.END_STONE_BRICKS;
			case PURPUR -> Blocks.PURPUR_BLOCK;
			default -> Blocks.STONE_BRICKS;
		};
	}

	/** The paving where many feet and winters have been at it. */
	public Block wornFloor() {
		return switch (this) {
			case STONE, FROSTED -> Blocks.CRACKED_STONE_BRICKS;
			case MOSSY -> Blocks.MOSSY_COBBLESTONE;
			case SANDSTONE -> Blocks.SMOOTH_SANDSTONE;
			case RED_SANDSTONE -> Blocks.SMOOTH_RED_SANDSTONE;
			case DEEPSLATE -> Blocks.CRACKED_DEEPSLATE_TILES;
			case BLACKSTONE -> Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS;
			default -> floor();
		};
	}

	/** The block and item id of a stone of this rock. */
	public String name(RuneKind kind) {
		return this == STONE ? kind.id : id + "_" + kind.id;
	}
}
