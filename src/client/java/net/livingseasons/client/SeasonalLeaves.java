package net.livingseasons.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.SimpleUnbakedExtraModel;
import net.livingseasons.LivingSeasons;
import net.livingseasons.block.ModBlocks;
import net.livingseasons.client.mixin.SpriteContentsAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fall colors on the game's own leaf textures.
 *
 * A block tint can only darken a texture. Vanilla's leaf textures are mid gray (oak) or already colored
 * (cherry, azalea, pale oak, poplar), so tinting them gives muddy fall colors or none. While the block atlas is
 * loading, this makes a second copy of each leaf texture, from whichever resource pack is active: same
 * pixels, turned gray and brightened. Turning leaves are drawn with that copy and a tint, so any color works.
 *
 * To add a tree: a line in {@link #FALL}, a model in models/block/seasonal, and the
 * livingseasons:deciduous_leaves block tag if it should go bare in winter.
 *
 * Each of those models has the next one as its parent, and the bare branches block starts the chain. The
 * Fabric API for Minecraft 26.1 doesn't load the files of extra models, but the game always loads parents.
 */
public final class SeasonalLeaves {
	private SeasonalLeaves() {
	}

	/** Each tree's fall colors, first the one it turns to first. Patches within a tree end up anywhere along the list. */
	private static final Map<String, int[]> FALL = new LinkedHashMap<>();

	static {
		FALL.put("minecraft:oak_leaves", new int[]{0xFFF2B632, 0xFFEE8A24, 0xFFD8541F, 0xFFB93A22});
		FALL.put("minecraft:birch_leaves", new int[]{0xFFFFE04A, 0xFFFBC62F, 0xFFF0A62A});
		FALL.put("minecraft:dark_oak_leaves", new int[]{0xFFD9922F, 0xFFC0642A, 0xFF9C3F26, 0xFF8A5530});
		FALL.put("minecraft:cherry_leaves", new int[]{0xFFFFA544, 0xFFF46C35, 0xFFDC3B3A});
		FALL.put("minecraft:azalea_leaves", new int[]{0xFFF0D048, 0xFFE09A3C, 0xFFC5574A});
		FALL.put("minecraft:flowering_azalea_leaves", new int[]{0xFFF0D048, 0xFFE58A5A, 0xFFC94F6A});
		FALL.put("minecraft:pale_oak_leaves", new int[]{0xFFEBDDB4, 0xFFD6B98A, 0xFFB58F72});
		FALL.put("minecraft:red_poplar_leaves", new int[]{0xFFF0552F, 0xFFDC2F2B, 0xFFB3202A});
		FALL.put("minecraft:orange_poplar_leaves", new int[]{0xFFFFAC35, 0xFFF98526, 0xFFE2611F});
		FALL.put("minecraft:yellow_poplar_leaves", new int[]{0xFFFFE045, 0xFFFFC234, 0xFFF5A02C});
		// Biomes O' Plenty, when it is installed. Its conifers and tropical trees are in BlockColorsMixin.
		FALL.put("biomesoplenty:pink_maple_leaves", new int[]{0xFFF58A5A, 0xFFE8503C, 0xFFC92F3A});
		FALL.put("biomesoplenty:magenta_maple_leaves", new int[]{0xFFE8604A, 0xFFCC2F45, 0xFFA02048});
		FALL.put("biomesoplenty:purple_maple_leaves", new int[]{0xFFC9485A, 0xFFA02A4C, 0xFF7A2350});
		FALL.put("biomesoplenty:jacaranda_leaves", new int[]{0xFFF2D04A, 0xFFE0AE3A, 0xFFC08A3A});
		FALL.put("biomesoplenty:snowblossom_leaves", new int[]{0xFFFFD27A, 0xFFF5A05A, 0xFFE0705A});
		FALL.put("biomesoplenty:flowering_oak_leaves", new int[]{0xFFF2B632, 0xFFEE8A24, 0xFFD8541F, 0xFFB93A22});
		FALL.put("biomesoplenty:origin_oak_leaves", new int[]{0xFFFFD83A, 0xFFFFA82A, 0xFFF0641F});
		FALL.put("biomesoplenty:willow_leaves", new int[]{0xFFF0DC5A, 0xFFE0BE3E, 0xFFC79A3A});
		FALL.put("biomesoplenty:cypress_leaves", new int[]{0xFFD9A03A, 0xFFC4702E, 0xFF9C4A28});
	}

	/** One leaf block's seasonal look. */
	public static final class Look {
		public final int[] fall;
		/** Poplars wear their fall colors all year in vanilla. */
		public final boolean poplar;
		private final Identifier id;
		private final ExtraModelKey<BlockStateModel> model;
		/** Tint that makes the gray copy look like the original texture with a white tint. Null until the texture is loaded. */
		private volatile float @Nullable [] original;

		private Look(Identifier id, int[] fall) {
			this.id = id;
			this.fall = fall;
			this.poplar = id.getPath().endsWith("poplar_leaves");
			this.model = ExtraModelKey.create(id::toString);
		}

		public boolean ready() {
			return this.original != null;
		}

		/** How bright the gray copy is on average, from 0 to 1. */
		public float brightness() {
			float[] o = this.original;
			return o == null ? 1f : o[3];
		}

		/** The tint for the gray copy that matches the original texture drawn with {@code tint}. */
		public int matching(int tint) {
			float[] o = this.original;
			if (o == null) {
				return tint;
			}
			return ARGB.color(255, channel(ARGB.red(tint) * o[0]), channel(ARGB.green(tint) * o[1]), channel(ARGB.blue(tint) * o[2]));
		}

		/** The other way around: the tint with which the original texture is this color on average. */
		public int tintFor(int average) {
			float[] o = this.original;
			if (o == null) {
				return average;
			}
			return ARGB.color(255, channel(ARGB.red(average) / (o[0] * o[3])), channel(ARGB.green(average) / (o[1] * o[3])), channel(ARGB.blue(average) / (o[2] * o[3])));
		}

		private static int channel(float v) {
			return Math.clamp(Math.round(v), 0, 255);
		}
	}

	private static final Map<Block, Look> LOOKS = new IdentityHashMap<>();

	public static void init() {
		FALL.forEach((name, fall) -> {
			Identifier id = Identifier.parse(name);
			// Poplars only exist from Minecraft 26.3 on, other mods' leaves only with those mods.
			BuiltInRegistries.BLOCK.getOptional(id).ifPresent(block -> LOOKS.put(block, new Look(id, fall)));
		});
		ModelLoadingPlugin.register(context -> LOOKS.values().forEach(look ->
			context.addModel(look.model, SimpleUnbakedExtraModel.blockStateModel(LivingSeasons.id("block/seasonal/" + look.id.getPath())))));
	}

	public static @Nullable Look look(Block block) {
		return LOOKS.get(block);
	}

	public static Iterable<Block> blocks() {
		return LOOKS.keySet();
	}

	public static @Nullable BlockStateModel model(Look look) {
		return Minecraft.getInstance().getModelManager().getModel(look.model);
	}

	/** What to draw for a leaf block right now instead of its own model: bare branches, or its fall look. Null for its own. */
	public static @Nullable BlockStateModel seasonalModel(BlockStateModelSet models, BlockState state, BlockAndTintGetter level, BlockPos pos) {
		if (SeasonalColors.isBare(state, level, pos)) {
			return models.get(ModBlocks.BARE_BRANCHES.defaultBlockState());
		}
		Look look = SeasonalColors.seasonalLook(state, level, pos);
		return look == null ? null : model(look);
	}

	/** Adds the gray copies to the block atlas. Called while its sprites are being listed. */
	public static void addSprites(ResourceManager resources, SpriteSource.Output output) {
		for (Look look : LOOKS.values()) {
			Identifier source = look.id.withPrefix("block/");
			resources.getResource(SpriteSource.TEXTURE_ID_CONVERTER.idToFile(source)).ifPresent(resource -> {
				Identifier copy = LivingSeasons.id("block/seasonal/" + look.id.getPath());
				output.add(copy, loader -> {
					SpriteContents sprite = loader.loadSprite(copy, resource);
					if (sprite != null) {
						look.original = brighten(((SpriteContentsAccessor) sprite).livingseasons$image());
					}
					return sprite;
				});
			});
		}
	}

	/** Turns the image gray and stretches it to full brightness. Returns the original's average color relative to the result, and how bright the result is. */
	private static float[] brighten(NativeImage image) {
		int w = image.getWidth();
		int h = image.getHeight();
		int[] histogram = new int[256];
		int count = 0;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = image.getPixel(x, y);
				if (ARGB.alpha(p) > 10) {
					histogram[luminance(p)]++;
					count++;
				}
			}
		}
		// The brightest few pixels may clip, so one highlight doesn't keep the whole texture dark.
		int white = 255;
		for (int left = count / 25; white > 1 && (left -= histogram[white]) >= 0; white--) {
		}
		double r = 0, g = 0, b = 0, gray = 0;
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int p = image.getPixel(x, y);
				int v = Math.min(255, luminance(p) * 255 / white);
				if (ARGB.alpha(p) > 10) {
					r += ARGB.red(p);
					g += ARGB.green(p);
					b += ARGB.blue(p);
					gray += v;
				}
				image.setPixel(x, y, ARGB.color(ARGB.alpha(p), v, v, v));
			}
		}
		gray = Math.max(gray, 1);
		return new float[]{(float) (r / gray), (float) (g / gray), (float) (b / gray), (float) (gray / Math.max(count, 1) / 255)};
	}

	private static int luminance(int p) {
		return (ARGB.red(p) * 77 + ARGB.green(p) * 150 + ARGB.blue(p) * 29) >> 8;
	}
}
