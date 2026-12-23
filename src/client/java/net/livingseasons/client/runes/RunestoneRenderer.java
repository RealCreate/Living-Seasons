package net.livingseasons.client.runes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.livingseasons.LivingSeasons;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RunestoneBlockEntity;
import net.livingseasons.season.SeasonClock;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The light of a runestone: its runes, the sign of the season on its narrow middle, and a crystal floating over the
 * crown. All of it glows in the color of the season once you have woken the stone, and hardly at all before.
 * Positions are those of tools/runestones/build_runestones.py, in sixteenths of a block.
 */
final class RunestoneRenderer implements BlockEntityRenderer<RunestoneBlockEntity, RunestoneRenderer.State> {
	private static final RenderType LIGHT = RenderTypes.eyes(LivingSeasons.id("textures/block/runestone/glow.png"));
	private static final float SHEET = 128f;
	/** Where the deep, main and light pixels lie on the sheet, as TONES in the script. */
	private static final int[] TONE_U = {0, 64, 0}, TONE_V = {0, 0, 64};
	private static final int[] ASLEEP = {0xFF8C98A6, 0xFFB8C4D0, 0xFFE4ECF4};
	/** Just above the stone and whatever grows on it. */
	private static final float LIFT = 0.16f;

	static final class State extends BlockEntityRenderState {
		RuneKind kind = RuneKind.RUNESTONE;
		float glow;
		float time;
		int season;
		final int[] colors = new int[3];
	}

	/** Something flat on all four sides: how far out, how high up, its size, and its place on the sheet. */
	private record Mark(float out, float y, int w, int h, int u, int v) {
	}

	private static final Mark[] RUNESTONE = {new Mark(6, 5, 12, 3, 0, 8), new Mark(6, 21, 12, 3, 0, 12)};
	private static final Mark[] GREAT = {new Mark(7, 8, 14, 3, 16, 8), new Mark(7, 34, 14, 3, 16, 12), new Mark(4, 14, 3, 3, 0, 16), new Mark(4, 28, 3, 3, 4, 16)};
	private static final Mark[] WAYSHRINE = {new Mark(3, 5, 3, 3, 0, 16)};

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public void extractRenderState(RunestoneBlockEntity stone, State state, float partial, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(stone, state, partial, camera, breaking);
		state.kind = stone.kind();
		state.glow = Mth.lerp(partial, stone.lastGlow, stone.glow);
		// Stones do not all pulse together.
		state.time = stone.age + partial + (stone.getBlockPos().hashCode() & 1023);
		state.season = SeasonClock.season().ordinal();
		for (int tone = 0; tone < 3; tone++) {
			state.colors[tone] = SeasonLight.color(tone);
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		float pulse = 0.82f + 0.18f * Mth.sin(state.time * 0.07f);
		float strength = Mth.lerp(state.glow, 0.13f, pulse);
		int[] light = new int[3];
		for (int tone = 0; tone < 3; tone++) {
			light[tone] = ARGB.color((int) (255 * strength), ARGB.srgbLerp(state.glow, ASLEEP[tone], state.colors[tone]));
		}
		int halo = ARGB.color((int) (95 * strength * state.glow), state.colors[SeasonLight.MAIN]);
		Mark[] marks = switch (state.kind) {
			case RUNESTONE -> RUNESTONE;
			case GREAT -> GREAT;
			case WAYSHRINE -> WAYSHRINE;
		};
		pose.pushPose();
		pose.translate(0.5f, 0f, 0.5f);
		pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
		for (int side = 0; side < 4; side++) {
			pose.pushPose();
			pose.rotateDegrees(Axis.YP, side * 90f);
			out.submitCustomGeometry(pose, LIGHT, (p, buffer) -> {
				for (Mark m : marks) {
					toned(p, buffer, -m.w / 2f, m.y, m.out + LIFT, m.w, m.h, m.u, m.v, light);
					if (state.glow > 0) {
						flat(p, buffer, -m.w / 2f - 1, m.y - 2, m.out + LIFT + 0.02f, m.w + 2, m.h + 4, 48, 48, 16, 16, halo);
					}
				}
				if (state.kind != RuneKind.WAYSHRINE) {
					float y = state.kind == RuneKind.GREAT ? 19 : 11;
					toned(p, buffer, -3.5f, y, 4 + LIFT, 7, 7, state.season * 8, 0, light);
					if (state.glow > 0) {
						flat(p, buffer, -5.5f, y - 2, 4 + LIFT + 0.02f, 11, 11, 48, 48, 16, 16, halo);
					}
				}
			});
			pose.popPose();
		}
		if (state.glow > 0.02f) {
			crystal(state, pose, out, light, halo, camera);
		}
		pose.popPose();
	}

	/** The crystal over the crown, or inside the shrine, and the runes that circle a great runestone. */
	private static void crystal(State state, PoseStack pose, SubmitNodeCollector out, int[] light, int halo, CameraRenderState camera) {
		float bob = Mth.sin(state.time * 0.06f);
		float size = (state.kind == RuneKind.GREAT ? 2.5f : state.kind == RuneKind.WAYSHRINE ? 1.7f : 1.7f) * Mth.sqrt(state.glow);
		float y = switch (state.kind) {
			case RUNESTONE -> 33.5f + bob * 0.8f;
			case GREAT -> 50f + bob;
			case WAYSHRINE -> 15f + bob * 0.4f;
		};
		pose.pushPose();
		pose.translate(0f, y, 0f);
		pose.pushPose();
		pose.rotate(camera.orientation);
		// In the lamp of a shrine the light is what you see between the columns.
		float wide = size * (state.kind == RuneKind.WAYSHRINE ? 3.2f : 2.4f);
		out.submitCustomGeometry(pose, LIGHT, (p, buffer) -> flat(p, buffer, -wide, -wide, 0, wide * 2, wide * 2, 48, 48, 16, 16, halo));
		pose.popPose();
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, state.time * 2.2f);
		int alpha = (int) (235 * state.glow);
		out.submitCustomGeometry(pose, LIGHT, (p, buffer) -> {
			for (int i = 0; i < 4; i++) {
				float a = i * Mth.HALF_PI, b = a + Mth.HALF_PI;
				float ax = Mth.cos(a) * size, az = Mth.sin(a) * size, bx = Mth.cos(b) * size, bz = Mth.sin(b) * size;
				for (int tone = 0; tone < 3; tone++) {
					// Every other side is a little darker, and so is the lower half.
					int bright = ARGB.color(alpha, ARGB.srgbLerp(i % 2 * 0.14f, state.colors[tone], 0xFF000000));
					int dark = ARGB.color(alpha, ARGB.srgbLerp(0.14f + i % 2 * 0.14f, state.colors[tone], 0xFF000000));
					facet(p, buffer, ax, az, bx, bz, size * 1.7f, tone, bright);
					facet(p, buffer, ax, az, bx, bz, -size * 1.7f, tone, dark);
				}
			}
		});
		pose.popPose();
		pose.popPose();
		if (state.kind != RuneKind.GREAT) {
			return;
		}
		for (int i = 0; i < 8; i++) {
			int rune = i;
			pose.pushPose();
			pose.rotateDegrees(Axis.YP, i * 45f - state.time * 0.8f);
			pose.translate(0f, 24f + Mth.sin(state.time * 0.05f + i * 1.7f) * 2.2f, 12.5f);
			out.submitCustomGeometry(pose, LIGHT, (p, buffer) -> {
				toned(p, buffer, -1.5f, -1.5f, 0, 3, 3, rune * 4, 20, light);
				toned(p, buffer, 1.5f, -1.5f, 0, -3, 3, rune * 4, 20, light);
			});
			pose.popPose();
		}
	}

