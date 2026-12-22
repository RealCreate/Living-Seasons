package net.livingseasons.worldgen.roads;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The stone that a bridge is built of: a body of several stones that look good together, a rougher foot, and a smooth trim.
 * The body is a list from dark to light, so patches of it blend into each other like worn masonry.
 */
enum Masonry {
	STONE(mix(Blocks.TUFF, 7, Blocks.TUFF_BRICKS, 13, Blocks.COBBLESTONE, 15, Blocks.STONE_BRICKS, 27, Blocks.CRACKED_STONE_BRICKS, 8, Blocks.STONE, 6, Blocks.ANDESITE, 14, Blocks.POLISHED_ANDESITE, 10),
		mix(Blocks.TUFF, 25, Blocks.MOSSY_COBBLESTONE, 35, Blocks.COBBLESTONE, 25, Blocks.MOSSY_STONE_BRICKS, 15),
		Blocks.POLISHED_ANDESITE, Blocks.POLISHED_ANDESITE_STAIRS, Blocks.CHISELED_STONE_BRICKS,
		new Block[] {Blocks.STONE_BRICK_STAIRS, Blocks.COBBLESTONE_STAIRS, Blocks.ANDESITE_STAIRS}, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_WALL),
	TUFF(mix(Blocks.COBBLED_DEEPSLATE, 6, Blocks.TUFF, 20, Blocks.TUFF_BRICKS, 36, Blocks.POLISHED_TUFF, 14, Blocks.ANDESITE, 12, Blocks.STONE_BRICKS, 12),
		mix(Blocks.COBBLED_DEEPSLATE, 35, Blocks.TUFF, 40, Blocks.MOSSY_COBBLESTONE, 25),
		Blocks.POLISHED_TUFF, Blocks.POLISHED_TUFF_STAIRS, Blocks.CHISELED_TUFF_BRICKS,
		new Block[] {Blocks.TUFF_BRICK_STAIRS, Blocks.TUFF_STAIRS, Blocks.TUFF_BRICK_STAIRS}, Blocks.TUFF_BRICK_SLAB, Blocks.TUFF_BRICK_WALL),
	MOSSY(mix(Blocks.TUFF, 8, Blocks.MOSSY_COBBLESTONE, 20, Blocks.MOSSY_STONE_BRICKS, 22, Blocks.COBBLESTONE, 18, Blocks.STONE_BRICKS, 20, Blocks.ANDESITE, 12),
		mix(Blocks.MOSS_BLOCK, 12, Blocks.MOSSY_COBBLESTONE, 50, Blocks.MOSSY_STONE_BRICKS, 23, Blocks.TUFF, 15),
		Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.CHISELED_STONE_BRICKS,
		new Block[] {Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.COBBLESTONE_STAIRS, Blocks.MOSSY_STONE_BRICK_STAIRS}, Blocks.COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE_WALL),
	SLATE(mix(Blocks.DEEPSLATE_TILES, 14, Blocks.DEEPSLATE_BRICKS, 32, Blocks.CRACKED_DEEPSLATE_BRICKS, 8, Blocks.COBBLED_DEEPSLATE, 20, Blocks.TUFF_BRICKS, 16, Blocks.TUFF, 10),
		mix(Blocks.DEEPSLATE_TILES, 20, Blocks.COBBLED_DEEPSLATE, 60, Blocks.TUFF, 20),
		Blocks.POLISHED_TUFF, Blocks.POLISHED_TUFF_STAIRS, Blocks.CHISELED_DEEPSLATE,
		new Block[] {Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.COBBLED_DEEPSLATE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS}, Blocks.DEEPSLATE_BRICK_SLAB, Blocks.DEEPSLATE_BRICK_WALL),
	/** Mud bricks with grey tuff and a few fired bricks, for warm, dry places. */
	MUD(mix(Blocks.BRICKS, 7, Blocks.PACKED_MUD, 24, Blocks.MUD_BRICKS, 51, Blocks.TUFF_BRICKS, 10, Blocks.TUFF, 8),
		mix(Blocks.TUFF, 35, Blocks.PACKED_MUD, 35, Blocks.COBBLESTONE, 30),
		Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS, Blocks.CHISELED_TUFF_BRICKS,
		new Block[] {Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_STAIRS, Blocks.TUFF_BRICK_STAIRS}, Blocks.MUD_BRICK_SLAB, Blocks.MUD_BRICK_WALL);

	final BlockState trim;
	final Block trimStairs;
	/** Carved blocks, used sparingly. */
	final BlockState accent;
	final Block slab;
	final Block wall;
	private final Block[] stairs;
	private final BlockState[] body;
	private final BlockState[] foot;

	Masonry(BlockState[] body, BlockState[] foot, Block trim, Block trimStairs, Block accent, Block[] stairs, Block slab, Block wall) {
		this.body = body;
		this.foot = foot;
		this.trim = trim.defaultBlockState();
		this.trimStairs = trimStairs;
		this.accent = accent.defaultBlockState();
		this.stairs = stairs;
		this.slab = slab;
		this.wall = wall;
	}

	/** A list of 100 blocks, from pairs of block and share. */
	static BlockState[] mix(Object... parts) {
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

	BlockState body(double roll) {
		return body[Math.clamp((int) (roll * 100), 0, 99)];
	}

	BlockState foot(double roll) {
		return foot[Math.clamp((int) (roll * 100), 0, 99)];
	}

	Block stairs(double roll) {
		return roll < 0.6 ? stairs[0] : roll < 0.82 ? stairs[1] : stairs[2];
	}

	/** A stone of another colour that goes with this one. */
	Masonry partner() {
		return switch (this) {
			case STONE, MOSSY, MUD -> TUFF;
			case TUFF, SLATE -> STONE;
		};
	}

	/** A stone that stands out against this one. */
	Masonry contrast() {
		return switch (this) {
			case STONE, MOSSY -> SLATE;
			case TUFF -> STONE;
			case SLATE -> TUFF;
			case MUD -> STONE;
		};
	}

	/** Stone that suits the biome. The roll, 0 to 1, picks between the kinds that do. */
	static Masonry in(Holder<Biome> biome, double roll) {
		float temperature = biome.value().getBaseTemperature();
		if (biome.is(BiomeTags.IS_BADLANDS) || temperature >= 1.5f && !biome.is(BiomeTags.IS_SAVANNA)) {
			return roll < 0.5 ? MUD : roll < 0.8 ? TUFF : STONE;
		}
		if (biome.is(BiomeTags.IS_SAVANNA)) {
			return roll < 0.3 ? MUD : roll < 0.7 ? STONE : TUFF;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return roll < 0.7 ? MOSSY : TUFF;
		}
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || temperature < 0.3f) {
			return roll < 0.35 ? SLATE : roll < 0.7 ? STONE : TUFF;
		}
		return roll < 0.4 ? STONE : roll < 0.7 ? TUFF : roll < 0.92 ? MOSSY : SLATE;
	}
}
