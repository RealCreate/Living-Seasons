package net.livingseasons.client.ships;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.carts.CartLook;
import net.livingseasons.client.carts.Timber;
import net.livingseasons.ships.Ship;
import net.livingseasons.ships.ShipTier;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.phys.Vec3;

/**
 * Builds a ship out of planks, beams and cloth that wear the textures of blocks, like the carts. x is to the left, y up from
 * the keel and z ahead, in blocks.
 */
final class ShipShape extends Timber {
	private static final int SHADE = 0xFF9A948E;
	/** Rolled up sails and laid down masts are above everyone's heads. */
	private static final float PIVOT = 2.2f;

	private final ShipRenderState s;
	private final ShipTier tier;
	private final float len;
	private final float floor;
	private final int level;

	private ShipShape(ShipRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		super(pose, out, state.lightCoords);
		s = state;
		tier = state.look.tier();
		len = tier.length / 2;
		floor = tier.floor;
		level = tier.level();
	}

	static void draw(ShipRenderState state, PoseStack.Pose pose, VertexConsumer out) {
		new ShipShape(state, pose, out).ship();
	}

	private void ship() {
		hull();
		ends();
		deck();
		benches();
		oars();
		if (!s.carrying) {
			cargo();
		}
		for (ShipTier.Mast mast : tier.masts) {
			mast(mast);
		}
		if (tier.cannons() > 0) {
			cannon(1);
			cannon(-1);
		}
		lamps();
	}

	// --- The hull ---

	/** How much higher the sides are towards the ends. */
	private float sheer(float z) {
		float t = Math.abs(z) / len;
		float most = switch (tier) {
			case ROWBOAT -> 0.14f;
			case FISHING_BOAT -> 0.28f;
			case RIVER_BARGE -> 0.12f;
			case TRADING_SHIP -> 0.55f;
			case LONGSHIP -> 0.75f;
			case DRAGON_SHIP -> 0.95f;
		};
		return most * t * t * t;
	}

	private float top(float z) {
		return floor + tier.side + sheer(z);
	}

	/** The bottom rises to both ends. */
	private float keel(float z) {
		float t = Math.abs(z) / len;
		return 0.55f * tier.draft * t * t * t * t;
	}

	/** Half the width at a height: narrow at the keel, full near the top. */
	private float wide(float z, float y) {
		float t = Math.clamp((y - keel(z)) / (top(z) - keel(z)), 0, 1);
		float round = tier == ShipTier.RIVER_BARGE ? 0.88f : 0.5f;
		return tier.half(z) * (round + (1 - round) * (float) Math.pow(t, 0.55));
	}

