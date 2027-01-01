package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Upgrade;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Quiet Traveler: monsters notice you from less far away. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityVisibilityMixin {
	@ModifyReturnValue(method = "getVisibilityPercent", at = @At("RETURN"))
	private double livingseasons$quiet(double visibility) {
		if (((LivingEntity) (Object) this).getVehicle() instanceof net.livingseasons.dragon.Drake drake) {
			visibility *= drake.hides();
		}
		if ((Object) this instanceof ServerPlayer player && SkillsConfig.INSTANCE.skills) {
			return visibility * (1 - Skills.data(player).value(Upgrade.QUIET_TRAVELER));
		}
		return visibility;
	}
}
