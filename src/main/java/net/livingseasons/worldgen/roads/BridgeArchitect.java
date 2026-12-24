package net.livingseasons.worldgen.roads;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.function.IntFunction;

/**
 * Draws bridges, one method for each {@link BridgeDesign}. Everything is laid out in whole blocks along a straight line,
 * the way a player would build it, and both halves of a bridge mirror each other.
 */
final class BridgeArchitect {
	private final Blueprint b;
	/** Sideways from the middle: the last lane of the deck, the railing on it, and what sticks out past that. */
	private final int deckEdge;
	private final int railing;
	private final int outside;
	/** How much higher roofs and gates are than on the first, narrower bridges. */
	private final int taller;
	private final Masonry stone;
	/** A second stone for arch rings, copings and bands. */
	private final Masonry band;
	private final Timber wood;
	private final Timber frame;
	private final int length;

	private BridgeArchitect(Blueprint b, Masonry stone, Timber wood) {
		this.b = b;
		deckEdge = b.deck;
		railing = deckEdge + 1;
		outside = deckEdge + 2;
		taller = deckEdge - Road.NARROW;
		this.stone = stone;
		this.band = stone.partner();
		this.wood = wood;
		this.frame = wood.partner();
		this.length = b.length;
	}

	static Blueprint draw(int half, BridgeDesign design, Masonry stone, Timber wood, int x0, int z0, boolean alongX, int first, int last, int[] floor, int water, long seed) {
		int[] top = profile(design, first, last, floor.length);
		Blueprint b = new Blueprint(half, x0, z0, alongX, top, floor, water, seed);
		BridgeArchitect architect = new BridgeArchitect(b, stone, wood);
		switch (design) {
			case SMALL -> architect.small();
			case TIMBER -> architect.timber();
			case FLOWERS -> architect.flowers();
			case COVERED -> architect.covered();
			case COLUMNS -> architect.columns();
			case ARCH -> architect.arch();
			case OVERGROWN -> architect.overgrown();
			case BATTLEMENT -> architect.battlement();
			case VIADUCT -> architect.viaduct();
			case AQUEDUCT -> architect.aqueduct();
			case GRAND -> architect.grand();
			case ROPE -> architect.rope();
		}
		return b.finish();
	}

	// ---------------------------------------------------------------- shape of the deck

	/** Height of the deck surface in half blocks, from the height of the road block at each end. */
	private static int[] profile(BridgeDesign design, int first, int last, int length) {
		int[] top = new int[length];
		for (int a = 0; a < length; a++) {
			double t = length == 1 ? 0 : a / (length - 1.0);
			double line = 2 * (first + 1) + 2 * (last - first) * t;
			double bow = 1 - (2 * t - 1) * (2 * t - 1);
			double rise = switch (design) {
				case SMALL -> length < 7 ? 0 : 1;
				// A round back, as high as slabs allow.
				case ARCH, OVERGROWN -> Math.min(length * 0.25, 14) * bow;
				// Up a ramp, then level, so boats fit under.
				case GRAND, TIMBER, COLUMNS, BATTLEMENT, VIADUCT, FLOWERS -> Math.min(Math.min(a, length - 1 - a) * 0.5, switch (design) {
					case GRAND -> length >= 50 ? 12 : length >= 40 ? 9 : 6;
					case VIADUCT -> length >= 40 ? 9 : 6;
					case TIMBER, BATTLEMENT -> length >= 40 ? 8 : 6;
					case COLUMNS -> length >= 20 ? 7 : 4;
					default -> 4;
				});
				case ROPE -> -Math.min(9, length * 0.14) * bow;
				case COVERED, AQUEDUCT -> 0;
			};
			top[a] = (int) Math.round(line + rise);
		}
		top[0] = 2 * (first + 1);
		top[length - 1] = 2 * (last + 1);
		int[] up = top.clone();
		for (int a = 1; a < length; a++) {
			up[a] = Math.clamp(up[a], up[a - 1] - 1, up[a - 1] + 1);
		}
		int[] back = top.clone();
		for (int a = length - 2; a >= 0; a--) {
			back[a] = Math.clamp(back[a], back[a + 1] - 1, back[a + 1] + 1);
		}
		// Close to each end follow the walk from that end, and make them meet.
		for (int a = 0; a < length; a++) {
			int least = Math.max(up[0] - a, back[length - 1] - (length - 1 - a));
			int most = Math.min(up[0] + a, back[length - 1] + (length - 1 - a));
			top[a] = least > most ? up[a] : Math.clamp(a < length / 2 ? up[a] : back[a], least, most);
		}
		for (int a = 1; a < length; a++) {
			top[a] = Math.clamp(top[a], top[a - 1] - 1, top[a - 1] + 1);
		}
		return top;
	}

	/** Distance to the nearer end. */
	private int in(int a) {
		return Math.min(a, length - 1 - a);
	}

	/** The end that is nearer: -1 for the start, 1 for the far end. */
	private int end(int a) {
		return a * 2 < length - 1 ? -1 : 1;
	}

	private int base(int a) {
		return b.base(a);
	}

	// ---------------------------------------------------------------- blocks

	private BlockState body(Masonry of, int a, int c, int y) {
		return of.body(b.patches(a, c, y));
	}

	private BlockState body(int a, int c, int y) {
		// Damp and rough near the water, clean higher up.
		int over = y - b.below(a);
		if (over <= 0 || over <= 2 && b.hash(a, c, y, 53) < 0.55 - over * 0.2) {
			return stone.foot(b.patches(a, c, y));
		}
		return body(stone, a, c, y);
	}

	private Block steps(int a, int c, int y) {
		return stone.stairs(b.hash(a, c, y, 54));
	}

	private IntFunction<BlockState> masonry(int a, int c) {
		return y -> body(a, c, y);
	}

	private void fill(int a, int c, int from, int to) {
		for (int y = from; y <= to; y++) {
			b.put(a, c, y, body(a, c, y));
		}
	}

	/** Lays the walking surface: whole blocks, with a slab where the deck is half a block higher. */
	private void surface(int a, int c, BlockState block, Block slab) {
		b.put(a, c, base(a), block);
		if (b.half(a)) {
			b.put(a, c, base(a) + 1, slab.defaultBlockState());
		}
	}

	private void stoneDeck() {
		for (int a = 0; a < length; a++) {
			for (int c = -deckEdge; c <= deckEdge; c++) {
				boolean kerb = Math.abs(c) == deckEdge;
				double patch = b.patches(a, c, base(a));
				surface(a, c, kerb ? stone.trim : stone.body(patch), stone.slab);
			}
		}
	}

	/** Solid ends that stand on the banks. */
	private void abutments(int deep) {
		for (int a = 0; a < length; a++) {
			if (in(a) >= deep) {
				continue;
			}
			for (int c = -railing; c <= railing; c++) {
				b.bank(a, c, base(a) - 1, masonry(a, c));
			}
		}
	}

	/** A pillar at each corner of the bridge, with a lamp. */
	private void newels(int height, boolean lamps) {
		for (int a = 0; a < length; a += length - 1) {
			for (int c = -railing; c <= railing; c += 2 * railing) {
				int foot = base(a) + 1;
				b.bank(a, c, foot - 1, masonry(a, c));
				for (int up = 0; up < height; up++) {
					b.put(a, c, foot + up, up == height - 1 ? stone.accent : body(a, c, foot + up));
				}
				b.put(a, c, foot + height, lamps ? Blueprint.lantern(false) : stone.slab.defaultBlockState());
				// Steps lead down from the pillar to the road and to the wall.
				b.put(a + end(a), c, foot, Blueprint.stairs(steps(a, c, foot), b.along(-end(a))));
				b.bank(a + end(a), c, foot - 1, masonry(a + end(a), c));
			}
		}
	}

