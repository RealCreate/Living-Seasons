package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.alchemy.Alchemy;
import net.livingseasons.survival.BodyTemperature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Drinking water cools you down, hot food warms you up. Alchemy makes potions last longer. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityConsumeMixin {
	@WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
	private ItemStack livingseasons$temperatureFromFood(ItemStack stack, Level level, LivingEntity entity, Operation<ItemStack> original) {
		ItemStack used = stack.copy();
		ItemStack result = original.call(stack, level, entity);
		if (entity instanceof ServerPlayer player) {
			BodyTemperature.onConsumed(player, used);
			return Alchemy.drank(player, used, result);
		}
		return result;
	}
}
