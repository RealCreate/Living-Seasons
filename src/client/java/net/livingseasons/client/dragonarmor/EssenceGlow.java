package net.livingseasons.client.dragonarmor;

import com.google.common.collect.MapMaker;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.mixin.ItemStackRenderStateAccessor;
import net.livingseasons.client.mixin.LayerRenderStateAccessor;
import net.livingseasons.client.mixin.SpriteContentsAccessor;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonTools;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Puts the look of the dragons, see {@link DragonBlade}, over the model that a tool has anyway. */
public final class EssenceGlow {
	/** The faces to draw, and the pictures that they get their colors from, in the same order as the colors. */
	private record Look(ItemQuads quads, List<DragonBlade> blades) {
	}

	/** What was worked out for the faces of a model. They are the same objects until the resources are loaded again. */
	private static final Map<ItemQuads, Map<DragonEssence, Look>> KNOWN = new MapMaker().weakKeys().makeMap();
	private static final Direction[] SIDES = {Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST};
	/** How far it lies above the tool, so that both don't flicker. */
	private static final float ABOVE = 0.002f;

	private EssenceGlow() {
	}

	public static void add(ItemStackRenderState out, ItemStack stack) {
		DragonEssence essence = DragonEssence.of(stack);
		if (essence.packed() == 0 || !DragonTools.fits(stack)) {
			return;
		}
		// Icons are drawn once and kept, unless they move. This tells them apart.
		out.appendModelIdentityElement(essence);
		if (essence.elder()) {
			out.setAnimated();
		}
		boolean tool = DragonTools.isTool(stack);
		boolean bow = stack.getItem() instanceof ProjectileWeaponItem;
		ItemStackRenderStateAccessor state = (ItemStackRenderStateAccessor) out;
		int there = state.livingseasons$activeLayers();
		for (int i = 0; i < there; i++) {
			LayerRenderStateAccessor from = (LayerRenderStateAccessor) state.livingseasons$layers()[i];
			ItemQuads quads = from.livingseasons$quads();
			if (quads.isEmpty()) {
				continue; // a trident in the hand, which is no flat item
			}
			Look look = KNOWN.computeIfAbsent(quads, q -> new ConcurrentHashMap<>()).computeIfAbsent(essence, e -> look(quads, e, tool, bow));
			ItemStackRenderState.LayerRenderState layer = out.newLayer();
			layer.setQuads(look.quads);
			look.blades.forEach(b -> b.tint(layer.tintLayers()));
			layer.setUsesBlockLight(from.livingseasons$usesBlockLight());
			layer.setItemTransform(from.livingseasons$itemTransform());
			layer.setLocalTransform(from.livingseasons$localTransform());
			layer.setExtents(from.livingseasons$extents());
			if (from.livingseasons$particleMaterial() != null) {
				layer.setParticleMaterial(from.livingseasons$particleMaterial());
			}
		}
	}