	/** Planks that lap over each other, outside and inside, with a rail on top. */
	private void hull() {
		int parts = s.far ? 10 : Math.round(tier.length * 1.7f);
		int strakes = s.far ? 3 : 4 + level / 2;
		boolean fine = level >= 4;
		for (int i = 0; i < parts; i++) {
			float z0 = -len + tier.length * i / parts;
			float z1 = -len + tier.length * (i + 1) / parts;
			float u0 = z0 - (float) Math.floor(z0);
			float u1 = Math.min(1, u0 + z1 - z0);
			for (int j = 0; j < strakes; j++) {
				float a = j / (float) strakes, b = (j + 1) / (float) strakes;
				float ya0 = mix(z0, a), yb0 = mix(z0, b), ya1 = mix(z1, a), yb1 = mix(z1, b);
				float out = 0.022f * j;
				boolean band = j == strakes - 2 && level >= 5;
				int color = band ? WHITE : j % 2 == 0 ? DARK : WHITE;
				TextureAtlasSprite skin = band ? s.stripes : s.wood;
				float v0 = (j % 3) / 3f, v1 = v0 + 0.33f;
				for (int e = -1; e <= 1; e += 2) {
					float xa0 = e * (wide(z0, ya0) + out), xb0 = e * (wide(z0, yb0) + out), xa1 = e * (wide(z1, ya1) + out), xb1 = e * (wide(z1, yb1) + out);
					float in = e * 0.07f;
					if (e > 0) {
						quad(skin, color, xb1, yb1, z1, xa1, ya1, z1, xa0, ya0, z0, xb0, yb0, z0, u0, v0, u1, v1, true);
						quad(s.wood, DARK, xb0 - in, yb0, z0, xa0 - in, ya0, z0, xa1 - in, ya1, z1, xb1 - in, yb1, z1, u0, v0, u1, v1, true);
						if (j > 0) {
							// The lower edge of the plank, that lies over the one below.
							quad(s.wood, DARKER, xa0, ya0, z0, xa1, ya1, z1, xa1 - 0.03f, ya1, z1, xa0 - 0.03f, ya0, z0, u0, 0, u1, 0.1f);
						}
					} else {
						quad(skin, color, xb0, yb0, z0, xa0, ya0, z0, xa1, ya1, z1, xb1, yb1, z1, u0, v0, u1, v1, true);
						quad(s.wood, DARK, xb1 - in, yb1, z1, xa1 - in, ya1, z1, xa0 - in, ya0, z0, xb0 - in, yb0, z0, u0, v0, u1, v1, true);
						if (j > 0) {
							quad(s.wood, DARKER, xa1, ya1, z1, xa0, ya0, z0, xa0 + 0.03f, ya0, z0, xa1 + 0.03f, ya1, z1, u0, 0, u1, 0.1f);
						}
					}
				}
			}
			for (int e = -1; e <= 1; e += 2) {
				float x0 = e * (wide(z0, top(z0)) + 0.022f * strakes - 0.02f), x1 = e * (wide(z1, top(z1)) + 0.022f * strakes - 0.02f);
				beam(fine ? s.metal : s.wood, fine ? WHITE : DARKER, x0, top(z0) + 0.02f, z0, x1, top(z1) + 0.02f, z1, fine ? 0.1f : 0.09f);
			}
			// The bottom, that fish see.
			float w0 = wide(z0, keel(z0)), w1 = wide(z1, keel(z1));
			quad(s.wood, DARKER, w0, keel(z0), z0, w1, keel(z1), z1, -w1, keel(z1), z1, -w0, keel(z0), z0, u0, 0, u1, 1);
		}
		if (level >= 5 && !s.far) {
			int n = level == 5 ? 5 : 6;
			for (int e = -1; e <= 1; e += 2) {
				for (int i = 0; i < n; i++) {
					float z = -len * 0.5f + len * 0.88f * i / (n - 1);
					push();
					at.translate(e * (wide(z, top(z)) + 0.16f), top(z) - 0.1f, z);
					if (e < 0) {
						at.rotateY((float) Math.PI);
					}
					at.scale(1.15f);
					shield(s.wood, s.metal, i % 2 == 0 ? s.sail : s.stripes, i % 2 == 0 ? s.stripes : s.sail, false);
					pop();
				}
			}
		}
	}

	private float mix(float z, float t) {
		return keel(z) + (top(z) - keel(z)) * t;
	}

