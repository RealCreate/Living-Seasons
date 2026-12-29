package net.livingseasons.runes;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The three sizes of stone and what they are good for. The box sizes match tools/runestones/build_runestones.py,
 * only cut off at the edge of the block.
 */
public enum RuneKind {
	/** The common stone: travels to every stone you have woken in its dimension. */
	RUNESTONE("runestone", 2, 1f, Integer.MAX_VALUE, false,
		new int[][]{{16, 0, 3}, {14, 3, 4}, {12, 4, 9}, {10, 9, 10}, {8, 10, 19}, {10, 19, 20}, {12, 20, 25}, {14, 25, 27}, {12, 27, 32}}),
	/** The big stone of towns: half the price, and the only way to stones in other dimensions. */
	GREAT("great_runestone", 3, 0.5f, Integer.MAX_VALUE, true,
		new int[][]{{16, 0, 7}, {14, 7, 12}, {12, 12, 33}, {14, 33, 38}, {16, 38, 48}}),
	/** The small shrine by the road: half the price, but only to stones nearby. */
	WAYSHRINE("wayshrine", 2, 0.5f, 1500, false,
		new int[][]{{12, 0, 2}, {10, 2, 4}, {6, 4, 10}, {10, 10, 12}, {8, 12, 18}, {12, 18, 20}, {8, 20, 22}, {4, 22, 26}});

	/** What a rune tablet asks compared to a runestone. */
	public static final float TABLET_PRICE = 1.5f;
	/** What travel with the book asks compared to a runestone. It needs no stone and no tablet, so stones stay the better way. */
	public static final float BOOK_PRICE = 2f;
	/** To a place without a stone. */
	public static final float WAYPOINT_PRICE = 3f;

	public final String id;
	/** In blocks. */
	public final int height;
	public final float price;
	/** How far it travels, in blocks. */
	public final int range;
	/** Whether it travels to other dimensions. */
	public final boolean crosses;
	private final VoxelShape[] shapes;

	RuneKind(String id, int height, float price, int range, boolean crosses, int[][] boxes) {
		this.id = id;
		this.height = height;
		this.price = price;
		this.range = range;
		this.crosses = crosses;
		this.shapes = new VoxelShape[height];
		for (int part = 0; part < height; part++) {
			VoxelShape shape = Shapes.empty();
			for (int[] box : boxes) {
				int from = Math.max(0, box[1] - part * 16);
				int to = Math.min(16, box[2] - part * 16);
				if (from < to) {
					double side = 8 - box[0] / 2.0;
					shape = Shapes.or(shape, Block.box(side, from, side, 16 - side, to, 16 - side));
				}
			}
			shapes[part] = shape;
		}
	}

	public VoxelShape shape(int part) {
		return part < height ? shapes[part] : Shapes.empty();
	}
}
