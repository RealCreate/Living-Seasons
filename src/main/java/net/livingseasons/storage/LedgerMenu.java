package net.livingseasons.storage;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.anti_ad.mc.ipn.api.IPNPlayerSideOnly;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The open ledger. The things of the storage are no slots: the server tells the client which there are and how many, and after that
 * only what changes, and the client asks for them by number. Beside them are a crafting grid that fills itself up again, and the
 * inventory.
 */
@IPNPlayerSideOnly
public class LedgerMenu extends AbstractContainerMenu {
	/** Where the right page begins, and what lies on it. */
	public static final int SECOND = 190, CRAFT_X = SECOND + 45, CRAFT_Y = 27, RESULT_X = SECOND + 136, RESULT_Y = 45;
	public static final int INVENTORY_X = SECOND + 17, INVENTORY_Y = 142;
	private static final int GRID = 1, BAG = 10, END = 46, PART = 400;

	/** A line on the client. */
	public static final class Entry {
		public final int id;
		public final ItemVariant what;
		/** The stack to draw and to search in. */
		public final ItemStack stack;
		public long count;
		public boolean makes;

		private Entry(int id, ItemVariant what) {
			this.id = id;
			this.what = what;
			stack = what.toStack();
		}
	}

	// On the client
	public final Map<Integer, Entry> entries = new LinkedHashMap<>();
	public StoragePayloads.@Nullable State state;
	public StoragePayloads.@Nullable Planned planned;
	/** Goes up when something has changed. */
	public int news;

	/** Whether what is asked for goes to a request pipe. */
	public final boolean sends;
	private final Player player;
	private final CraftingContainer grid = new TransientCraftingContainer(this, 3, 3);
	private final ResultContainer result = new ResultContainer();

	// On the server
	private @Nullable GlobalPos at;
	private boolean far;
	private @Nullable Net net;
	private final Map<ItemVariant, Integer> ids = new HashMap<>();
	private final List<ItemVariant> things = new ArrayList<>();
	private final Set<ItemVariant> dirty = new LinkedHashSet<>();
	private final Consumer<ItemVariant> watcher = dirty::add;
	private int age;
	/** While a recipe is laid out nobody needs to know what half of it would make. */
	private boolean laying;

	LedgerMenu(int id, Inventory inventory, boolean sends) {
		super(Vaults.LEDGER_MENU, id);
		this.sends = sends;
		player = inventory.player;
		addSlot(new Result(RESULT_X, RESULT_Y));
		for (int i = 0; i < 9; i++) {
			addSlot(new Slot(grid, i, CRAFT_X + i % 3 * 18, CRAFT_Y + i / 3 * 18, Slot.Section.CONTAINER));
		}
		PipeMenu.inventory(this::addSlot, inventory, INVENTORY_X, INVENTORY_Y);
	}