	/** What closes the hull in front and at the back. */
	private void ends() {
		if (tier == ShipTier.RIVER_BARGE) {
			for (int e = -1; e <= 1; e += 2) {
				float z = e * (len - 0.04f);
				float w = wide(z, top(z)) + 0.05f;
				box(s.wood, WHITE, -w, keel(z), z - 0.05f, w, top(z), z + 0.05f);
				box(s.wood, DARKER, -w - 0.03f, top(z) - 0.02f, z - 0.08f, w + 0.03f, top(z) + 0.07f, z + 0.08f);
				for (int f = -1; f <= 1; f += 2) {
					box(s.metal, WHITE, f * w * 0.6f - 0.05f, keel(z), z + (e > 0 ? 0.05f : -0.065f), f * w * 0.6f + 0.05f, top(z), z + (e > 0 ? 0.065f : -0.05f));
				}
			}
			return;
		}
		for (int e = -1; e <= 1; e += 2) {
			float thick = 0.09f + 0.022f * level;
			float z = e * (len - 0.02f);
			float up = top(z);
			beam(s.wood, DARK, 0, keel(z) - 0.02f, e * (len - 0.12f), 0, up + 0.12f, e * (len + 0.05f), thick);
			if (level >= 5) {
				neck(e > 0, up);
			} else {
				float more = level == 4 ? 0.75f : 0.16f + 0.1f * level;
				beam(s.wood, WHITE, 0, up + 0.05f, e * (len + 0.04f), 0, up + more, e * (len + 0.1f + more * 0.25f), thick);
				float cap = up + more, cz = e * (len + 0.1f + more * 0.25f);
				box(s.metal, WHITE, -thick * 0.62f, cap - 0.03f, cz - thick * 0.62f, thick * 0.62f, cap + 0.05f, cz + thick * 0.62f);
			}
		}
		if (tier == ShipTier.ROWBOAT) {
			// A flat stern.
			float z = -len + 0.16f;
			box(s.wood, WHITE, -tier.half(z), keel(z) + 0.05f, z - 0.04f, tier.half(z), top(z), z + 0.04f);
		}
	}

	/** A carved dragon that looks ahead, or the curl of its tail. */
	private void neck(boolean front, float up) {
		float f = front ? 1 : -1;
		float k = level == 5 ? 1.25f : 1.6f;
		push();
		at.translate(0, up - 0.1f, f * (len - 0.02f)).scale(k);
		float[][] bones = front
			? new float[][]{{0, 0}, {0.35f, 0.16f}, {0.7f, 0.22f}, {1f, 0.14f}, {1.2f, 0.12f}}
			: new float[][]{{0, 0}, {0.4f, 0.16f}, {0.8f, 0.24f}, {1.12f, 0.16f}, {1.28f, -0.03f}, {1.18f, -0.2f}, {1.02f, -0.17f}};
		for (int i = 0; i + 1 < bones.length; i++) {
			float thick = 0.21f - 0.018f * i;
			beam(s.wood, i % 2 == 0 ? WHITE : DARK, 0, bones[i][0], f * bones[i][1], 0, bones[i + 1][0], f * bones[i + 1][1], thick);
			if (!s.far) {
				float z = f * bones[i + 1][1], y = bones[i + 1][0], t = thick * 0.56f;
				box(s.metal, WHITE, -t, y - 0.02f, z - t, t, y + 0.02f, z + t);
			}
		}
		if (front) {
			at.translate(0, 1.24f, 0.12f).rotateX(0.18f).scale(1.45f);
			dragonHead(s.wood, s.metal, s.stripes, s.far);
		}
		pop();
	}

	// --- On deck ---

	private void deck() {
		int parts = s.far ? 8 : Math.round(tier.length * 1.4f);
		for (int i = 0; i < parts; i++) {
			float z0 = -len + 0.1f + (tier.length - 0.2f) * i / parts;
			float z1 = -len + 0.1f + (tier.length - 0.2f) * (i + 1) / parts;
			planks(z0, z1, floor, i % 2 == 0 ? WHITE : 0xFFE4DCD0);
		}
		float up = Ship.helmDeck(tier);
		if (up > 0) {
			float to = (float) tier.seats.getFirst().z + 0.5f;
			int n = 4;
			for (int i = 0; i < n; i++) {
				float z0 = -len + 0.2f + (to + len - 0.2f) * i / n;
				float z1 = -len + 0.2f + (to + len - 0.2f) * (i + 1) / n;
				planks(z0, z1, floor + up, i % 2 == 0 ? 0xFFE4DCD0 : WHITE);
			}
			float w = wide(to, floor + up) - 0.05f;
			box(s.wood, DARK, -w, floor, to - 0.05f, w, floor + up + 0.01f, to + 0.03f);
			box(s.wood, WHITE, -0.4f, floor, to + 0.03f, 0.4f, floor + up / 2, to + 0.25f);
		}
		// The oar it is steered with, on the right at the back, and the bar the helmsman holds.
		if (level >= 2) {
			float z = (float) tier.seats.getFirst().z - 0.35f;
			float x = -tier.half(z) - 0.13f;
			float rail = top(z);
			beam(s.wood, DARK, x + 0.03f, rail + 0.4f, z + 0.12f, x - 0.02f, -0.15f, z - 0.35f, 0.09f);
			push();
			at.translate(x - 0.02f, -0.15f, z - 0.36f).rotateX(-0.2f);
			box(s.wood, WHITE, -0.03f, -0.25f, -0.24f, 0.03f, 0.55f, 0.16f);
			pop();
			beam(s.wood, WHITE, x + 0.03f, rail + 0.36f, z + 0.12f, -0.25f, floor + up + 0.75f, z + 0.5f, 0.06f);
			box(s.metal, WHITE, x - 0.06f, rail - 0.03f, z - 0.07f, x + 0.12f, rail + 0.06f, z + 0.09f);
		}
	}

