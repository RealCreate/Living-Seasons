package net.livingseasons.worldgen.roads;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;

/**
 * A mine that takes a road straight through a mountain. It runs exactly along x or z, so its frames, rails and
 * gates are drawn once in a {@link Blueprint}. The digging depends on what each chunk holds: rock is cut and partly walled
 * up, water is kept out, and where the mine breaks into a cave the road goes on over boards, on posts or on chains.
 *
 * <p>Positions are given like in a blueprint: a along the mine, c across it, y up.
 */
final class Mine {
	/** Blocks from one frame to the next. */
	private static final int SPAN = 7;
	private static final int FIRST = 3;
	/** The rails lie on this side, so the middle and the other side stay free to walk. */
	private static final int TRACK = 1;
	/** How far the posts of a frame go down into a cave, and its chains up. */
	private static final int REACH = 48;

	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	private static final BlockState[] FLOOR = Masonry.mix(Blocks.COBBLESTONE, 26, Blocks.STONE, 18, Blocks.ANDESITE, 24, Blocks.TUFF, 12, Blocks.COARSE_DIRT, 12, Blocks.PACKED_MUD, 8);
	private static final Block[] ORES = {Blocks.COAL_ORE, Blocks.COAL_ORE, Blocks.COPPER_ORE, Blocks.COPPER_ORE, Blocks.IRON_ORE};

	/** Half the width that is always free, not counting the frames. */
	private final int free;
	private final int wall;
	private final int outside;
	/** How much higher it is than the first, narrower mines. */
	private final int taller;
	private final Road road;
	private final int start;
	private final int length;
	private final Blueprint b;
	private final MineDesign design;
	private final Masonry stone;
	private final Timber wood;
	private final Timber frame;
	private final BlockState leaves;
	private final boolean back;
	private final Direction.Axis along;
	private final Direction.Axis across;

