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
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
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
import java.util.function.Function;

/** Puts the look of the dragons, see {@link DragonBlade}, over the model that a tool has anyway. */
public final class EssenceGlow {
	/** The faces to draw, and what they get their colors from, in the same order as the colors. */
	private record Part(ItemQuads quads, List<DragonBlade.Paint> paints) {
	}

	/** One picture of the tool with the faces that show it. */
	private record Picture(DragonBlade blade, List<BakedQuad> faces) {
	}

	/** The tool, and its flames, which are worked out when they are seen for the first time. */
	private record Look(List<Picture> pictures, Part body, Part[] flames, Vector3fc[] room) {
		Part flames(int frame) {
			if (flames[frame] == null) {
				flames[frame] = part(pictures, p -> p.blade.flames(frame), true);
			}
			return flames[frame];
		}
	}

	/** What was worked out for the faces of a model. They are the same objects until the resources are loaded again. */
	private static final Map<ItemQuads, Map<DragonEssence, Look>> KNOWN = new MapMaker().weakKeys().makeMap();
	private static final Direction[] SIDES = {Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST};
	/** How far it lies above the tool, so that both don't flicker. */
	private static final float ABOVE = 0.002f;

	/** Flames are as bright from all sides. */
	private static final RenderType FLAMES = RenderTypes.eyes(TextureAtlas.LOCATION_ITEMS);

	private EssenceGlow() {
	}