	private void planks(float z0, float z1, float y, int color) {
		float w0 = wide(z0, y) - 0.02f, w1 = wide(z1, y) - 0.02f;
		int n = Math.max(1, Math.round(tier.beam / 0.9f));
		for (int i = 0; i < n; i++) {
			float a = -1 + 2f * i / n, b = -1 + 2f * (i + 1) / n;
			quad(s.wood, color, a * w0, y, z0, a * w1, y, z1, b * w1, y, z1, b * w0, y, z0, 0, 0, Math.min(1, z1 - z0), 0.9f);
		}
	}

	private void benches() {
		float last = Float.NaN;
		for (int i = 0; i < tier.seats.size(); i++) {
			float z = (float) tier.seats.get(i).z;
			if (z == last) {
				continue;
			}
			last = z;
			float most = 0;
			for (Vec3 seat : tier.seats) {
				most = Math.max(most, seat.z == z ? (float) Math.abs(seat.x) : 0);
			}
			float y = floor + (i == 0 ? Ship.helmDeck(tier) : 0);
			float w = Math.min(level == 1 ? 9 : most + 0.36f, wide(z, y + 0.3f) - 0.06f);
			box(s.wood, WHITE, -w, y + 0.26f, z - 0.2f, w, y + 0.33f, z + 0.18f);
			for (int e = -1; e <= 1; e += 2) {
				box(s.wood, DARK, e * (w - 0.1f) - 0.05f, y, z - 0.14f, e * (w - 0.1f) + 0.05f, y + 0.26f, z + 0.12f);
			}
		}
	}

	private void oars() {
		int pairs = tier == ShipTier.ROWBOAT ? 1 : tier == ShipTier.LONGSHIP ? 5 : 0;
		// The crew rows until the sails are up, then the oars are lifted out of the water.
		float work = tier == ShipTier.ROWBOAT ? 1 : 1 - s.sails;
		double stroke = s.rowed ? s.gone / (tier == ShipTier.ROWBOAT ? 2.6 : 3.4) * Math.PI * 2 : 0;
		for (int i = 0; i < pairs; i++) {
			float z = pairs == 1 ? 0.3f : -1.7f + 0.85f * i;
			for (int e = -1; e <= 1; e += 2) {
				float reach = tier == ShipTier.ROWBOAT ? 1.35f : 2.2f;
				float sweep = (s.rowed ? (float) Math.cos(stroke) * 0.5f * work : tier == ShipTier.ROWBOAT ? -0.7f : 0) + 0.05f;
				float dip = s.rowed ? 0.26f + (float) Math.sin(stroke) * 0.2f * work - 0.42f * (1 - work) : tier == ShipTier.ROWBOAT ? 0.02f : -0.14f;
				push();
				at.translate(e * (wide(z, top(z)) + 0.08f), top(z) + 0.07f, z);
				if (e < 0) {
					at.rotateY((float) Math.PI);
				}
				at.rotateY(e * sweep).rotateZ(-dip);
				box(s.wood, WHITE, -0.55f, -0.03f, -0.03f, reach, 0.03f, 0.03f);
				box(s.wood, DARK, reach - 0.05f, -0.02f, -0.1f, reach + 0.5f, 0.02f, 0.1f);
				box(s.metal, WHITE, -0.05f, -0.05f, -0.05f, 0.05f, 0.05f, 0.05f);
				pop();
			}
		}
	}