	/** A sign in its three tones. */
	private static void toned(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float w, float h, int u, int v, int[] colors) {
		for (int tone = 0; tone < 3; tone++) {
			flat(pose, buffer, x, y, z, w, h, u + TONE_U[tone], v + TONE_V[tone], (int) Math.abs(w), (int) h, colors[tone]);
		}
	}

	private static void flat(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float w, float h, int u, int v, int uw, int vh, int color) {
		float u0 = u / SHEET, v0 = v / SHEET, u1 = (u + uw) / SHEET, v1 = (v + vh) / SHEET;
		vertex(pose, buffer, x, y, z, u0, v1, color);
		vertex(pose, buffer, x + w, y, z, u1, v1, color);
		vertex(pose, buffer, x + w, y + h, z, u1, v0, color);
		vertex(pose, buffer, x, y + h, z, u0, v0, color);
	}

	/** One of the eight sides of the crystal. Its tip is the fourth corner too. */
	private static void facet(PoseStack.Pose pose, VertexConsumer buffer, float ax, float az, float bx, float bz, float tip, int tone, int color) {
		float u0 = (44 + TONE_U[tone]) / SHEET, u1 = (48 + TONE_U[tone]) / SHEET, v0 = TONE_V[tone] / SHEET, v1 = (4 + TONE_V[tone]) / SHEET;
		boolean up = tip > 0;
		vertex(pose, buffer, up ? bx : ax, 0, up ? bz : az, u0, v1, color);
		vertex(pose, buffer, up ? ax : bx, 0, up ? az : bz, u1, v1, color);
		vertex(pose, buffer, 0, tip, 0, u1, v0, color);
		vertex(pose, buffer, 0, tip, 0, u0, v0, color);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int color) {
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(pose, 0f, 1f, 0f);
	}
}
