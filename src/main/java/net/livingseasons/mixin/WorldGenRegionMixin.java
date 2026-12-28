package net.livingseasons.mixin;

import net.livingseasons.dragonarmor.DragonSpoils;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Buildings bring no elytra into the world. This catches the end ship and the buildings of other mods alike. */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {
	@Inject(method = "addFreshEntity", at = @At("HEAD"))
	private void livingseasons$noElytra(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (entity instanceof ItemFrame frame) {
			DragonSpoils.frame(frame);
		}
	}
}
