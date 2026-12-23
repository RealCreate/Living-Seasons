package net.livingseasons.carts;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The load of a cart, on pages of six rows. All pages are there at once, and the screen shows one of them. */
public class CartMenu extends AbstractContainerMenu {
	public static final int PER_PAGE = 54;
	public static final int LEFT = 17;
	public static final int CARGO_Y = 26;
	public static final int INVENTORY_Y = 142;

	/** Tells the client which cart this is. The slots come along, because the news of a new level may arrive later than the menu. */
	public record Opening(int entity, int slots) {
		static final StreamCodec<ByteBuf, Opening> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Opening::entity, ByteBufCodecs.VAR_INT, Opening::slots, Opening::new);
	}

	private final Container container;
	public final @Nullable Cart cart;
	public final int size;
	/** The page on the screen, or -1 when it shows something else. Only counts on the client. */
	public int page;
	public boolean inventoryShown = true;

	private final class PageSlot extends Slot {
		private final int on;

		PageSlot(int i) {
			super(CartMenu.this.container, i, LEFT + i % 9 * 18, CARGO_Y + i % PER_PAGE / 9 * 18, Section.CONTAINER);
			on = i / PER_PAGE;
		}

		@Override
		public boolean isActive() {
			return on == page;
		}
	}

	private final class PackSlot extends Slot {
		PackSlot(Inventory inventory, int i, int x, int y, Section section) {
			super(inventory, i, x, y, section);
		}

		@Override
		public boolean isActive() {
			return inventoryShown;
		}
	}

	/** On the client, where the load comes from the server slot by slot. */
	CartMenu(int id, Inventory inventory, Opening opening) {
		this(id, inventory, inventory.player.level().getEntity(opening.entity) instanceof Cart c ? c : null, new SimpleContainer(Math.clamp(opening.slots, 0, CartTier.MOST_SLOTS)));
	}

	CartMenu(int id, Inventory inventory, @Nullable Cart cart, Container load) {
		super(Carts.MENU, id);
		this.cart = cart;
		container = load;
		size = load.getContainerSize();
		container.startOpen(inventory.player);
		for (int i = 0; i < size; i++) {
			addSlot(new PageSlot(i));
		}
		for (int i = 0; i < 27; i++) {
			addSlot(new PackSlot(inventory, i + 9, LEFT + i % 9 * 18, INVENTORY_Y + i / 9 * 18, Slot.Section.INVENTORY));
		}
		for (int i = 0; i < 9; i++) {
			addSlot(new PackSlot(inventory, i, LEFT + i * 18, INVENTORY_Y + 58, Slot.Section.HOTBAR));
		}
	}

	public int pages() {
		return (size + PER_PAGE - 1) / PER_PAGE;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack before = stack.copy();
		if (!(index < size ? moveItemStackTo(stack, size, slots.size(), true) : moveItemStackTo(stack, 0, size, false))) {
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
	public boolean stillValid(Player player) {
		// A new level has more slots than this menu knows of.
		return container.stillValid(player) && (cart == null || cart.tier().slots == size);
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		container.stopOpen(player);
	}
}
