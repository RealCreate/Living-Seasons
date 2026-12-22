package net.livingseasons.worldgen.roads;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws one column of a bridge at a time. The deck is {@link #DECK} blocks wide on each side of the centre line, then come
 * the rails up to {@link #RAIL}, and buttresses, eaves and climbing plants outside that.
 */
final class BridgeBuilder {
	static final double DECK = 2.0;
	static final double RAIL = 3.35;
	/** Anything that rises above the rail stands outside this, clear of the space that is kept free of branches. */
	static final double OUTER = 2.5;
	/** Wooden bridges at least this long get lanterns along the rail. */
	private static final int LONG = 30;
	private static final int ROPE_TOWER = 8;

	private static final BlockState LANTERN = Blocks.LANTERN.defaultBlockState();
	private static final BlockState HANGING_LANTERN = LANTERN.setValue(LanternBlock.HANGING, true);
	private static final BlockState FLOWERS = Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
	private static final BlockState GREENERY = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

	private final RoadBuilder at;
	private final RoadNetwork network;
	private final long seed;

	// The column being drawn.
	private Road road;
	private int i;
	private int along;
	private int length;
	private int x;
	private int y;
	private int z;
	private int ground;
	private double distance;
	private double side;
	private boolean rail;
	private boolean outer;
	/** Blocks past the last support, and to the nearest one. */
	private double past;
	private double span;
	private double fromSupport;
	private Timber wood;
	private Masonry stone;

	BridgeBuilder(RoadBuilder at, RoadNetwork network, long seed) {
		this.at = at;
		this.network = network;
		this.seed = seed;
	}

	void column(Road road, int index, double distance, double side, int x, int z, int ground) {
		this.road = road;
		this.i = index;
		this.distance = distance;
		this.side = side;
		this.x = x;
		this.y = road.y[index];
		this.z = z;
		this.ground = ground;
		along = index - road.bridgeStart[index];
		length = road.bridgeLength[index];
		rail = distance > DECK;
		outer = distance > OUTER;
		BridgeDesign design = BridgeDesign.values()[road.look[index]];
		// Supports stand at even distances, with one at each end.
		int spans = design.spacing == 0 ? 1 : Math.max(1, Math.round((float) length / design.spacing));
		span = (double) length / spans;
		past = (along + 0.5) % span;
		fromSupport = Math.min(past, span - past);
		Holder<Biome> biome = network.bridgeBiome(road, index);
		wood = Timber.in(biome, roll(32));
		stone = Masonry.in(biome, roll(33));

		if (distance > RAIL) {
			outside(design);
			return;
		}
		if (design == BridgeDesign.ROPE) {
			rope();
			return;
		}
		at.clear(x, y + 1, z, y + (design == BridgeDesign.COVERED ? 6 : 4));
		switch (design) {
			case STONE, GRAND -> stoneArches(design == BridgeDesign.GRAND, spans);
			case COLUMNS -> {
				columns();
				deck();
				if (rail && length >= 5) {
					parapet(length / design.spacing);
				}
			}
			case AQUEDUCT -> aqueduct();
			default -> timber(design);
		}
	}

	private double roll(int salt) {
		return BridgeDesign.roll(seed, road, i, salt);
	}

	private double hash(int a, int b, int salt) {
		return RoadBuilder.hash(seed, a, b, salt);
	}

	// ---------------------------------------------------------------- outside the rail

	private void outside(BridgeDesign design) {
		double beyond = distance - RAIL;
		if (design == BridgeDesign.COVERED && beyond < 0.9) {
			at.hang(x, y + 4, z, wood.slab);
			return;
		}
		if (!design.isStone() || beyond > 2.6) {
			return;
		}
		// Buttresses: each pier steps outwards towards its foot.
		int top = y - 3 - (int) (beyond * 2.2);
		if (fromSupport < 1 && (design == BridgeDesign.STONE || design == BridgeDesign.GRAND) && y - ground > 5) {
			pillar(top, ground);
		}
		if (beyond < 0.95 && stone.canOvergrow() && roll(35) < 0.6) {
			int cluster = along / 3;
			int which = side > 0 ? 1 : 2;
			if (hash(road.bridgeStart[i] + cluster, which, 36) < 0.22) {
				int bottom = y - 1 - (int) (hash(x, z, 37) * 5);
				BlockState leaves = hash(cluster, which, 38) < 0.4 ? FLOWERS : GREENERY;
				for (int py = y + 1; py >= bottom; py--) {
					at.hang(x, py, z, leaves);
				}
			}
		}
	}

	// ---------------------------------------------------------------- stone

	private void stoneArches(boolean towers, int spans) {
		if (fromSupport < 1.5) {
			pillar(y - 1, ground);
		} else {
			// Thin in the middle of the arch, thick where it meets the pier.
			double centre = 1 - (fromSupport - 1.5) / Math.max(1, span / 2 - 1.5);
			int depth = centre < 0.45 ? 1 : centre < 0.7 ? 2 : centre < 0.88 ? 3 : 5;
			pillar(y - 1, Math.max(ground, y - 1 - depth));
			footing();
		}
		deck();
		if (!rail) {
			return;
		}
		if (towers) {
			// Lantern towers on the piers, with a railing that hangs from tower to tower.
			if (outer && fromSupport < 1) {
				for (int py = y + 1; py <= y + 6; py++) {
					at.set(x, py, z, block(py));
				}
				at.set(x, y + 7, z, past < 1 ? LANTERN : stone.slab);
				return;
			}
			int top = hanging(past);
			int lowest = Math.min(top, Math.min(hanging(past - 1), hanging(past + 1)) + 1);
			for (int up = 1; up <= top; up++) {
				if (up == 1 || up >= lowest || along % 3 == 0) {
					at.connected(x, y + up, z, stone.wall);
				}
			}
			return;
		}
		parapet(spans);
	}

	/** The side wall: a plain one, a solid one, or battlements. */
	private void parapet(int spans) {
		boolean lamp = outer && fromSupport < 0.6 && spans > 1;
		double kind = roll(34);
		if (kind < 0.35) {
			at.connected(x, y + 1, z, stone.wall);
		} else {
			at.set(x, y + 1, z, block(y + 1));
			if (outer && !lamp && (kind < 0.65 ? fromSupport < 1.6 : along % 4 < 2)) {
				at.set(x, y + 2, z, stone.slab);
			}
		}
		if (lamp) {
			at.set(x, y + 2, z, LANTERN);
		}
	}

	/** Separate columns side by side, with a wider head and foot. */
	private void columns() {
		if (fromSupport < 1.6) {
			at.set(x, y - 1, z, block(y - 1));
			if (fromSupport < 1 && (distance > 2.1 || distance < 0.9)) {
				pillar(y - 2, ground);
			} else if (y - ground > 4) {
				pillar(ground + 1, ground);
			}
		}
	}

	/** Height of the hanging railing between two towers. */
	private int hanging(double where) {
		double t = 2 * Math.clamp(where / span, 0, 1) - 1;
		return 2 + (int) Math.round(3.4 * t * t);
	}

	private void aqueduct() {
		if (fromSupport < 1.5) {
			pillar(y - 1, ground);
		} else {
			at.set(x, y - 1, z, block(y - 1));
			// The arch itself, with open corners between it and the deck.
			int here = archDepth(fromSupport);
			int steeper = archDepth(fromSupport - 1);
			for (int depth = here; depth <= Math.max(here + 1, steeper); depth++) {
				if (y - depth > ground) {
					at.set(x, y - depth, z, block(y - depth));
				}
			}
			footing();
		}
		deck();
		if (rail) {
			at.set(x, y + 1, z, block(y + 1));
			if (outer && fromSupport < 0.6) {
				at.set(x, y + 2, z, LANTERN);
			} else if (outer && along % 4 < 2) {
				at.connected(x, y + 2, z, stone.wall);
			}
		}
	}

	/** How far below the deck the round arch runs at a distance from the middle of a pier. */
	private int archDepth(double fromPier) {
		double half = span / 2 - 1.5;
		double u = 1 - Math.clamp((fromPier - 1.5) / half, 0, 1);
		double rise = Math.min(half, Math.max(1, y - Math.max(ground, network.seaLevel() - 2) - 3)) * (1 - Math.sqrt(1 - u * u));
		return 2 + (int) Math.round(rise);
	}

	private void deck() {
		at.set(x, y, z, block(y));
		if (!rail && road.step[i]) {
			at.set(x, y + 1, z, stone.slab);
		}
	}

	private BlockState block(int py) {
		return stone.block(hash(x * 31 + py, z, 24));
	}

	/** Stonework from a height down to the ground. */
	private void pillar(int top, int bottom) {
		for (int py = top; py > bottom; py--) {
			at.set(x, py, z, block(py));
		}
	}

	/** The wider foot of a tall stone pillar. */
	private void footing() {
		if (fromSupport < 2.5 && y - ground > 6) {
			pillar(ground + 2, ground);
		}
	}

	// ---------------------------------------------------------------- wood

	private void timber(BridgeDesign design) {
		boolean end = along == 0 || along == length - 1;
		boolean alongX = runsAlongX();
		BlockState lengthwise = wood.beam(alongX ? Direction.Axis.X : Direction.Axis.Z);
		BlockState across = wood.beam(alongX ? Direction.Axis.Z : Direction.Axis.X);

		at.set(x, y, z, rail ? lengthwise : wood.planks);
		double fromPost = fromSupport;
		if (design == BridgeDesign.PILLARS) {
			if (roll(39) < 0.5) {
				columns();
			} else if (fromSupport < 1.5) {
				pillar(y - 1, ground);
			} else {
				footing();
			}
			fromPost = fromSupport - 0.5;
		} else if (fromSupport < 1) {
			at.hang(x, y - 1, z, across);
			if (outer) {
				post(y - 1);
			} else if (past < 1) {
				// Tall posts are tied together, but not where a boat could hit its head.
				for (int py = y - 7; py > Math.max(ground, network.seaLevel() + 3); py -= 6) {
					at.hang(x, py, z, across);
				}
			}
		}
		// Braces lean from each support out to the deck.
		if (outer && fromPost >= 1 && fromPost < 3) {
			at.hang(x, fromPost < 2 ? y - 2 : y - 1, z, lengthwise);
		}

		if (design == BridgeDesign.COVERED) {
			roof();
		}
		if (!rail) {
			if (road.step[i]) {
				at.set(x, y + 1, z, wood.slab);
			}
			return;
		}
		if (length < 5) {
			return;
		}
		if (design == BridgeDesign.COVERED && outer && fromSupport < 1) {
			at.set(x, y + 1, z, Blocks.STONE_BRICKS.defaultBlockState());
			at.set(x, y + 2, z, wood.log);
			at.set(x, y + 3, z, wood.log);
			return;
		}
		if (design == BridgeDesign.FLOWERS && outer && !end) {
			int spot = along % 9;
			if (spot >= 2 && spot <= 4) {
				at.set(x, y + 1, z, FLOWERS);
				if (spot == 3 && at.get(x, y - 1, z).isAir()) {
					at.set(x, y - 1, z, Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true));
				}
				return;
			}
			if (spot == 6) {
				at.connected(x, y + 1, z, wood.fence);
				at.set(x, y + 2, z, LANTERN);
				return;
			}
		}
		at.connected(x, y + 1, z, wood.fence);
		boolean lamp = end || length >= LONG && past < 1 && along > 4 && along < length - 5;
		if (lamp && outer && design != BridgeDesign.COVERED) {
			at.set(x, y + 2, z, LANTERN);
		}
	}

	private void roof() {
		if (outer) {
			at.set(x, y + 4, z, wood.slab);
		} else {
			at.set(x, y + 4, z, wood.planks);
			if (distance < 1.3) {
				at.set(x, y + 5, z, wood.slab);
			}
			if (distance < 0.75 && past < 1 && along > 1) {
				at.set(x, y + 3, z, HANGING_LANTERN);
			}
		}
	}

	private boolean runsAlongX() {
		int before = Math.max(0, i - 1);
		int after = Math.min(road.length - 1, i + 1);
		return Math.abs(road.x[after] - road.x[before]) > Math.abs(road.z[after] - road.z[before]);
	}

	private void post(int top) {
		for (int py = top; py > ground && py > y - 60; py--) {
			at.set(x, py, z, wood.log);
		}
	}

	// ---------------------------------------------------------------- rope

	private void rope() {
		int first = road.y[i - along];
		int last = road.y[i - along + length - 1];
		boolean tower = along < 2 || along >= length - 2;
		double t = (along + 0.5) / length;
		// The deck hangs half a block at a time, so nobody has to jump.
		int halves = ropeDeck(first, last, t);
		int deck = Math.floorDiv(halves - 1, 2);
		at.clear(x, Math.min(deck, y) + 1, z, y + 5);
		BlockState across = wood.beam(runsAlongX() ? Direction.Axis.Z : Direction.Axis.X);

		if (tower) {
			at.set(x, deck, z, halves % 2 == 0 ? wood.planks : wood.slab);
			if (halves % 2 != 0) {
				at.set(x, deck - 1, z, wood.planks);
			}
			if (outer) {
				post(y);
				for (int py = y + 1; py <= y + ROPE_TOWER + 1; py++) {
					at.set(x, py, z, wood.log);
				}
				if (along == 0 || along == length - 1) {
					at.set(x, y + ROPE_TOWER + 2, z, LANTERN);
				}
			} else {
				at.set(x, y + 5, z, across);
				at.set(x, y + ROPE_TOWER, z, across);
				if (distance < 0.75 && (along == 0 || along == length - 1)) {
					at.set(x, y + 4, z, HANGING_LANTERN);
				}
			}
			return;
		}
		at.set(x, deck, z, halves % 2 == 0 ? wood.topSlab : wood.slab);
		if (!rail) {
			return;
		}
		int cable = cable(first, last, along);
		int lowest = Math.min(cable, Math.min(cable(first, last, along - 1), cable(first, last, along + 1)) + 1);
		for (int py = deck + 1; py <= cable; py++) {
			if (py == deck + 1 || py >= lowest || along % 3 == 0) {
				at.connected(x, py, z, wood.fence);
			}
		}
	}

	/** Height of the top of the hanging deck, in half blocks. */
	private int ropeDeck(int first, int last, double t) {
		double sag = Math.min(3, length * 0.045);
		return (int) Math.round(2 * (first + 1 + (last - first) * t - sag * 4 * t * (1 - t)));
	}

	private int cable(int first, int last, int where) {
		double t = Math.clamp((where + 0.5) / length, 0, 1);
		double sag = Math.min(3, length * 0.045);
		double low = 2 * t - 1;
		return (int) Math.round(first + (last - first) * t + 2 - sag * 4 * t * (1 - t) + (ROPE_TOWER - 2) * low * low);
	}

	/** Ropes that hold a tower from behind, sloping down beside the road. */
	void stays(Road road, int index, double distance, int x, int z) {
		if (distance <= OUTER || distance > RAIL) {
			return;
		}
		for (int k = 1; k < ROPE_TOWER; k++) {
			for (int end = index - k; end <= index + k; end += 2 * k) {
				if (end >= 0 && end < road.length && road.kind[end] == Road.BRIDGE) {
					if (road.look[end] == BridgeDesign.ROPE.ordinal()) {
						Timber wood = Timber.in(network.bridgeBiome(road, end), BridgeDesign.roll(seed, road, end, 32));
						at.hang(x, road.y[end] + ROPE_TOWER - k, z, wood.log);
					}
					return;
				}
			}
		}
	}
}
