package net.livingseasons.runes;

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

	/** The block and item id of a stone of this rock. */
	public String name(RuneKind kind) {
		return this == STONE ? kind.id : id + "_" + kind.id;
	}
}
