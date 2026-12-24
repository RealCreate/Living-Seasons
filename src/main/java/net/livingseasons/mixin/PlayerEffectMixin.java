package net.livingseasons.mixin;

import net.livingseasons.alchemy.Alchemy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Alchemy: harmful effects wear off sooner with an Iron Stomach. */
@Mixin(LivingEntity.class)
public abstract class PlayerEffectMixin {
	@ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), argsOnly = true)
	private MobEffectInstance livingseasons$ironStomach(MobEffectInstance effect) {
		return (Object) this instanceof ServerPlayer player ? Alchemy.suffer(player, effect) : effect;
	}
}
