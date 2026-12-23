package net.livingseasons.worldgen.nether;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.jspecify.annotations.Nullable;

import java.util.SplittableRandom;

import static net.livingseasons.worldgen.nether.Sketch.block;

/** Places of an old black stone road: a round floor with a runestone, and what is left of the causeways that led to it. */
final class NetherRuins {
	/** One place in each square of this many blocks, where there is room for it. */
	static final int SQUARE = 440;
	/** How far a causeway goes at most, so also how far a place can reach. */
	static final int LONGEST = 104;
	private static final int FLOOR = 7;

	private NetherRuins() {
	}

	/** Where the middle of a square's place is: x, height of the ground, z. Null if nothing suits. */
	static int @Nullable [] find(NetherLand land, int sx, int sz) {
		SplittableRandom r = new SplittableRandom(NetherNoise.hash(land.key() + 60, sx, sz));
		for (int i = 0; i < 24; i++) {
			int x = sx * SQUARE + 30 + r.nextInt(SQUARE - 60), z = sz * SQUARE + 30 + r.nextInt(SQUARE - 60);
			NetherLand.Column c = land.column(x, z);
			if (c.fort() > 0 || c.massif() > 0.1 || c.lake() > 0.35 || c.river() < 0.7 || land.forts.nearBastion(x, z, 112)) {
				continue;
			}
			int ground = land.ground(x, z, 18);
			if (ground < NetherLand.LAVA + 3) {
				continue;
			}
			boolean flat = true;
			for (int k = 0; k < 8 && flat; k++) {
				int near = land.ground(x + (int) (Math.cos(k * Math.PI / 4) * FLOOR), z + (int) (Math.sin(k * Math.PI / 4) * FLOOR), 10);
				flat = near >= ground - 4 && near <= ground + 3;
			}
			if (flat) {
				return new int[] {x, ground, z};
			}
		}
		return null;
	}