	Mine(Road road, int start, RoadNetwork network) {
		this.road = road;
		free = road.half;
		wall = free + 1;
		outside = wall + 1;
		taller = road.wide() ? 2 : 0;
		this.start = start;
		length = road.mineLength[start];
		int end = start + length - 1;
		int x1 = (int) Math.floor(road.x[start]);
		int z1 = (int) Math.floor(road.z[start]);
		int x2 = (int) Math.floor(road.x[end]);
		int z2 = (int) Math.floor(road.z[end]);
		back = x2 < x1 || z2 < z1;
		int[] top = new int[length];
		int[] floor = new int[length];
		for (int a = 0; a < length; a++) {
			top[a] = 2 * (road.y[at(a)] + 1);
			floor[a] = road.y[at(a)];
		}
		b = new Blueprint(free, Math.min(x1, x2), Math.min(z1, z2), x1 != x2, top, floor, network.seaLevel() - 1, network.seed());
		along = b.ahead.getAxis();
		across = b.right.getAxis();
		design = MineDesign.values()[road.look[start] - 1];
		Holder<Biome> biome = network.biome(road, start);
		Masonry local = Masonry.in(biome, roll(33));
		stone = design == MineDesign.DEEP ? roll(33) < 0.6 ? Masonry.SLATE : Masonry.TUFF : design == MineDesign.LUSH ? roll(33) < 0.5 ? Masonry.TUFF : Masonry.MOSSY : local;
		wood = Timber.in(biome, roll(32), network.everyWood());
		frame = wood.partner();
		leaves = Blueprint.leaves(biome.is(BiomeTags.IS_JUNGLE) ? Blocks.JUNGLE_LEAVES : roll(34) < 0.5 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
		for (int a = FIRST; a < length - 2; a += SPAN) {
			frame(a);
			if (a + SPAN < length - 2) {
				things(a + SPAN / 2);
			}
		}
		track();
		for (int e = -1; e <= 1; e += 2) {
			if (length >= 12 || e < 0) {
				gate(e);
			}
		}
		b.finish();
	}

	private double roll(int salt) {
		return RoadBuilder.hash(b.seed(), (int) Math.floor(road.x[start]), (int) Math.floor(road.z[start]), salt);
	}

	/** The point of the road at a position along the mine. */
	private int at(int a) {
		return back ? start + length - 1 - a : start + a;
	}

	private int base(int a) {
		return b.base(a);
	}

	private boolean isFrame(int a) {
		return a >= FIRST && a < length - 2 && (a - FIRST) % SPAN == 0;
	}

	private MineDesign.Frame kind(int a) {
		return b.hash(a / 45, 0, 0, 62) < 0.6 ? design.first : design.second;
	}

	private BlockState masonry(int a, int c, int y) {
		return stone.body(b.patches(a, c, y));
	}

	/** Whether the wall has a niche here, one block deep. */
	private boolean niche(int a, int side) {
		return b.hash((a - FIRST + SPAN) / SPAN, side, 0, 63) < 0.72 || b.patches(a, side * 9, 0) > 0.55;
	}

	// ---------------------------------------------------------------- drawing one chunk

	void draw(RoadBuilder at, int chunkX, int chunkZ) {
		for (int a = 0; a < length; a++) {
			for (int c = -outside; c <= outside; c++) {
				if (b.x(a, c) >> 4 == chunkX && b.z(a, c) >> 4 == chunkZ) {
					dig(at, a, c);
				}
			}
		}
		b.stamp(at, chunkX, chunkZ);
		for (int a = FIRST + SPAN / 2; a < length; a += SPAN) {
			for (int c = -wall; c <= wall; c += 2 * wall) {
				if (cart(a, c) && b.x(a, c) >> 4 == chunkX && b.z(a, c) >> 4 == chunkZ) {
					at.cart(b.x(a, c), base(a) + 1, b.z(a, c), along == Direction.Axis.X, b.hash(a, c, 0, 78) < 0.3);
				}
			}
		}
	}

	/** Takes out what later grew into the passage, such as dripstone or a geode of the chunk next door. */
	void clear(RoadBuilder at, int fromX, int fromZ, int toX, int toZ) {
		for (int a = 0; a < length; a++) {
			for (int c = -free; c <= free; c++) {
				int x = b.x(a, c);
				int z = b.z(a, c);
				if (x < fromX || x > toX || z < fromZ || z > toZ) {
					continue;
				}
				for (int y = base(a) + 1; y <= base(a) + 4 + taller; y++) {
					BlockState now = at.get(x, y, z);
					if (now.isSolidRender() && y <= base(a) + 3 + taller || now.is(Blocks.POINTED_DRIPSTONE)) {
						at.set(x, y, z, AIR);
					}
				}
				// Dripstone and sculk also turn the floor and its slabs into more of the same.
				boolean step = road.step[at(a)] && !(c == TRACK && rails(a));
				if (at.get(x, base(a), z).is(Blocks.DRIPSTONE_BLOCK) || step && at.get(x, base(a), z).is(Blocks.SCULK)) {
					at.set(x, base(a), z, step ? stone.trim : FLOOR[(int) (b.patches(a, c, 4) * 99)]);
				}
				BlockState above = at.get(x, base(a) + 1, z);
				if (step && (above.isAir() || above.is(Blocks.SCULK_VEIN) || above.is(Blocks.WATER))) {
					at.set(x, base(a) + 1, z, stone.slab.defaultBlockState());
				}
			}
		}
	}

	/** Whether wood at a position would be in the way of people in the mine. */
	boolean cuts(int x, int y, int z) {
		// The mine starts at the lowest x or z and runs up from there.
		int a = along == Direction.Axis.X ? x - b.x(0, 0) : z - b.z(0, 0);
		int c = along == Direction.Axis.X ? z - b.z(0, 0) : x - b.x(0, 0);
		return a >= 0 && a < length && Math.abs(c) <= free && y > base(a) && y <= base(a) + 4 + taller;
	}

	private void dig(RoadBuilder at, int a, int c) {
		int x = b.x(a, c);
		int z = b.z(a, c);
		int y = base(a);
		int off = Math.abs(c);
		int side = Integer.signum(c);
		boolean hollow = !at.get(x, y, z).isSolid() && !at.get(x, y - 1, z).isSolid();
		boolean cave = at.get(x, y + 1, z).isAir() && at.get(x, y + 2, z).isAir();
		boolean post = off == wall && isFrame(a);
		boolean open = off <= free || off == wall && niche(a, side);
		int roof = taller + (off < free ? 5 : off == free ? b.patches(a, c, 90) > 0.4 ? 5 : 4 : b.patches(a, c, 91) > 0.5 ? 4 : 3);
		if (post && hollow) {
			hold(at, a, c);
		}
		if (open) {
			for (int h = 1; h <= roof; h++) {
				at.set(x, y + h, z, AIR);
			}
		}
		// Walls and ceiling: keeps water, lava and sand out, and walls up part of the rock.
		for (int h = open ? roof + 1 : 0; h <= 6 + taller; h++) {
			BlockState now = at.get(x, y + h, z);
			boolean leaks = !now.getFluidState().isEmpty() || open && h == roof + 1 && now.getBlock() instanceof FallingBlock;
			if (leaks) {
				at.set(x, y + h, z, masonry(a, c, y + h));
			} else if (now.isSolidRender()) {
				if (h > 0 && b.hash(a, c, y + h, 64) < 0.028) {
					at.set(x, y + h, z, ORES[(int) (b.hash(a, c, y + h, 65) * ORES.length)].defaultBlockState());
				} else if (b.patches(a + 57, c, y + h) < design.lining) {
					at.set(x, y + h, z, masonry(a, c, y + h));
				}
			}
		}
		if (off > wall) {
			return;
		}
		if (hollow) {
			// Boards over the cave, with a railing where one could fall.
			at.set(x, y, z, b.hash(a / 2, 0, 0, 66) < 0.25 || off == wall ? frame.planks : wood.planks);
			if (off == wall && cave && !post) {
				at.connected(x, y + 1, z, frame.fence);
			}
		} else if (open) {
			at.set(x, y, z, c == TRACK && rails(a) && a % 2 == 0 ? wood.planks : b.patches(a + 23, c, 3) < 0.4 ? masonry(a, c, y) : FLOOR[(int) (b.patches(a, c, 4) * 99)]);
		}
		if (off <= free && road.step[at(a)] && !(c == TRACK && rails(a))) {
			at.set(x, y, z, hollow ? wood.planks : stone.trim);
			at.set(x, y + 1, z, hollow ? wood.slab : stone.slab.defaultBlockState());
			return;
		}
		if (!open || !at.get(x, y + roof + 1, z).isSolidRender()) {
			return;
		}
		grow(at, a, c, x, y, z, roof, hollow);
	}

	/** Leaves, glow berries, moss and cobwebs, under solid rock only. */
	private void grow(RoadBuilder at, int a, int c, int x, int y, int z, int roof, boolean hollow) {
		int off = Math.abs(c);
		double green = b.patches(a + 91, c, 7);
		if (off >= free && green < design.green) {
			if (off == wall || green < design.green * 0.5) {
				at.set(x, y + roof, z, leaves);
				if (off == wall && b.hash(a, c, 0, 67) < 0.5) {
					at.set(x, y + roof - 1, z, leaves);
				}
			} else if (b.hash(a, c, 0, 68) < 0.55) {
				at.set(x, y + roof, z, Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true));
			}
			if (off == free && !hollow && b.hash(a, c, 0, 69) < 0.5) {
				at.set(x, y + 1, z, Blocks.MOSS_CARPET.defaultBlockState());
			}
		} else if (off == free && b.hash(a, c, 0, 70) < 0.02) {
			at.set(x, y + roof, z, Blocks.COBWEB.defaultBlockState());
		}
	}

