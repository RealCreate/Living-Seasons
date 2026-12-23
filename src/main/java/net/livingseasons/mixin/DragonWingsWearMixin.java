package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Flying on dragon wings does not wear out the chestplate they grow from. */
@Mixin(LivingEntity.class)
public abstract class DragonWingsWearMixin {
	@WrapOperation(method = "updateFallFlying", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V"))
	private void livingseasons$noWear(ItemStack stack, int amount, LivingEntity wearer, EquipmentSlot slot, Operation<Void> original) {
		if (!DragonGear.of(stack).wings()) {
			original.call(stack, amount, wearer, slot);
		}
	}
}
