package net.livingseasons.client.people;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.PaintedTexture;
import net.livingseasons.work.BuildPayloads.Aim;
import net.livingseasons.work.BuildPayloads.Aimed;
import net.livingseasons.work.BuildPayloads.GrowPage;
import net.livingseasons.work.BuildPayloads.PlansAsk;
import net.livingseasons.work.BuildPayloads.PlansPage;
import net.livingseasons.work.BuildPayloads.SitePage;
import net.livingseasons.work.Builds;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.Blueprint.Spot;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The builder's book in the player's hand: which building is chosen, and where it would stand. */
public final class BuildPages {
	private static final int FAR = 48;
	/** The picture of a building in a book, larger than on the page so that it stays sharp. */
	static final int PICTURE_W = 480, PICTURE_H = 300;

	/** What the player has chosen to build. */
	static @Nullable Blueprint chosen;
	private static @Nullable Aimed aimed;
	private static @Nullable BlockPos asked;
	private static @Nullable Direction ahead;
	private static int waits;
	private static @Nullable PaintedTexture texture;
	private static @Nullable Blueprint shown;

	private BuildPages() {
	}

	static void init() {
		Builds.onUse = BuildPages::use;
		ClientPlayNetworking.registerGlobalReceiver(PlansPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof PlansScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new PlansScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(SitePage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof SiteScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new SiteScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(GrowPage.TYPE, (page, context) -> {
			if (ClientCompat.screen(context.client()) instanceof GrowScreen open) {
				open.update(page);
			} else {
				ClientCompat.setScreen(context.client(), new GrowScreen(page));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(Aimed.TYPE, (page, context) -> {
			if (page.begun()) {
				chosen = null;
				aimed = null;
				context.client().gui.hud.setOverlayMessage(Component.empty(), false);
			} else if (page.spot().print().equals(chosen)) {
				aimed = page;
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			chosen = null;
			aimed = null;
			HouseModel.forget();
		});
		ClientTickEvents.END_CLIENT_TICK.register(BuildPages::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(BuildPages::draw);
	}

	private static boolean isHeld(Minecraft mc) {
		return mc.player != null && mc.player.isHolding(Builds.BOOK);
	}

	public static void choose(Blueprint print) {
		chosen = print;
		aimed = null;
		asked = null;
	}

	private static void use(Player player) {
		if (chosen == null || player.isShiftKeyDown()) {
			WorkPages.ask(new PlansAsk());
		} else if (asked != null && ahead != null && aimed != null) {
			WorkPages.ask(new Aim(chosen, asked, ahead, true));
			waits = 0;
		}
	}

	private static void tick(Minecraft mc) {
		if (chosen == null || !isHeld(mc) || mc.level == null) {
			aimed = null;
			asked = null;
			return;
		}
		waits--;
		HitResult hit = mc.player.pick(FAR, 1, false);
		if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
			BlockPos at = block.getBlockPos().relative(block.getDirection());
			Direction to = mc.player.getDirection();
			// Now and then also when nothing has moved, as the world may have changed.
			if ((!at.equals(asked) || to != ahead) && waits <= 0 || waits < -40) {
				asked = at;
				ahead = to;
				waits = 3;
				WorkPages.ask(new Aim(chosen, at, to, false));
			}
		}
		if (aimed != null) {
			mc.gui.hud.setOverlayMessage(aimed.refused().isEmpty() ? Component.translatable("livingseasons.build.here", mc.options.keyUse.getTranslatedKeyMessage(), mc.options.keyShift.getTranslatedKeyMessage())
				: Component.translatable("livingseasons.build.refuse." + aimed.refused()).withStyle(ChatFormatting.RED), false);
		}
	}

	private static void draw(LevelSubmitContext context) {
		if (aimed == null) {
			return;
		}
		Spot spot = aimed.spot();
		HouseModel model = HouseModel.of(spot.print());
		boolean good = aimed.refused().isEmpty();
		Vec3 eye = context.levelState().cameraRenderState.pos;
		PoseStack stack = context.poseStack();
		stack.pushPose();
		stack.translate(spot.origin().getX() - eye.x, spot.origin().getY() - eye.y, spot.origin().getZ() - eye.z);
		stack.translate(0.5, 0, 0.5);
		stack.rotate(Axis.YP.rotationDegrees(degrees(spot.rotation())));
		stack.translate(-0.5, 0, -0.5);
		TextureAtlasSprite blank = Minecraft.getInstance().getModelManager().getBlockStateModelSet().getParticleMaterial(Blocks.CONCRETE.white().defaultBlockState()).sprite();
		context.submitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS), (pose, out) -> model.draw(pose, out, blank, good ? 0xFFF0FFE8 : 0xFFFF7060, 185));
		stack.popPose();
	}

	/** Blocks turn clockwise as seen from above, and the world the other way around. */
	private static float degrees(Rotation rotation) {
		return switch (rotation) {
			case NONE -> 0;
			case CLOCKWISE_90 -> -90;
			case CLOCKWISE_180 -> 180;
			case COUNTERCLOCKWISE_90 -> 90;
		};
	}

	/** The picture of a building, ready to be drawn. */
	static PaintedTexture picture(Blueprint print) {
		if (texture == null) {
			texture = new PaintedTexture(LivingSeasons.id("building"), PICTURE_W, PICTURE_H);
			shown = null;
		}
		if (!print.equals(shown)) {
			texture.paint(HouseModel.of(print).picture(PICTURE_W, PICTURE_H));
			shown = print;
		}
		return texture;
	}

	/** The page is closed. */
	static void closed() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}

	/** For tests: the picture of a building, as the page shows it. */
	public static int[] paint(Blueprint print, int w, int h) {
		return new HouseModel(print).picture(w, h);
	}

	/** For tests: whether a see-through building is shown, and why it can't be built there. */
	public static @Nullable String preview() {
		return aimed == null ? null : aimed.refused();
	}
}
