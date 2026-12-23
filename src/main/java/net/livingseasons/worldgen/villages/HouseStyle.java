package net.livingseasons.worldgen.villages;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** What the houses of a landscape are built of. The shape of a house and its materials are chosen apart from each other. */
record HouseStyle(Mix foot, Mix lower, Mix upper, Block post, Block beam, Pitch pitch, Mix roof, Block[] roofStairs, Block[] roofSlabs, Block verge, Block vergeStairs, Block vergeSlab,
		Mix chimney, Block chimneyWall, Block planks, Block plankStairs, Block plankSlab, Block fence, Block trapdoor, Block door, Block glass, Block lintel,
		Block bed, Block carpet, Block[] pots, boolean timbered) {
	enum Pitch {
		SHALLOW, NORMAL, STEEP
	}

	/** Blocks from dark to light with their shares, so that a wall runs from one into the next. */
	static final class Mix {
		private final Block[] blocks;
		private final double[] upTo;

		private Mix(Object... parts) {
			blocks = new Block[parts.length / 2];
			upTo = new double[blocks.length];
			double sum = 0;
			for (int i = 0; i < blocks.length; i++) {
				blocks[i] = (Block) parts[2 * i];
				sum += (Integer) parts[2 * i + 1];
				upTo[i] = sum;
			}
			for (int i = 0; i < blocks.length; i++) {
				upTo[i] /= sum;
			}
		}

		BlockState at(double roll) {
			for (int i = 0; i < blocks.length; i++) {
				if (roll < upTo[i]) {
					return blocks[i].defaultBlockState();
				}
			}
			return blocks[blocks.length - 1].defaultBlockState();
		}
	}

	private static Mix mix(Object... parts) {
		return new Mix(parts);
	}

	private static Block[] of(Block... blocks) {
		return blocks;
	}

	/** Cold mountains: thick grey stone under steep slate. */
	static final HouseStyle SLATE = new HouseStyle(
		mix(Blocks.COBBLED_DEEPSLATE, 45, Blocks.TUFF, 30, Blocks.COBBLESTONE, 25),
		mix(Blocks.COBBLED_DEEPSLATE, 8, Blocks.TUFF, 14, Blocks.COBBLESTONE, 20, Blocks.STONE_BRICKS, 24, Blocks.ANDESITE, 22, Blocks.STONE, 12),
		mix(Blocks.TUFF, 10, Blocks.STONE_BRICKS, 30, Blocks.ANDESITE, 30, Blocks.STONE, 20, Blocks.POLISHED_ANDESITE, 10),
		Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_LOG, Pitch.STEEP,
		mix(Blocks.DEEPSLATE_TILES, 60, Blocks.DEEPSLATE_BRICKS, 40), of(Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_BRICK_STAIRS),
		of(Blocks.DEEPSLATE_TILE_SLAB, Blocks.DEEPSLATE_BRICK_SLAB), Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB,
		mix(Blocks.COBBLED_DEEPSLATE, 30, Blocks.TUFF_BRICKS, 40, Blocks.COBBLESTONE, 30), Blocks.TUFF_BRICK_WALL,
		Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_TRAPDOOR, Blocks.SPRUCE_DOOR, Blocks.GLASS_PANE, Blocks.POLISHED_ANDESITE_STAIRS,
		Blocks.BED.pick(DyeColor.LIGHT_BLUE), Blocks.CARPET.pick(DyeColor.LIGHT_BLUE), of(Blocks.POTTED_FERN, Blocks.POTTED_SPRUCE_SAPLING, Blocks.POTTED_BLUE_ORCHID), false);

	/** Mild forests and plains: brick below, plaster between dark beams above, red tiles. */
	static final HouseStyle BRICK = new HouseStyle(
		mix(Blocks.TUFF, 15, Blocks.COBBLESTONE, 45, Blocks.STONE_BRICKS, 25, Blocks.ANDESITE, 15),
		mix(Blocks.GRANITE, 12, Blocks.BRICKS, 72, Blocks.TERRACOTTA, 8, Blocks.POLISHED_GRANITE, 8),
		mix(Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), 8, Blocks.CALCITE, 92),
		Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Pitch.STEEP,
		mix(Blocks.BRICKS, 65, Blocks.GRANITE, 35), of(Blocks.BRICK_STAIRS, Blocks.BRICK_STAIRS, Blocks.GRANITE_STAIRS),
		of(Blocks.BRICK_SLAB, Blocks.GRANITE_SLAB), Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_SLAB,
		mix(Blocks.COBBLESTONE, 30, Blocks.STONE_BRICKS, 45, Blocks.ANDESITE, 25), Blocks.STONE_BRICK_WALL,
		Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_TRAPDOOR, Blocks.DARK_OAK_DOOR, Blocks.GLASS_PANE, Blocks.STONE_BRICK_STAIRS,
		Blocks.BED.pick(DyeColor.RED), Blocks.CARPET.pick(DyeColor.RED), of(Blocks.POTTED_POPPY, Blocks.POTTED_OXEYE_DAISY, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_FERN), true);

	/** Warm coasts and lavender fields: white walls, bright doors and low tiled roofs. */
	static final HouseStyle PLASTER = new HouseStyle(
		mix(Blocks.TUFF, 20, Blocks.ANDESITE, 40, Blocks.DIORITE, 40),
		mix(Blocks.DIORITE, 8, Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), 10, Blocks.CALCITE, 82),
		mix(Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE), 10, Blocks.CALCITE, 90),
		Blocks.POLISHED_DIORITE, Blocks.STRIPPED_OAK_LOG, Pitch.SHALLOW,
		mix(Blocks.BRICKS, 60, Blocks.GRANITE, 40), of(Blocks.BRICK_STAIRS, Blocks.GRANITE_STAIRS, Blocks.BRICK_STAIRS),
		of(Blocks.BRICK_SLAB, Blocks.GRANITE_SLAB), Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB,
		mix(Blocks.CALCITE, 100), Blocks.DIORITE_WALL,
		Blocks.OAK_PLANKS, Blocks.OAK_STAIRS, Blocks.OAK_SLAB, Blocks.OAK_FENCE, Blocks.WARPED_TRAPDOOR, Blocks.WARPED_DOOR, Blocks.GLASS_PANE, Blocks.DIORITE_STAIRS,
		Blocks.BED.pick(DyeColor.CYAN), Blocks.CARPET.pick(DyeColor.CYAN), of(Blocks.POTTED_ALLIUM, Blocks.POTTED_AZALEA, Blocks.POTTED_PINK_TULIP), false);

	/** Hot and dry: thick mud walls with flat roofs to sit on. */
	static final HouseStyle MUD = new HouseStyle(
		mix(Blocks.MUD_BRICKS, 70, Blocks.TUFF_BRICKS, 10, Blocks.BRICKS, 20),
		mix(Blocks.MUD_BRICKS, 35, Blocks.PACKED_MUD, 65),
		mix(Blocks.PACKED_MUD, 85, Blocks.MUD_BRICKS, 15),
		Blocks.MUD_BRICKS, Blocks.STRIPPED_JUNGLE_LOG, Pitch.NORMAL,
		mix(Blocks.MUD_BRICKS, 70, Blocks.PACKED_MUD, 30), of(Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_STAIRS),
		of(Blocks.MUD_BRICK_SLAB, Blocks.MUD_BRICK_SLAB), Blocks.MUD_BRICKS, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_SLAB,
		mix(Blocks.PACKED_MUD, 50, Blocks.MUD_BRICKS, 50), Blocks.MUD_BRICK_WALL,
		Blocks.ACACIA_PLANKS, Blocks.ACACIA_STAIRS, Blocks.ACACIA_SLAB, Blocks.ACACIA_FENCE, Blocks.WARPED_TRAPDOOR, Blocks.WARPED_DOOR, Blocks.GLASS_PANE, Blocks.MUD_BRICK_STAIRS,
		Blocks.BED.pick(DyeColor.ORANGE), Blocks.CARPET.pick(DyeColor.ORANGE), of(Blocks.POTTED_CACTUS, Blocks.POTTED_DEAD_BUSH, Blocks.POTTED_ACACIA_SAPLING), false);

	private HouseStyle with(Mix lower, Mix upper, Mix roof, Block[] roofStairs, Block[] roofSlabs, boolean timbered) {
		return new HouseStyle(foot, lower, upper, post, beam, pitch, roof, roofStairs, roofSlabs, verge, vergeStairs, vergeSlab, chimney, chimneyWall, planks, plankStairs, plankSlab,
			fence, trapdoor, door, glass, lintel, bed, carpet, pots, timbered);
	}

	/** Neighbours do not build the same house twice: walls and roofs of a village differ, but all from its own few materials. */
	HouseStyle variant(double roll) {
		if (this == BRICK) {
			return roll < 0.35 ? with(lower, upper, SLATE.roof, SLATE.roofStairs, SLATE.roofSlabs, true)
				: roll < 0.7 ? with(SLATE.lower, upper, roof, roofStairs, roofSlabs, true) : with(upper, upper, roof, roofStairs, roofSlabs, true);
		}
		if (this == SLATE) {
			return roll < 0.4 ? this : roll < 0.7 ? with(lower, BRICK.upper, roof, roofStairs, roofSlabs, true)
				: with(lower, mix(Blocks.SPRUCE_PLANKS, 100), roof, roofStairs, roofSlabs, false);
		}
		return this;
	}
}
