package net.livingseasons.storage;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.anti_ad.mc.ipn.api.IPNIgnore;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * How a pipe is set, and also what a coffer may hold. Most of its places only show things: a click with something in the hand writes it
 * down there and leaves it in the hand.
 */
@IPNIgnore
public class PipeMenu extends AbstractContainerMenu {
	/** What the page is about. A coffer has no pipe. */
	public record Opening(int kind, int open) {
		static final StreamCodec<RegistryFriendlyByteBuf, Opening> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Opening::kind, ByteBufCodecs.VAR_INT, Opening::open, Opening::new);
	}

	public static final int LEFT = 17, TOP = 40, INVENTORY_Y = 146, SORT_COLUMNS = 8;
	public static final int EXCEPT = 0, MAKES = 1;

	/** Null for a coffer. */
	public final @Nullable PipeKind kind;
	/** For sorting: which sides are open, as bits. */
	public final int open;
	public final int places;
	private final Container shown;
	private final int[] counts = new int[9];
	private final int[] flags = new int[1];
	private final Player player;
	private @Nullable PipeEntity pipe;
	private @Nullable InteractionHand hand;
	private ItemStack coffer = ItemStack.EMPTY;
	private boolean ready;

	PipeMenu(int id, Inventory inventory, Opening opening) {
		this(id, inventory, opening, null);
	}

	private PipeMenu(int id, Inventory inventory, Opening opening, @Nullable Container real) {
		super(Vaults.PIPE_MENU, id);
		kind = opening.kind < 0 ? null : PipeKind.values()[Math.min(opening.kind, PipeKind.values().length - 1)];
		open = opening.open;
		player = inventory.player;
		places = isSort() ? 6 * SORT_COLUMNS : 9;
		shown = real != null ? real : new SimpleContainer(places);
		for (int i = 0; i < places; i++) {
			int x = isSort() ? LEFT + 18 + i % SORT_COLUMNS * 18 : LEFT + i * 18, y = isSort() ? 28 + i / SORT_COLUMNS * 18 : TOP;
			addSlot(new Slot(shown, i, x, y, Slot.Section.CONTAINER) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return isCraft() && stack.has(Vaults.PATTERN);
				}

				@Override
				public int getMaxStackSize() {
					return 1;
				}

				@Override
				public boolean mayPickup(Player player) {
					return isCraft();
				}

				@Override
				public boolean isFake() {
					return !isCraft();
				}
			});
		}
		inventory(this::addSlot, inventory, LEFT, INVENTORY_Y);
		for (int i = 0; i < 9; i++) {
			addDataSlot(DataSlot.shared(counts, i));
		}
		addDataSlot(DataSlot.shared(flags, 0));
	}

	static void inventory(Consumer<Slot> to, Inventory inventory, int x, int y) {
		for (int i = 0; i < 27; i++) {
			to.accept(new Slot(inventory, i + 9, x + i % 9 * 18, y + i / 9 * 18, Slot.Section.INVENTORY));
		}
		for (int i = 0; i < 9; i++) {
			to.accept(new Slot(inventory, i, x + i * 18, y + 58, Slot.Section.HOTBAR));
		}
	}

	private static void open(ServerPlayer player, Component title, Opening opening, @Nullable Container real, Consumer<PipeMenu> with) {
		player.openMenu(new ExtendedMenuProvider<Opening>() {
			@Override
			public Opening getScreenOpeningData(ServerPlayer player) {
				return opening;
			}

			@Override
			public Component getDisplayName() {
				return title;
			}

			@Override
			public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
				PipeMenu menu = new PipeMenu(id, inventory, opening, real);
				with.accept(menu);
				menu.ready = true;
				return menu;
			}
		});
	}

	static void open(ServerPlayer player, PipeEntity pipe) {
		int sides = 0;
		for (Direction side : Direction.values()) {
			sides |= PipeBlock.open(pipe.getBlockState(), side) ? 1 << side.ordinal() : 0;
		}
		open(player, pipe.getBlockState().getBlock().getName(), new Opening(pipe.kind().ordinal(), sides), pipe.craft == null ? null : pipe.craft.scrolls, menu -> {
			menu.pipe = pipe;
			if (menu.isSort()) {
				for (Direction side : Direction.values()) {
					menu.fill(side.ordinal() * SORT_COLUMNS, SORT_COLUMNS, pipe.side(side).items());
				}
			} else if (menu.isStock()) {
				for (int i = 0; i < Math.min(9, pipe.wants().size()); i++) {
					menu.shown.setItem(i, pipe.wants().get(i).what().toStack());
					menu.counts[i] = pipe.wants().get(i).count();
				}
				menu.flags[0] = pipe.makes() ? 1 : 0;
			} else if (!menu.isCraft()) {
				menu.fill(0, 9, pipe.filter().items());
				menu.flags[0] = pipe.filter().except() ? 1 : 0;
			}
		});
	}

	/** For the coffer in a hand. */
	static void open(ServerPlayer player, InteractionHand hand) {
		ItemStack coffer = player.getItemInHand(hand);
		open(player, coffer.getHoverName(), new Opening(-1, 0), null, menu -> {
			menu.hand = hand;
			menu.coffer = coffer;
			Filter filter = coffer.getOrDefault(Vaults.FILTER, Filter.ALL);
			menu.fill(0, 9, filter.items());
			menu.flags[0] = filter.except() ? 1 : 0;
		});
	}

	private void fill(int from, int most, List<ItemVariant> items) {
		for (int i = 0; i < Math.min(most, items.size()); i++) {
			shown.setItem(from + i, items.get(i).toStack());
		}
	}

	public boolean isSort() {
		return kind != null && kind.sorts();
	}

	public boolean isStock() {
		return kind == PipeKind.STOCK;
	}

	public boolean isCraft() {
		return kind == PipeKind.CRAFT;
	}

	public int count(int place) {
		return counts[place];
	}

	/** Whether it is about everything but these things, or for stock pipes, whether missing things are made. */
	public boolean on() {
		return flags[0] != 0;
	}

	// --- Changing it ---

	/** Writes everything down in the pipe or on the coffer. */
	private void apply() {
		if (!ready || !(player instanceof ServerPlayer) || !stillValid(player)) {
			return;
		}
		if (isSort()) {
			for (Direction side : Direction.values()) {
				pipe.side(side, new Filter(items(side.ordinal() * SORT_COLUMNS, SORT_COLUMNS), false));
			}
		} else if (isStock()) {
			List<PipeEntity.Want> wants = new ArrayList<>();
			for (int i = 0; i < 9; i++) {
				if (!shown.getItem(i).isEmpty() && counts[i] > 0) {
					wants.add(new PipeEntity.Want(ItemVariant.of(shown.getItem(i)), counts[i]));
				}
			}
			pipe.wants(wants);
			pipe.makes(on());
		} else {
			Filter filter = new Filter(items(0, 9), on());
			if (pipe != null) {
				pipe.filter(filter);
			} else if (filter.equals(Filter.ALL)) {
				coffer.remove(Vaults.FILTER);
			} else {
				coffer.set(Vaults.FILTER, filter);
			}
		}
	}

	private List<ItemVariant> items(int from, int n) {
		List<ItemVariant> out = new ArrayList<>();
		for (int i = from; i < from + n; i++) {
			ItemVariant what = ItemVariant.of(shown.getItem(i));
			if (!what.isBlank() && !out.contains(what)) {
				out.add(what);
			}
		}
		return List.copyOf(out);
	}

	@Override
	public void clicked(int index, int button, ContainerInput input, Player player) {
		if (hand == InteractionHand.MAIN_HAND && (index >= places && slots.get(index).getItem() == coffer || input == ContainerInput.SWAP)) {
			return;
		}
		if (index < 0 || index >= places || isCraft()) {
			super.clicked(index, button, input, player);
			return;
		}
		if (input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE && input != ContainerInput.QUICK_CRAFT) {
			return;
		}
		ItemStack carried = getCarried();
		if (input == ContainerInput.QUICK_CRAFT && carried.isEmpty()) {
			return;
		}
		if (!carried.isEmpty()) {
			boolean same = ItemStack.isSameItemSameComponents(carried, shown.getItem(index));
			shown.setItem(index, carried.copyWithCount(1));
			if (isStock()) {
				counts[index] = Math.min(9999, (same ? counts[index] : 0) + (button == 0 ? carried.getCount() : 1));
			}
		} else if (isStock() && !shown.getItem(index).isEmpty()) {
			int by = input == ContainerInput.QUICK_MOVE ? 16 : 1;
			counts[index] = Math.clamp(counts[index] + (button == 0 ? by : -by), 0, 9999);
			if (counts[index] == 0) {
				shown.setItem(index, ItemStack.EMPTY);
			}
		} else {
			shown.setItem(index, ItemStack.EMPTY);
		}
		apply();
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (button == EXCEPT || button == MAKES) {
			flags[0] ^= 1;
			apply();
			return true;
		}
		return false;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem(), before = stack.copy();
		if (isCraft()) {
			if (index < places ? !moveItemStackTo(stack, places, slots.size(), true) : !moveItemStackTo(stack, 0, places, false)) {
				return ItemStack.EMPTY;
			}
			if (stack.isEmpty()) {
				slot.setByPlayer(ItemStack.EMPTY);
			} else {
				slot.setChanged();
			}
			return before;
		}
		// Writes it down in the first empty place.
		if (index >= places && !isSort()) {
			for (int i = 0; i < places; i++) {
				if (ItemStack.isSameItemSameComponents(shown.getItem(i), stack)) {
					return ItemStack.EMPTY;
				}
			}
			for (int i = 0; i < places; i++) {
				if (shown.getItem(i).isEmpty()) {
					shown.setItem(i, stack.copyWithCount(1));
					if (isStock()) {
						counts[i] = stack.getCount();
					}
					apply();
					break;
				}
			}
		}
		return ItemStack.EMPTY;
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
		return (target.container != shown || isCraft()) && super.canTakeItemForPickAll(carried, target);
	}

	@Override
	public boolean canDragTo(Slot slot) {
		return slot.container != shown || isCraft();
	}

	@Override
	public boolean stillValid(Player player) {
		if (!(player instanceof ServerPlayer)) {
			return true;
		}
		return pipe != null ? Container.stillValidBlockEntity(pipe, player) : hand != null && player.getItemInHand(hand) == coffer;
	}
}
