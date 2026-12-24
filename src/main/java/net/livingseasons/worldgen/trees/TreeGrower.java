package net.livingseasons.worldgen.trees;

import it.unimi.dsi.fastutil.longs.Long2ByteLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

import java.util.SplittableRandom;

/**
 * Grows one tree from a {@link TreeSpecies}, a seed and a size. Pure arithmetic with its own random numbers, so the same
 * seed gives the same tree on every Minecraft version and in every chunk that a giant tree touches.
 *
 * <p>The trunk's foot is at 0, 0, 0. Wood is drawn first, then leaves around it. At the end every leaf that vanilla
 * would let decay (more than 6 steps from wood) is dropped, so the trees that generate are stable, natural trees: the
 * seasons color them, winter strips them and an axe fells them.
 */
public final class TreeGrower {
	/** Block kinds in a grown tree. Leaves are LEAF + distance to wood (1 to 6), or LEAF_2 + distance. */
	public static final byte LOG_X = 1, LOG_Y = 2, LOG_Z = 3, WOOD = 4, BRANCH = 5, LEAF = 10, LEAF_2 = 20;
	private static final byte RAW_LEAF = 9;
	private static final int REACH = 6;

	private final TreeSpecies s;
	private final SplittableRandom random;
	private final long seed;
	private final double scale;
	private final double height;
	private final Long2ByteLinkedOpenHashMap blocks = new Long2ByteLinkedOpenHashMap();

	private TreeGrower(TreeSpecies species, long seed, double size) {
		this.s = species;
		this.seed = seed;
		this.random = new SplittableRandom(seed);
		double natural = between(species.minHeight, species.maxHeight);
		this.height = Math.max(2, natural * size);
		// Crowns and trunks grow with the tree, a little slower than its height.
		this.scale = Math.pow(height / ((species.minHeight + species.maxHeight) / 2), 0.85);
	}

	public static GrownTree grow(TreeSpecies species, long seed, double size) {
		TreeGrower g = new TreeGrower(species, seed, size);
		switch (species.form) {
			case CONIFER -> g.conifer();
			case SPREADING, UMBRELLA -> g.branching();
			case CLOUD -> g.cloud();
			case PARASOL -> g.parasol();
			case PALM -> g.palm();
			case BUSH -> g.bush();
		}
		g.settleLeaves();
		return new GrownTree(g.blocks);
	}

	// ---------------------------------------------------------------- shapes

	private void conifer() {
		double r = Math.max(0.5, s.trunk * scale);
		double lean = s.bend * 0.35 * height * between(0, 1), leanYaw = yaw();
		double top = height;
		double[] at = new double[3];
		for (double y = 0; y <= top; y += 0.5) {
			bendTrunk(at, y, lean, leanYaw, 0);
			trunkDisc(at[0], y, at[2], trunkRadius(y, r, 0.9));
		}
		roots(r);
		double base = s.crownBase * height, crown = s.crownRadius * scale;
		double y = base;
		double turn = yaw();
		if (s.deadTwigs || s.dead) {
			for (double ty = height * 0.22; ty < base; ty += between(2, 5)) {
				bendTrunk(at, ty, lean, leanYaw, 0);
				double a = yaw();
				branchLine(at[0], ty, at[2], a, -0.1, trunkRadius(ty, r, 0.9) + between(1, 2.2 + r));
			}
		}
		while (y < top - 1) {
			double t = (y - base) / (top - base);
			// Outline: a cone fills out quickly above the lowest ring, a column stays even until near the top.
			double outline = Math.min(1, 0.72 + t * 4) * Math.pow(1 - t, 0.35 + 0.55 * s.cone);
			double reach = Math.max(1.2, crown * outline) * between(0.78, 1.12);
			bendTrunk(at, y, lean, leanYaw, 0);
			int count = Math.max(3, (int) Math.round(3 + reach * 0.55));
			turn += 0.7 + random.nextDouble();
			for (int i = 0; i < count; i++) {
				if (random.nextDouble() < 0.12) {
					continue;
				}
				double a = turn + i * 2 * Math.PI / count + between(-0.3, 0.3);
				double length = reach * between(0.7, 1.08);
				if (s.dead) {
					if (random.nextDouble() < 0.6) {
						branchLine(at[0], y, at[2], a, -s.droop, length * 0.8);
					}
				} else {
					bough(at[0], y + between(-0.5, 0.5), at[2], a, length, trunkRadius(y, r, 0.9));
				}
			}
			y += Math.max(1, s.ring * between(0.75, 1.2) * Math.min(1.3, 0.6 + reach / 8));
		}
		if (!s.dead) {
			bendTrunk(at, top, lean, leanYaw, 0);
			int x = floor(at[0]), z = floor(at[2]), ty = floor(top);
			for (int d = 0; d <= 2; d++) {
				leaf(x, ty + d, z);
			}
			for (int d = -2; d <= 0; d++) {
				leaf(x + 1, ty + d, z);
				leaf(x - 1, ty + d, z);
				leaf(x, ty + d, z + 1);
				leaf(x, ty + d, z - 1);
			}
		}
	}

