package net.livingseasons.client.storage;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.storage.VaultEntity;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** The coffers on their shelves. The positions are those of tools/storage/build_storage.py, in sixteenths of a block. */
final class VaultRenderer implements BlockEntityRenderer<VaultEntity, VaultRenderer.State> {
	private static final float SIZE = 0.4f, ROW = 5.4f, LOWEST = 2f;

	static final class State extends BlockEntityRenderState {
		final @Nullable ItemStackRenderState[] coffers = new ItemStackRenderState[VaultEntity.PLACES];
		Direction facing = Direction.NORTH;
	}

	private final ItemModelResolver items;

	VaultRenderer(BlockEntityRendererProvider.Context context) {
		items = context.itemModelResolver();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(VaultEntity vault, State state, float partial, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(vault, state, partial, camera, breaking);
		state.facing = vault.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
		for (int i = 0; i < VaultEntity.PLACES; i++) {
			ItemStack coffer = vault.getItem(i);
			state.coffers[i] = null;
			if (!coffer.isEmpty()) {
				ItemStackRenderState item = new ItemStackRenderState();
				items.updateForTopItem(item, coffer, ItemDisplayContext.ON_SHELF, vault.getLevel(), null, i);
				state.coffers[i] = item;
			}
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0.5f, 0f, 0.5f);
		// The model looks north, where a player sees its left side in the east.
		pose.rotateDegrees(Axis.YP, 180 - state.facing.toYRot());
		for (int i = 0; i < VaultEntity.PLACES; i++) {
			if (state.coffers[i] != null) {
				pose.pushPose();
				float y = LOWEST + (4 - i / 2) * ROW;
				pose.translate((i % 2 == 0 ? 3.5f : -3.5f) / 16, y / 16, -2.9f / 16);
				pose.scale(SIZE, SIZE, SIZE);
				// The middle of an item is the middle of its block, and a coffer stands three pixels above the ground.
				pose.translate(0f, 5f / 16, 0f);
				state.coffers[i].submit(pose, out, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
				pose.popPose();
			}
		}
		pose.popPose();
	}
}
