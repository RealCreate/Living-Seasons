package net.livingseasons.worldgen.nether;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.SplittableRandom;

import static net.livingseasons.worldgen.nether.Sketch.along;
import static net.livingseasons.worldgen.nether.Sketch.block;

/** Draws the large things that grow, stand and hang in the Nether. Each depends only on the land and on its own random numbers. */
final class NetherThings {
	private NetherThings() {
	}

	/** A solid that runs from one point to another, its radius changing from the first to the second. */
	private interface Skin {
		BlockState at(double along, double fromAxis, int x, int y, int z);
	}

	private static void rod(Sketch s, double[] from, double[] to, double thick, double tip, boolean firm, Skin skin) {
		double r = Math.max(thick, tip) + 1, dx = to[0] - from[0], dy = to[1] - from[1], dz = to[2] - from[2], length = dx * dx + dy * dy + dz * dz;
		for (int x = (int) Math.floor(Math.min(from[0], to[0]) - r); x <= Math.max(from[0], to[0]) + r; x++) {
			for (int y = (int) Math.floor(Math.min(from[1], to[1]) - r); y <= Math.max(from[1], to[1]) + r; y++) {
				for (int z = (int) Math.floor(Math.min(from[2], to[2]) - r); z <= Math.max(from[2], to[2]) + r; z++) {
					double t = Math.clamp(((x - from[0]) * dx + (y - from[1]) * dy + (z - from[2]) * dz) / length, 0, 1);
					double away = Math.sqrt(sq(x - from[0] - t * dx) + sq(y - from[1] - t * dy) + sq(z - from[2] - t * dz)), radius = thick + (tip - thick) * t;
					if (away <= Math.max(radius, 0.55)) {
						BlockState state = skin.at(t, away / Math.max(radius, 0.55), x, y, z);
						if (state != null && firm) {
							s.firm(x, y, z, state);
						} else if (state != null) {
							s.put(x, y, z, state);
						}
					}
				}
			}
		}
	}

	private static double sq(double v) {
		return v * v;
	}

	private static double[] point(double x, double y, double z) {
		return new double[] {x, y, z};
	}

	/** A fungus as high as the hall allows, with one or two smaller caps on its stem and vines around the rim. */
	static void fungus(Sketch s, SplittableRandom r, int x, int z, int ground, int room, boolean warpedStem, boolean warpedCap) {
		int height = Math.min(room - 5, 17 + r.nextInt(16));
		if (height < 13) {
			return;
		}
		double leanX = (r.nextDouble() - 0.5) * height * 0.35, leanZ = (r.nextDouble() - 0.5) * height * 0.35, thick = 1.1 + height * 0.045;
		String bark = warpedStem ? "warped_hyphae" : "crimson_hyphae", wart = warpedCap ? "warped_wart_block" : "nether_wart_block";
		BlockState stem = block(bark), cap = block(wart), light = block("shroomlight");
		double[] foot = point(x, ground - 3, z), knee = point(x + leanX * 0.25, ground + height * 0.5, z + leanZ * 0.25), top = point(x + leanX, ground + height, z + leanZ);
		rod(s, foot, knee, thick + 0.5, thick, false, (t, a, bx, by, bz) -> stem);
		rod(s, knee, top, thick, thick * 0.75, false, (t, a, bx, by, bz) -> stem);
		for (int i = 0; i < 5; i++) {
			double angle = (i + r.nextDouble() * 0.6) * Math.PI * 0.4, far = thick + 2 + r.nextDouble() * 2;
			rod(s, point(x + Math.cos(angle) * far, ground - 1, z + Math.sin(angle) * far), point(x, ground + 3 + r.nextInt(2), z), 0.7, 1, false, (t, a, bx, by, bz) -> stem);
		}
		cap(s, r, top[0], top[1], top[2], 5.5 + height * 0.17 + r.nextDouble() * 1.5, cap, light, warpedCap);
		int shelves = height > 20 ? 1 + r.nextInt(2) : r.nextInt(2);
		for (int i = 0; i < shelves; i++) {
			double at = 0.42 + 0.22 * i + 0.06 * r.nextDouble(), angle = r.nextDouble() * Math.PI * 2, far = 3.5 + r.nextDouble() * 2.5;
			double sx = x + leanX * Math.max(0, at * 2 - 1) * 0.75 + leanX * 0.25 * Math.min(1, at * 2), sz = z + leanZ * Math.max(0, at * 2 - 1) * 0.75 + leanZ * 0.25 * Math.min(1, at * 2);
			double sy = ground + height * at;
			rod(s, point(sx, sy, sz), point(sx + Math.cos(angle) * far, sy + 3, sz + Math.sin(angle) * far), 0.9, 0.7, false, (t, a, bx, by, bz) -> stem);
			cap(s, r, sx + Math.cos(angle) * far, sy + 3, sz + Math.sin(angle) * far, 3 + r.nextDouble() * 1.4, cap, light, warpedCap);
		}
	}