	/** One needle bough: a sloping branch with a flat fan of leaves that narrows to its tip. */
	private void bough(double x, double y, double z, double a, double length, double trunk) {
		double dx = Math.cos(a), dz = Math.sin(a), droop = s.droop * between(0.7, 1.3);
		double total = length + Math.max(0, trunk - 0.5);
		for (double d = 0.5; d <= total; d += 0.5) {
			double t = d / total;
			// Boughs leave the trunk almost level, sink, and lift a little again at the tip.
			double by = y - droop * d + droop * 0.45 * total * t * t * t;
			double bx = x + dx * d, bz = z + dz * d;
			if (d < total * 0.62 && total > 2.6) {
				line(bx, by, bz, dx, -droop, dz);
			}
			double half = (length < 2.4 ? 0.75 : 0.35 + length * 0.3 * Math.sin(Math.PI * Math.min(1, 0.22 + t * 0.78)));
			for (double w = -half; w <= half; w += 0.5) {
				if (Math.abs(w) > half - 0.6 && random.nextDouble() < 0.3) {
					continue;
				}
				double lx = bx - dz * w, lz = bz + dx * w;
				leaf(floor(lx), floor(by - Math.abs(w) * droop * 0.5), floor(lz));
			}
			if (t < 0.7 && random.nextDouble() < 0.55) {
				leaf(floor(bx), floor(by) + 1, floor(bz));
			}
			if (random.nextDouble() < 0.16) {
				leaf(floor(bx), floor(by) - 1, floor(bz));
			}
		}
	}

	/** Trunk, limbs and twigs with clumps of leaves: every broad-leaved tree, and the flat-topped ones. */
	private void branching() {
		boolean flat = s.form == TreeSpecies.Form.UMBRELLA;
		double r = Math.max(0.5, s.trunk * scale), crown = s.crownRadius * scale;
		double lean = s.bend * height * between(0.5, 1.2), leanYaw = yaw(), phase = yaw();
		double fork = height * s.crownBase * between(0.9, 1.1);
		double trunkTop = flat ? Math.max(fork + 1, height * 0.86) : height * 0.8;
		if (flat && s.levels < 3 && s.crownBase < 0.5) {
			trunkTop = fork + 1;
		}
		double[] at = new double[3];
		double lift = s.stilts ? Math.max(2, height * 0.2) : 0;
		for (double y = lift; y <= trunkTop; y += 0.5) {
			bendTrunk(at, y, lean, leanYaw, phase);
			trunkDisc(at[0], y, at[2], trunkRadius(y - lift, r, flat ? 0.45 : 0.75));
		}
		if (s.stilts) {
			stilts(lift, r);
		} else {
			roots(r);
		}
		double clumpSize = Math.min(5, s.clump * Math.pow(scale, 0.6)), clumpHeight = Math.min(4, s.clumpHeight * Math.pow(scale, 0.6));
		double turn = yaw();
		int limbs = Math.max(2, (int) Math.round(s.limbs * between(0.85, 1.2)));
		for (int i = 0; i < limbs; i++) {
			// Limbs leave the trunk between the fork and its top, turning around it by the golden angle.
			double t = limbs == 1 ? 0 : (double) i / (limbs - 1);
			double y = fork + (trunkTop - fork) * (flat ? 0.55 * t : t * 0.92);
			bendTrunk(at, y, lean, leanYaw, phase);
			double a = turn + i * 2.399963 + between(-0.3, 0.3);
			double out = crown * (flat ? between(0.75, 1.05) : between(0.75, 1.1) * (1 - 0.55 * t * t));
			double leanOut = Math.min(0.97, s.limbLean * between(0.85, 1.15) * (flat ? 1 : 1.12 - 0.62 * t));
			double[] dir = {Math.cos(a) * leanOut, Math.sqrt(1 - leanOut * leanOut), Math.sin(a) * leanOut};
			double limbRadius = Math.max(0.45, Math.min(r * 0.62, trunkRadius(y, r, 0.75) * 0.72));
			double length = Math.max(1.5, out / Math.max(0.55, leanOut) * 0.72);
			if (flat) {
				// Reach the canopy height, however far out the limb goes.
				double rise = height - clumpHeight - y;
				double n = Math.sqrt(out * out * 0.45 + rise * rise);
				dir = new double[] {Math.cos(a) * out * 0.67 / n, rise / n, Math.sin(a) * out * 0.67 / n};
				length = n * 0.9;
			}
			limb(at[0], y, at[2], dir, length, limbRadius, s.levels, clumpSize, clumpHeight, flat);
		}
		if (!s.dead && trunkTop > height * 0.7) {
			bendTrunk(at, trunkTop, lean, leanYaw, phase);
			clump(at[0], trunkTop + (flat ? clumpHeight * 0.4 : clumpHeight * 0.5), at[2], clumpSize * 1.1, clumpHeight * (flat ? 1 : 1.15));
		}
	}

