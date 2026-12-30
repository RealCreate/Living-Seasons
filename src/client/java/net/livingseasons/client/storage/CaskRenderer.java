package net.livingseasons.client.storage;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.storage.CaskEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** What is in a cask, behind its windows. */
final class CaskRenderer implements BlockEntityRenderer<CaskEntity, CaskRenderer.State> {
	static final class State extends BlockEntityRenderState {
		@Nullable Liquid liquid;
		float full;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CaskEntity cask, State state, float partial, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(cask, state, partial, camera, breaking);
		state.full = (float) cask.tank.amount / CaskEntity.ROOM;
		state.liquid = cask.tank.amount <= 0 ? null : Liquid.of(cask.tank.variant, null, cask.getBlockPos(), state.lightCoords);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		if (state.liquid != null) {
			// Its windows go from 4 to 12, and what is in there should be seen even if it is little.
			state.liquid.box(pose, out, 1.3f, 1.6f, 1.3f, 14.7f, 4.4f + 8f * state.full, 14.7f);
		}
	}
}