	// ---------------------------------------------------------------- arches

	/** Openings between piers: first and last block of each. */
	private int[][] openings(int spacing, int pier, int ends) {
		int room = length - 2 * ends;
		int n = Math.max(1, Math.round((room + pier) / (float) spacing));
		while (n > 1 && (room - (n - 1) * pier) / n < 4) {
			n--;
		}
		int open = room - (n - 1) * pier;
		int[][] out = new int[n][2];
		int width = open / n;
		// The middle takes up what does not divide evenly, so both halves stay alike.
		int extra = open - width * n;
		int at = ends;
		for (int k = 0; k < n; k++) {
			int mine = width;
			int mirrored = Math.min(k, n - 1 - k);
			int fromMiddle = (n - 1) / 2 - mirrored;
			if (n % 2 == 1 && extra % 2 == 1 && fromMiddle == 0) {
				mine++;
			}
			int pairs = extra / 2;
			int rank = n % 2 == 1 ? fromMiddle - 1 : fromMiddle;
			if (rank >= 0 && rank < pairs) {
				mine++;
			}
			out[k][0] = at;
			out[k][1] = at + mine - 1;
			at += mine + pier;
		}
		out[n - 1][1] = length - ends - 1;
		return out;
	}

	/** Middle of every pier. */
	private static int[] piers(int[][] openings) {
		int[] out = new int[openings.length - 1];
		for (int k = 0; k < out.length; k++) {
			out[k] = (openings[k][1] + openings[k + 1][0]) / 2;
		}
		return out;
	}

	/**
	 * Height of the underside of an arch over each block of an opening. Roundness 1 is half a circle, less is flatter.
	 * Under a sloping deck the whole curve leans with it. It never follows the single steps of the deck, so it rises to
	 * one highest place and falls again, with at least `crown` blocks left above it.
	 */
	private int[] underside(int[] opening, double roundness, int crown) {
		int from = opening[0];
		int to = opening[1];
		int width = to - from + 1;
		double half = width / 2.0;
		int lowestDeck = Integer.MAX_VALUE;
		int ground = Integer.MIN_VALUE;
		for (int a = from; a <= to; a++) {
			lowestDeck = Math.min(lowestDeck, base(a));
			ground = Math.max(ground, Math.max(b.water, Math.min(b.floor[a], base(a) - 3)));
		}
		double rise = Math.clamp(half * roundness, 0, Math.max(1, lowestDeck - crown - ground - 1));
		double slope = (base(to) - base(from)) / Math.max(1.0, width - 1);
		double[] curve = new double[width];
		double foot = Double.MAX_VALUE;
		for (int k = 0; k < width; k++) {
			double u = (k + 0.5 - half) / half;
			curve[k] = rise * Math.sqrt(1 - u * u) + slope * (k + 0.5 - half);
			foot = Math.min(foot, base(from + k) - crown + 0.49 - curve[k]);
		}
		int[] out = new int[width];
		for (int k = 0; k < width; k++) {
			out[k] = (int) Math.round(foot + curve[k]);
		}
		return out;
	}

	/** Which way an arch falls at one of its blocks: -1, 1 or 0 where it is level or at a single highest block. */
	private static int falls(int[] under, int k) {
		if (peak(under, k)) {
			return 0;
		}
		int toPier = 2 * k < under.length - 1 ? -1 : 1;
		for (int side : new int[] {toPier, -toPier}) {
			int next = k + side;
			if (next < 0 || next >= under.length || under[next] < under[k]) {
				return side;
			}
		}
		return 0;
	}

	private static boolean peak(int[] under, int k) {
		return k > 0 && k < under.length - 1 && under[k - 1] < under[k] && under[k + 1] < under[k];
	}

	/**
	 * Lowest block of an arch. Its stairs sit one block lower than its level parts: a stair is cut out by half a block on
	 * the side of the crown, so next to a level part of the same height that part would hang below it like an extra layer.
	 */
	private static int lowest(int[] under, int k) {
		return falls(under, k) != 0 || peak(under, k) ? under[k] - 1 : under[k];
	}

	private interface Fill {
		/** What goes at a height, given how far above the edge of the arch it is. Null for nothing. */
		BlockState at(int a, int c, int y, int above);
	}

	/** Builds an arch across the whole width, with upside-down stairs that round off its edge. */
	private void vault(int[] opening, int[] under, Fill fill, Block edge) {
		int from = opening[0];
		int to = opening[1];
		for (int a = from; a <= to; a++) {
			int here = lowest(under, a - from);
			int falls = falls(under, a - from);
			for (int c = -railing; c <= railing; c++) {
				for (int y = here; y < base(a); y++) {
					BlockState state = fill.at(a, c, y, y - here);
					if (y == here && falls != 0) {
						state = Blueprint.under(edge == null ? steps(a, c, y) : edge, b.along(falls));
					}
					if (state != null) {
						b.put(a, c, y, state);
					}
				}
			}
		}
	}

	/** Solid piers between the openings, from the deck down to the bed. */
	private void piers(int[][] openings, int narrow, IntFunction<IntFunction<BlockState>> of) {
		for (int k = 0; k + 1 < openings.length; k++) {
			for (int a = openings[k][1] + 1; a < openings[k + 1][0]; a++) {
				for (int c = -railing + narrow; c <= railing - narrow; c++) {
					b.leg(a, c, base(a) - 1, of == null ? masonry(a, c) : of.apply(c));
				}
			}
		}
	}

	/** Cutwaters: buttresses that lean against a pier on both sides and step down towards the water. */
	private void buttresses(int[] piers, int below) {
		for (int a : piers) {
			for (int s = -1; s <= 1; s += 2) {
				int top = base(a) - below;
				int c = s * outside;
				b.put(a, c, top + 1, Blueprint.stairs(steps(a, c, top), b.side(-s)));
				b.leg(a, c, top, masonry(a, c));
				for (int d = -1; d <= 1; d += 2) {
					b.hang(a + d, c, top - 2, stone.wall.defaultBlockState());
					b.leg(a + d, c, top - 3, masonry(a + d, c));
				}
				c = s * (outside + 1);
				b.put(a, c, top - 2, Blueprint.stairs(steps(a, c, top - 2), b.side(-s)));
				b.leg(a, c, top - 3, masonry(a, c));
			}
		}
	}

