package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.dragonarmor.DragonArmor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Two pieces put together in the crafting grid make a new, plain one. Dragon armor would lose its scales, so it can't go in there. An anvil keeps them. */
@Mixin(RepairItemRecipe.class)
public abstract class DragonArmorRepairMixin {
	@ModifyReturnValue(method = "canCombine", at = @At("RETURN"))
	private static boolean livingseasons$keepScales(boolean can, ItemStack first, ItemStack second) {
		return can && !first.has(DragonArmor.GEAR) && !second.has(DragonArmor.GEAR);
	}
}
