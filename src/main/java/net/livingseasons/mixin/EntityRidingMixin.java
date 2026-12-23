package net.livingseasons.mixin;

import net.livingseasons.skills.Riding;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Riding: a proud mount only carries a skilled rider. Forced rides pass: a portal, a command, or a mount that catches its falling rider. */
@Mixin(Entity.class)
public abstract class EntityRidingMixin {
	private static final String START = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z";

	@Inject(method = START, at = @At("HEAD"), cancellable = true)
	private void livingseasons$mayMount(Entity mount, boolean force, boolean events, CallbackInfoReturnable<Boolean> cir) {
		if (!force && (Object) this instanceof ServerPlayer player && !Riding.mayMount(player, mount)) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = START, at = @At("RETURN"))
	private void livingseasons$mounted(Entity mount, boolean force, boolean events, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && (Object) this instanceof ServerPlayer player) {
			Riding.onMounted(player, mount);
		}
	}
}
