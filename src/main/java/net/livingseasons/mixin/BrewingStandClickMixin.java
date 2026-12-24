package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.livingseasons.alchemy.Alchemy;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Alchemy: notices which ingredients a player puts into a brewing stand by hand. */
@Mixin(AbstractContainerMenu.class)
public abstract class BrewingStandClickMixin {
	@WrapMethod(method = "clicked")
	private void livingseasons$byHand(int slot, int button, ContainerInput input, Player player, Operation<Void> original) {
		if ((Object) this instanceof BrewingStandMenu menu && player instanceof ServerPlayer brewer
			&& menu.getSlot(3).container instanceof BrewingStandBlockEntity stand) {
			ItemStack before = stand.getItem(3).copy();
			original.call(slot, button, input, player);
			Alchemy.clicked(brewer, stand, before);
		} else {
			original.call(slot, button, input, player);
		}
	}
}
