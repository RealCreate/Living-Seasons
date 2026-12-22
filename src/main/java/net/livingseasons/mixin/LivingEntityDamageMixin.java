package net.livingseasons.mixin;

import net.livingseasons.skills.Skills;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sword and bow ranks deal more damage; armor ranks take less. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float livingseasons$rankDamage(float damage, net.minecraft.server.level.ServerLevel level, DamageSource source) {
		return Skills.modifyIncomingDamage((LivingEntity) (Object) this, source, damage);
	}
}