	/** Opens the ledger. With a request pipe, everything is sent there. */
	static void open(ServerPlayer player, ServerLevel level, BlockPos pos, @Nullable BlockPos request, boolean far) {
		player.openMenu(new ExtendedMenuProvider<Boolean>() {
			@Override
			public Boolean getScreenOpeningData(ServerPlayer player) {
				return request != null;
			}

			@Override
			public Component getDisplayName() {
				return Component.translatable(request != null ? "block.livingseasons.request_pipe" : "block.livingseasons.ledger");
			}

			@Override
			public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
				LedgerMenu menu = new LedgerMenu(id, inventory, request != null);
				menu.at = GlobalPos.of(level.dimension(), pos.immutable());
				menu.far = far;
				return menu;
			}
		});
		if (request == null) {
			player.setAttached(Vaults.MINE, GlobalPos.of(level.dimension(), pos.immutable()));
		}
		Deeds.event(player, "storage", far ? "far" : "read", 1);
		level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.7f, 0.9f);
	}

	private final class Result extends ResultSlot {
		Result(int x, int y) {
			super(player, grid, result, 0, x, y);
		}

		/** Whatever a craft used up comes back out of the storage. */
		@Override
		public void onTake(Player taker, ItemStack carried) {
			List<ItemStack> before = grid.getItems().stream().map(ItemStack::copy).toList();
			super.onTake(taker, carried);
			if (net == null || !(taker instanceof ServerPlayer)) {
				return;
			}
			for (int i = 0; i < 9; i++) {
				ItemStack was = before.get(i), now = grid.getItem(i);
				if (!was.isEmpty() && (now.isEmpty() || ItemStack.isSameItemSameComponents(was, now) && now.getCount() < was.getCount()) && net.take(ItemVariant.of(was), 1) == 1) {
					grid.setItem(i, was.copyWithCount(now.getCount() + 1));
				}
			}
		}
	}

	// --- Telling the client ---

	private @Nullable UUID owner() {
		return at != null && Nets.entity(((ServerPlayer) player).level().getServer(), at) instanceof Owned owned ? owned.owner() : null;
	}

	/** Finds the network again if something was built or broken. */
	private void connect(ServerPlayer player) {
		ServerLevel level = player.level().getServer().getLevel(at.dimension());
		Net now = level == null || !level.isLoaded(at.pos()) ? null : Nets.at(level, at.pos(), owner());
		if (now == net) {
			return;
		}
		if (net != null) {
			net.sources.forEach(s -> s.unwatch(watcher));
		}
		net = now;
		dirty.addAll(things);
		if (net != null) {
			net.sources.forEach(s -> s.watch(watcher));
			dirty.addAll(net.all().keySet());
			dirty.addAll(net.skills.keySet());
		}
	}

	@Override
	public void broadcastChanges() {
		super.broadcastChanges();
		if (!(player instanceof ServerPlayer p) || at == null) {
			return;
		}
		connect(p);
		if (net == null) {
			return;
		}
		if (age % 4 == 0) {
			net.look();
		}
		if (age % 20 == 0) {
			net.stayAwake();
		}
		if (!dirty.isEmpty() && age % 2 == 0) {
			tell(p);
		}
		if (age % 10 == 0) {
			StoragePayloads.State now = state(p);
			if (!now.equals(state) && ServerPlayNetworking.canSend(p, StoragePayloads.State.TYPE)) {
				state = now;
				ServerPlayNetworking.send(p, now);
			}
		}
		age++;
	}

	private void tell(ServerPlayer p) {
		List<StoragePayloads.Line> lines = new ArrayList<>();
		// At the start everything at once is quicker than to ask every chest for every thing.
		Object2LongMap<ItemVariant> all = dirty.size() > 200 ? net.all() : null;
		for (ItemVariant what : dirty) {
			Integer id = ids.get(what);
			long count = all == null ? net.count(what) : all.getLong(what);
			boolean makes = net.skills.containsKey(what);
			if (id == null) {
				if (count == 0 && !makes) {
					continue;
				}
				id = things.size();
				things.add(what);
				ids.put(what, id);
				lines.add(new StoragePayloads.Line(id, Optional.of(what), count, makes));
			} else {
				lines.add(new StoragePayloads.Line(id, Optional.empty(), count, makes));
			}
		}
		dirty.clear();
		if (ServerPlayNetworking.canSend(p, StoragePayloads.Lines.TYPE)) {
			for (int i = 0; i < lines.size(); i += PART) {
				ServerPlayNetworking.send(p, new StoragePayloads.Lines(containerId, List.copyOf(lines.subList(i, Math.min(lines.size(), i + PART)))));
			}
		}
	}

	private StoragePayloads.State state(ServerPlayer p) {
		long used = 0, room = 0;
		int coffers = 0, chests = 0;
		for (Source source : net.sources) {
			if (source instanceof CofferSource c) {
				used += c.coffer().count();
				room += c.tier().room;
				coffers++;
			} else {
				chests++;
			}
		}
		List<StoragePayloads.Order> orders = new ArrayList<>();
		for (Crafts.Job job : Crafts.jobs(net)) {
			boolean stuck = !job.done() && job.steps.stream().allMatch(s -> s.done() || s.cooking == 0 && job.ready(s) == 0) || job.done();
			orders.add(new StoragePayloads.Order(job.id, job.what, job.count, job.left(), stuck));
		}
		UUID owner = owner();
		boolean mine = p.getUUID().equals(owner);
		List<StoragePayloads.Friend> friends = new ArrayList<>();
		if (mine) {
			Map<UUID, String> have = Keys.of(net.server).of(owner);
			have.forEach((id, name) -> friends.add(new StoragePayloads.Friend(id, name, true)));
			for (ServerPlayer other : net.server.getPlayerList().getPlayers()) {
				if (other != p && !have.containsKey(other.getUUID())) {
					friends.add(new StoragePayloads.Friend(other.getUUID(), other.getScoreboardName(), false));
				}
			}
		}
		return new StoragePayloads.State(containerId, used, room, coffers, chests, mine, orders, friends);
	}

	/** On the client. */
	public void show(StoragePayloads.Lines lines) {
		for (StoragePayloads.Line line : lines.lines()) {
			Entry entry = entries.get(line.id());
			if (entry == null && line.what().isPresent()) {
				entry = new Entry(line.id(), line.what().get());
				entries.put(line.id(), entry);
			}
			if (entry != null) {
				entry.count = line.count();
				entry.makes = line.makes();
			}
		}
		news++;
	}

	// --- What the player asks for ---

	private @Nullable ItemVariant thing(int id) {
		return id >= 0 && id < things.size() ? things.get(id) : null;
	}

	void act(StoragePayloads.Do ask) {
		ServerPlayer p = (ServerPlayer) player;
		connect(p);
		if (net == null) {
			return;
		}
		ItemVariant what = thing(ask.id());
		ItemStack hand = getCarried();
		switch (ask.ask()) {
			case STACK, HALF, ONE -> {
				if (what == null) {
					return;
				}
				int most = what.toStack().getMaxStackSize();
				int have = hand.isEmpty() ? 0 : what.matches(hand) ? hand.getCount() : most;
				long n = switch (ask.ask()) {
					case STACK -> most;
					case HALF -> (Math.min(most, net.count(what)) + 1) / 2;
					default -> 1;
				};
				n = net.take(what, Math.min(n, most - have));
				if (n > 0) {
					setCarried(what.toStack((int) (have + n)));
					Deeds.add(p, "storage_taken", (int) n);
				}
			}
			case QUICK -> {
				if (what == null) {
					return;
				}
				int most = what.toStack().getMaxStackSize();
				if (sends) {
					long n = net.send(what, Math.clamp(ask.count(), 1, 64L * most), at);
					if (n > 0) {
						Deeds.add(p, "storage_sent", (int) n);
					}
					return;
				}
				long n = net.take(what, most);
				if (n > 0) {
					ItemStack stack = what.toStack((int) n);
					p.getInventory().add(stack);
					if (!stack.isEmpty()) {
						n -= stack.getCount();
						give(what, stack.getCount());
					}
					Deeds.add(p, "storage_taken", (int) n);
				}
			}
			case PUT, PUT_ONE -> {
				if (!hand.isEmpty()) {
					long n = net.put(ItemVariant.of(hand), ask.ask() == StoragePayloads.Ask.PUT ? hand.getCount() : 1);
					hand.shrink((int) n);
					setCarried(hand.isEmpty() ? ItemStack.EMPTY : hand);
					Deeds.add(p, "storage_put", (int) n);
				}
			}
			case CLEAR -> clear();
			case WRITE, WRITE_SMELT -> write(p, ask.ask() == StoragePayloads.Ask.WRITE_SMELT);
			case PLAN -> {
				if (what != null && ServerPlayNetworking.canSend(p, StoragePayloads.Planned.TYPE)) {
					long n = Math.clamp(ask.count(), 1, Crafts.MOST);
					Crafts.Plan plan = Crafts.plan(net, what, n);
					List<StoragePayloads.Need> needs = new ArrayList<>();
					plan.lacks().forEach((v, c) -> needs.add(new StoragePayloads.Need(v, c, true)));
					plan.uses().forEach((v, c) -> needs.add(new StoragePayloads.Need(v, c, false)));
					ServerPlayNetworking.send(p, new StoragePayloads.Planned(containerId, ask.id(), n, plan.works(), needs));
				}
			}
			case ORDER -> {
				if (what != null) {
					Crafts.order(net, what, Math.clamp(ask.count(), 1, Crafts.MOST), false);
				}
			}
		}
	}

	void about(StoragePayloads.About ask) {
		ServerPlayer p = (ServerPlayer) player;
		connect(p);
		if (net == null) {
			return;
		}
		if (ask.order()) {
			if (!Crafts.cancel(net, ask.id())) {
				p.sendSystemMessage(Component.translatable("livingseasons.storage.full"), true);
			}
			return;
		}
		UUID owner = owner();
		if (p.getUUID().equals(owner)) {
			ServerPlayer friend = net.server.getPlayerList().getPlayer(ask.id());
			if (!ask.on()) {
				Keys.of(net.server).set(owner, ask.id(), null);
			} else if (friend != null) {
				Keys.of(net.server).set(owner, ask.id(), friend.getScoreboardName());
				Deeds.event(p, "storage", "friend", 1);
			}
		}
	}

	/** Puts something back that was just taken, or down in front of the player if it no longer fits. */
	private void give(ItemVariant what, long n) {
		long in = net == null ? 0 : net.put(what, n);
		if (in < n) {
			drop(((ServerPlayer) player).level(), player.blockPosition(), what, n - in);
		}
	}

	static void drop(ServerLevel level, BlockPos pos, ItemVariant what, long n) {
		int most = what.toStack().getMaxStackSize();
		for (long left = n; left > 0; left -= most) {
			Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, what.toStack((int) Math.min(left, most)));
		}
	}

	/** Puts what lies in the grid back into the storage, and what finds no room there into the inventory. */
	private void clear() {
		for (int i = 0; i < 9; i++) {
			ItemStack stack = grid.removeItemNoUpdate(i);
			if (!stack.isEmpty()) {
				stack.shrink((int) (net == null ? 0 : net.put(ItemVariant.of(stack), stack.getCount())));
				if (!stack.isEmpty()) {
					player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
				}
			}
		}
		slotsChanged(grid);
	}

	private void write(ServerPlayer p, boolean smelt) {
		Pattern pattern = Pattern.read(p.level(), grid.getItems(), smelt);
		if (pattern == null) {
			p.sendSystemMessage(Component.translatable("livingseasons.storage.scroll.nothing"), true);
			return;
		}
		ItemVariant blank = ItemVariant.of(Vaults.SCROLL);
		ItemStack scroll = ItemStack.EMPTY;
		for (int i = 0; i < Inventory.INVENTORY_SIZE && scroll.isEmpty(); i++) {
			if (blank.matches(p.getInventory().getItem(i))) {
				scroll = p.getInventory().removeItem(i, 1);
			}
		}
		if (scroll.isEmpty() && (net.take(blank, 1) == 1 || p.isCreative())) {
			scroll = blank.toStack();
		}
		if (scroll.isEmpty()) {
			p.sendSystemMessage(Component.translatable("livingseasons.storage.scroll.none"), true);
			return;
		}
		scroll.set(Vaults.PATTERN, pattern);
		p.getInventory().placeItemBackInInventory(scroll, Prediction.SERVER_ONLY);
		Deeds.event(p, "storage", "scroll", 1);
		p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.PLAYERS, 0.7f, 1.1f);
	}

	/** Lays a recipe into the grid, out of the storage first and out of the inventory after that. */
	void lay(List<ItemVariant> recipe, boolean most) {
		laying = true;
		put(recipe, most);
		laying = false;
		slotsChanged(grid);
	}

	private void put(List<ItemVariant> recipe, boolean most) {
		connect((ServerPlayer) player);
		if (net == null || recipe.size() != 9) {
			return;
		}
		clear();
		for (int round = 0; round < (most ? 64 : 1); round++) {
			List<Integer> laid = new ArrayList<>();
			for (int i = 0; i < 9; i++) {
				ItemVariant what = recipe.get(i);
				ItemStack there = grid.getItem(i);
				if (what.isBlank()) {
					continue;
				}
				if (there.getCount() >= what.toStack().getMaxStackSize() || net.take(what, 1) == 0 && !bag(what)) {
					if (round > 0) {
						// Only whole rounds: what this one has laid already goes back.
						for (int j : laid) {
							ItemVariant back = ItemVariant.of(grid.getItem(j));
							grid.getItem(j).shrink(1);
							give(back, 1);
						}
						return;
					}
					continue;
				}
				grid.setItem(i, what.toStack(there.getCount() + 1));
				laid.add(i);
			}
		}
	}

	private boolean bag(ItemVariant what) {
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (what.matches(player.getInventory().getItem(i))) {
				player.getInventory().removeItem(i, 1);
				return true;
			}
		}
		return false;
	}

	// --- The slots ---

	@Override
	public void slotsChanged(Container container) {
		if (!(player instanceof ServerPlayer p) || laying) {
			return;
		}
		CraftingInput input = grid.asCraftInput();
		ItemStack out = ItemStack.EMPTY;
		RecipeHolder<CraftingRecipe> recipe = p.level().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, p.level()).orElse(null);
		if (recipe != null && result.setRecipeUsed(p, recipe)) {
			ItemStack made = recipe.value().assemble(input);
			out = made.isItemEnabled(p.level().enabledFeatures()) ? made : out;
		}
		result.setItem(0, out);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		// Only the server knows what fits into the storage.
		if (!(player instanceof ServerPlayer p) || !slots.get(index).hasItem()) {
			return ItemStack.EMPTY;
		}
		Slot slot = slots.get(index);
		if (index == 0) {
			ItemStack first = slot.getItem().copy();
			for (int made = 0; made + first.getCount() <= Math.max(first.getMaxStackSize(), first.getCount()) && ItemStack.isSameItemSameComponents(first, slot.getItem()); made += first.getCount()) {
				ItemStack stack = slot.getItem().copy(), all = stack.copy();
				if (!fits(stack)) {
					break;
				}
				moveItemStackTo(stack, BAG, END, true);
				slot.remove(all.getCount());
				slot.onTake(p, all);
				slotsChanged(grid);
			}
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		if (net != null && !sends || net != null && index < BAG) {
			int n = (int) net.put(ItemVariant.of(stack), stack.getCount());
			if (n > 0) {
				slot.remove(n);
				slot.setChanged();
				if (index >= BAG) {
					Deeds.add(p, "storage_put", n);
				}
			}
		}
		return ItemStack.EMPTY;
	}

	private boolean fits(ItemStack stack) {
		int room = 0;
		for (int i = BAG; i < END; i++) {
			ItemStack there = slots.get(i).getItem();
			room += there.isEmpty() ? stack.getMaxStackSize() : ItemStack.isSameItemSameComponents(there, stack) ? there.getMaxStackSize() - there.getCount() : 0;
		}
		return room >= stack.getCount();
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
		return target.container != result && super.canTakeItemForPickAll(carried, target);
	}

	@Override
	public boolean stillValid(Player player) {
		if (!(player instanceof ServerPlayer p) || at == null) {
			return true;
		}
		if (!player.isAlive() || Nets.entity(p.level().getServer(), at) == null) {
			return false;
		}
		BlockEntity there = Nets.entity(p.level().getServer(), at);
		if (!(there instanceof LedgerEntity) && !(there instanceof PipeEntity pipe && pipe.kind() == PipeKind.REQUEST) || !Keys.of(p.level().getServer()).allows(((Owned) there).owner(), p.getUUID()) && !p.isCreative()) {
			return false;
		}
		return far ? FarLedger.reaches(p, at) : p.level().dimension() == at.dimension() && p.distanceToSqr(Vec3.atCenterOf(at.pos())) <= 81;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		if (player instanceof ServerPlayer) {
			if (player.isAlive() && !((ServerPlayer) player).hasDisconnected()) {
				clear();
			} else {
				clearContainer(player, grid);
			}
			if (net != null) {
				net.sources.forEach(s -> s.unwatch(watcher));
			}
		}
	}
}
