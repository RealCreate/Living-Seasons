package net.livingseasons.work;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The storehouse of a village: all the chests and barrels around its desk, as one. They stay what they are, and can be opened by hand. */
final class Store {
	/** How far from the desk a chest still belongs to it. */
	static final int REACH = 9;
	private static final int DOWN = 3, UP = 7;

	/**
	 * @param one   one of these things
	 * @param count how many there are
	 */
	record Stock(ItemStack one, int count) {
	}

	private static final Map<String, Store> OPEN = new HashMap<>();

	final ServerLevel level;
	final BlockPos desk;
	private List<BlockPos> chests = List.of();
	private long looked = -1000, counted = -1000;
	private final Object2IntMap<Item> counts = new Object2IntOpenHashMap<>();
	private int free, slots;
	/** When someone last put everything in order. */
	long sorted = -100000;

	private Store(ServerLevel level, BlockPos desk) {
		this.level = level;
		this.desk = desk;
	}

	static void clear() {
		OPEN.clear();
	}

	/** The storehouse of a village, or null if there is none, or none that is loaded. */
	static @Nullable Store of(ServerLevel level, Works works) {
		BlockPos desk = works.desk().orElse(null);
		if (desk == null || !level.isLoaded(desk)) {
			return null;
		}
		if (!level.getBlockState(desk).is(Work.DESK)) {
			works.at(null).save(level.getServer());
			return null;
		}
		Store store = OPEN.get(works.town());
		if (store == null || store.level != level || !store.desk.equals(desk)) {
			store = new Store(level, desk);
			OPEN.put(works.town(), store);
		}
		return store;
	}

	static @Nullable Store of(MinecraftServer server, ServerLevel level, String town) {
		return of(level, Works.of(server, town));
	}

	static @Nullable RandomizableContainerBlockEntity chest(ServerLevel level, BlockPos pos) {
		// A chest that nobody has looked into yet keeps its surprise.
		return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity box
			&& (box instanceof ChestBlockEntity || box instanceof BarrelBlockEntity || box instanceof ShulkerBoxBlockEntity) && box.getLootTable() == null ? box : null;
	}

