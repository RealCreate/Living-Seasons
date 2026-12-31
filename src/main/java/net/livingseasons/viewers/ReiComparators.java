package net.livingseasons.viewers;

import me.shedaniel.rei.api.common.entry.comparison.ItemComparatorRegistry;
import me.shedaniel.rei.api.common.plugins.REICommonPlugin;
import net.livingseasons.carts.CartItem;
import net.livingseasons.carts.Carts;
import net.livingseasons.ships.ShipItem;
import net.livingseasons.ships.Ships;
import net.livingseasons.carving.Carving;
import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Tells REI that every rune is a thing of its own, and so is every level of a cart or a ship, whatever its colors. REI loads it on servers
 * too, so it is not with the rest in client/viewers.
 */
public final class ReiComparators implements REICommonPlugin {
	@Override
	public void registerItemComparators(ItemComparatorRegistry registry) {
		registry.register((context, stack) -> {
			Holder<Enchantment> rune = stack.get(Carving.RUNE);
			return rune == null ? 0 : rune.getRegisteredName().hashCode();
		}, Carving.SIMPLE, Carving.GREATER);
		registry.register((context, stack) -> CartItem.look(stack).tier().ordinal(), Carts.ITEM);
		registry.register((context, stack) -> ShipItem.look(stack).tier().ordinal(), Ships.ITEM);
	}
}