	public static void add(ItemStackRenderState out, ItemStack stack, ItemDisplayContext context) {
		DragonEssence essence = DragonEssence.of(stack);
		if (essence.packed() == 0 || !DragonTools.fits(stack)) {
			return;
		}
		// Icons are drawn once and kept, unless they move. This tells them apart.
		out.appendModelIdentityElement(essence);
		out.setAnimated();
		boolean icon = context == ItemDisplayContext.GUI;
		if (icon) {
			out.setOversizedInGui(true); // flames may reach a little out of a slot
		}
		int frame = (int) (Util.getMillis() / DragonBlade.FRAME_TIME % DragonBlade.FRAMES);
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
			for (Part part : new Part[]{look.body, look.flames(frame)}) {
				ItemStackRenderState.LayerRenderState layer = out.newLayer();
				layer.setQuads(part.quads);
				part.paints.forEach(p -> p.tint(layer.tintLayers()));
				layer.setUsesBlockLight(from.livingseasons$usesBlockLight());
				layer.setItemTransform(from.livingseasons$itemTransform());
				layer.setLocalTransform(from.livingseasons$localTransform());
				layer.setExtents(icon ? () -> look.room : from.livingseasons$extents());
				if (from.livingseasons$particleMaterial() != null) {
					layer.setParticleMaterial(from.livingseasons$particleMaterial());
				}
			}
		}
	}

	private static Look look(ItemQuads from, DragonEssence essence, boolean tool, boolean bow) {
		// Each picture has a face on the front and one on the back.
		Map<TextureAtlasSprite, List<BakedQuad>> faces = new LinkedHashMap<>();
		for (BakedQuad quad : from.all()) {
			if (quad.direction().getAxis() == Direction.Axis.Z) {
				faces.computeIfAbsent(quad.materialInfo().sprite(), s -> new ArrayList<>()).add(quad);
			}
		}
		List<Picture> pictures = new ArrayList<>();
		List<Vector3fc> room = new ArrayList<>();
		faces.forEach((sprite, quads) -> {
			SpriteContents contents = sprite.contents();
			if (contents.width() != contents.height()) {
				return;
			}
			DragonBlade blade = new DragonBlade(((SpriteContentsAccessor) contents).livingseasons$image(), contents.width(), essence, tool, bow, contents.name().getPath().endsWith("_in_hand"));
			pictures.add(new Picture(blade, quads));
			for (BakedQuad quad : quads) {
				Frame frame = Frame.of(quad, blade);
				if (frame != null) {
					room.add(frame.at(0, 0));
					room.add(frame.at(blade.size, blade.size));
				}
			}
		});
		return new Look(pictures, part(pictures, p -> p.blade.body, false), new Part[DragonBlade.FRAMES], room.toArray(Vector3fc[]::new));
	}

	private static Part part(List<Picture> pictures, Function<Picture, DragonBlade.Paint> what, boolean flames) {
		TextureAtlasSprite light = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS).getSprite(LivingSeasons.id("item/essence_light"));
		List<BakedQuad> out = new ArrayList<>();
		List<DragonBlade.Paint> paints = new ArrayList<>();
		int tints = 0;
		for (Picture picture : pictures) {
			DragonBlade blade = picture.blade;
			DragonBlade.Paint paint = what.apply(picture);
			for (BakedQuad quad : picture.faces) {
				Frame frame = Frame.of(quad, blade);
				if (frame != null) {
					face(frame, blade, paint, tints, light, flames, out);
					if (quad.direction() == Direction.SOUTH) {
						float back = quad.position(0).z();
						for (BakedQuad other : picture.faces) {
							back = Math.min(back, other.position(0).z());
						}
						sides(frame, back, blade, paint, tints, light, out);
					}
				}
			}
			paints.add(paint);
			tints += paint.dyes.size();
		}
		return new Part(ItemQuads.split(out), paints);
	}

	/** Where the picture lies on a face: its upper left corner, with the room for the flames, and the ways of a pixel to the right and down. */
	private record Frame(BakedQuad quad, float[] u, float[] v, Vector3f origin, Vector3f x, Vector3f y) {
		static @Nullable Frame of(BakedQuad quad, DragonBlade blade) {
			int size = blade.size - 2 * blade.room;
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
			Vector3f x = new Vector3f(right).sub(origin).div(size);
			Vector3f y = new Vector3f(down).sub(origin).div(size);
			return new Frame(quad, u, v, new Vector3f(origin).fma(-blade.room, x).fma(-blade.room, y), x, y);
		}

		Vector3f at(float px, float py) {
			return new Vector3f(origin).fma(px, x).fma(py, y);
		}
	}

	/** The front or the back, with pixels of the same color in a row as one. */
	private static void face(Frame frame, DragonBlade blade, DragonBlade.Paint paint, int tints, TextureAtlasSprite light, boolean clear, List<BakedQuad> out) {
		for (int y = 0; y < blade.size; y++) {
			for (int x = 0; x < blade.size; ) {
				int n = paint.number(x, y);
				int end = x + 1;
				while (n >= 0 && end < blade.size && paint.number(end, y) == n) {
					end++;
				}
				if (n >= 0) {
					Vector3f[] at = new Vector3f[4];
					for (int i = 0; i < 4; i++) {
						at[i] = frame.at(frame.u[i] == 0 ? x : end, y + frame.v[i]).fma(ABOVE, frame.quad.direction().step());
					}
					out.add(quad(frame.quad, at, frame.quad.direction(), tints + n, paint.dyes.get(n).lit(), light, clear));
				}
				x = end;
			}
		}
	}

	/** The thin sides of what is painted, where nothing is next to it. */
	private static void sides(Frame frame, float back, DragonBlade blade, DragonBlade.Paint paint, int tints, TextureAtlasSprite light, List<BakedQuad> out) {
		// Faces are seen from the side on which their corners go around in the same way as those of the front.
		Vector3fc[] f = {frame.quad.position(0), frame.quad.position(1), frame.quad.position(2)};
		boolean same = new Vector3f(f[1]).sub(f[0]).cross(new Vector3f(f[2]).sub(f[0])).z > 0;
		for (int y = 0; y < blade.size; y++) {
			for (int x = 0; x < blade.size; x++) {
				int n = paint.number(x, y);
				if (n < 0 || ARGB.alpha(paint.dyes.get(n).color()) < 255) {
					continue; // flames are thin sheets
				}
				for (Direction way : SIDES) {
					int dx = way.getStepX();
					int dy = -way.getStepY();
					if (paint.number(x + dx, y + dy) >= 0 || blade.covered(x + dx, y + dy)) {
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
					out.add(quad(frame.quad, at, way, tints + n, paint.dyes.get(n).lit(), light, false));
				}
			}
		}
	}

	private static BakedQuad quad(BakedQuad like, Vector3f[] at, Direction way, int tint, boolean lit, TextureAtlasSprite light, boolean clear) {
		BakedQuad.MaterialInfo m = like.materialInfo();
		long uv = UVPair.pack(light.getU(0.5f), light.getV(0.5f));
		int shine = lit ? 15 : m.lightEmission();
		BakedQuad.MaterialInfo info = clear ? new BakedQuad.MaterialInfo(light, ChunkSectionLayer.TRANSLUCENT, FLAMES, Sheets.translucentItemGlintSheet(), Sheets.translucentItemGlintSpecialSheet(), tint, m.shadeDirectionOverride(), shine)
			: new BakedQuad.MaterialInfo(light, m.layer(), m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), tint, m.shadeDirectionOverride(), shine);
		return new BakedQuad(at[0], at[1], at[2], at[3], uv, uv, uv, uv, way, info);
	}
}