	private void limb(double x, double y, double z, double[] dir, double length, double radius, int level, double clumpSize, double clumpHeight, boolean flat) {
		double[] d = dir.clone();
		double gnarl = s.gnarl;
		double swayA = yaw(), swayB = yaw();
		double nextFork = length * between(0.38, 0.55);
		int side = random.nextBoolean() ? 1 : -1;
		for (double t = 0; t < length; t += 0.7) {
			double f = t / length;
			// Slow swaying plus small kinks reads as grown wood; pure noise reads as scribble.
			d[0] += gnarl * (0.45 * Math.sin(t * 0.55 + swayA) + between(-0.5, 0.5)) * 0.6;
			d[2] += gnarl * (0.45 * Math.sin(t * 0.55 + swayB) + between(-0.5, 0.5)) * 0.6;
			d[1] += s.lift + (flat ? 0 : -0.012 * f) + gnarl * between(-0.3, 0.3) * 0.6;
			normalize(d);
			x += d[0] * 0.7;
			y += d[1] * 0.7;
			z += d[2] * 0.7;
			double rad = radius * (1 - 0.6 * f);
			if (rad < 0.75) {
				line(x, y, z, d[0], d[1], d[2]);
			} else {
				ball(x, y, z, rad);
			}
			if (level > 0 && t >= nextFork) {
				nextFork += Math.max(1.6, length * between(0.2, 0.34));
				side = -side;
				double turn = side * between(0.55, 1.15);
				double c = Math.cos(turn), sn = Math.sin(turn);
				double[] child = {d[0] * c - d[2] * sn, d[1] * 0.7 + between(-0.12, 0.28), d[0] * sn + d[2] * c};
				normalize(child);
				limb(x, y, z, child, length * between(0.42, 0.62) * (1 - 0.25 * f), Math.max(0.4, rad * 0.7), level - 1, clumpSize * 0.94, clumpHeight, flat);
			}
			if (!s.dead && f > 0.35 && random.nextDouble() < (level == 0 ? 0.24 : level == 1 ? 0.13 : 0.03)) {
				clump(x, y + 0.5, z, clumpSize * 0.72, clumpHeight * 0.8);
			}
		}
		if (!s.dead) {
			clump(x, y + clumpHeight * 0.35, z, clumpSize * between(0.88, 1.12), clumpHeight * between(0.9, 1.1));
		}
	}

