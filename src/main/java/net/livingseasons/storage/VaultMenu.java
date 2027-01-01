package net.livingseasons.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The ten places of a vault, in two columns like its shelves. */
public class VaultMenu extends AbstractContainerMenu {
	/** Where the places are on the page: two columns, with room beside each for how full it is. */
	public static final int LEFT = 21, TOP = 34, COLUMN = 80, ROW = 21;
	public static final int INVENTORY_X = 17, INVENTORY_Y = 146;

	private final Container vault;

	VaultMenu(int id, Inventory inventory, BlockPos pos) {
		this(id, inventory, new SimpleContainer(VaultEntity.PLACES) {
			@Override
			public int getMaxStackSize() {
				return 1;
			}
		});
	}

	VaultMenu(int id, Inventory inventory, Container vault) {
		super(Vaults.VAULT_MENU, id);
		this.vault = vault;
		for (int i = 0; i < VaultEntity.PLACES; i++) {
			addSlot(new Slot(vault, i, LEFT + i % 2 * COLUMN, TOP + i / 2 * ROW, Slot.Section.CONTAINER) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return CofferItem.tier(stack) != null;
				}
			});
		}
		PipeMenu.inventory(this::addSlot, inventory, INVENTORY_X, INVENTORY_Y);
	}

	@Override
	public boolean stillValid(Player player) {
		return vault.stillValid(player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		if (index < VaultEntity.PLACES) {
			ItemStack stack = slot.remove(1), before = stack.copy();
			if (!moveItemStackTo(stack, VaultEntity.PLACES, slots.size(), true)) {
				slot.set(stack);
				return ItemStack.EMPTY;
			}
			return before;
		}
		ItemStack stack = slot.getItem(), before = stack.copy();
		if (!moveItemStackTo(stack, 0, VaultEntity.PLACES, false)) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return before;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		if (player instanceof ServerPlayer p && vault instanceof VaultEntity v) {
			v.filled(p);
		}
	}
}
