package net.livingseasons.client.storage;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.storage.Parcel;
import net.livingseasons.storage.PipeEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** What is on its way through a pipe. */
final class PipeRenderer implements BlockEntityRenderer<PipeEntity, PipeRenderer.State> {
	static final class State extends BlockEntityRenderState {
		final List<Moving> moving = new ArrayList<>();
		float turn;
	}

	/** Where something is, in blocks from the corner. Either an item or a liquid. */
	private record Moving(float x, float y, float z, boolean more, @Nullable ItemStackRenderState item, @Nullable Liquid liquid, Direction.@Nullable Axis along) {
	}

	private final ItemModelResolver items;

	PipeRenderer(BlockEntityRendererProvider.Context context) {
		items = context.itemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public int getViewDistance() {
		return 40;
	}

	@Override
	public void extractRenderState(PipeEntity pipe, State state, float partial, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(pipe, state, partial, camera, breaking);
		state.moving.clear();
		if (pipe.parcels().isEmpty()) {
			return;
		}
		state.turn = (pipe.getLevel().getGameTime() % 7200 + partial) * 2;
		for (Parcel p : pipe.parcels()) {
			float end = p.to == null ? 0.5f : 1f;
			float t = Math.min(end, (p.progress + (p.held || p.to == null && p.progress >= p.speed / 2 ? 0 : partial)) / p.speed);
			Direction side = t < 0.5f ? p.from : p.to;
			float out = Math.abs(t - 0.5f) - 0.02f * (p.id % 3);
			float x = 0.5f, y = 0.5f, z = 0.5f;
			if (side != null) {
				x += side.getStepX() * out;
				y += side.getStepY() * out;
				z += side.getStepZ() * out;
			}
			if (p.item.isBlank()) {
				if (!p.fluid.isBlank()) {
					state.moving.add(new Moving(x, y, z, false, null, Liquid.of(p.fluid, null, pipe.getBlockPos(), state.lightCoords), side == null ? null : side.getAxis()));
				}
				continue;
			}
			ItemStackRenderState item = new ItemStackRenderState();
			items.updateForTopItem(item, p.item.toStack(), ItemDisplayContext.FIXED, pipe.getLevel(), null, p.id);
			state.moving.add(new Moving(x, y, z, p.amount > 1, item, null, null));
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		for (Moving m : state.moving) {
			pose.pushPose();
			if (m.liquid != null) {
				pose.translate(m.x - 0.5f, m.y - 0.5f, m.z - 0.5f);
				float a = m.along == Direction.Axis.X ? 4.2f : 2.4f, b = m.along == Direction.Axis.Y ? 4.2f : 2.4f, c = m.along == Direction.Axis.Z ? 4.2f : 2.4f;
				m.liquid.box(pose, out, 8 - a, 8 - b, 8 - c, 8 + a, 8 + b, 8 + c);
				pose.popPose();
				continue;
			}
			pose.translate(m.x, m.y, m.z);
			pose.rotateDegrees(Axis.YP, state.turn);
			AABB box = m.item.getModelBoundingBox();
			double wide = Math.max(0.3, Math.max(box.maxX - box.minX, Math.max(box.maxY - box.minY, box.maxZ - box.minZ)));
			float size = (float) (0.3 / wide);
			pose.scale(size, size, size);
			m.item.submit(pose, out, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			if (m.more) {
				pose.translate(0.12f / size * 0.4f, 0.1f / size * 0.4f, 0.12f / size * 0.6f);
				m.item.submit(pose, out, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			}
			pose.popPose();
		}
	}
}