	/** A dome that is open below, with lights under it. */
	private static void cap(Sketch s, SplittableRandom r, double cx, double cy, double cz, double wide, BlockState cap, BlockState light, boolean warped) {
		double tall = wide * 0.62, brim = -wide * 0.34;
		long grain = r.nextLong();
		for (int x = (int) Math.floor(cx - wide - 1); x <= cx + wide + 1; x++) {
			for (int z = (int) Math.floor(cz - wide - 1); z <= cz + wide + 1; z++) {
				double d = Math.hypot(x - cx, z - cz) / (wide + 0.8 * NetherNoise.at(grain, x / 4.0, z / 4.0));
				if (d > 1) {
					continue;
				}
				double upper = tall * Math.sqrt(1 - d * d) + brim * d * d * 0.6, lower = d > 0.72 ? brim * (d - 0.4) * 1.5 : upper - 1.8 - 0.5 * (1 - d);
				int low = (int) Math.round(cy + Math.min(lower, upper - 1)), high = (int) Math.round(cy + upper);
				for (int y = low; y <= high; y++) {
					s.put(x, y, z, cap);
				}
				double roll = NetherNoise.roll(grain, x, z);
				if (d < 0.7 && roll < 0.075) {
					s.put(x, low - 1, z, light);
				} else if (d > 0.74 && roll < 0.22 && !warped) {
					int length = 2 + (int) (NetherNoise.roll(grain + 1, x, z) * 7);
					for (int i = 1; i <= length; i++) {
						s.put(x, low - i, z, (i == length ? Blocks.WEEPING_VINES : Blocks.WEEPING_VINES_PLANT).defaultBlockState());
					}
				} else if (d > 0.74 && roll < 0.2) {
					int length = 1 + (int) (NetherNoise.roll(grain + 1, x, z) * 3);
					for (int i = 1; i <= length; i++) {
						s.put(x, low - i, z, cap);
					}
				}
			}
		}
	}

	/** Leaning crystals that grow out of one spot, on the ground or on the ceiling. */
	static void crystals(Sketch s, SplittableRandom r, int x, int z, int base, int room, boolean down) {
		int count = 2 + r.nextInt(5), sign = down ? -1 : 1;
		long grain = r.nextLong();
		double turn = r.nextDouble() * Math.PI * 2;
		for (int i = 0; i < count; i++) {
			double length = Math.min(room * 0.75, i == 0 ? 11 + r.nextInt(17) : 5 + r.nextInt(11)), thick = 0.9 + length * 0.085;
			double angle = turn + i * 2.4, lean = i == 0 ? 0.12 + 0.2 * r.nextDouble() : 0.35 + 0.5 * r.nextDouble();
			double ox = Math.cos(angle) * (i == 0 ? 0 : 1.5), oz = Math.sin(angle) * (i == 0 ? 0 : 1.5);
			double[] from = point(x + ox, base - sign * 3, z + oz), to = point(x + ox + Math.cos(angle) * length * lean, base + sign * length, z + oz + Math.sin(angle) * length * lean);
			String shell = i % 3 == 1 ? "magenta_stained_glass" : "purple_stained_glass";
			boolean lit = thick > 1.5;
			rod(s, from, to, thick, thick * 0.35, true, (t, a, bx, by, bz) -> {
				double roll = NetherNoise.roll(grain, bx, by, bz);
				if (a < 0.45 && lit) {
					return block("pearlescent_froglight");
				}
				return t > 0.25 && roll < 0.16 + 0.4 * t ? block(shell) : block("amethyst_block");
			});
		}
		for (int i = 0; i < 26; i++) {
			int bx = x + r.nextInt(13) - 6, bz = z + r.nextInt(13) - 6;
			int by = base + (down ? 4 : -4);
			while (Math.abs(by - base) < 7 && s.land.solid(bx, by, bz)) {
				by += sign;
			}
			if (!s.land.solid(bx, by, bz) && s.land.solid(bx, by - sign, bz)) {
				String size = switch (r.nextInt(3)) {
					case 0 -> "medium_amethyst_bud";
					case 1 -> "large_amethyst_bud";
					default -> "amethyst_cluster";
				};
				s.firm(bx, by - sign, bz, block("amethyst_block"));
				s.put(bx, by, bz, block(size).setValue(AmethystClusterBlock.FACING, down ? Direction.DOWN : Direction.UP));
			}
		}
	}