	/** The chests and barrels around a desk, the nearest first. */
	static List<BlockPos> around(ServerLevel level, BlockPos desk) {
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(desk.offset(-REACH, -DOWN, -REACH), desk.offset(REACH, UP, REACH))) {
			if (level.getBlockState(pos).hasBlockEntity() && chest(level, pos) != null) {
				found.add(pos.immutable());
			}
		}
		found.sort(Comparator.comparingInt((BlockPos p) -> Math.abs(p.getX() - desk.getX()) + Math.abs(p.getZ() - desk.getZ())).thenComparing(BlockPos::compareTo));
		return found;
	}

	List<BlockPos> places() {
		if (level.getGameTime() - looked > 100) {
			looked = level.getGameTime();
			chests = around(level, desk);
		}
		return chests;
	}

	private List<RandomizableContainerBlockEntity> boxes() {
		List<RandomizableContainerBlockEntity> out = new ArrayList<>();
		for (BlockPos pos : places()) {
			RandomizableContainerBlockEntity box = chest(level, pos);
			if (box != null) {
				out.add(box);
			}
		}
		return out;
	}

	private void count() {
		if (level.getGameTime() - counted < 20) {
			return;
		}
		counted = level.getGameTime();
		counts.clear();
		free = slots = 0;
		for (RandomizableContainerBlockEntity box : boxes()) {
			for (int i = 0; i < box.getContainerSize(); i++) {
				ItemStack stack = box.getItem(i);
				slots++;
				if (stack.isEmpty()) {
					free++;
				} else {
					counts.mergeInt(stack.getItem(), stack.getCount(), Integer::sum);
				}
			}
		}
	}

	private void changed() {
		counted = -1000;
	}

	/** Looks again at once, for a player who wants to know. */
	void refresh() {
		looked = counted = -1000;
	}

	int count(Item item) {
		count();
		return counts.getInt(item);
	}

	/** How many there are that nobody has named, enchanted or worn. */
	int plain(Item item) {
		int all = 0;
		for (RandomizableContainerBlockEntity box : boxes()) {
			for (int i = 0; i < box.getContainerSize(); i++) {
				ItemStack stack = box.getItem(i);
				if (stack.is(item) && stack.getComponentsPatch().isEmpty()) {
					all += stack.getCount();
				}
			}
		}
		return all;
	}

	int count(Predicate<ItemStack> which) {
		count();
		int all = 0;
		for (Object2IntMap.Entry<Item> e : counts.object2IntEntrySet()) {
			if (which.test(new ItemStack(e.getKey()))) {
				all += e.getIntValue();
			}
		}
		return all;
	}

	int all() {
		count();
		return counts.values().intStream().sum();
	}

	int free() {
		count();
		return free;
	}

	int slots() {
		count();
		return slots;
	}

	List<Stock> stock() {
		List<ItemStack> ones = new ArrayList<>();
		List<Integer> numbers = new ArrayList<>();
		Map<Item, List<Integer>> places = new HashMap<>();
		for (RandomizableContainerBlockEntity box : boxes()) {
			for (int i = 0; i < box.getContainerSize(); i++) {
				ItemStack stack = box.getItem(i);
				if (stack.isEmpty()) {
					continue;
				}
				List<Integer> same = places.computeIfAbsent(stack.getItem(), k -> new ArrayList<>());
				int at = same.stream().filter(n -> ItemStack.isSameItemSameComponents(ones.get(n), stack)).findFirst().orElse(-1);
				if (at < 0) {
					same.add(ones.size());
					ones.add(stack.copyWithCount(1));
					numbers.add(stack.getCount());
				} else {
					numbers.set(at, numbers.get(at) + stack.getCount());
				}
			}
		}
		List<Stock> out = new ArrayList<>();
		for (int i = 0; i < ones.size(); i++) {
			out.add(new Stock(ones.get(i), numbers.get(i)));
		}
		return out;
	}

	/** Puts something away, next to others of its kind if it can. What doesn't fit stays in the stack. */
	void put(ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		List<RandomizableContainerBlockEntity> boxes = boxes();
		for (int pass = 0; pass < 3 && !stack.isEmpty(); pass++) {
			for (RandomizableContainerBlockEntity box : boxes) {
				if (stack.isEmpty()) {
					break;
				}
				if (box instanceof ShulkerBoxBlockEntity && net.minecraft.world.level.block.Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock) {
					continue;
				}
				// First on top of others, then into a chest that already has some, then anywhere.
				if (pass == 1 && !has(box, stack.getItem())) {
					continue;
				}
				boolean changed = false;
				for (int i = 0; i < box.getContainerSize() && !stack.isEmpty(); i++) {
					ItemStack there = box.getItem(i);
					if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, stack)) {
						int fits = Math.min(stack.getCount(), Math.min(box.getMaxStackSize(), there.getMaxStackSize()) - there.getCount());
						if (fits > 0) {
							there.grow(fits);
							stack.shrink(fits);
							changed = true;
						}
					} else if (pass > 0 && there.isEmpty()) {
						box.setItem(i, stack.split(stack.getMaxStackSize()));
						changed = true;
					}
				}
				if (changed) {
					box.setChanged();
				}
			}
		}
		changed();
	}

	private static boolean has(RandomizableContainerBlockEntity box, Item item) {
		for (int i = 0; i < box.getContainerSize(); i++) {
			if (box.getItem(i).is(item)) {
				return true;
			}
		}
		return false;
	}

	boolean hasAny(Predicate<ItemStack> which) {
		count();
		return counts.keySet().stream().anyMatch(item -> which.test(new ItemStack(item)));
	}

	/** Takes up to so many things that fit, all of the same kind. */
	ItemStack take(Predicate<ItemStack> which, int most) {
		ItemStack got = ItemStack.EMPTY;
		for (RandomizableContainerBlockEntity box : boxes()) {
			for (int i = box.getContainerSize() - 1; i >= 0 && got.getCount() < most; i--) {
				ItemStack there = box.getItem(i);
				if (there.isEmpty() || !which.test(there) || !got.isEmpty() && !ItemStack.isSameItemSameComponents(got, there)) {
					continue;
				}
				int n = Math.min(Math.min(most, there.getMaxStackSize()) - got.getCount(), there.getCount());
				if (n <= 0) {
					return got;
				}
				if (got.isEmpty()) {
					got = there.copyWithCount(n);
				} else {
					got.grow(n);
				}
				there.shrink(n);
				if (there.isEmpty()) {
					box.setItem(i, ItemStack.EMPTY);
				}
				box.setChanged();
				changed();
			}
		}
		return got;
	}

	/** Whether a player is looking into one of the chests now. */
	private boolean isBusy() {
		for (BlockPos pos : places()) {
			if (ChestBlockEntity.getOpenCount(level, pos) > 0 || level.getBlockState(pos).getValueOrElse(BarrelBlock.OPEN, false)) {
				return true;
			}
		}
		return false;
	}

	/** Puts all things of a kind together and fills up the stacks. Shulker boxes are left alone. */
	boolean sort() {
		if (isBusy()) {
			return false;
		}
		List<RandomizableContainerBlockEntity> boxes = boxes().stream().filter(b -> !(b.getBlockState().getBlock() instanceof ShulkerBoxBlock)).toList();
		List<ItemStack> all = new ArrayList<>();
		for (RandomizableContainerBlockEntity box : boxes) {
			for (int i = 0; i < box.getContainerSize(); i++) {
				ItemStack stack = box.getItem(i);
				if (!stack.isEmpty()) {
					all.add(stack.copy());
				}
			}
		}
		all.sort(Comparator.comparingInt((ItemStack s) -> shelf(s)).thenComparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem())).thenComparingInt(s -> s.getComponentsPatch().hashCode())
			.thenComparingInt(s -> -s.getCount()));
		List<ItemStack> full = new ArrayList<>();
		for (ItemStack stack : all) {
			// Two different things may share a hash, so every stack of the same item is asked.
			for (int i = full.size() - 1; i >= 0 && !stack.isEmpty() && full.get(i).is(stack.getItem()); i--) {
				ItemStack last = full.get(i);
				if (ItemStack.isSameItemSameComponents(last, stack) && last.getCount() < last.getMaxStackSize()) {
					int n = Math.min(stack.getCount(), last.getMaxStackSize() - last.getCount());
					last.grow(n);
					stack.shrink(n);
				}
			}
			if (!stack.isEmpty()) {
				full.add(stack);
			}
		}
		int next = 0;
		for (RandomizableContainerBlockEntity box : boxes) {
			for (int i = 0; i < box.getContainerSize(); i++) {
				box.setItem(i, next < full.size() ? full.get(next++) : ItemStack.EMPTY);
			}
			box.setChanged();
		}
		sorted = level.getGameTime();
		changed();
		return true;
	}

	/** Food first, then things for building, and tools at the end. */
	private static int shelf(ItemStack stack) {
		return stack.has(DataComponents.FOOD) ? 0 : stack.getMaxStackSize() == 1 ? 3 : stack.getItem() instanceof net.minecraft.world.item.BlockItem ? 1 : 2;
	}

	// --- Meals ---

	/** What a worker eats in a day. */
	static final int MEAL = 10;

	/** How filling something is for the table of the village, or 0 for what is kept for better days. */
	static int filling(ItemStack stack) {
		return Goods.MEALS.contains(stack.getItem()) && stack.getComponentsPatch().isEmpty() ? stack.getOrDefault(DataComponents.FOOD, new net.minecraft.world.food.FoodProperties.Builder().build()).nutrition() : 0;
	}

	/** For how many workers there is something to eat for a day. */
	int meals() {
		count();
		int all = 0;
		for (Item item : Goods.MEALS) {
			all += counts.getInt(item) * filling(new ItemStack(item));
		}
		return all / MEAL;
	}

	/** Someone eats, what there is most of first. */
	boolean eat() {
		if (meals() < 1) {
			return false;
		}
		for (int left = MEAL; left > 0; ) {
			Item most = Goods.MEALS.stream().max(Comparator.comparingInt(this::count)).orElseThrow();
			ItemStack one = take(s -> s.is(most) && filling(s) > 0, 1);
			if (one.isEmpty()) {
				return true;
			}
			left -= Math.max(1, filling(one));
		}
		return true;
	}
}