	/** A winding trunk whose bare limbs sweep out and then up, each to its own round puff of leaves. */
	private void cloud() {
		double r = Math.max(0.5, s.trunk * scale), crown = s.crownRadius * scale;
		double lean = s.bend * height * between(0.6, 1.1), leanYaw = yaw(), phase = yaw();
		double puff = s.clump * Math.pow(scale, 0.6), tall = s.clumpHeight * Math.pow(scale, 0.6);
		double fork = height * s.crownBase, top = height - tall;
		double[] at = new double[3];
		for (double y = 0; y <= top; y += 0.5) {
			bendTrunk(at, y, lean, leanYaw, phase);
			trunkDisc(at[0], y, at[2], trunkRadius(y, r, 0.8));
		}
		roots(r);
		puff(at[0], top, at[2], puff * 1.1, tall * 1.1);
		int limbs = Math.max(3, (int) Math.round(s.limbs * between(0.9, 1.15)));
		double turn = yaw();
		for (int i = 0; i < limbs; i++) {
			// The lowest limbs reach farthest, so that together the puffs make a dome with gaps to look through.
			double t = (double) i / (limbs - 1), from = fork + (top - fork) * 0.62 * t;
			bendTrunk(at, from, lean, leanYaw, phase);
			double a = turn + i * 2.399963 + between(-0.25, 0.25), out = crown * (1 - 0.42 * t) * between(0.88, 1.08);
			double end = fork + (top - fork) * (0.36 + 0.5 * t) + between(-2, 2);
			double size = between(0.82, 1.05) * (1 - 0.12 * t);
			double[] tip = sweep(at[0], from, at[2], a, out, Math.max(from + 3, end), trunkRadius(from, r, 0.8) * 0.62);
			puff(tip[0], tip[1] + tall * size * 0.3, tip[2], puff * size, tall * size);
			if (s.levels > 0 && t < 0.75) {
				// A shorter arm on one side, lower down, with a small puff.
				double side = a + (random.nextBoolean() ? 1 : -1) * between(0.55, 0.85), small = between(0.5, 0.64);
				double[] arm = sweep(tip[3], tip[4], tip[5], side, out * between(0.42, 0.55), tip[4] + between(1.5, 4), 0.7);
				puff(arm[0], arm[1] + tall * small * 0.3, arm[2], puff * small, tall * small);
			}
		}
	}

	/** Draws a limb that leaves almost level and curls up to its tip. Gives the tip, then a spot on its first half. */
	private double[] sweep(double x, double y, double z, double a, double out, double end, double radius) {
		double dx = Math.cos(a), dz = Math.sin(a), wave = between(-1, 1) * out * 0.12, rise = end - y;
		int steps = (int) Math.ceil((out + rise) * 1.6);
		double[] spot = new double[6];
		double px = x, py = y, pz = z;
		for (int i = 1; i <= steps; i++) {
			double t = (double) i / steps, d = out * t * (1.25 - 0.25 * t), w = wave * Math.sin(t * 5);
			double nx = x + dx * d - dz * w, ny = y + rise * (0.2 * t + 0.8 * t * t), nz = z + dz * d + dx * w;
			double thick = radius * (1 - 0.55 * t);
			if (thick < 0.75) {
				line(nx, ny, nz, nx - px, ny - py, nz - pz);
			} else {
				ball(nx, ny, nz, thick);
			}
			px = nx;
			py = ny;
			pz = nz;
			if (i == steps * 45 / 100) {
				spot[3] = nx;
				spot[4] = ny;
				spot[5] = nz;
			}
		}
		spot[0] = px;
		spot[1] = py;
		spot[2] = pz;
		return spot;
	}

	/** A round, billowing puff: a flat-bottomed ball with smaller balls swelling out of it, and twigs inside that keep it alive. */
	private void puff(double x, double y, double z, double width, double tall) {
		dome(x, y, z, width * 0.78, tall * 0.85);
		int lobes = 5 + (int) Math.round(width * 0.6);
		double turn = yaw();
		for (int i = 0; i < lobes; i++) {
			double up = i < lobes * 0.6 ? between(-0.12, 0.2) : between(0.4, 0.75) * Math.min(1, tall / 4.5);
			double a = turn + i * 2.399963, out = width * 0.62 * Math.sqrt(1 - up * up);
			double lx = x + Math.cos(a) * out, ly = y + tall * 0.8 * up, lz = z + Math.sin(a) * out, size = between(0.4, 0.52);
			for (double t = 0; t <= 0.8; t += 0.5 / width) {
				line(x + (lx - x) * t, y + (ly - y) * t, z + (lz - z) * t, lx - x, ly - y, lz - z);
			}
			dome(lx, ly, lz, width * size, tall * size * 1.1);
		}
	}