	/** Carries a frame through a cave: on posts down to the floor, or on chains from the ceiling where the floor is too deep. */
	private void hold(RoadBuilder at, int a, int c) {
		int x = b.x(a, c);
		int z = b.z(a, c);
		int y = base(a);
		int bottom = y - 1;
		while (bottom > y - REACH && !at.get(x, bottom, z).isSolid()) {
			bottom--;
		}
		if (at.get(x, bottom, z).isSolid()) {
			boolean timber = kind(a) == MineDesign.Frame.TIMBER || kind(a) == MineDesign.Frame.POSTS;
			for (int h = y - 1; h > bottom; h--) {
				// Not in water, and never in lava.
				boolean wet = !at.get(x, h, z).getFluidState().isEmpty();
				at.set(x, h, z, wet || !timber || h <= bottom + 2 ? stone.foot(b.patches(a, c, h)) : frame.log);
			}
			return;
		}
		int top = y + 6 + taller;
		while (top < y + REACH && !at.get(x, top, z).isSolid()) {
			top++;
		}
		if (at.get(x, top, z).isSolid()) {
			for (int h = y + 6 + taller; h < top; h++) {
				at.set(x, h, z, Blocks.IRON_CHAIN.defaultBlockState());
			}
		}
	}

	// ---------------------------------------------------------------- the plan

