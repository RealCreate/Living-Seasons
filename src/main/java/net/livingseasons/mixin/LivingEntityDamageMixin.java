package net.livingseasons.mixin;

import net.livingseasons.backpack.PackPowers;
import net.livingseasons.danger.Fights;
import net.livingseasons.dragonarmor.DragonPowers;
import net.livingseasons.dragonarmor.DragonTools;
import net.livingseasons.dragonfight.DragonFights;
import net.livingseasons.skills.Skills;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Swords and Archery deal more damage; Toughness and dragon armor take less. Mobs far from spawn are harder to fight. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float livingseasons$rankDamage(float damage, net.minecraft.server.level.ServerLevel level, DamageSource source) {
		LivingEntity self = (LivingEntity) (Object) this;
		return DragonFights.modifyDamage(self, source, Fights.modifyDamage(self, source, DragonPowers.modifyTaken(self, source, PackPowers.soften(self, source, DragonTools.modifyDealt(self, source, Skills.modifyIncomingDamage(self, source, damage))))));
	}
}
