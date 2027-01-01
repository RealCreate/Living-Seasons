package net.livingseasons.client.mixin;

import net.livingseasons.client.wild.FarmLooks;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/** Ours are made together with Minecraft's, each time that resources load. */
@Mixin(EntityRenderers.class)
public abstract class FarmRenderersMixin {
	@Inject(method = "createEntityRenderers", at = @At("HEAD"))
	private static void livingseasons$farm(EntityRendererProvider.Context context, CallbackInfoReturnable<Map<EntityType<?>, EntityRenderer<?, ?>>> cir) {
		FarmLooks.load(context);
	}
}
