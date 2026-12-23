package net.livingseasons.mixin;

import net.livingseasons.carving.RuneConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With runes, the anvil still repairs, renames and joins two pieces of gear, but it is no way around the rune table:
 * books don't go on gear, and two of the same level don't make a higher one. It also never cuts a level above the
 * game's own limit back down.
 */
@Mixin(AnvilMenu.class)
public abstract class AnvilRunesMixin extends ItemCombinerMenu {
	@Shadow
	@Final
	private DataSlot cost;

	private AnvilRunesMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access, ItemCombinerMenuSlotDefinition slots) {
		super(type, id, inventory, access, slots);
	}

	@Inject(method = "createResult", at = @At("TAIL"))
	private void livingseasons$runes(CallbackInfo ci) {
		ItemStack result = resultSlots.getItem(0);
		ItemStack input = inputSlots.getItem(0);
		ItemStack addition = inputSlots.getItem(1);
		if (!RuneConfig.INSTANCE.runes || result.isEmpty() || addition.isEmpty() || player.hasInfiniteMaterials()) {
			return;
		}
		if (addition.has(DataComponents.STORED_ENCHANTMENTS) && !input.is(Items.ENCHANTED_BOOK)) {
			resultSlots.setItem(0, ItemStack.EMPTY);
			cost.set(0);
			broadcastChanges();
			return;
		}
		ItemEnchantments a = EnchantmentHelper.getEnchantmentsForCrafting(input);
		ItemEnchantments b = EnchantmentHelper.getEnchantmentsForCrafting(addition);
		ItemEnchantments now = EnchantmentHelper.getEnchantmentsForCrafting(result);
		boolean wrong = false;
		for (Holder<Enchantment> e : now.keySet()) {
			wrong |= now.getLevel(e) != Math.max(a.getLevel(e), b.getLevel(e));
		}
		if (wrong) {
			EnchantmentHelper.updateEnchantments(result, all -> {
				for (Holder<Enchantment> e : now.keySet()) {
					all.set(e, Math.max(a.getLevel(e), b.getLevel(e)));
				}
			});
			resultSlots.setItem(0, result);
			broadcastChanges();
		}
	}
}
