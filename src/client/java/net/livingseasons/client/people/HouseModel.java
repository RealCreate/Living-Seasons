package net.livingseasons.client.people;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.livingseasons.client.mixin.SpriteContentsAccessor;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.Blueprint.Part;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A building as it will look, before a single block of it stands: as a picture in the builder's book, and see-through in the world. */
final class HouseModel {
	/** One side of a block. Without a sprite it is of one color. */
	private record Side(float[] at, float @Nullable [] uv, @Nullable TextureAtlasSprite sprite, int color, Direction facing) {
	}

	private static final Map<Blueprint, HouseModel> MADE = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<Blueprint, HouseModel> eldest) {
			return size() > 24;
		}
	};
	/** From where the picture is taken: the front, its right side, and a little from above. */
	private static final double TURN = Math.toRadians(32), TILT = Math.toRadians(28);

	private final List<Side> sides = new ArrayList<>();
	private int @Nullable [] picture;

	static HouseModel of(Blueprint print) {
		return MADE.computeIfAbsent(print, HouseModel::new);
	}

	/** Other textures, or another world. */
	static void forget() {
		MADE.clear();
	}

	private HouseModel(Blueprint print) {
		Map<BlockPos, BlockState> blocks = new HashMap<>();
		for (Part part : print.drawing().parts()) {
			if (!part.state().isAir()) {
				blocks.put(part.pos(), part.state());
			}
		}
		Minecraft mc = Minecraft.getInstance();
		RandomSource random = RandomSource.create();
		List<BlockStateModelPart> parts = new ArrayList<>();
		blocks.forEach((pos, state) -> {
			parts.clear();
			random.setSeed(state.getSeed(pos));
			mc.getModelManager().getBlockStateModelSet().get(state).collectParts(random, parts);
			int before = sides.size();
			for (BlockStateModelPart part : parts) {
				for (Direction d : Direction.values()) {
					BlockState next = blocks.get(pos.relative(d));
					if (next == null || !next.isSolidRender() && !(next.getBlock() == state.getBlock() && !state.isSolidRender() && state.getShape(EmptyBlockGetter.INSTANCE, pos).equals(net.minecraft.world.phys.shapes.Shapes.block()))) {
						part.getQuads(d).forEach(q -> add(mc, pos, state, q));
					}
				}
				part.getQuads(null).forEach(q -> add(mc, pos, state, q));
			}
			if (sides.size() == before && !hidden(blocks, pos)) {
				// Drawn by the game in its own way: chests, bells and water. A plain box will do.
				var shape = state.getFluidState().isEmpty() ? state.getShape(EmptyBlockGetter.INSTANCE, pos) : net.minecraft.world.phys.shapes.Shapes.box(0, 0, 0, 1, 0.88, 1);
				int color = 0xFF000000 | state.getMapColor(EmptyBlockGetter.INSTANCE, pos).col;
				shape.toAabbs().forEach(box -> plain(box.move(pos), color));
			}
		});
	}

	private static boolean hidden(Map<BlockPos, BlockState> blocks, BlockPos pos) {
		return Arrays.stream(Direction.values()).allMatch(d -> blocks.get(pos.relative(d)) instanceof BlockState next && next.isSolidRender());
	}

	private void add(Minecraft mc, BlockPos pos, BlockState state, BakedQuad quad) {
		float[] at = new float[12], uv = new float[8];
		for (int i = 0; i < 4; i++) {
			Vector3fc v = quad.position(i);
			at[i * 3] = v.x() + pos.getX();
			at[i * 3 + 1] = v.y() + pos.getY();
			at[i * 3 + 2] = v.z() + pos.getZ();
			uv[i * 2] = UVPair.unpackU(quad.packedUV(i));
			uv[i * 2 + 1] = UVPair.unpackV(quad.packedUV(i));
		}
		int color = 0xFFFFFFFF;
		if (quad.materialInfo().isTinted()) {
			BlockTintSource tint = mc.getBlockColors().getTintSource(state, quad.materialInfo().tintIndex());
			color = tint == null ? color : 0xFF000000 | tint.color(state);
		}
		sides.add(new Side(at, uv, quad.materialInfo().sprite(), color, quad.direction()));
	}

	private void plain(AABB b, int color) {
		float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ, x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
		sides.add(new Side(new float[] {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, null, null, color, Direction.UP));
		sides.add(new Side(new float[] {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0}, null, null, color, Direction.NORTH));
		sides.add(new Side(new float[] {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, null, null, color, Direction.SOUTH));
		sides.add(new Side(new float[] {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1}, null, null, color, Direction.WEST));
		sides.add(new Side(new float[] {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}, null, null, color, Direction.EAST));
	}

	// ---------------------------------------------------------------- in the world

	/** Draws it see-through, placed and turned by the stack. */
	void draw(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite blank, int tint, int alpha) {
		for (Side s : sides) {
			int c = ARGB.color(alpha, ARGB.multiply(shade(s.color, light(s.facing)), tint));
			for (int i = 0; i < 4; i++) {
				float u = s.uv == null ? blank.getU(0.5f) : s.uv[i * 2], v = s.uv == null ? blank.getV(0.5f) : s.uv[i * 2 + 1];
				out.addVertex(pose, s.at[i * 3], s.at[i * 3 + 1], s.at[i * 3 + 2]).setColor(c).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
			}
		}
	}

	private static float light(Direction facing) {
		return switch (facing) {
			case UP -> 1f;
			case DOWN -> 0.5f;
			case NORTH, SOUTH -> 0.86f;
			default -> 0.66f;
		};
	}

	private static int shade(int color, float by) {
		return ARGB.color(ARGB.alpha(color), Math.round(ARGB.red(color) * by), Math.round(ARGB.green(color) * by), Math.round(ARGB.blue(color) * by));
	}

	// ---------------------------------------------------------------- as a picture

	/** Drawn twice as large and made smaller, so that edges are smooth. */
	private static final int FINE = 2;

	int[] picture(int w, int h) {
		if (picture == null || picture.length != w * h) {
			picture = paint(w, h);
		}
		return picture;
	}

	private int[] paint(int w, int h) {
		int wide = w * FINE, high = h * FINE;
		double sin = Math.sin(TURN), cos = Math.cos(TURN), up = Math.cos(TILT), down = Math.sin(TILT);
		// Across the picture, up in it, and away from the eye. The door looks at us, so x runs to the left.
		float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		float[][] flat = new float[sides.size()][];
		for (int n = 0; n < flat.length; n++) {
			float[] at = sides.get(n).at, out = flat[n] = new float[12];
			for (int i = 0; i < 4; i++) {
				double x = at[i * 3], y = at[i * 3 + 1], z = at[i * 3 + 2];
				double across = -x * cos + z * sin, deep = z * cos + x * sin;
				out[i * 3] = (float) across;
				out[i * 3 + 1] = (float) (-y * up - deep * down);
				out[i * 3 + 2] = (float) (deep * up - y * down);
				minX = Math.min(minX, out[i * 3]);
				maxX = Math.max(maxX, out[i * 3]);
				minY = Math.min(minY, out[i * 3 + 1]);
				maxY = Math.max(maxY, out[i * 3 + 1]);
			}
		}
		// Small things are not blown up to fill the page.
		float scale = Math.min(Math.min((wide - 8) / Math.max(1, maxX - minX), (high - 8) / Math.max(1, maxY - minY)), high / 7f);
		float left = (wide - (maxX - minX) * scale) / 2 - minX * scale, top = (high - (maxY - minY) * scale) / 2 - minY * scale;
		int[] pixels = new int[wide * high];
		float[] depth = new float[wide * high];
		Arrays.fill(depth, Float.MAX_VALUE);
		for (int n = 0; n < flat.length; n++) {
			float[] p = flat[n];
			for (int i = 0; i < 4; i++) {
				p[i * 3] = p[i * 3] * scale + left;
				p[i * 3 + 1] = p[i * 3 + 1] * scale + top;
			}
			Side s = sides.get(n);
			triangle(s, p, 0, 1, 2, pixels, depth, wide, high);
			triangle(s, p, 0, 2, 3, pixels, depth, wide, high);
		}
		int[] out = new int[w * h];
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int a = 0, r = 0, g = 0, b = 0;
				for (int k = 0; k < FINE * FINE; k++) {
					int c = pixels[(y * FINE + k / FINE) * wide + x * FINE + k % FINE];
					if (c != 0) {
						a++;
						r += ARGB.red(c);
						g += ARGB.green(c);
						b += ARGB.blue(c);
					}
				}
				out[y * w + x] = a == 0 ? 0 : ARGB.color(255 * a / (FINE * FINE), r / a, g / a, b / a);
			}
		}
		return out;
	}

	private static void triangle(Side s, float[] p, int a, int b, int c, int[] pixels, float[] depth, int wide, int high) {
		float ax = p[a * 3], ay = p[a * 3 + 1], bx = p[b * 3], by = p[b * 3 + 1], cx = p[c * 3], cy = p[c * 3 + 1];
		float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
		if (Math.abs(area) < 1e-4f) {
			return;
		}
		NativeImage image = s.sprite == null ? null : ((SpriteContentsAccessor) s.sprite.contents()).livingseasons$image();
		int size = s.sprite == null ? 0 : s.sprite.contents().width(), tall = s.sprite == null ? 0 : s.sprite.contents().height();
		float u0 = s.sprite == null ? 0 : s.sprite.getU0(), v0 = s.sprite == null ? 0 : s.sprite.getV0(), du = s.sprite == null ? 1 : s.sprite.getU1() - u0, dv = s.sprite == null ? 1 : s.sprite.getV1() - v0;
		float light = light(s.facing);
		int fromX = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx)))), toX = Math.min(wide - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
		int fromY = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, cy)))), toY = Math.min(high - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
		for (int y = fromY; y <= toY; y++) {
			for (int x = fromX; x <= toX; x++) {
				float px = x + 0.5f, py = y + 0.5f;
				float wb = ((px - ax) * (cy - ay) - (py - ay) * (cx - ax)) / area, wc = ((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / area, wa = 1 - wb - wc;
				if (wa < -1e-4f || wb < -1e-4f || wc < -1e-4f) {
					continue;
				}
				float z = wa * p[a * 3 + 2] + wb * p[b * 3 + 2] + wc * p[c * 3 + 2];
				int at = y * wide + x;
				if (z >= depth[at] - 1e-4f) {
					continue;
				}
				int color = s.color;
				if (image != null) {
					float u = (wa * s.uv[a * 2] + wb * s.uv[b * 2] + wc * s.uv[c * 2] - u0) / du, v = (wa * s.uv[a * 2 + 1] + wb * s.uv[b * 2 + 1] + wc * s.uv[c * 2 + 1] - v0) / dv;
					int texel = image.getPixel(Math.clamp((int) (u * size), 0, size - 1), Math.clamp((int) (v * tall), 0, tall - 1));
					if (ARGB.alpha(texel) < 100) {
						continue;
					}
					color = ARGB.multiply(texel | 0xFF000000, color);
				}
				depth[at] = z;
				pixels[at] = shade(color, light) | 0xFF000000;
			}
		}
	}
}