	private void dome(double x, double y, double z, double width, double tall) {
		int n = (int) Math.ceil(width), h = (int) Math.ceil(tall);
		int bx = floor(x), by = floor(y), bz = floor(z);
		for (int dy = -h; dy <= h; dy++) {
			for (int dx = -n; dx <= n; dx++) {
				for (int dz = -n; dz <= n; dz++) {
					double cx = bx + dx + 0.5 - x, cy = by + dy + 0.5 - y, cz = bz + dz + 0.5 - z;
					double vertical = cy / (cy < 0 ? tall * 0.6 : tall);
					if ((cx * cx + cz * cz) / (width * width) + vertical * vertical < 1 - s.ragged * random.nextDouble()) {
						leaf(bx + dx, by + dy, bz + dz);
					}
				}
			}
		}
	}

	/** A trunk with a waist, and branches that fork from it like the ribs of an umbrella, up to every part of a domed roof. */
	private void parasol() {
		double r = Math.max(0.5, s.trunk * scale), crown = s.crownRadius * scale;
		double lean = s.bend * height * between(0.3, 1), leanYaw = yaw(), phase = yaw();
		double neck = height * s.crownBase, rim = height * 0.72;
		double[] at = new double[3];
		for (double y = 0; y <= neck; y += 0.5) {
			bendTrunk(at, y, lean, leanYaw, phase);
			// Stout below, narrow under the branches.
			trunkDisc(at[0], y, at[2], trunkRadius(y, r, 0.3) * (1 - 0.25 * y / neck));
		}
		roots(r);
		double x = at[0], z = at[2];
		ball(x, neck + 0.5, z, r);
		int ribs = Math.max(5, (int) Math.round(3 + crown * 0.55)), tips = (int) Math.round(crown * crown * 0.3);
		double turn = yaw(), waveA = yaw(), waveB = yaw();
		for (int i = 0; i < tips; i++) {
			double out = crown * 0.95 * Math.sqrt((i + 0.6) / tips), a = turn + i * 2.399963;
			// Branches to neighbouring tips share a rib near the trunk.
			double rib = turn + Math.round((a - turn) * ribs / (2 * Math.PI)) * 2 * Math.PI / ribs;
			double end = roof(out / crown, rim) - 1.8;
			double px = x, py = neck, pz = z;
			int steps = (int) Math.ceil((out + end - neck) * 1.7);
			for (int k = 1; k <= steps; k++) {
				double t = (double) k / steps, side = rib + (a - rib) * t * t * (3 - 2 * t), d = out * t;
				double nx = x + Math.cos(side) * d, ny = neck + (end - neck) * Math.pow(t, 0.85), nz = z + Math.sin(side) * d;
				if (floor(nx) != floor(px) || floor(ny) != floor(py) || floor(nz) != floor(pz)) {
					set(floor(nx), floor(ny), floor(nz), BRANCH);
				}
				px = nx;
				py = ny;
				pz = nz;
			}
		}
		int n = (int) Math.ceil(crown + 1);
		for (int dx = -n; dx <= n; dx++) {
			for (int dz = -n; dz <= n; dz++) {
				double cx = floor(x) + dx + 0.5 - x, cz = floor(z) + dz + 0.5 - z, a = Math.atan2(cz, cx);
				double edge = crown * (1 + 0.05 * Math.sin(a * 3 + waveA) + 0.04 * Math.sin(a * 7 + waveB)) + between(-0.5, 0.4);
				double part = Math.sqrt(cx * cx + cz * cz) / edge;
				if (part > 1) {
					continue;
				}
				double top = roof(part, rim), thick = 1.6 + 1.2 * (1 - part) + between(-0.3, 0.5);
				for (int y = floor(top - thick); y <= floor(top); y++) {
					leaf(floor(x) + dx, y, floor(z) + dz);
				}
			}
		}
	}

