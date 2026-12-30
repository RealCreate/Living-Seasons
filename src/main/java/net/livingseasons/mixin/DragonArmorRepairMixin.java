package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.Tempering;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Two pieces put together in the crafting grid make a new, plain one. Dragon armor would lose its scales, and a tool its dragon dust, so they can't go in there. An anvil keeps them. */
@Mixin(RepairItemRecipe.class)
public abstract class DragonArmorRepairMixin {
	@ModifyReturnValue(method = "canCombine", at = @At("RETURN"))
	private static boolean livingseasons$keepScales(boolean can, ItemStack first, ItemStack second) {
		return can && !livingseasons$isForged(first) && !livingseasons$isForged(second);
	}

	@Unique
	private static boolean livingseasons$isForged(ItemStack stack) {
		return stack.has(DragonArmor.GEAR) || stack.has(DragonArmor.ESSENCE) || stack.has(Tempering.STEPS) || stack.has(Tempering.WON);
	}
}