	/** What a fire left of a tree. */
	static void charredTree(Sketch s, SplittableRandom r, int x, int z, int ground, int room) {
		double height = Math.min(room - 4, 7 + r.nextInt(10)), leanX = (r.nextDouble() - 0.5) * 4, leanZ = (r.nextDouble() - 0.5) * 4, thick = 0.6 + height * 0.05;
		if (height < 6) {
			return;
		}
		long grain = r.nextLong();
		Skin bark = (t, a, bx, by, bz) -> NetherNoise.roll(grain, bx, by, bz) < 0.07 ? Blocks.MAGMA_BLOCK.defaultBlockState()
				: NetherNoise.roll(grain + 1, bx, by, bz) < 0.3 ? block("coal_block") : along("basalt", 0, 1, 0);
		double[] top = point(x + leanX, ground + height, z + leanZ);
		rod(s, point(x, ground - 3, z), top, thick + 0.4, 0.5, false, bark);
		int limbs = 3 + r.nextInt(4);
		for (int i = 0; i < limbs; i++) {
			double at = 0.45 + 0.5 * i / limbs, angle = i * 2.4 + r.nextDouble(), far = (1.2 - at) * height * (0.5 + 0.3 * r.nextDouble()) + 1.5;
			double[] from = point(x + leanX * at, ground + height * at, z + leanZ * at);
			double[] to = point(from[0] + Math.cos(angle) * far, from[1] + far * 0.55, from[2] + Math.sin(angle) * far);
			rod(s, from, to, 0.7, 0.4, false, (t, a, bx, by, bz) -> along(NetherNoise.roll(grain + 2, bx, by, bz) < 0.25 ? "polished_basalt" : "basalt", to[0] - from[0], to[1] - from[1], to[2] - from[2]));
		}
	}

	/** Leaning blades of black glass with veins that weep and glow. */
	static void shards(Sketch s, SplittableRandom r, int x, int z, int ground, int room) {
		long grain = r.nextLong();
		double wind = r.nextDouble() * Math.PI * 2;
		int count = 1 + r.nextInt(4);
		for (int i = 0; i < count; i++) {
			double length = Math.min(room * 0.8, 9 + r.nextInt(18) - i * 3), thick = 1.3 + length * 0.1, angle = wind + (r.nextDouble() - 0.5) * 1.2, lean = 0.2 + 0.35 * r.nextDouble();
			if (length < 5) {
				return;
			}
			double fx = x + (i == 0 ? 0 : (r.nextDouble() - 0.5) * 12), fz = z + (i == 0 ? 0 : (r.nextDouble() - 0.5) * 12);
			rod(s, point(fx, ground - 4, fz), point(fx + Math.cos(angle) * length * lean, ground + length, fz + Math.sin(angle) * length * lean), thick, 0.2, true, (t, a, bx, by, bz) -> {
				double vein = Math.abs(NetherNoise.at(grain, bx / 6.0, by / 9.0, bz / 6.0));
				return vein < 0.035 ? block("crying_obsidian") : t < 0.3 && NetherNoise.at(grain + 1, bx / 4.0, by / 4.0, bz / 4.0) > 0.1 - t ? block("blackstone")
						: NetherNoise.roll(grain, bx, by, bz) < 0.012 ? block("gilded_blackstone") : block("obsidian");
			});
		}
	}