	private void frame(int a) {
		int y = base(a);
		// Height of the beam overhead, and of the corners right below it.
		int beam = 5 + taller;
		int corner = beam - 1;
		MineDesign.Frame kind = kind(a);
		for (int s = -1; s <= 1; s += 2) {
			int c = s * wall;
			switch (kind) {
				case TIMBER -> {
					for (int h = 1; h <= corner; h++) {
						b.put(a, c, y + h, h == 2 ? wood.stripped : wood.log);
					}
					for (int h = 1; h <= 3; h += 2) {
						b.put(a, c - s, y + h, Blueprint.shutter(frame.trapdoor, b.side(-s)));
					}
					for (int d = -1; d <= 1; d += 2) {
						b.put(a + d, c, y + 1, Blueprint.stairs(frame.stairs, b.along(-d)));
						b.put(a + d, c, y + corner, Blueprint.under(frame.stairs, b.along(-d)));
					}
					b.put(a, c - s, y + corner, Blueprint.under(frame.stairs, b.side(s)));
				}
				case POSTS -> {
					for (int d = 0; d <= 1; d++) {
						b.put(a + d, c, y + 1, frame.log);
						for (int h = 2; h < corner - 1; h++) {
							b.put(a + d, c, y + h, frame.log);
						}
						b.put(a + d, c, y + corner - 1, d == 0 ? frame.planks : Blueprint.stairs(frame.stairs, b.along(-1)));
						b.put(a + d, c - s, y + 2, Blueprint.shutter(wood.trapdoor, b.side(-s)));
					}
					b.put(a, c, y + corner, frame.beam(across));
					b.put(a, c - s, y + corner, Blueprint.under(frame.stairs, b.side(s)));
				}
				case PILLARS -> {
					b.put(a, c, y + 1, stone.trim);
					for (int h = 2; h < corner; h++) {
						b.put(a, c, y + h, masonry(a, c, y + h));
					}
					b.put(a, c, y + corner, stone.accent);
					if (!road.wide()) {
						// Carts would bump into it.
						b.put(a, c - s, y + 1, Blueprint.stairs(stone.stairs(b.hash(a, c, y, 54)), b.side(s)));
					}
					b.put(a, c - s, y + corner, Blueprint.under(stone.trimStairs, b.side(s)));
					for (int d = -1; d <= 1; d += 2) {
						b.put(a + d, c, y + beam, frame.strippedBeam(along));
						b.put(a + d, c, y + corner, Blueprint.shutter(frame.trapdoor, b.along(d)));
					}
				}
				case VAULT -> {
					for (int h = 1; h < corner; h++) {
						b.put(a, c, y + h, h == 1 ? stone.trim : masonry(a, c, y + h));
					}
					b.put(a, c, y + corner, stone.trim);
					b.put(a, c - s, y + corner, Blueprint.under(stone.stairs(b.hash(a, c, y, 54)), b.side(s)));
				}
			}
		}
		for (int c = -wall; c <= wall; c++) {
			b.put(a, c, y + beam, switch (kind) {
				case TIMBER -> frame.strippedBeam(across);
				case POSTS -> Math.abs(c) == wall ? frame.planks : frame.topSlab;
				case PILLARS -> frame.beam(across);
				case VAULT -> c == 0 ? stone.accent : masonry(a, c, y + beam);
			});
		}
		b.put(a, 0, y + corner, Blueprint.lantern(true));
	}