	/** How high the roof of a parasol is, from its middle (0) to its rim (1). */
	private double roof(double part, double rim) {
		return rim + (height - rim) * Math.sqrt(Math.max(0, 1 - part * part * 0.96));
	}

	private void palm() {
		double r = Math.max(0.5, s.trunk * scale);
		double lean = s.bend * height * between(0.4, 1.2), a = yaw();
		double x = 0, z = 0;
		for (double y = 0; y <= height; y += 0.35) {
			double t = y / height, out = lean * t * t * (1.6 - 0.6 * t);
			x = 0.5 + Math.cos(a) * out;
			z = 0.5 + Math.sin(a) * out;
			if (y < 1.2 * r * s.flare || r > 0.75) {
				ball(x, y + 0.5, z, y < 2 ? r * s.flare * 0.8 : r);
			} else {
				set(floor(x), floor(y), floor(z), LOG_Y);
			}
		}
		roots(r);
		int fronds = 8 + random.nextInt(4);
		double turn = yaw();
		for (int i = 0; i < fronds; i++) {
			double fa = turn + i * 2 * Math.PI / fronds + between(-0.2, 0.2);
			double length = s.crownRadius * Math.min(1.15, scale) * between(0.8, 1.1), up = between(0.35, 0.95);
			int px = floor(x), py = floor(height), pz = floor(z);
			for (double d = 0.4; d <= length; d += 0.4) {
				double t = d / length;
				int nx = floor(x + Math.cos(fa) * d), nz = floor(z + Math.sin(fa) * d);
				int ny = floor(height + 0.6 + up * d - (up + 0.75) * 1.1 * length * t * t * t);
				// Keep each frond joined face to face, or its tip would decay.
				while (px != nx || py != ny || pz != nz) {
					if (px != nx) {
						px += Integer.signum(nx - px);
					} else if (pz != nz) {
						pz += Integer.signum(nz - pz);
					} else {
						py += Integer.signum(ny - py);
					}
					leaf(px, py, pz);
				}
				if (t > 0.2 && t < 0.75 && random.nextDouble() < 0.45) {
					int w = random.nextBoolean() ? 1 : -1;
					leaf(px + (Math.abs(Math.sin(fa)) > 0.7 ? w : 0), py, pz + (Math.abs(Math.sin(fa)) > 0.7 ? 0 : w));
				}
				if (d > 1 && d < 1.5 && length > 5.5) {
					set(px, py, pz, WOOD);
				}
			}
		}
		clump(x, height + 0.8, z, 1.6, 1.1);
	}

	private void bush() {
		set(0, 0, 0, LOG_Y);
		int parts = 1 + random.nextInt(3);
		for (int i = 0; i < parts; i++) {
			double a = yaw(), d = i == 0 ? 0 : between(0.8, 1.8) * scale;
			double x = 0.5 + Math.cos(a) * d, z = 0.5 + Math.sin(a) * d;
			clump(x, 0.6 + between(0, 0.6), z, s.clump * scale * between(0.75, 1.1), Math.min(height, s.clumpHeight * scale * between(0.8, 1.1)));
		}
	}

	// ---------------------------------------------------------------- parts

	/** Where the trunk's centre is at a height: a lean that eases in, and an S bend. */
	private void bendTrunk(double[] at, double y, double lean, double yaw, double phase) {
		double t = y / height;
		double out = lean * t * (0.4 + 0.6 * t), sway = lean * 0.4 * Math.sin(t * 5 + phase) * t;
		at[0] = 0.5 + Math.cos(yaw) * out - Math.sin(yaw) * sway;
		at[1] = y;
		at[2] = 0.5 + Math.sin(yaw) * out + Math.cos(yaw) * sway;
	}

	private double trunkRadius(double y, double r, double taper) {
		double foot = 1 + (s.flare - 1) * Math.exp(-y / Math.max(1, r * 1.5));
		return Math.max(0.45, r * (1 - taper * y / height)) * foot;
	}