	/** Barrels, crates, sacks and hay in the hold, more of them the fuller it is. */
	private void cargo() {
		int[] kinds = {0, 1, 2, 3, 1, 2, 0, 1};
		int[] order = {3, 4, 0, 7, 2, 5, 1, 6};
		ShipTier.Hold hold = tier.hold;
		boolean tiny = tier == ShipTier.ROWBOAT;
		int across = tiny ? 1 : 2, along = tiny ? 2 : 4;
		float cellX = hold.width() / across, cellZ = hold.length() / along;
		float size = Math.min(level >= 4 ? 0.85f : 0.72f, Math.min(cellX, cellZ) * 0.94f);
		int n = tiny ? (s.load + 3) / 4 : s.load;
		for (int i = 0; i < n; i++) {
			int cell = tiny ? i : order[i];
			push();
			at.translate(tiny ? 0 : (cell % 2 == 0 ? 0.42f : -0.42f) * cellX, floor, hold.from() + cellZ * (cell / across + 0.5f)).rotateY((cell * 37 % 11 - 5) * 0.035f);
			parcel(kinds[cell], size, s.wood, s.rope, s.barrelSide, s.barrelTop, s.hay, s.hayTop);
			if (level >= 5 && s.load > 6 && cell % 3 == 0) {
				at.translate(0, size * (kinds[cell] == 0 ? 1.1f : 0.86f), 0).rotateY(0.4f);
				parcel(1, size * 0.7f, s.wood, s.rope, s.barrelSide, s.barrelTop, s.hay, s.hayTop);
			}
			pop();
		}
	}

	private void cannon(int e) {
		float z = tier.cannonAt();
		float x = e * wide(z, top(z));
		float y = top(z) + 0.05f;
		box(s.wood, DARKER, x - 0.13f, y - 0.06f, z - 0.16f, x + 0.13f, y + 0.05f, z + 0.16f);
		box(s.metal, WHITE, x - 0.05f, y + 0.05f, z - 0.05f, x + 0.05f, y + 0.2f, z + 0.05f);
		push();
		at.translate(x, y + 0.3f, z);
		if (e < 0) {
			at.rotateY((float) Math.PI);
		}
		at.rotateZ(0.08f);
		box(s.iron, WHITE, -0.42f, -0.14f, -0.14f, 0.12f, 0.14f, 0.14f);
		box(s.iron, WHITE, 0.12f, -0.105f, -0.105f, 0.62f, 0.105f, 0.105f);
		box(s.metal, WHITE, 0.56f, -0.135f, -0.135f, 0.66f, 0.135f, 0.135f);
		box(s.metal, WHITE, 0.06f, -0.155f, -0.155f, 0.13f, 0.155f, 0.155f);
		box(s.metal, WHITE, -0.52f, -0.05f, -0.05f, -0.42f, 0.05f, 0.05f);
		box(s.iron, DARKER, 0.655f, -0.07f, -0.07f, 0.665f, 0.07f, 0.07f);
		pop();
	}

