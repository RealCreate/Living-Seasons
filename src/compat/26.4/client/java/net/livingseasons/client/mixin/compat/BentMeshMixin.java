package net.livingseasons.client.mixin.compat;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.client.book.Bend;
import net.livingseasons.client.book.Bent;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Bends what lies on a page of the open book, just before its corners go to the graphics card. */
@Mixin(GuiRenderer.class)
public abstract class BentMeshMixin {
	@WrapOperation(method = "addElementToMesh", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/state/gui/GuiElementRenderState;buildVertices(Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"))
	private void livingseasons$bend(GuiElementRenderState element, VertexConsumer target, Operation<Void> original) {
		Object pose = switch (element) {
			case BlitRenderState blit -> blit.pose();
			case GlyphRenderState glyph -> glyph.pose();
			case ColoredRectangleRenderState fill -> fill.pose();
			default -> null;
		};
		if (pose instanceof Bent bent) {
			Bend bend = bent.consumer(target);
			original.call(element, bend);
			bend.finish();
		} else {
			original.call(element, target);
		}
	}
}