	private void trunkDisc(double x, double y, double z, double r) {
		int by = floor(y);
		if (r < 0.75) {
			set(floor(x), by, floor(z), LOG_Y);
			return;
		}
		int n = (int) Math.ceil(r);
		for (int dx = -n; dx <= n; dx++) {
			for (int dz = -n; dz <= n; dz++) {
				double cx = floor(x) + dx + 0.5 - x, cz = floor(z) + dz + 0.5 - z;
				double angle = Math.atan2(cz, cx);
				// Ridged bark on thick trunks.
				double edge = r * (1 + (r > 1.6 ? 0.1 * Math.sin(angle * 5 + seed % 7) : 0)) + 0.1;
				if (cx * cx + cz * cz <= edge * edge) {
					set(floor(x) + dx, by, floor(z) + dz, r > 2.2 ? WOOD : LOG_Y);
				}
			}
		}
	}

	/** Roots run out from the foot of the trunk and dive into the ground. */
	private void roots(double r) {
		if (s.roots == 0) {
			return;
		}
		int count = (int) Math.round(s.roots * between(0.75, 1.15));
		double turn = yaw();
		for (int i = 0; i < count; i++) {
			double a = turn + i * 2 * Math.PI / count + between(-0.35, 0.35);
			double reach = r * s.rootReach * between(0.7, 1.15), from = r * between(0.9, 1.8);
			for (double d = r * 0.4; d < reach; d += 0.5) {
				double t = d / reach;
				a += between(-0.09, 0.09);
				double y = from * (1 - t) * (1 - t) - 0.9 * t;
				double thick = Math.max(0.4, r * 0.42 * (1 - t));
				double x = 0.5 + Math.cos(a) * d, z = 0.5 + Math.sin(a) * d;
				if (thick < 0.75) {
					set(floor(x), floor(y), floor(z), WOOD);
				} else {
					ball(x, y, z, thick);
				}
			}
		}
	}

	private void stilts(double lift, double r) {
		int count = Math.max(4, (int) Math.round(s.roots * between(0.8, 1.1)));
		double turn = yaw();
		for (int i = 0; i < count; i++) {
			double a = turn + i * 2 * Math.PI / count + between(-0.3, 0.3);
			double reach = between(1.6, s.rootReach) * scale, from = lift + between(0, 1.6);
			for (double t = 0; t <= 1; t += 0.06) {
				double d = reach * Math.sqrt(t);
				set(floor(0.5 + Math.cos(a) * d), floor(from - (from + 2) * t * t), floor(0.5 + Math.sin(a) * d), WOOD);
			}
		}
	}

	private void branchLine(double x, double y, double z, double a, double slope, double length) {
		double dx = Math.cos(a), dz = Math.sin(a);
		for (double d = 0.5; d < length; d += 0.5) {
			line(x + dx * d, y + slope * d, z + dz * d, dx, slope, dz);
		}
	}

	/** A one-block branch: a log lying along its main direction. */
	private void line(double x, double y, double z, double dx, double dy, double dz) {
		double ax = Math.abs(dx), ay = Math.abs(dy), az = Math.abs(dz);
		set(floor(x), floor(y), floor(z), ay >= ax && ay >= az ? LOG_Y : ax >= az ? LOG_X : LOG_Z);
	}

	private void ball(double x, double y, double z, double r) {
		int n = (int) Math.ceil(r);
		int bx = floor(x), by = floor(y), bz = floor(z);
		for (int dx = -n; dx <= n; dx++) {
			for (int dy = -n; dy <= n; dy++) {
				for (int dz = -n; dz <= n; dz++) {
					double cx = bx + dx + 0.5 - x, cy = by + dy + 0.5 - y, cz = bz + dz + 0.5 - z;
					if (cx * cx + cy * cy + cz * cz <= r * r) {
						set(bx + dx, by + dy, bz + dz, WOOD);
					}
				}
			}
		}
	}

