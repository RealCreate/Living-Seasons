package net.livingseasons.client.dragonarmor;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.platform.NativeImage;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.mixin.ItemStackRenderStateAccessor;
import net.livingseasons.client.mixin.LayerRenderStateAccessor;
import net.livingseasons.client.mixin.SpriteContentsAccessor;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonTools;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The light on a tool with the dust of dragons in it: its edge shines in the colors of the kinds, one from the grip and the
 * other toward the tip, brighter with every level. It lies over the model that the tool has anyway, so it works for any flat
 * item, also from other mods.
 */
public final class EssenceGlow {
	/** What was worked out for the faces of a model. They are the same objects until the resources are loaded again. */
	private static final Map<ItemQuads, Map<DragonEssence, ItemQuads>> KNOWN = new MapMaker().weakKeys().makeMap();

	private EssenceGlow() {
	}

	public static void add(ItemStackRenderState out, ItemStack stack) {
		DragonEssence essence = DragonEssence.of(stack);
		if (essence.packed() == 0 || !DragonTools.fits(stack)) {
			return;
		}
		// Icons are drawn once and kept. This tells them apart.
		out.appendModelIdentityElement(essence);
		ItemStackRenderStateAccessor state = (ItemStackRenderStateAccessor) out;
		int there = state.livingseasons$activeLayers();
		for (int i = 0; i < there; i++) {
			LayerRenderStateAccessor from = (LayerRenderStateAccessor) state.livingseasons$layers()[i];
			ItemQuads quads = from.livingseasons$quads();
			if (quads.isEmpty()) {
				continue; // a trident in the hand, which is no flat item
			}
			ItemStackRenderState.LayerRenderState layer = out.newLayer();
			layer.setQuads(KNOWN.computeIfAbsent(quads, q -> new ConcurrentHashMap<>()).computeIfAbsent(essence, e -> light(quads)));
			// One tint for the half at the grip and one for the other.
			layer.tintLayers().add(tint(essence, 0));
			layer.tintLayers().add(tint(essence, 1));
			layer.setUsesBlockLight(from.livingseasons$usesBlockLight());
			layer.setItemTransform(from.livingseasons$itemTransform());
			layer.setLocalTransform(from.livingseasons$localTransform());
			layer.setExtents(from.livingseasons$extents());
			if (from.livingseasons$particleMaterial() != null) {
				layer.setParticleMaterial(from.livingseasons$particleMaterial());
			}
		}
	}

	private static int tint(DragonEssence essence, float at) {
		List<DragonKind> kinds = essence.kinds();
		DragonKind kind = at < 0.5f ? kinds.getFirst() : kinds.getLast();
		return ARGB.color(0.35f + 0.2f * essence.level(kind), EssenceLook.color(kind));
	}

	private static ItemQuads light(ItemQuads from) {
		TextureAtlasSprite light = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS).getSprite(LivingSeasons.id("item/essence_light"));
		List<BakedQuad> out = new ArrayList<>();
		for (BakedQuad quad : from.all()) {
			if (quad.direction().getAxis() == Direction.Axis.Z) {
				rim(quad, light, out);
			} else {
				Vector3f[] at = new Vector3f[4];
				for (int v = 0; v < 4; v++) {
					at[v] = new Vector3f(quad.position(v));
				}
				out.add(lit(quad, at, light));
			}
		}
		return ItemQuads.split(out);
	}

	/** Lights the outermost pixels on the front or the back of a flat item. */
	private static void rim(BakedQuad quad, TextureAtlasSprite light, List<BakedQuad> out) {
		TextureAtlasSprite sprite = quad.materialInfo().sprite();
		NativeImage image = ((SpriteContentsAccessor) sprite.contents()).livingseasons$image();
		int w = sprite.contents().width();
		int h = sprite.contents().height();
		// Which corner of the picture lies at each corner of the face.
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
			return; // a part of a picture, as on blocks
		}
		Vector3f x = new Vector3f(right).sub(origin);
		Vector3f y = new Vector3f(down).sub(origin);
		for (int py = 0; py < h; py++) {
			for (int px = 0; px < w; px++) {
				if (!solid(image, px, py, w, h) || solid(image, px - 1, py, w, h) && solid(image, px + 1, py, w, h) && solid(image, px, py - 1, w, h) && solid(image, px, py + 1, w, h)) {
					continue;
				}
				Vector3f[] at = new Vector3f[4];
				for (int i = 0; i < 4; i++) {
					at[i] = new Vector3f(origin).fma((px + u[i]) / w, x).fma((py + v[i]) / h, y);
				}
				out.add(lit(quad, at, light));
			}
		}
	}

	private static boolean solid(NativeImage image, int x, int y, int w, int h) {
		return x >= 0 && y >= 0 && x < w && y < h && ARGB.alpha(image.getPixel(x, y)) > 25;
	}

	/** A face that shines by itself, a hair above the one it lies on. */
	private static BakedQuad lit(BakedQuad q, Vector3f[] at, TextureAtlasSprite light) {
		float along = 0;
		for (Vector3f p : at) {
			along += (p.x + p.y) / 8;
			p.fma(0.002f, q.direction().step());
		}
		BakedQuad.MaterialInfo m = q.materialInfo();
		long uv = UVPair.pack(light.getU(0.5f), light.getV(0.5f));
		BakedQuad.MaterialInfo info = new BakedQuad.MaterialInfo(light, m.layer(), Sheets.translucentItemSheet(), Sheets.translucentItemGlintSheet(),
			Sheets.translucentItemGlintSpecialSheet(), along < 0.5f ? 0 : 1, m.shadeDirectionOverride(), 15);
		return new BakedQuad(at[0], at[1], at[2], at[3], uv, uv, uv, uv, q.direction(), info);
	}
}