	/** Stone buttons on the outside, like the ends of tie rods. */
	private void studs(int[][] openings, double share) {
		for (int a = 1; a < length - 1; a++) {
			for (int s = -1; s <= 1; s += 2) {
				for (int y = base(a) - 4; y <= base(a) + 1; y++) {
					BlockState wall = b.planned(a, s * railing, y);
					if (wall != null && wall.isSolidRender() && b.hash(a, s, y, 55) < share) {
						b.hang(a, s * outside, y, Blocks.STONE_BUTTON.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, b.side(s)));
					}
				}
			}
		}
	}

	/** A cascade of leaves over the side, widest at the top. */
	private void ivy(int a, int s, int drop, boolean flowers) {
		BlockState leaves = Blueprint.leaves(flowers ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES);
		for (int d = -1; d <= 1; d++) {
			if (a + d < 1 || a + d > length - 2) {
				continue;
			}
			int from = base(a + d) + (d == 0 ? 2 : b.hash(a + d, s, 0, 56) < 0.5 ? 1 : 0);
			int to = from - (d == 0 ? drop : (int) (b.hash(a + d, s, 0, 57) * drop * 0.7));
			for (int y = from; y >= to; y--) {
				b.hang(a + d, s * outside, y, y < from && b.hash(a + d, s, y, 58) < 0.25 ? Blueprint.leaves(Blocks.OAK_LEAVES) : leaves);
			}
			if (d == 0) {
				// It climbs onto the parapet too.
				int rail = from;
				while (b.planned(a, s * railing, rail) != null) {
					rail++;
				}
				if (b.planned(a, s * railing, rail - 1) != null) {
					// In place of the coping, so it does not float above a slab.
					b.put(a, s * railing, b.planned(a, s * railing, rail - 1).isSolidRender() ? rail : rail - 1, leaves);
				}
				if (drop > 3) {
					b.hang(a, s * (outside + 1), from - 2, leaves);
				}
			}
		}
	}

	/** Bushes against the foot of a pier on dry land. */
	private void bushes(int[] piers) {
		for (int a : piers) {
			if (b.floor[a] <= b.water) {
				continue;
			}
			for (int s = -1; s <= 1; s += 2) {
				for (int d = -2; d <= 2; d++) {
					for (int c = outside; c <= outside + 1; c++) {
						double roll = b.hash(a + d, s * c, 0, 59);
						if (roll < 0.55) {
							int tall = roll < 0.15 ? 3 : roll < 0.3 ? 2 : 1;
							b.plant(a + d, s * c, tall, base(a) - 3, y -> Blueprint.leaves(roll < 0.25 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
						}
					}
				}
			}
		}
	}

	/** Side wall that follows the deck in half steps, one block higher than where you walk. */
	private void sideWall(int a, int c) {
		int top = b.top[a] + 2;
		for (int y = base(a) + 1; 2 * (y + 1) <= top; y++) {
			b.put(a, c, y, body(a, c, y));
		}
		if (top % 2 != 0) {
			b.put(a, c, top / 2, stone.slab.defaultBlockState());
		}
	}

	// ---------------------------------------------------------------- stone bridges

	/** A round-backed bridge of mixed, weathered stone on stepped buttresses. */
	private void arch() {
		stoneDeck();
		abutments(2);
		int[][] openings = openings(length < 24 ? 20 : 15, 3, 2);
		for (int[] opening : openings) {
			vault(opening, underside(opening, 0.85, 1), (a, c, y, above) -> above <= 1 && Math.abs(c) == railing ? body(band, a, c, y) : body(a, c, y), band.stairs(0));
		}
		piers(openings, 0, null);
		int[] piers = piers(openings);
		buttresses(piers, 2);
		for (int a = 0; a < length; a++) {
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				fill(a, c, base(a), base(a));
				sideWall(a, c);
				// A coping of slabs and stairs, broken here and there.
				int next = Math.clamp(a - end(a), 0, length - 1);
				if (b.top[a] % 2 == 0 && b.top[next] > b.top[a] && in(a) > 0) {
					b.put(a, c, base(a) + 2, Blueprint.stairs(band.stairs(b.hash(a, c, 3, 54)), b.along(-end(a))));
				} else if (b.top[a] % 2 == 0 && in(a) > 0 && b.hash(a / 2, s, 0, 60) < 0.7) {
					b.put(a, c, base(a) + 2, band.slab.defaultBlockState());
				}
			}
		}
		for (int a : piers) {
			for (int s = -1; s <= 1; s += 2) {
				b.put(a, s * railing, base(a) + 1, body(a, s, base(a) + 1));
				b.put(a, s * railing, base(a) + 2, stone.accent);
				b.put(a, s * railing, base(a) + 3, Blueprint.lantern(false));
			}
		}
		newels(1, false);
		studs(openings, 0.09);
		bushes(piers);
	}

	/** An old bridge with a pierced parapet, taken over by leaves. */
	private void overgrown() {
		stoneDeck();
		abutments(2);
		int[][] openings = openings(10, 3, 2);
		for (int[] opening : openings) {
			vault(opening, underside(opening, 1, 1), (a, c, y, above) -> y == base(a) - 1 && Math.abs(c) == railing
				? null : above == 0 && Math.abs(c) == railing ? body(band, a, c, y) : body(a, c, y), null);
		}
		piers(openings, 0, null);
		for (int a = 0; a < length; a++) {
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				// A dark, recessed band under the parapet.
				b.put(a, c, base(a) - 1, in(a) < 2 ? body(a, c, base(a) - 1) : Blueprint.under(Blocks.DEEPSLATE_TILE_STAIRS, b.side(-s)));
				b.put(a, s * deckEdge, base(a) - 1, body(a, s * deckEdge, base(a) - 1));
				fill(a, c, base(a), base(a));
				int rail = base(a) + 1;
				if (b.half(a)) {
					fill(a, c, rail, rail);
					rail++;
				}
				b.put(a, c, rail, a % 2 == 0 ? body(a, c, rail) : stone.wall.defaultBlockState());
				b.put(a, c, rail + 1, in(a) > 0 && b.hash(a, c, 0, 61) < 0.12 ? Blocks.MOSS_CARPET.defaultBlockState() : stone.slab.defaultBlockState());
			}
		}
		int[] piers = piers(openings);
		for (int a : piers) {
			for (int s = -1; s <= 1; s += 2) {
				for (int d = -1; d <= 1; d++) {
					b.leg(a + d, s * outside, base(a) - 4, masonry(a + d, s * outside));
					b.put(a + d, s * outside, base(a) - 3, Blueprint.stairs(steps(a, s, d), b.side(-s)));
				}
				if (b.hash(a, s, 0, 62) < 0.75) {
					ivy(a, s, 4 + (int) (b.hash(a, s, 0, 63) * 4), b.hash(a, s, 0, 64) < 0.35);
				}
			}
		}
		for (int s = -1; s <= 1; s += 2) {
			for (int a = 2; a < length - 2; a += 5) {
				double roll = b.hash(a, s, 0, 65);
				if (roll < 0.4) {
					ivy(a + (int) (roll * 10), s, 2 + (int) (roll * 9), roll < 0.12);
				}
			}
		}
		newels(2, true);
		bushes(piers);
	}

	/** A level stone bridge with battlements on corbelled piers. */
	private void battlement() {
		stoneDeck();
		abutments(2);
		int[][] openings = openings(13, 3, 2);
		for (int[] opening : openings) {
			int[] under = underside(opening, 0.75, 1);
			vault(opening, under, (a, c, y, above) -> Math.abs(c) == railing && above == 0 ? band.trim : body(a, c, y), band.trimStairs);
		}
		piers(openings, 0, null);
		int[] piers = piers(openings);
		for (int a : piers) {
			// Each pier widens in steps towards the deck, and again at its foot.
			for (int d = -1; d <= 1; d++) {
				for (int s = -1; s <= 1; s += 2) {
					b.put(a + d, s * outside, base(a) - 1, Blueprint.under(steps(a, s, 1), b.side(-s)));
					b.put(a + d, s * outside, base(a) - 4, Blueprint.under(steps(a, s, 2), b.side(-s)));
					b.put(a + d, s * outside, base(a) - 3, d == 0 ? stone.accent : stone.trim);
					b.put(a + d, s * outside, base(a) - 2, Blueprint.stairs(steps(a, s, 3), b.side(-s)));
				}
			}
			for (int d = -2; d <= 2; d++) {
				for (int c = -outside; c <= outside; c++) {
					if (Math.abs(d) == 2 || Math.abs(c) == outside) {
						int column = a + d;
						int row = c;
						b.foot(column, c, 2, base(a) - 6, y -> stone.foot(b.patches(column, row, y)));
					}
				}
			}
		}
		merlons(5);
		cornice();
		newels(3, true);
		bushes(piers);
	}

	/** Upside-down stairs along both edges, under the parapet. */
	private void cornice() {
		for (int a = 1; a < length - 1; a++) {
			for (int s = -1; s <= 1; s += 2) {
				if (b.planned(a, s * outside, base(a)) == null) {
					b.put(a, s * outside, base(a), Blueprint.under(band.trimStairs, b.side(-s)));
				}
			}
		}
	}

	/** Battlements: raised blocks with steps on both sides, and low walls between them. */
	private void merlons(int period) {
		int middle = (length - 1) / 2;
		for (int a = 0; a < length; a++) {
			// Counted from the middle, so both ends match.
			int out = 2 * a < length - 1 ? middle - a : a - (length - 1 - middle);
			int spot = Math.floorMod(out + 1, period);
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				fill(a, c, base(a), base(a));
				int y = base(a) + 1;
				if (b.half(a)) {
					fill(a, c, y, y);
					y++;
				}
				if (spot == 1) {
					b.put(a, c, y, (out + 1) / period % 2 == 0 ? stone.accent : band.trim);
					b.put(a, c, y + 1, band.slab.defaultBlockState());
				} else if (spot == 0 || spot == 2) {
					int inwards = out == 0 && spot != 1 ? 0 : spot == 0 ? 1 : -1;
					b.put(a, c, y, Blueprint.stairs(steps(a, c, y), b.along(inwards * (2 * a < length - 1 ? -1 : 1))));
				} else {
					b.put(a, c, y, b.half(a) ? stone.slab.defaultBlockState() : stone.wall.defaultBlockState());
				}
			}
		}
	}

	/** A long, calm bridge: low arches, square piers with turrets, and twin stone rails between them. */
	private void viaduct() {
		stoneDeck();
		abutments(3);
		int[][] openings = openings(15, 3, 3);
		for (int[] opening : openings) {
			vault(opening, underside(opening, 0.5, 1), (a, c, y, above) -> above == 0 && Math.abs(c) == railing ? band.trim : body(a, c, y), band.trimStairs);
		}
		piers(openings, 0, null);
		int[] piers = piers(openings);
		for (int a = 0; a < length; a++) {
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				fill(a, c, base(a), base(a));
				int y = base(a) + 1;
				if (b.half(a)) {
					fill(a, c, y, y);
					y++;
				}
				// A low kerb, a dark slit, and a rounded rail on top.
				b.put(a, c, y, in(a) % 3 == 0 ? stone.wall.defaultBlockState() : stone.slab.defaultBlockState());
				b.put(a, c, y + 1, band.slab.defaultBlockState());
				if (in(a) % 3 != 0) {
					b.put(a, c, y, stone.wall.defaultBlockState());
				}
				b.put(a, s * outside, base(a), Blueprint.topSlab(band.slab));
			}
		}
		for (int a : piers) {
			for (int s = -1; s <= 1; s += 2) {
				turret(a, s, 3);
			}
		}
		newels(3, true);
		bushes(piers);
	}

	/** A pilaster on the face of a pier that rises above the rail and ends in a cap. */
	private void turret(int a, int s, int height) {
		int deck = base(a);
		for (int d = -1; d <= 1; d++) {
			b.leg(a + d, s * outside, deck - 3, masonry(a + d, s * outside));
			b.put(a + d, s * outside, deck - 2, body(a + d, s * outside, deck - 2));
			b.put(a + d, s * outside, deck - 1, band.trim);
			b.put(a + d, s * (outside + 1), deck - 1, Blueprint.under(band.trimStairs, b.side(-s)));
			for (int y = deck; y <= deck + height; y++) {
				for (int c = railing; c <= outside; c++) {
					boolean cap = y == deck + height;
					b.put(a + d, s * c, y, cap ? d == 0 ? band.trim : Blueprint.stairs(band.trimStairs, b.along(-d)) : body(a + d, s * c, y));
				}
			}
			b.put(a + d, s * (outside + 1), deck, Blueprint.stairs(steps(a, s, d), b.side(-s)));
		}
		b.put(a, s * outside, deck + 1, stone.accent);
		b.put(a, s * railing, deck + height + 1, stone.slab.defaultBlockState());
		b.put(a, s * outside, deck + height + 1, Blueprint.lantern(false));
	}

	/** Slim piers and tall round arches with open corners, for deep valleys. */
	private void aqueduct() {
		stoneDeck();
		abutments(2);
		int[][] openings = openings(19, 3, 2);
		Direction.Axis along = b.ahead.getAxis();
		for (int[] opening : openings) {
			int[] under = underside(opening, 1, 3);
			int from = opening[0];
			int to = opening[1];
			vault(opening, under, (a, c, y, above) -> {
				int next = Math.clamp(a + falls(under, a - from), from, to);
				int thick = Math.max(2, under[a - from] - under[next - from] + 1);
				if (above < thick) {
					// Two ribs with a darker web between them.
					return Math.abs(c) == railing ? body(band, a, c, y) : above == 0 ? null : body(stone.contrast(), a, c, y);
				}
				if (y >= base(a) - 1) {
					return body(a, c, y);
				}
				// Lattice in the open corners.
				return Math.abs(c) == deckEdge ? frame.fence.defaultBlockState() : null;
			}, null);
		}
		int[] piers = piers(openings);
		piers(openings, 0, null);
		for (int a : piers) {
			for (int s = -1; s <= 1; s += 2) {
				// A strip of timber runs up the face of each pier between two stone corners.
				b.leg(a, s * railing, base(a) - 3, y -> frame.log);
				for (int d = -1; d <= 1; d += 2) {
					b.leg(a + d, s * outside, base(a) - 9, masonry(a + d, s * outside));
					b.put(a + d, s * outside, base(a) - 8, Blueprint.stairs(steps(a, s, d), b.side(-s)));
				}
				b.put(a, s * outside, base(a) - 8, Blueprint.under(stone.trimStairs, b.side(-s)));
			}
		}
		for (int a = 0; a < length; a++) {
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				// A warm band of wood under a crenellated parapet.
				b.put(a, c, base(a), frame.strippedBeam(along));
				b.put(a, c, base(a) - 1, body(a, c, base(a) - 1));
				if (in(a) > 0) {
					b.put(a, s * outside, base(a) - 1, in(a) % 2 == 0 ? Blueprint.under(steps(a, c, 0), b.side(-s)) : Blueprint.topSlab(stone.slab));
					b.put(a, s * outside, base(a), Blueprint.lid(frame.trapdoor, b.side(s), true));
				}
				int y = base(a) + 1;
				fill(a, c, y, y);
				if (b.half(a)) {
					fill(a, c, ++y, y);
				}
				if (in(a) % 3 == 1) {
					fill(a, c, y + 1, y + 1);
					b.put(a, c, y + 2, stone.slab.defaultBlockState());
				} else if (in(a) % 12 == 6) {
					b.put(a, c, y + 1, Blueprint.lantern(false));
				}
			}
		}
		newels(3, true);
	}

	/** The great bridge: round arches in light stone against dark walls, lantern towers, and railings that hang between them. */
	private void grand() {
		Masonry dark = stone.contrast();
		stoneDeck();
		abutments(3);
		int[][] openings = openings(17, 3, 3);
		for (int[] opening : openings) {
			vault(opening, underside(opening, 0.9, 1), (a, c, y, above) -> Math.abs(c) < railing ? body(a, c, y) : above <= 1 ? stone.trim : body(dark, a, c, y), stone.trimStairs);
			// A lamp hangs under the crown of each arch.
			int middle = (opening[0] + opening[1]) / 2;
			int[] under = underside(opening, 0.9, 1);
			int crown = lowest(under, middle - opening[0]);
			if (crown - b.below(middle) > 5) {
				b.put(middle, 0, crown - 1, Blocks.IRON_CHAIN.defaultBlockState());
				b.put(middle, 0, crown - 2, Blueprint.lantern(true));
			}
		}
		piers(openings, 0, null);
		int[] piers = piers(openings);
		int[] towers = new int[piers.length + 2];
		towers[0] = 1;
		System.arraycopy(piers, 0, towers, 1, piers.length);
		towers[towers.length - 1] = length - 2;
		for (int a = 0; a < length; a++) {
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				b.put(a, c, base(a), stone.trim);
				b.put(a, c, base(a) - 1, body(dark, a, c, base(a) - 1));
				// A deep cornice: brackets below, a smooth ledge above.
				if (in(a) > 0) {
					b.put(a, s * outside, base(a) - 1, a % 2 == 0 ? Blueprint.under(steps(a, c, 0), b.side(-s)) : Blueprint.topSlab(stone.slab));
					b.put(a, s * outside, base(a), Blueprint.stairs(stone.trimStairs, b.side(-s)));
				}
			}
		}
		for (int a : piers) {
			for (int s = -1; s <= 1; s += 2) {
				// Dark oak columns on a wide stone foot.
				b.put(a, s * outside, base(a) - 1, stone.accent);
				b.leg(a, s * outside, base(a) - 2, y -> frame.log);
				for (int d = -2; d <= 2; d++) {
					for (int c = railing; c <= outside + 1; c++) {
						if (Math.abs(d) < 2 || c < outside + 1) {
							int column = a + d;
							int row = s * c;
							b.leg(column, row, Math.min(b.below(a) + (c == outside + 1 || Math.abs(d) == 2 ? 1 : 2), base(a) - 4), y -> stone.foot(b.patches(column, row, y)));
						}
					}
				}
			}
		}
		for (int k = 0; k + 1 < towers.length; k++) {
			for (int s = -1; s <= 1; s += 2) {
				hangingRail(towers[k], towers[k + 1], s);
			}
		}
		for (int a : towers) {
			for (int s = -1; s <= 1; s += 2) {
				lanternTower(a, s * railing);
			}
		}
		bushes(piers);
	}

	private static final int TOWER = 6;

	/** The railing sags from tower to tower. Slim walls carry it. */
	private void hangingRail(int from, int to, int s) {
		int c = s * railing;
		int before = Integer.MIN_VALUE;
		for (int a = from + 1; a < to; a++) {
			double t = 2.0 * (a - from) / (to - from) - 1;
			double line = b.top[from] + (b.top[to] - b.top[from]) * (double) (a - from) / (to - from);
			int half = (int) Math.round(Math.max(line, b.top[a]) + 4 + (2 * TOWER - 5) * t * t);
			int y = Math.floorDiv(half, 2);
			// Whole blocks where it is steep and at every other half step, so that each piece touches the next one and its post.
			boolean whole = half % 2 != 0 || before != Integer.MIN_VALUE && Math.abs(half - before) >= 2 || Math.min(a - from, to - a) == 1;
			b.put(a, c, y, whole ? body(a, c, y) : stone.slab.defaultBlockState());
			before = half;
			for (int post = base(a) + 1; post < y; post++) {
				if (post == base(a) + 1 || Math.min(a - from, to - a) % 2 == 0) {
					b.put(a, c, post, stone.wall.defaultBlockState());
				}
			}
		}
	}

	private void lanternTower(int a, int c) {
		int y = base(a) + 1;
		for (int up = 0; up < TOWER; up++) {
			b.put(a, c, y + up, up == 2 ? stone.accent : up == TOWER - 1 ? stone.trim : body(a, c, y + up));
		}
		for (int d = -1; d <= 1; d += 2) {
			if (a + d >= 0 && a + d < length) {
				b.put(a + d, c, y, body(a + d, c, y));
				b.put(a + d, c, y + 1, Blueprint.stairs(steps(a, c, d), b.along(-d)));
				b.put(a + d, c, y + TOWER - 1, Blueprint.under(stone.trimStairs, b.along(-d)));
			}
		}
		// The lantern room: a light behind wooden lattice, under a stone cap.
		int light = y + TOWER;
		b.put(a, c, light, Blocks.SHROOMLIGHT.defaultBlockState());
		b.put(a, c, light + 1, stone.trim);
		b.put(a, c, light + 2, stone.wall.defaultBlockState());
		for (int d = -1; d <= 1; d += 2) {
			b.put(a + d, c, light, Blueprint.shutter(frame.trapdoor, b.along(d)));
			b.put(a + d, c, light + 1, Blueprint.stairs(stone.trimStairs, b.along(-d)));
			b.put(a, c + d, light + 1, Blueprint.stairs(stone.trimStairs, b.side(-d)));
			b.put(a, c + d, light - 1, Blueprint.under(stone.trimStairs, b.side(-d)));
		}
	}

	/** A flat stone deck on pairs of columns with heads and feet. */
	private void columns() {
		stoneDeck();
		abutments(1);
		int[][] openings = openings(8, 1, 1);
		int[] piers = piers(openings);
		boolean single = b.hash(0, 0, 0, 66) < 0.4;
		for (int a : piers) {
			for (int c = -outside; c <= outside; c++) {
				b.put(a, c, base(a) - 1, Math.abs(c) == outside ? Blueprint.under(steps(a, c, 0), b.side(-c)) : stone.trim);
			}
			for (int c = -deckEdge; c <= deckEdge; c += single ? deckEdge : 2 * deckEdge) {
				int row = c;
				b.leg(a, c, base(a) - 2, y -> stone == Masonry.SLATE ? Blocks.POLISHED_TUFF.defaultBlockState() : b.hash(a, row, y, 67) < 0.3 ? body(a, row, y) : stone.trim);
				for (int d = -1; d <= 1; d += 2) {
					// The head of the column, and its foot.
					b.put(a + d, c, base(a) - 2, Blueprint.under(steps(a, c, d), b.along(-d)));
					b.put(a, c + d, base(a) - 2, Blueprint.under(steps(a, c, d), b.side(-d)));
					int column = a + d;
					int beside = c + d;
					b.foot(column, c, 1, base(a) - 4, y -> stone.foot(b.hash(column, row, y, 68)));
					b.foot(a, beside, 1, base(a) - 4, y -> stone.foot(b.hash(column, beside, y, 68)));
				}
			}
		}
		for (int a = 0; a < length; a++) {
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				fill(a, c, base(a), base(a));
				int y = base(a) + 1;
				if (b.half(a)) {
					fill(a, c, y, y);
					y++;
				}
				boolean post = Arrays.binarySearch(piers, a) >= 0;
				if (post) {
					b.put(a, c, y, stone.trim);
					b.put(a, c, y + 1, in(a) % 2 == 0 ? Blueprint.lantern(false) : stone.slab.defaultBlockState());
				} else {
					b.put(a, c, y, stone.wall.defaultBlockState());
				}
				if (in(a) > 0 && !post) {
					b.put(a, c, base(a) - 1, Blueprint.under(steps(a, c, 5), b.side(-s)));
				}
			}
		}
		newels(2, true);
		bushes(piers);
	}

	// ---------------------------------------------------------------- small bridges

	/** For brooks and ditches: a few slabs of stone or some boards between two stone sills. */
	private void small() {
		boolean boards = b.hash(0, 0, 0, 69) < 0.6;
		for (int a = 0; a < length; a++) {
			boolean sill = in(a) == 0;
			for (int c = -deckEdge; c <= deckEdge; c++) {
				BlockState block = sill ? body(a, c, base(a)) : boards ? Math.abs(c) == deckEdge ? frame.strippedBeam(b.ahead.getAxis()) : wood.planks : b.hash(a, c, 0, 70) < 0.6 ? stone.trim : body(a, c, base(a));
				surface(a, c, block, boards && !sill ? slabOf(wood) : stone.slab);
			}
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				if (sill) {
					b.bank(a, c, base(a), masonry(a, c));
					b.put(a, c, base(a) + 1, stone.wall.defaultBlockState());
					b.put(a, c, base(a) + 2, a == 0 == s > 0 ? Blueprint.lantern(false) : stone.slab.defaultBlockState());
				} else if (boards) {
					b.put(a, c, base(a), Blueprint.under(frame.stairs, b.side(-s)));
					if (length > 6) {
						b.put(a, c, base(a) + 1, wood.fence.defaultBlockState());
					}
				} else {
					b.put(a, c, base(a), Blueprint.under(steps(a, c, 0), b.side(-s)));
				}
			}
		}
		abutments(1);
	}

	private static Block slabOf(Timber wood) {
		return wood.slab.getBlock();
	}

	// ---------------------------------------------------------------- wooden bridges

	private void boards(int a, double odd) {
		for (int c = -deckEdge; c <= deckEdge; c++) {
			boolean other = b.hash(a, c, 0, 71) < odd;
			surface(a, c, other ? frame.planks : wood.planks, slabOf(other ? frame : wood));
		}
	}

	/** Feet of stone under the ends of a wooden bridge. */
	private void sills() {
		for (int a = 0; a < length; a += length - 1) {
			for (int c = -railing; c <= railing; c++) {
				b.bank(a, c, base(a) - 1, masonry(a, c));
			}
		}
	}

	/** Heavy timber on pairs of tall posts, tied and braced, for wide water. */
	private void timber() {
		Direction.Axis along = b.ahead.getAxis();
		Direction.Axis across = b.right.getAxis();
		sills();
		int[][] openings = openings(8, 1, 1);
		int[] posts = piers(openings);
		for (int a = 0; a < length; a++) {
			boards(a, 0.16);
			for (int s = -1; s <= 1; s += 2) {
				b.put(a, s * railing, base(a), frame.beam(along));
				b.put(a, s * outside, base(a), Blueprint.lid(frame.trapdoor, b.side(s), true));
				int y = base(a) + 1;
				if (b.half(a)) {
					b.put(a, s * railing, y++, slabOf(frame).defaultBlockState());
				}
				b.put(a, s * railing, y, b.half(a) || in(a) % 4 != 2 ? wood.fence.defaultBlockState() : Blueprint.gate(wood.gate, b.side(s)));
			}
		}
		for (int a : posts) {
			int y = base(a);
			for (int c = -outside - 1; c <= outside + 1; c++) {
				b.put(a, c, y - 1, frame.beam(across));
			}
			for (int s = -1; s <= 1; s += 2) {
				b.leg(a, s * railing, y - 2, h -> frame.log);
				// Arms curve out from each post to the deck.
				for (int d = -1; d <= 1; d += 2) {
					b.put(a + d, s * railing, y - 1, frame.strippedBeam(along));
					b.put(a + d, s * railing, y - 2, Blueprint.under(frame.stairs, b.along(-d)));
					b.put(a + 2 * d, s * railing, y - 1, Blueprint.under(frame.stairs, b.along(-d)));
				}
				// Struts from the ends of the cross beam back to the post.
				b.put(a, s * outside, y - 2, Blueprint.under(frame.stairs, b.side(-s)));
				int rail = b.half(a) ? y + 2 : y + 1;
				b.put(a, s * railing, rail, frame.log);
				b.put(a, s * railing, rail + 1, frame.log);
				b.put(a, s * railing, rail + 2, slabOf(frame).defaultBlockState());
				b.put(a, s * outside, rail + 1, frame.fence.defaultBlockState());
				b.put(a, s * outside, rail, Blueprint.lantern(true));
				// Stone boots where the posts meet the bed.
				for (int d = -1; d <= 1; d += 2) {
					int column = a + d;
					b.foot(column, s * railing, 1, y - 4, h -> stone.foot(b.hash(column, railing, h, 72)));
				}
			}
			// Cross ties below, clear of boats.
			for (int tie = y - 7; tie > b.water + 3 && tie > b.floor[a] + 1; tie -= 6) {
				for (int c = -deckEdge; c <= deckEdge; c++) {
					b.put(a, c, tie, frame.strippedBeam(across));
				}
				for (int s = -1; s <= 1; s += 2) {
					b.put(a, s * deckEdge, tie + 1, Blueprint.stairs(frame.stairs, b.side(s)));
					b.put(a, s * deckEdge, tie - 1, Blueprint.under(frame.stairs, b.side(s)));
				}
			}
		}
		for (int a = 0; a < length; a += length - 1) {
			for (int s = -1; s <= 1; s += 2) {
				b.put(a, s * railing, base(a) + 1, frame.log);
				b.put(a, s * railing, base(a) + 2, Blueprint.lantern(false));
			}
		}
	}

	/** A garden on a bridge: hedges in planters, lantern posts, gates for railings, and glow berries underneath. */
	private void flowers() {
		Direction.Axis along = b.ahead.getAxis();
		sills();
		int[] posts = piers(openings(9, 1, 1));
		for (int a = 0; a < length; a++) {
			boards(a, 0.1);
			for (int s = -1; s <= 1; s += 2) {
				b.put(a, s * railing, base(a), frame.beam(along));
				if (in(a) > 0) {
					b.put(a, s * railing, base(a) - 1, Blueprint.under(wood.stairs, b.side(-s)));
				}
				if (b.half(a)) {
					b.put(a, s * railing, base(a) + 1, slabOf(frame).defaultBlockState());
				}
			}
		}
		for (int s = -1; s <= 1; s += 2) {
			for (int a = 1; a < length - 1; a++) {
				int spot = Math.floorMod(in(a) + (s > 0 ? 0 : 4), 9);
				int rail = base(a) + (b.half(a) ? 2 : 1);
				int c = s * railing;
				BlockState blossom = Blueprint.leaves(Blocks.FLOWERING_AZALEA_LEAVES);
				if (spot >= 2 && spot <= 4) {
					// The hedge fills the rail and a box that sticks out over the side.
					b.put(a, c, rail, blossom);
					b.put(a, s * outside, base(a), frame.beam(along));
					b.put(a, s * outside, base(a) + 1, blossom);
					if (rail > base(a) + 1) {
						b.put(a, s * outside, rail, blossom);
					}
					b.put(a, s * (outside + 1), base(a), Blueprint.shutter(wood.trapdoor, b.side(s)));
					b.put(a, s * outside, base(a) - 1, spot == 3 ? frame.log : Blueprint.under(frame.stairs, b.along(spot == 2 ? a * 2 < length ? 1 : -1 : a * 2 < length ? -1 : 1)));
					if (spot == 3) {
						int hang = 1 + (int) (b.hash(a, s, 0, 73) * 3);
						for (int k = 1; k <= hang; k++) {
							boolean tip = k == hang;
							b.hang(a, s * outside, base(a) - 1 - k, (tip ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState().setValue(CaveVines.BERRIES, k % 2 == 1 || tip));
						}
					}
				} else if (spot == 6 || spot == 0) {
					b.put(a, c, rail, wood.fence.defaultBlockState());
					b.put(a, c, rail + 1, Blueprint.lantern(false));
				} else if (spot == 7 || spot == 8) {
					b.put(a, c, rail, Blueprint.gate(wood.gate, b.side(s)));
				} else {
					b.put(a, c, rail, wood.fence.defaultBlockState());
				}
			}
		}
		for (int a : posts) {
			for (int c = -railing; c <= railing; c++) {
				b.put(a, c, base(a) - 1, frame.beam(b.right.getAxis()));
			}
			for (int s = -1; s <= 1; s += 2) {
				b.leg(a, s * railing, base(a) - 2, y -> frame.log);
				for (int d = -1; d <= 1; d += 2) {
					b.put(a + d, s * railing, base(a) - 2, Blueprint.under(frame.stairs, b.along(-d)));
				}
			}
		}
		// Big log posts welcome you at each end.
		for (int a = 0; a < length; a += length - 1) {
			for (int s = -1; s <= 1; s += 2) {
				b.put(a, s * railing, base(a) + 1, frame.beam(b.right.getAxis()));
				b.put(a, s * outside, base(a) + 1, frame.beam(b.right.getAxis()));
				b.leg(a, s * outside, base(a), y -> frame.log);
				b.put(a, s * outside, base(a) + 2, Blueprint.lantern(false));
				b.put(a, s * railing, base(a) + 2, slabOf(frame).defaultBlockState());
			}
		}
	}

	/** A stepped roof on posts of stone and light wood, with flower boxes between them and lamps in the water. */
	private void covered() {
		Direction.Axis along = b.ahead.getAxis();
		Timber light = wood.dark() ? Timber.BIRCH : wood;
		Timber dark = light == wood ? frame : wood;
		sills();
		int[][] openings = openings(6, 1, 1);
		int[] posts = new int[openings.length + 1];
		posts[posts.length - 1] = length - 1;
		System.arraycopy(piers(openings), 0, posts, 1, openings.length - 1);
		int roof = 0;
		for (int a = 0; a < length; a++) {
			roof = Math.max(roof, base(a) + 5 + taller);
		}
		for (int a = 0; a < length; a++) {
			for (int c = -deckEdge; c <= deckEdge; c++) {
				surface(a, c, Math.abs(c) == deckEdge ? dark.planks : light.planks, slabOf(light));
			}
			for (int s = -1; s <= 1; s += 2) {
				b.put(a, s * railing, base(a), dark.beam(along));
				b.put(a, s * railing, base(a) - 1, Blueprint.under(dark.stairs, b.side(-s)));
				b.put(a, s * railing, roof - 1, light.strippedBeam(along));
			}
		}
		BlockState blossom = Blueprint.leaves(Blocks.FLOWERING_AZALEA_LEAVES);
		for (int k = 0; k < posts.length; k++) {
			int a = posts[k];
			for (int s = -1; s <= 1; s += 2) {
				int c = s * railing;
				int y = base(a);
				b.leg(a, c, y - 1, h -> h <= b.below(a) + 1 ? stone.foot(b.hash(a, c, h, 74)) : dark.log);
				b.put(a, c, y, stone.trim);
				b.put(a, c, y + 1, Blocks.STONE_BRICKS.defaultBlockState());
				for (int h = y + 2; h < roof - 1; h++) {
					b.put(a, c, h, light.stripped);
				}
				b.put(a, c, roof - 1, Blocks.STONE_BRICKS.defaultBlockState());
				b.put(a, s * outside, roof - 1, Blueprint.under(Blocks.STONE_BRICK_STAIRS, b.side(-s)));
				// Brackets under the eaves.
				for (int d = -1; d <= 1; d += 2) {
					if (a + d >= 0 && a + d < length) {
						b.put(a + d, c, roof - 2, Blueprint.under(light.stairs, b.along(-d)));
					}
				}
				if (k + 1 == posts.length) {
					continue;
				}
				int next = posts[k + 1];
				int middle = (a + next) / 2;
				for (int p = a + 1; p < next; p++) {
					int from = Math.min(p - a, next - p);
					int deck = base(p);
					if (from == 1) {
						b.put(p, c, deck + 1, dark.log);
						b.put(p, c, deck + 2, k % 2 == 0 == p < middle ? Blocks.POTTED_POPPY.defaultBlockState() : dark.slab);
					} else if (Math.abs(p - middle) <= (next - a) % 2) {
						b.put(p, c, deck + 1, blossom);
						b.put(p, s * outside, deck, blossom);
						b.hang(p, s * outside, deck - 1, blossom);
						b.put(p, s * outside, deck + 1, blossom);
					} else {
						b.put(p, c, deck + 1, Blueprint.gate(light.gate, b.side(s)));
					}
				}
				// Lamps on posts that stand in the water beside the bridge.
				int lamp = a + 1;
				b.leg(lamp, s * (outside + 1), base(lamp), h -> light.stripped);
				b.put(lamp, s * (outside + 1), base(lamp) + 1, Blueprint.lantern(false));
			}
			if (k > 0 && k + 1 < posts.length) {
				b.put(a, 0, roof - 1, Blueprint.lantern(true));
			}
			for (int c = -deckEdge; c <= deckEdge; c++) {
				if (c != 0) {
					b.put(a, c, roof - 1, Blueprint.topSlab(slabOf(light)));
				}
			}
		}
		for (int a = -1; a <= length; a++) {
			for (int c = -outside - 1; c <= outside + 1; c++) {
				int far = Math.abs(c);
				boolean gable = a == -1 || a == length;
				b.put(a, c, roof, far == outside + 1 ? Blueprint.lid(dark.trapdoor, b.side(c), false) : gable ? dark.slab : far == outside ? dark.slab : dark.planks);
				for (int step = 1; step <= deckEdge && !gable; step++) {
					int eaves = deckEdge + 1 - step;
					if (far <= eaves && (step == 1 || in(a) > 0)) {
						b.put(a, c, roof + step, far < eaves ? light.planks : Blueprint.stairs(step == 1 ? dark.stairs : light.stairs, b.side(-c)));
					}
				}
			}
		}
	}

	// ---------------------------------------------------------------- rope bridge

	/** How high above the deck the ropes start, and how high the towers reach. */
	private static final int ROPE_TOP = 12;
	private static final int ROPE_TOWER = 17;
	/** Height of the gate beam on a narrow bridge. The struts of a tower lean against it. */
	private static final int ROPE_GATE = 6;

	/** A sagging bridge of loose boards on dark ropes, between two tall timber towers that narrow to a pair of horns. */
	private void rope() {
		// Pale towers and dark ropes, so that the ropes stand out as lines.
		boolean dark = wood.dark();
		Timber pale = dark ? Timber.OAK : wood;
		Timber ropes = dark ? wood : wood.partner();
		for (int a = 0; a < length; a++) {
			for (int c = -deckEdge; c <= deckEdge; c++) {
				if (in(a) < 4) {
					surface(a, c, Math.abs(c) == deckEdge ? ropes.planks : pale.planks, slabOf(pale));
					continue;
				}
				double roll = b.hash(a, c, 0, 75);
				Timber board = b.hash(a / 2, 0, 0, 76) < 0.3 || roll < 0.12 ? ropes : pale;
				if (b.half(a)) {
					b.put(a, c, base(a) + 1, slabOf(board).defaultBlockState());
				} else {
					b.put(a, c, base(a), roll > 0.94 && Math.abs(c) < deckEdge ? Blueprint.lid(pale.trapdoor, b.ahead, true) : board.topSlab);
				}
			}
		}
		int first = base(0) + ROPE_TOP;
		int last = base(length - 1) + ROPE_TOP;
		int from = 1;
		int to = length - 2;
		int[] cable = new int[length];
		for (int a = from; a <= to; a++) {
			double t = (a - from) / (double) (to - from);
			double low = Math.abs(2 * t - 1);
			double line = first + (last - first) * t;
			double middle = base(length / 2) + 2;
			cable[a] = (int) Math.round(Math.max(base(a) + 2, middle + (line - middle) * low * low));
		}
		for (int s = -1; s <= 1; s += 2) {
			int c = s * railing;
			for (int a = from + 1; a < to; a++) {
				int deck = base(a) + (b.half(a) ? 1 : 0);
				b.put(a, c, deck, ropes.topSlab);
				b.put(a, c, deck + 1, ropes.fence.defaultBlockState());
				// The rope itself: one line that steps down without a break.
				int above = Math.max(cable[a], Math.max(cable[a - 1], cable[a + 1]));
				for (int y = Math.max(cable[a], deck + 2); y <= above; y++) {
					b.put(a, c, y, ropes.fence.defaultBlockState());
				}
				if (in(a) % 2 == 1) {
					// Every other block a rope holds the deck. They stand apart, so they stay single lines.
					for (int y = deck + 2; y < cable[a]; y++) {
						b.put(a, c, y, ropes.fence.defaultBlockState());
					}
				} else if (in(a) % 8 == 4 && cable[a] > deck + 3) {
					b.put(a, c, deck + 2, Blueprint.lantern(false));
				}
			}
		}
		for (int e = -1; e <= 1; e += 2) {
			ropeTower(e, pale, ropes);
			int a = e < 0 ? 0 : length - 1;
			for (int c = -outside; c <= outside; c++) {
				for (int d = 0; d < 4; d++) {
					if (d == 0 || Math.abs(c) == outside) {
						b.leg(a - e * d, c, base(a) - 1, masonry(a, c));
					}
				}
			}
			for (int c = -railing; c <= railing; c++) {
				// The deck of the tower rests on beams that reach back to the bank.
				b.put(a - 3 * e, c, base(a - 3 * e) - 1, ropes.beam(b.right.getAxis()));
				b.put(a - 4 * e, c, base(a - 4 * e) - 1, Blueprint.under(ropes.stairs, b.along(e)));
			}
		}
	}

	/** One tower: it stands on rocks, gets narrower twice, and leans on two struts that end in rocks as well. */
	private void ropeTower(int e, Timber pale, Timber ropes) {
		int end = e < 0 ? 0 : length - 1;
		int in = -e;
		int a = end + in;
		int y = base(end);
		int gate = ROPE_GATE + taller;
		// The tower narrows twice: from the railing to these two lanes.
		int waist = railing - 1;
		int horn = railing - 2;
		Direction.Axis across = b.right.getAxis();
		Direction.Axis along = b.ahead.getAxis();
		for (int s = -1; s <= 1; s += 2) {
			int c = s * railing;
			// Rocks around the foot.
			for (int d = -1; d <= 1; d++) {
				b.put(a + d, c, y, masonry(a + d, c).apply(y));
				b.put(a + d, s * outside, y, masonry(a + d, s * outside).apply(y));
			}
			b.put(a - 1, c, y + 1, Blueprint.stairs(stone.stairs(b.hash(a, c, y, 77)), b.along(1)));
			b.put(a + 1, c, y + 1, Blueprint.stairs(stone.stairs(b.hash(a, c, y, 77)), b.along(-1)));
			b.put(a, s * outside, y + 1, Blueprint.stairs(stone.stairs(b.hash(a, c, y, 77)), b.side(-s)));
			// Legs with their bark on up to the gate, bare above it.
			for (int up = 1; up <= 9; up++) {
				b.put(a, c, y + up, up < gate - 1 ? pale.log : pale.stripped);
			}
			b.put(a, c, y + 10, Blueprint.stairs(pale.stairs, b.side(-s)));
			for (int up = 8; up <= 14; up++) {
				b.put(a, s * waist, y + up, pale.stripped);
			}
			b.put(a, s * waist, y + 15, Blueprint.stairs(pale.stairs, b.side(-s)));
			for (int up = 13; up <= ROPE_TOWER; up++) {
				b.put(a, s * horn, y + up, up == ROPE_TOWER ? pale.planks : pale.stripped);
			}
			// Beam ends that stick out on all sides, two at the gate and one where the ropes start.
			for (int up = gate; up <= gate + 1; up++) {
				b.put(a, s * outside, y + up, up == gate ? pale.strippedBeam(across) : Blueprint.shutter(pale.trapdoor, b.side(s)));
			}
			for (int d = -1; d <= 1; d += 2) {
				b.put(a + d, c, y + gate, pale.strippedBeam(along));
				b.put(a + d, c, y + gate - 1, Blueprint.under(pale.stairs, b.along(-d)));
				b.put(a + d, s * waist, y + ROPE_TOP, ropes.beam(along));
			}
			b.put(a, c, y + ROPE_TOP, ropes.beam(across));
			b.put(a, c, y + ROPE_TOP - 1, Blueprint.under(ropes.stairs, b.side(-s)));
			b.put(a + in, c, y + ROPE_TOP, ropes.planks);
			b.put(a + in, c, y + ROPE_TOP + 1, Blueprint.lantern(false));

			// The struts, a stair of timber from the gate down to a heap of rocks.
			for (int k = 0; k <= gate + 3; k++) {
				int at = a + e * (2 + k);
				int h = y + gate - k;
				b.hang(at, c, h, pale.strippedBeam(along));
				b.hang(at, c, h - 1, Blueprint.under(pale.stairs, b.along(e)));
			}
			int heap = a + e * (gate + 1);
			for (int d = -1; d <= 2; d++) {
				for (int o = -1; o <= 1; o++) {
					int far = Math.abs(o) + (d < 0 || d > 1 ? 1 : 0);
					if (far < 2) {
						b.foot(heap + e * d, c + s * o, far == 0 ? 2 : 1, y + 3, masonry(heap + e * d, c + s * o));
					}
				}
			}
		}
		// Beams between the legs, each with a grille under it.
		grille(a, y + gate, deckEdge, pale, ropes, across, true);
		b.put(a, 0, y + gate - 2, Blueprint.lantern(true));
		grille(a, y + ROPE_TOP, horn, pale, ropes, across, false);
		for (int c = -horn; c <= horn; c++) {
			b.put(a, c, y + 9, ropes.fence.defaultBlockState());
		}
		for (int c = 1 - horn; c < horn; c++) {
			b.put(a, c, y + 14, pale.strippedBeam(across));
			b.put(a, c, y + 16, ropes.fence.defaultBlockState());
		}
	}

	/** A cross beam from -half to half, with dark trapdoors below. At the gate the corners are braced. */
	private void grille(int a, int y, int half, Timber pale, Timber ropes, Direction.Axis across, boolean gate) {
		for (int c = -half; c <= half; c++) {
			b.put(a, c, y, pale.strippedBeam(across));
			b.put(a, c, y - 1, gate && Math.abs(c) == half ? Blueprint.under(pale.stairs, b.side(c)) : gate && c == 0 ? ropes.fence.defaultBlockState()
				: Blueprint.shutter(ropes.trapdoor, b.ahead));
		}
	}
}