	/** A clump of leaves: domed on top, flatter below, with a ragged edge and a short twig inside to keep it alive. */
	private void clump(double x, double y, double z, double width, double tall) {
		int n = (int) Math.ceil(width), h = (int) Math.ceil(tall);
		int bx = floor(x), by = floor(y), bz = floor(z);
		for (int dy = -h; dy <= h; dy++) {
			for (int dx = -n; dx <= n; dx++) {
				for (int dz = -n; dz <= n; dz++) {
					double cx = bx + dx + 0.5 - x, cy = by + dy + 0.5 - y, cz = bz + dz + 0.5 - z;
					double vertical = cy / (cy < 0 ? tall * 0.62 : tall);
					double d = (cx * cx + cz * cz) / (width * width) + vertical * vertical;
					if (d < 1 - s.ragged * random.nextDouble()) {
						leaf(bx + dx, by + dy, bz + dz);
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- blocks

	private void set(int x, int y, int z, byte kind) {
		long key = GrownTree.pack(x, y, z);
		byte old = blocks.get(key);
		if (old == 0 || old == RAW_LEAF || kind == WOOD) {
			blocks.put(key, kind);
		}
	}

	private void leaf(int x, int y, int z) {
		if (!s.dead && y > 0 || s.form == TreeSpecies.Form.BUSH && y >= 0) {
			blocks.putIfAbsent(GrownTree.pack(x, y, z), RAW_LEAF);
		}
	}

	/** Works out every leaf's distance to wood the way vanilla does, drops the ones that would decay, hangs strands. */
	private void settleLeaves() {
		if (s.strands > 0) {
			hangStrands();
		}
		LongArrayList edge = new LongArrayList();
		for (Long2ByteMap.Entry e : blocks.long2ByteEntrySet()) {
			if (e.getByteValue() <= BRANCH) {
				edge.add(e.getLongKey());
			}
		}
		for (int step = 1; step <= REACH; step++) {
			LongArrayList next = new LongArrayList();
			for (int i = 0; i < edge.size(); i++) {
				long at = edge.getLong(i);
				int x = GrownTree.x(at), y = GrownTree.y(at), z = GrownTree.z(at);
				for (int side = 0; side < 6; side++) {
					long key = GrownTree.pack(x + (side == 0 ? 1 : side == 1 ? -1 : 0), y + (side == 2 ? 1 : side == 3 ? -1 : 0),
						z + (side == 4 ? 1 : side == 5 ? -1 : 0));
					if (blocks.get(key) == RAW_LEAF) {
						boolean second = s.leaves2 != null && patch(key) < s.leaves2Share;
						blocks.put(key, (byte) ((second ? LEAF_2 : LEAF) + step));
						next.add(key);
					}
				}
			}
			edge = next;
		}
		blocks.long2ByteEntrySet().removeIf(e -> e.getByteValue() == RAW_LEAF);
	}

	private void hangStrands() {
		LongArrayList under = new LongArrayList();
		for (Long2ByteMap.Entry e : blocks.long2ByteEntrySet()) {
			long k = e.getLongKey();
			if (e.getByteValue() == RAW_LEAF && blocks.get(GrownTree.pack(GrownTree.x(k), GrownTree.y(k) - 1, GrownTree.z(k))) == 0) {
				under.add(k);
			}
		}
		for (int i = 0; i < under.size(); i++) {
			long k = under.getLong(i);
			int x = GrownTree.x(k), y = GrownTree.y(k), z = GrownTree.z(k);
			double out = Math.sqrt(x * x + z * z) / Math.max(1, s.crownRadius * scale);
			if (random.nextDouble() < 0.12 + 0.4 * Math.min(1, out)) {
				int length = 1 + random.nextInt(s.strands);
				for (int d = 1; d <= length && y - d > 1; d++) {
					leaf(x, y - d, z);
				}
			}
		}
	}

	/** Second leaf color comes in patches of a few blocks instead of single speckles. */
	private double patch(long key) {
		long h = GrownTree.pack(GrownTree.x(key) >> 1, GrownTree.y(key) >> 1, GrownTree.z(key) >> 1) * 0x9E3779B97F4A7C15L + seed;
		h = (h ^ (h >>> 32)) * 0xD6E8FEB86659FD93L;
		return ((h ^ (h >>> 32)) >>> 11) * 0x1.0p-53;
	}

	private double between(double a, double b) {
		return a + (b - a) * random.nextDouble();
	}

	private double yaw() {
		return random.nextDouble() * Math.PI * 2;
	}

	private static void normalize(double[] d) {
		double n = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
		d[0] /= n;
		d[1] /= n;
		d[2] /= n;
	}

	private static int floor(double v) {
		return (int) Math.floor(v);
	}
}