	private static Look look(ItemQuads from, DragonEssence essence, boolean tool, boolean bow) {
		TextureAtlasSprite light = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS).getSprite(LivingSeasons.id("item/essence_light"));
		// Each picture has a face on the front and one on the back.
		Map<TextureAtlasSprite, List<BakedQuad>> pictures = new LinkedHashMap<>();
		for (BakedQuad quad : from.all()) {
			if (quad.direction().getAxis() == Direction.Axis.Z) {
				pictures.computeIfAbsent(quad.materialInfo().sprite(), s -> new ArrayList<>()).add(quad);
			}
		}
		List<BakedQuad> out = new ArrayList<>();
		List<DragonBlade> blades = new ArrayList<>();
		int tints = 0;
		for (var entry : pictures.entrySet()) {
			SpriteContents contents = entry.getKey().contents();
			if (contents.width() != contents.height()) {
				continue;
			}
			DragonBlade blade = new DragonBlade(((SpriteContentsAccessor) contents).livingseasons$image(), contents.width(), essence, tool, bow, contents.name().getPath().endsWith("_in_hand"));
			for (BakedQuad quad : entry.getValue()) {
				Frame frame = Frame.of(quad, blade.size);
				if (frame != null) {
					face(frame, blade, tints, light, out);
					if (quad.direction() == Direction.SOUTH) {
						float back = quad.position(0).z();
						for (BakedQuad other : entry.getValue()) {
							back = Math.min(back, other.position(0).z());
						}
						sides(frame, back, blade, tints, light, out);
					}
				}
			}
			blades.add(blade);
			tints += blade.dyes.size();
		}
		return new Look(ItemQuads.split(out), blades);
	}

	/** Where the picture lies on a face: its upper left corner and the ways of a pixel to the right and down. */
	private record Frame(BakedQuad quad, float[] u, float[] v, Vector3f origin, Vector3f x, Vector3f y) {
		static @Nullable Frame of(BakedQuad quad, int size) {
			TextureAtlasSprite sprite = quad.materialInfo().sprite();
			float[] u = new float[4];
			float[] v = new float[4];
			Vector3fc origin = null;
			Vector3fc right = null;
			Vector3fc down = null;
			for (int i = 0; i < 4; i++) {
				u[i] = Math.round((UVPair.unpackU(quad.packedUV(i)) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()));
				v[i] = Math.round((UVPair.unpackV(quad.packedUV(i)) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()));
				if (u[i] == 0 && v[i] == 0) {
					origin = quad.position(i);
				} else if (v[i] == 0) {
					right = quad.position(i);
				} else if (u[i] == 0) {
					down = quad.position(i);
				}
			}
			if (origin == null || right == null || down == null) {
				return null; // a part of a picture, as on blocks
			}
			return new Frame(quad, u, v, new Vector3f(origin), new Vector3f(right).sub(origin).div(size), new Vector3f(down).sub(origin).div(size));
		}

		Vector3f at(float px, float py) {
			return new Vector3f(origin).fma(px, x).fma(py, y);
		}
	}

	/** The front or the back, with pixels of the same color in a row as one. */
	private static void face(Frame frame, DragonBlade blade, int tints, TextureAtlasSprite light, List<BakedQuad> out) {
		for (int y = 0; y < blade.size; y++) {
			for (int x = 0; x < blade.size; ) {
				int n = blade.number(x, y);
				int end = x + 1;
				while (n >= 0 && end < blade.size && blade.number(end, y) == n) {
					end++;
				}
				if (n >= 0) {
					Vector3f[] at = new Vector3f[4];
					for (int i = 0; i < 4; i++) {
						at[i] = frame.at(frame.u[i] == 0 ? x : end, y + frame.v[i]).fma(ABOVE, frame.quad.direction().step());
					}
					out.add(quad(frame.quad, at, frame.quad.direction(), tints + n, blade.dyes.get(n).lit(), light));
				}
				x = end;
			}
		}
	}

	/** The thin sides of what is painted, where nothing is next to it. */
	private static void sides(Frame frame, float back, DragonBlade blade, int tints, TextureAtlasSprite light, List<BakedQuad> out) {
		// Faces are seen from the side on which their corners go around in the same way as those of the front.
		Vector3fc[] f = {frame.quad.position(0), frame.quad.position(1), frame.quad.position(2)};
		boolean same = new Vector3f(f[1]).sub(f[0]).cross(new Vector3f(f[2]).sub(f[0])).z > 0;
		for (int y = 0; y < blade.size; y++) {
			for (int x = 0; x < blade.size; x++) {
				int n = blade.number(x, y);
				if (n < 0) {
					continue;
				}
				for (Direction way : SIDES) {
					int dx = way.getStepX();
					int dy = -way.getStepY();
					if (blade.number(x + dx, y + dy) >= 0 || blade.covered(x + dx, y + dy)) {
						continue;
					}
					Vector3f a = frame.at(dx > 0 ? x + 1 : x, dy > 0 ? y + 1 : y).fma(ABOVE, way.step());
					Vector3f b = frame.at(dx < 0 ? x : x + 1, dy < 0 ? y : y + 1).fma(ABOVE, way.step());
					a.z += ABOVE;
					b.z += ABOVE;
					Vector3f c = new Vector3f(b.x, b.y, back - ABOVE);
					Vector3f d = new Vector3f(a.x, a.y, back - ABOVE);
					boolean out1 = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).dot(way.step()) > 0;
					Vector3f[] at = out1 == same ? new Vector3f[]{a, b, c, d} : new Vector3f[]{d, c, b, a};
					out.add(quad(frame.quad, at, way, tints + n, blade.dyes.get(n).lit(), light));
				}
			}
		}
	}

	private static BakedQuad quad(BakedQuad like, Vector3f[] at, Direction way, int tint, boolean lit, TextureAtlasSprite light) {
		BakedQuad.MaterialInfo m = like.materialInfo();
		long uv = UVPair.pack(light.getU(0.5f), light.getV(0.5f));
		BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(light, m.layer(), m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), tint, m.shadeDirectionOverride(), lit ? 15 : m.lightEmission());
		return new BakedQuad(at[0], at[1], at[2], at[3], uv, uv, uv, uv, way, info);
	}
}