	private void lamps() {
		if (s.look.lamp() == CartLook.Lamp.NONE || level < 2) {
			return;
		}
		float swing = (float) Math.sin(s.ageInTicks * 0.09f) * 0.06f - (float) Math.toRadians(s.pitch);
		float back = -len + 0.32f;
		float up = top(back) + (level >= 4 ? 1.35f : 1.05f);
		for (int e = level >= 4 ? -1 : 1; e <= 1; e += 2) {
			float x = level >= 4 ? e * wide(back, top(back)) : wide(back, top(back));
			box(s.wood, DARK, x - 0.035f, top(back) - 0.1f, back - 0.035f, x + 0.035f, up, back + 0.035f);
			box(s.wood, DARK, x - 0.035f, up - 0.05f, back - 0.32f, x + 0.035f, up + 0.02f, back + 0.035f);
			lamp(s.lamp, x, up - 0.05f, back - 0.26f, swing, 0.8f + 0.05f * level);
		}
		if (level >= 4) {
			float z = level == 4 ? len + 0.42f : len - 0.75f;
			float y = level == 4 ? top(len) + 0.72f : top(z) + 0.95f;
			if (level == 4) {
				box(s.wood, DARK, -0.03f, y - 0.02f, len, 0.03f, y + 0.04f, z + 0.04f);
				lamp(s.lamp, 0, y - 0.02f, z, swing, 0.95f);
			} else {
				for (int e = -1; e <= 1; e += 2) {
					float x = e * wide(z, top(z));
					box(s.wood, DARK, x - 0.03f, top(z) - 0.1f, z - 0.03f, x + 0.03f, y, z + 0.03f);
					box(s.wood, DARK, x + (e > 0 ? 0 : -0.26f), y - 0.05f, z - 0.03f, x + (e > 0 ? 0.26f : 0), y, z + 0.03f);
					lamp(s.lamp, x + e * 0.22f, y - 0.05f, z, swing, 0.95f);
				}
			}
		}
	}

	// --- Masts and sails ---

	private void mast(ShipTier.Mast mast) {
		float thick = 0.1f + 0.025f * level;
		float pivot = floor + PIVOT;
		float high = mast.top() - pivot;
		float set = s.sails * (1 - s.down);
		box(s.wood, DARK, -thick / 2, 0.05f, mast.z() - thick / 2, thick / 2, pivot + 0.2f, mast.z() + thick / 2);
		box(s.metal, WHITE, -thick * 0.62f, floor, mast.z() - thick * 0.62f, thick * 0.62f, floor + 0.12f, mast.z() + thick * 0.62f);
		box(s.metal, WHITE, -thick * 0.75f, pivot - 0.12f, mast.z() - thick * 0.75f, thick * 0.75f, pivot, mast.z() + thick * 0.75f);
		push();
		at.translate(0, pivot, mast.z());
		if (s.down > 0) {
			at.rotateX(-s.down * 1.53f);
		}
		box(s.wood, WHITE, -thick / 2, 0, -thick / 2, thick / 2, high, thick / 2);
		box(s.metal, WHITE, -thick * 0.62f, high - 0.14f, -thick * 0.62f, thick * 0.62f, high - 0.06f, thick * 0.62f);
		pennant(high);
		float yard = high - 0.55f;
		push();
		at.translate(0, yard, thick * 0.5f + 0.07f);
		if (s.down > 0) {
			at.rotateZ(s.down * 1.5f);
		}
		float w = mast.sail() / 2;
		box(s.wood, DARK, -w - 0.2f, -0.05f, -0.05f, w + 0.2f, 0.06f, 0.06f);
		for (int e = -1; e <= 1; e += 2) {
			box(s.metal, WHITE, e * (w + 0.2f) - 0.04f, -0.065f, -0.065f, e * (w + 0.2f) + 0.04f, 0.075f, 0.075f);
		}
		sail(w, yard - 0.18f, set);
		pop();
		pop();
		if (s.down < 0.03f && !s.far) {
			// Ropes from the top to the sides.
			for (int e = -1; e <= 1; e += 2) {
				for (int i = 0; i < (level >= 4 ? 2 : 1); i++) {
					float z = mast.z() - 0.75f - 0.6f * i;
					beam(s.rope, ROPE, 0, mast.top() - 0.3f, mast.z(), e * wide(z, top(z)), top(z), z, 0.035f);
				}
			}
			if (mast == tier.masts.getFirst()) {
				beam(s.rope, ROPE, 0, mast.top() - 0.2f, mast.z(), 0, top(len) + 0.1f, len, 0.035f);
			}
		}
	}

