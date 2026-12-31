package net.livingseasons.client.storage;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.storage.LedgerMenu;
import net.livingseasons.storage.StoragePayloads;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lays a recipe out of an item viewer into the grid of the ledger, out of what the storage and the inventory have. */
public final class Laying {
	private Laying() {
	}

	/**
	 * @param grid what may lie in each of the nine places
	 * @param send false only to look what is missing
	 * @return the places for which nothing is there
	 */
	public static List<Integer> lay(LedgerMenu menu, Inventory inventory, List<List<ItemStack>> grid, boolean most, boolean send) {
		Map<ItemVariant, Long> have = new HashMap<>();
		for (LedgerMenu.Entry e : menu.entries.values()) {
			have.merge(e.what, e.count, Long::sum);
		}
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			have.merge(ItemVariant.of(inventory.getItem(i)), (long) inventory.getItem(i).getCount(), Long::sum);
		}
		// What lies in the grid already goes back first.
		for (int i = 1; i <= 9; i++) {
			have.merge(ItemVariant.of(menu.getSlot(i).getItem()), (long) menu.getSlot(i).getItem().getCount(), Long::sum);
		}
		List<Integer> missing = new ArrayList<>();
		List<ItemVariant> out = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			ItemVariant best = ItemVariant.blank();
			long many = 0;
			List<ItemStack> any = i < grid.size() ? grid.get(i) : List.of();
			for (ItemStack stack : any) {
				long n = have.getOrDefault(ItemVariant.of(stack), 0L);
				if (!stack.isEmpty() && n > many) {
					best = ItemVariant.of(stack);
					many = n;
				}
			}
			if (many > 0) {
				have.merge(best, -1L, Long::sum);
			} else if (any.stream().anyMatch(s -> !s.isEmpty())) {
				missing.add(i);
			}
			out.add(best);
		}
		if (send) {
			ClientPlayNetworking.send(new StoragePayloads.Lay(menu.containerId, out, most));
		}
		return missing;
	}
}