	/** Spikes of old ice, from the ground or the ceiling. */
	static void ice(Sketch s, SplittableRandom r, int x, int z, int base, int room, boolean down) {
		long grain = r.nextLong();
		int count = 1 + r.nextInt(4), sign = down ? -1 : 1;
		for (int i = 0; i < count; i++) {
			double length = Math.min(room * 0.7, 8 + r.nextInt(20) - 4 * i), thick = 1.2 + length * 0.1;
			if (length < 4) {
				return;
			}
			double fx = x + (i == 0 ? 0 : (r.nextDouble() - 0.5) * 11), fz = z + (i == 0 ? 0 : (r.nextDouble() - 0.5) * 11);
			rod(s, point(fx, base - sign * 4, fz), point(fx + (r.nextDouble() - 0.5) * length * 0.3, base + sign * length, fz + (r.nextDouble() - 0.5) * length * 0.3), thick, 0.2, true,
					(t, a, bx, by, bz) -> NetherNoise.at(grain, bx / 5.0, by / 3.0, bz / 5.0) > 0.12 - 0.3 * t ? block("blue_ice") : block("packed_ice"));
		}
	}

	/** Blue flames on a patch of soul soil. */
	static void soulFire(Sketch s, SplittableRandom r, int x, int z, int ground) {
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				double d = Math.hypot(dx, dz) + r.nextDouble() * 1.6;
				int g = ground + 3;
				while (g > ground - 3 && !s.land.solid(x + dx, g, z + dz)) {
					g--;
				}
				if (d < 3.4 && s.land.solid(x + dx, g, z + dz) && !s.land.solid(x + dx, g + 1, z + dz)) {
					s.firm(x + dx, g, z + dz, block("soul_soil"));
					if (d < 2.6 && r.nextDouble() < 0.6) {
						s.put(x + dx, g + 1, z + dz, Blocks.SOUL_FIRE.defaultBlockState());
					}
				}
			}
		}
	}

	/** The ribs and spine of something that was larger than a ghast. */
	static void ribs(Sketch s, SplittableRandom r, int x, int z) {
		double angle = r.nextDouble() * Math.PI, ax = Math.cos(angle), az = Math.sin(angle);
		int pairs = 5 + r.nextInt(4), gap = 4;
		double size = 6 + r.nextDouble() * 4;
		int before = -1;
		double[] last = null;
		for (int i = 0; i < pairs + 4; i++) {
			double along = (i - (pairs + 4) / 2.0) * gap, px = x + ax * along, pz = z + az * along;
			int ground = s.land.ground((int) Math.round(px), (int) Math.round(pz), (int) size + 6);
			if (ground < NetherLand.LAVA || before >= 0 && Math.abs(ground - before) > 5) {
				return;
			}
			before = ground;
			double part = Math.sin(Math.PI * (i + 1.0) / (pairs + 5)), wide = size * (0.45 + 0.55 * part), high = wide * 1.15;
			boolean tail = i >= pairs;
			double back = ground + (tail ? high * Math.pow(0.55, i - pairs + 1) + 1 : high);
			double[] spine = point(px, back, pz);
			if (last != null) {
				double[] from = last;
				rod(s, from, spine, 1.15, 1.15, false, (t, a, bx, by, bz) -> along("bone_block", ax, 0, az));
			}
			last = spine;
			if (tail) {
				continue;
			}
			for (int side = -1; side <= 1; side += 2) {
				if (r.nextDouble() < 0.12) {
					continue;
				}
				double[] from = spine;
				// Ribs bow outwards and come back in at the ground. Some broke off.
				int parts = r.nextDouble() < 0.2 ? 5 : 9;
				for (int k = 1; k <= parts; k++) {
					double t = k / 9.0, out = Math.sin(t * Math.PI * 0.8) * wide, y = back - (high + 3) * (1 - Math.cos(t * Math.PI * 0.5));
					double[] to = point(px - az * out * side, y, pz + ax * out * side), f = from;
					rod(s, f, to, 0.75, 0.7, false, (q, a, bx, by, bz) -> along("bone_block", to[0] - f[0], to[1] - f[1], to[2] - f[2]));
					from = to;
				}
			}
		}
	}

	/** Six-sided columns of basalt that rise out of the lava like steps. */
	static void columns(Sketch s, SplittableRandom r, int x, int z) {
		double wide = 6 + r.nextDouble() * 8;
		int peak = NetherLand.LAVA + 5 + r.nextInt(22);
		long grain = r.nextLong();
		for (double u = -wide; u <= wide; u += 2.6) {
			for (double v = -wide; v <= wide; v += 3) {
				double cx = x + u, cz = z + v + (Math.floorMod((int) Math.round(u / 2.6), 2) == 0 ? 0 : 1.5), d = Math.hypot(cx - x, cz - z) / wide;
				double roll = NetherNoise.roll(grain, (int) Math.round(cx), (int) Math.round(cz));
				if (d > 1 || roll < 0.08) {
					continue;
				}
				int top = (int) Math.round(peak - (peak - NetherLand.LAVA + 2) * Math.pow(d, 1.4) + (roll - 0.5) * 6);
				if (top < NetherLand.LAVA - 2) {
					continue;
				}
				for (int bx = (int) Math.round(cx) - 1; bx <= Math.round(cx) + 1; bx++) {
					for (int bz = (int) Math.round(cz) - 1; bz <= Math.round(cz) + 1; bz++) {
						for (int y = top; y > 5 && (y > NetherLand.LAVA || !s.land.solid(bx, y, bz)); y--) {
							s.put(bx, y, bz, y == top ? block("smooth_basalt") : y < NetherLand.LAVA + 2 && NetherNoise.roll(grain, bx, y, bz) < 0.35 ? block("magma_block") : along("basalt", 0, 1, 0));
						}
					}
				}
			}
		}
	}

	/** Lava that falls out of the ceiling into the lake. */
	static void lavaFall(Sketch s, SplittableRandom r, int x, int z) {
		int top = s.land.ceiling(x, NetherLand.LAVA + 2, z);
		if (top > NetherLand.ROOF - 6 || top < NetherLand.LAVA + 15) {
			return;
		}
		int wide = r.nextInt(3);
		boolean alongX = r.nextBoolean();
		for (int i = 0; i <= wide; i++) {
			int bx = x + (alongX ? i : 0), bz = z + (alongX ? 0 : i), high = s.land.ceiling(bx, NetherLand.LAVA + 2, bz);
			s.firm(bx, high, bz, Blocks.LAVA.defaultBlockState());
			for (Direction side : Direction.Plane.HORIZONTAL) {
				s.put(bx + side.getStepX(), high, bz + side.getStepZ(), Blocks.MAGMA_BLOCK.defaultBlockState());
			}
			s.put(bx, high + 1, bz, Blocks.MAGMA_BLOCK.defaultBlockState());
			for (int y = high - 1; y >= NetherLand.LAVA; y--) {
				s.put(bx, y, bz, Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 8));
			}
		}
	}

	/** A cluster of glowstone that lights a whole hall. */
	static void chandelier(Sketch s, SplittableRandom r, int x, int z, int ceiling, int room) {
		long grain = r.nextLong();
		double deep = Math.min(room * 0.45, 7 + r.nextInt(12)), wide = 3 + deep * 0.25;
		for (int bx = (int) (x - wide); bx <= x + wide; bx++) {
			for (int bz = (int) (z - wide); bz <= z + wide; bz++) {
				double d = Math.hypot(bx - x, bz - z) / wide;
				if (d > 1) {
					continue;
				}
				double length = deep * Math.pow(1 - d, 1.3) * (0.55 + 0.9 * NetherNoise.roll(grain, bx, bz));
				int top = s.land.ceiling(bx, ceiling - 6, bz) + 1;
				for (int i = 0; i < length + 1; i++) {
					s.put(bx, top - i, bz, block("glowstone"));
				}
			}
		}
	}
}