	/** A square sail that hangs from its yard, rolled up at first, with the wind in it. */
	private void sail(float w, float high, float set) {
		float roll = 0.17f * (1 - set * 0.75f);
		if (set < 0.98f) {
			box(s.sail, WHITE, -w, -0.06f - roll, -0.02f, w, -0.04f, roll);
			for (int i = -2; i <= 2 && !s.far; i++) {
				float x = i * w * 0.42f;
				box(s.rope, ROPE, x - 0.025f, -0.075f - roll, -0.035f, x + 0.025f, 0.07f, roll + 0.015f);
			}
		}
		if (set < 0.03f) {
			return;
		}
		int across = 9, down = 8;
		float sway = (float) Math.sin(s.ageInTicks * 0.06f) * 0.05f;
		float deep = w * (0.34f + sway) * set;
		float drop = high * set;
		for (int i = 0; i < across; i++) {
			for (int j = 0; j < down; j++) {
				float a0 = i / (float) across, a1 = (i + 1) / (float) across, b0 = j / (float) down, b1 = (j + 1) / (float) down;
				boolean two = switch (s.look.pattern()) {
					case PLAIN -> false;
					case BANDS -> j % 2 == 1;
					case STRIPES -> i % 2 == 1;
					case CHECKS -> (i + j) % 2 == 1;
					case BORDER -> i == 0 || i == across - 1 || j == 0 || j == down - 1;
				};
				TextureAtlasSprite skin = two ? s.stripes : s.sail;
				float x0 = w * (1 - 2 * a0), x1 = w * (1 - 2 * a1);
				float y0 = -0.06f - drop * b0, y1 = -0.06f - drop * b1;
				float z00 = belly(a0, b0) * deep, z10 = belly(a1, b0) * deep, z01 = belly(a0, b1) * deep, z11 = belly(a1, b1) * deep;
				float u = i % 2 * 0.5f, v = j % 2 * 0.5f;
				// In front, then behind.
				quad(skin, WHITE, x1, y0, z10, x1, y1, z11, x0, y1, z01, x0, y0, z00, u, v, u + 0.5f, v + 0.5f, true);
				quad(skin, SHADE, x0, y0, z00 - 0.02f, x0, y1, z01 - 0.02f, x1, y1, z11 - 0.02f, x1, y0, z10 - 0.02f, u, v, u + 0.5f, v + 0.5f, true);
			}
		}
	}

	private static float belly(float a, float b) {
		return (float) (Math.sin(Math.PI * (0.12 + 0.76 * a)) * Math.sin(Math.PI * Math.pow(b, 0.8) * 0.86) + 0.12 * b);
	}

	/** The long flag at the top. */
	private void pennant(float high) {
		int n = s.far ? 2 : 6;
		float long_ = 0.5f + 0.14f * level;
		for (int i = 0; i < n; i++) {
			float a = i / (float) n, b = (i + 1) / (float) n;
			float xa = wave(a), xb = wave(b);
			float ha = 0.13f * (1 - a), hb = 0.13f * (1 - b);
			float za = -0.05f - long_ * a, zb = -0.05f - long_ * b;
			float y = high - 0.16f;
			quad(s.stripes, WHITE, xa, y + ha, za, xa, y - ha, za, xb, y - hb, zb, xb, y + hb, zb, 0, 0, 0.3f, 0.3f, true);
			quad(s.stripes, SHADE, xb - 0.01f, y + hb, zb, xb - 0.01f, y - hb, zb, xa - 0.01f, y - ha, za, xa - 0.01f, y + ha, za, 0, 0, 0.3f, 0.3f, true);
		}
	}

	private float wave(float t) {
		return (float) Math.sin(s.ageInTicks * 0.22f - t * 5) * 0.12f * t;
	}
}
