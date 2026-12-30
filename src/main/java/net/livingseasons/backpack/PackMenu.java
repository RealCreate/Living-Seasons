package net.livingseasons.backpack;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jspecify.annotations.Nullable;

/** The backpack that a player wears, while it is open. The item itself always holds what is in it, so nothing is lost or doubled. */
public class PackMenu extends AbstractContainerMenu {
	public static final int LEFT = 17;
	public static final int TOP = 26;
	public static final int INVENTORY_Y = 142;
	/** How many slots fit on one page of the book. The others are on a second page, this far to the right. */
	public static final int PAGE = 54;
	public static final int SECOND = 190;

	public final int size;
	/** Whether the screen shows the slots of the first page. Only counts on the client. */
	public boolean shown = true;
	private final Player player;
	/** The backpack that this is about. Null on the client. */
	private final @Nullable ItemStack pack;
	private final Container items;

	private class Place extends Slot {
		Place(Container container, int i, int x, int y, Section section) {
			super(container, i, x, y, section);
		}

		@Override
		public boolean isActive() {
			return shown;
		}
	}

	/** On the client, where the server tells what is in it slot by slot. */
	PackMenu(int id, Inventory inventory, int tier) {
		this(id, inventory, null, new SimpleContainer(PackTier.of(tier).slots));
	}

	static PackMenu of(int id, Inventory inventory, ItemStack pack, PackTier tier) {
		NonNullList<ItemStack> in = NonNullList.withSize(tier.slots, ItemStack.EMPTY);
		pack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(in);
		return new PackMenu(id, inventory, pack, new SimpleContainer(in.toArray(ItemStack[]::new)) {
			@Override
			public void setChanged() {
				super.setChanged();
				if (Backpacks.worn(inventory.player) == pack) {
					pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
				}
			}
		});
	}

	private PackMenu(int id, Inventory inventory, @Nullable ItemStack pack, Container items) {
		super(Backpacks.MENU, id);
		this.player = inventory.player;
		this.pack = pack;
		this.items = items;
		size = items.getContainerSize();
		for (int i = 0; i < size; i++) {
			boolean second = i >= PAGE;
			addSlot(new Place(items, i, LEFT + (second ? SECOND : 0) + i % 9 * 18, TOP + i % PAGE / 9 * 18, Slot.Section.CONTAINER) {
				@Override
				public boolean isActive() {
					return second || super.isActive();
				}

				@Override
				public boolean mayPlace(ItemStack stack) {
					return isWorn() && Backpacks.fits(stack);
				}

				@Override
				public boolean mayPickup(Player player) {
					return isWorn();
				}
			});
		}
		for (int i = 0; i < 27; i++) {
			addSlot(new Place(inventory, i + 9, LEFT + i % 9 * 18, INVENTORY_Y + i / 9 * 18, Slot.Section.INVENTORY));
		}
		for (int i = 0; i < 9; i++) {
			addSlot(new Place(inventory, i, LEFT + i * 18, INVENTORY_Y + 58, Slot.Section.HOTBAR));
		}
	}

	public boolean hasSecondPage() {
		return size > PAGE;
	}

	private boolean isWorn() {
		return pack == null || Backpacks.worn(player) == pack;
	}

	@Override
	public boolean stillValid(Player player) {
		return isWorn() && player.isAlive();
	}

	void sort() {
		if (pack != null && isWorn()) {
			Backpacks.sort((SimpleContainer) items);
		}
	}

	/** Only what is worn can be filled from afar. */
	@Nullable Container load() {
		return pack != null && isWorn() ? items : null;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem(), before = stack.copy();
		if (index < size ? !moveItemStackTo(stack, size, slots.size(), true) : !moveItemStackTo(stack, 0, size, false)) {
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
		if (player instanceof ServerPlayer server && isWorn()) {
			int full = 0;
			for (int i = 0; i < size; i++) {
				full += items.getItem(i).isEmpty() ? 0 : 1;
			}
			Deeds.max(server, "max/backpack_slots", full);
		}
	}
}
