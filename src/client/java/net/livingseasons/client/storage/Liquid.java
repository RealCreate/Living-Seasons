package net.livingseasons.client.storage;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

/** Some of a fluid, as a box. */
record Liquid(TextureAtlasSprite sprite, int color, int light) {
	static Liquid of(FluidVariant fluid, @Nullable BlockAndTintGetter level, BlockPos pos, int light) {
		var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.getFluid().defaultFluidState());
		int glow = fluid.getFluid().defaultFluidState().createLegacyBlock().getLightEmission();
		return new Liquid(model.stillMaterial().sprite(), 0xFF000000 | FluidVariantRendering.getColor(fluid, level, pos), glow > 0 ? LightCoordsUtil.lightCoordsWithEmission(light, glow) : light);
	}

	/** In sixteenths of a block. */
	void box(PoseStack pose, SubmitNodeCollector out, float x0, float y0, float z0, float x1, float y1, float z1) {
		out.submitCustomGeometry(pose, RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS), (p, b) -> {
			quad(p, b, 0, 1, 0, x0, z0, x1, z1, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
			quad(p, b, 0, -1, 0, x0, z0, x1, z1, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
			quad(p, b, 0, 0, -1, x0, y0, x1, y1, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
			quad(p, b, 0, 0, 1, x0, y0, x1, y1, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
			quad(p, b, -1, 0, 0, z0, y0, z1, y1, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
			quad(p, b, 1, 0, 0, z0, y0, z1, y1, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
		});
	}

	private void quad(PoseStack.Pose pose, VertexConsumer b, float nx, float ny, float nz, float u0, float v0, float u1, float v1, float... at) {
		float[] u = {u0, u0, u1, u1}, v = {v0, v1, v1, v0};
		for (int i = 0; i < 4; i++) {
			b.addVertex(pose, at[i * 3] / 16, at[i * 3 + 1] / 16, at[i * 3 + 2] / 16).setColor(color)
				.setUv(sprite.getU(Math.clamp(u[i] / 16, 0, 1)), sprite.getV(Math.clamp(v[i] / 16, 0, 1))).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
		}
	}
}