	static void draw(Sketch s, int x, int ground, int z) {
		SplittableRandom r = new SplittableRandom(NetherNoise.hash(s.land.key() + 61, x, z));
		long grain = r.nextLong();
		int y = ground + 1;
		// The floor lies in rings around the stone.
		for (int dx = -FLOOR; dx <= FLOOR; dx++) {
			for (int dz = -FLOOR; dz <= FLOOR; dz++) {
				double d = Math.hypot(dx, dz);
				if (d > FLOOR + 0.4 || d > FLOOR - 1 && NetherNoise.roll(grain, dx, dz) < 0.25) {
					continue;
				}
				int ring = (int) Math.round(d);
				BlockState floor = ring == 3 ? block("chiseled_polished_blackstone") : ring == 5 && (dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz)) ? block("gilded_blackstone") : bricks(grain, x + dx, y, z + dz);
				s.firm(x + dx, y, z + dz, floor);
				s.leg(x + dx, y - 1, z + dz, block("blackstone"));
				for (int up = 1; up <= 9; up++) {
					s.clear(x + dx, y + up, z + dz);
				}
			}
		}
		// Eight pillars, most of them broken. Whole ones next to each other still carry an arch.
		int[] heights = new int[8];
		for (int i = 0; i < 8; i++) {
			heights[i] = r.nextDouble() < 0.4 ? 7 : 1 + r.nextInt(5);
			int px = x + (int) Math.round(Math.cos((i + 0.5) * Math.PI / 4) * 6), pz = z + (int) Math.round(Math.sin((i + 0.5) * Math.PI / 4) * 6);
			s.leg(px, y, pz, block("polished_blackstone_bricks"));
			for (int up = 1; up <= heights[i]; up++) {
				s.firm(px, y + up, pz, up == 1 || up == 7 ? block("chiseled_polished_blackstone") : block("polished_basalt"));
			}
			if (heights[i] == 7) {
				s.firm(px, y + 8, pz, block("polished_blackstone_brick_slab"));
			} else if (r.nextDouble() < 0.5) {
				s.put(px, y + heights[i] + 1, pz, block(r.nextBoolean() ? "soul_lantern" : "polished_blackstone_brick_slab"));
			}
		}
		for (int i = 0; i < 8; i++) {
			if (heights[i] < 7 || heights[(i + 1) % 8] < 7) {
				continue;
			}
			double a = (i + 0.5) * Math.PI / 4, b = (i + 1.5) * Math.PI / 4;
			for (int k = 1; k < 10; k++) {
				double t = k / 10.0;
				int px = x + (int) Math.round((Math.cos(a) * (1 - t) + Math.cos(b) * t) * 6), pz = z + (int) Math.round((Math.sin(a) * (1 - t) + Math.sin(b) * t) * 6);
				s.firm(px, y + 8, pz, block("polished_blackstone_bricks"));
				if (k == 5) {
					s.put(px, y + 7, pz, block("soul_lantern").setValue(LanternBlock.HANGING, true));
				}
			}
		}
		s.marks.put(net.minecraft.core.BlockPos.asLong(x, y + 1, z), "stone");
		if (r.nextDouble() < 0.7) {
			int turn = r.nextInt(4);
			s.marks.put(net.minecraft.core.BlockPos.asLong(x + (turn < 2 ? 4 : -4), y + 1, z + (turn % 2 == 0 ? 3 : -3)), "chest");
		}
		int first = r.nextInt(4), roads = 2 + r.nextInt(3);
		for (int i = 0; i < roads; i++) {
			causeway(s, r, x, y, z, Direction.from2DDataValue(first + i * (roads == 2 ? 2 : 1)), 45 + r.nextInt(LONGEST - 45));
		}
	}

	private static BlockState bricks(long grain, int x, int y, int z) {
		double roll = NetherNoise.roll(grain, x, y, z);
		return block(roll < 0.3 ? "cracked_polished_blackstone_bricks" : roll < 0.36 ? "blackstone" : roll < 0.365 ? "gilded_blackstone" : "polished_blackstone_bricks");
	}

	/** A road that follows the land and crosses lava and canyons on arches. It crumbles more and more with the distance. */
	private static void causeway(Sketch s, SplittableRandom r, int x0, int y0, int z0, Direction to, int length) {
		long grain = r.nextLong();
		Direction side = to.getClockWise();
		int y = y0, sinceStep = 9;
		int[] land = new int[length + 25];
		for (int a = 0; a < land.length; a++) {
			land[a] = s.land.ground(x0 + to.getStepX() * a, z0 + to.getStepZ() * a, 5);
		}
		for (int a = FLOOR; a < length; a++) {
			// Look ahead, so that the road starts to climb or sink in time.
			int far = 0, count = 0;
			for (int k = 0; k <= 14; k += 2) {
				if (land[a + k] >= NetherLand.LAVA) {
					far += land[a + k] + 1;
					count++;
				}
			}
			int aim = count == 0 ? Math.max(y, NetherLand.LAVA + 8) : Math.max(far / count, NetherLand.LAVA + 6), before = y;
			if (++sinceStep >= 2 && Math.abs(aim - y) > 1) {
				y += Integer.signum(aim - y);
				sinceStep = 0;
			}
			int mx = x0 + to.getStepX() * a, mz = z0 + to.getStepZ() * a;
			// A wall of rock ends it.
			if (s.land.solid(mx, y + 4, mz) && s.land.solid(mx, y + 7, mz)) {
				return;
			}
			double worn = Math.pow((double) a / length, 1.6), hole = NetherNoise.at(grain, a / 7.0, 0) + 0.5;
			boolean open = land[a] < y - 5, pier = a % 13 == 0;
			boolean gone = hole < worn * 0.75 && !pier;
			for (int c = -3; c <= 3; c++) {
				int x = mx + side.getStepX() * c, z = mz + side.getStepZ() * c;
				double here = NetherNoise.roll(grain, a, c);
				if (gone || Math.abs(c) == 3 && here < 0.2 + worn * 0.6 || here < worn * 0.35) {
					continue;
				}
				boolean edge = Math.abs(c) == 3;
				BlockState deck = edge ? block("polished_blackstone") : bricks(grain, x, y, z);
				if (y != before && !edge) {
					// Stairs rise towards the higher side.
					Direction up = y > before ? to : to.getOpposite();
					s.firm(x, y > before ? y : before, z, block("polished_blackstone_brick_stairs").setValue(StairBlock.FACING, up));
					s.firm(x, (y > before ? y : before) - 1, z, block("blackstone"));
				} else {
					s.firm(x, y, z, deck);
				}
				for (int up = y > before || y < before ? 2 : 1; up <= 5; up++) {
					s.clear(x, y + up, z);
				}
				if (open) {
					int from = Math.floorMod(a, 13), arch = Math.min(from, 13 - from);
					int thick = arch == 0 ? 7 : arch == 1 ? 5 : arch == 2 ? 3 : arch < 5 ? 2 : 1;
					for (int down = 1; down <= thick; down++) {
						s.put(x, y - down, z, bricks(grain, x, y - down, z));
					}
					if (pier) {
						s.leg(x, y - thick, z, block(edge ? "polished_blackstone_bricks" : "blackstone"));
					}
				} else {
					s.leg(x, y - 1, z, block("blackstone"));
				}
				if (edge && open) {
					if (pier) {
						s.put(x, y + 1, z, block("polished_blackstone_bricks"));
						s.put(x, y + 2, z, NetherNoise.roll(grain + 1, a, c) < 0.45 ? block("soul_lantern") : block("polished_blackstone_brick_slab").setValue(SlabBlock.TYPE, SlabType.BOTTOM));
					} else if (here > 0.45 + worn * 0.4) {
						s.put(x, y + 1, z, block("polished_blackstone_brick_slab"));
					}
				}
			}
		}
	}
}
