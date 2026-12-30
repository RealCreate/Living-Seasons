package net.livingseasons.mixin;

import net.livingseasons.carving.Salvage;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Enchanted armor that a villager sells gives no runes at the rune mill, or armorers would sell what librarians don't. */
@Mixin(MerchantOffer.class)
public abstract class MerchantOfferMixin {
	@Inject(method = "assemble", at = @At("RETURN"))
	private void livingseasons$markSold(CallbackInfoReturnable<ItemStack> cir) {
		Salvage.mark(cir.getReturnValue());
	}
}