	/** Barrels, logs and rocks in the niches between two frames. */
	private void things(int a) {
		int y = base(a);
		for (int s = -1; s <= 1; s += 2) {
			int c = s * wall;
			if (!room(a, c)) {
				continue;
			}
			if (cart(a, c)) {
				b.put(a, c, y + 1, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, along == Direction.Axis.X ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH));
				continue;
			}
			double roll = b.hash(a, c, 0, 72);
			if (roll < 0.16) {
				b.put(a, c, y + 1, Blocks.BARREL.defaultBlockState());
				b.put(a + 1, c, y + 1, Blocks.BARREL.defaultBlockState());
				b.put(a, c, y + 2, roll < 0.08 ? Blueprint.lantern(false) : Blocks.BARREL.defaultBlockState());
			} else if (roll < 0.3) {
				b.put(a, c, y + 1, masonry(a, c, y + 1));
				b.put(a + 1, c, y + 1, Blueprint.stairs(stone.stairs(roll * 3), b.along(-1)));
				b.put(a, c, y + 2, stone.slab.defaultBlockState());
			} else if (roll < 0.42) {
				b.put(a, c, y + 1, wood.beam(along));
				b.put(a + 1, c, y + 1, wood.beam(along));
				b.put(a, c, y + 2, wood.beam(along));
			} else if (roll < 0.5) {
				b.put(a, c, y + 1, roll < 0.46 ? Blocks.CRAFTING_TABLE.defaultBlockState() : Blocks.CAULDRON.defaultBlockState());
				b.put(a + 1, c, y + 1, wood.planks);
				b.put(a + 1, c, y + 2, Blueprint.lantern(false));
			}
		}
	}

	/** Whether the niches in the middle between two frames have room for something. */
	private boolean room(int a, int c) {
		int side = Integer.signum(c);
		return a + SPAN - SPAN / 2 < length - 2 && niche(a, side) && niche(a + 1, side) && base(a + 1) == base(a) && !(side == TRACK && b.hash(a, c, 0, 71) < 0.4);
	}

	/** Whether a mine cart was left in the niche. */
	private boolean cart(int a, int c) {
		double roll = b.hash(a, c, 0, 72);
		return roll >= 0.5 && roll < 0.62 && room(a, c);
	}

	/** Whether rails lie here. Some stretches were taken up again. */
	private boolean rails(int a) {
		return b.hash(Math.floorDiv(a, 26), 0, 0, 73) < 0.7 && b.hash(a, 0, 0, 74) > 0.04;
	}

	private void track() {
		boolean x = along == Direction.Axis.X;
		for (int a = 0; a < length; a++) {
			if (!rails(a)) {
				continue;
			}
			int y = base(a);
			RailShape shape = x ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
			if (a + 1 < length && base(a + 1) > y) {
				shape = x ? RailShape.ASCENDING_EAST : RailShape.ASCENDING_SOUTH;
			} else if (a > 0 && base(a - 1) > y) {
				shape = x ? RailShape.ASCENDING_WEST : RailShape.ASCENDING_NORTH;
			}
			b.put(a, TRACK, y + 1, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, shape));
		}
	}

	// ---------------------------------------------------------------- the entrances

	/** The entrance at one end: a heavy gate, with a gabled porch in front of some, and leaves over others. */
	private void gate(int e) {
		int a = e < 0 ? 0 : length - 1;
		int y = base(a);
		// Height of the opening, and what is left out of it by the corbels.
		int lintel = 6 + taller;
		double roll = b.hash(a, 0, 0, 75);
		boolean green = design == MineDesign.LUSH || design == MineDesign.VAULT && roll < 0.5;
		boolean porch = design != MineDesign.LUSH && roll > (design == MineDesign.VAULT ? 0.7 : 0.45);
		boolean pillars = design == MineDesign.VAULT || design == MineDesign.LUSH || design == MineDesign.DEEP && roll < 0.5;
		int far = outside;
		for (int s = -1; s <= 1; s += 2) {
			int c = s * far;
			for (int h = 0; h <= lintel + 1; h++) {
				b.put(a, c, y + h, pillars ? h == lintel - 1 ? stone.accent : h == 0 || h == lintel + 1 ? stone.trim : masonry(a, c, y + h) : h == 3 || h == 4 ? wood.stripped : frame.log);
			}
			b.put(a, c, y + lintel + 2, pillars ? stone.slab.defaultBlockState() : frame.log);
			// In front of the pillar: a foot, a wrapping, and the end of a beam.
			b.leg(a + e, c, y, h -> stone.foot(b.patches(a + e, c, h)));
			b.put(a + e, c, y + 1, Blueprint.stairs(pillars ? stone.stairs(roll) : frame.stairs, b.along(-e)));
			b.put(a + e, c, y + lintel - 1, Blueprint.under(pillars ? stone.trimStairs : frame.stairs, b.along(-e)));
			b.put(a + e, c, y + lintel, wood.beam(along));
			if (!pillars) {
				b.put(a + e, c, y + 3, Blueprint.shutter(frame.trapdoor, b.along(e)));
			}
			// Corbels narrow the opening upwards.
			for (int h = 1; h < lintel; h++) {
				b.put(a, s * wall, y + h, h < lintel - 2 ? masonry(a, s * wall, y + h) : h == lintel - 2 ? frame.planks : wood.planks);
			}
			b.put(a, s * free, y + lintel - 1, Blueprint.under(wood.stairs, b.side(s)));
			b.put(a, s * wall + s * 2, y + lintel, frame.beam(across));
			// The rock beside the gate is walled up.
			for (int h = 0; h < lintel; h++) {
				b.put(a - e, s * (far + 1), y + h, masonry(a, c + s, y + h));
				b.put(a - e, c, y + h, masonry(a, c + s, y + h));
			}
		}
		for (int c = -wall; c <= wall; c++) {
			b.put(a, c, y + lintel, wood.strippedBeam(across));
			if (!porch) {
				b.put(a, c, y + lintel + 1, c % 3 == 0 && !pillars ? frame.planks : frame.fence.defaultBlockState());
				b.put(a, c, y + lintel + 2, Math.abs(c) == wall ? Blueprint.stairs(frame.stairs, b.side(Integer.signum(c))) : frame.slab);
			}
		}
		b.put(a, -1, y + lintel - 1, Blueprint.lantern(true));
		b.put(a, 1, y + lintel - 1, Blueprint.lantern(true));
		if (porch) {
			porch(a, e, y);
		}
		if (green) {
			for (int c = -far - 1; c <= far + 1; c++) {
				double thick = b.patches(a + c * 2, 3, y);
				int low = lintel + (Math.abs(c) >= wall ? -1 : 1);
				for (int h = low; h <= lintel + 3; h++) {
					if (thick < 0.62 - (h - low) * 0.12) {
						b.hang(a + e, c, y + h, leaves);
					}
				}
				if (Math.abs(c) <= free && c % 2 == 0) {
					b.hang(a, c, y + lintel - 1, Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true));
				}
			}
		}
		// Rocks from the digging on one side, supplies on the other.
		int s = roll * 10 % 1 < 0.5 ? 1 : -1;
		for (int d = 2; d <= 5; d++) {
			for (int c = outside + 2; c <= outside + 4; c++) {
				double here = b.hash(a + e * d, c * s, 0, 76);
				int high = d == 3 && c == outside + 3 ? 3 : (d == 3 || d == 4) && c <= outside + 3 ? here < 0.6 ? 2 : 1 : here < 0.4 ? 1 : 0;
				if (high > 0) {
					int row = a + e * d;
					int lane = c * s;
					b.foot(row, lane, high, y + 6, h -> stone.foot(b.patches(row, lane, h)));
				}
			}
		}
		b.foot(a + e * 3, -s * (outside + 2), 1, y + 5, h -> Blocks.BARREL.defaultBlockState());
		b.foot(a + e * 4, -s * (outside + 2), roll < 0.6 ? 2 : 1, y + 5, h -> Blocks.BARREL.defaultBlockState());
		b.foot(a + e * 3, -s * (outside + 3), 1, y + 5, h -> wood.beam(along));
		b.foot(a + e * 4, -s * (outside + 3), 1, y + 5, h -> wood.beam(along));
	}

	/** A gabled roof on posts in front of the gate. */
	private void porch(int a, int e, int y) {
		int out = a + e * 4;
		int eaves = 5 + taller;
		for (int s = -1; s <= 1; s += 2) {
			int c = s * outside;
			for (int h = 1; h < eaves; h++) {
				b.put(out, c, y + h, h == 1 ? stone.trim : frame.log);
			}
			b.leg(out, c, y, h -> stone.foot(b.patches(out, c, h)));
			b.put(out - e, c, y + eaves - 1, Blueprint.under(frame.stairs, b.along(e)));
			b.put(out, c - s, y + eaves - 1, Blueprint.under(frame.stairs, b.side(s)));
			for (int d = 1; d <= 4; d++) {
				b.put(a + e * d, c, y + eaves, wood.beam(along));
			}
		}
		for (int d = 0; d <= 5; d++) {
			int row = a + e * d;
			for (int s = -1; s <= 1; s += 2) {
				// Steps up to the ridge, partly mended with stone.
				for (int k = 0; k <= outside; k++) {
					int c = s * (outside + 1 - k);
					boolean mended = b.patches(row, s * 3, k * 2 + 40) < 0.38;
					b.put(row, c, y + eaves + k, Blueprint.stairs(mended ? stone.stairs(b.hash(row, c, k, 77)) : d == 5 ? frame.stairs : wood.stairs, b.side(-s)));
					if (k > 0 && (d == 5 || d == 0)) {
						b.put(row, c, y + eaves - 1 + k, Blueprint.under(frame.stairs, b.side(s)));
					}
				}
			}
			b.put(row, 0, y + eaves + outside, wood.planks);
			b.put(row, 0, y + eaves + outside + 1, d == 5 ? frame.planks : frame.slab);
		}
		for (int c = -wall; c <= wall; c++) {
			b.put(out, c, y + eaves, frame.strippedBeam(across));
		}
		// The gable: a post up to the ridge between boards.
		for (int up = 1; up <= wall; up++) {
			for (int c = up - wall; c <= wall - up; c++) {
				b.put(out, c, y + eaves + up, c == 0 ? frame.log : Blueprint.shutter(wood.trapdoor, b.along(e)));
			}
		}
		b.put(out, -free, y + eaves - 1, Blueprint.lantern(true));
		b.put(out, free, y + eaves - 1, Blueprint.lantern(true));
	}
}
