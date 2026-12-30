package net.livingseasons.storage;

import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageUtil;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ObjLongConsumer;
import java.util.function.Supplier;

/** A chest, or anything else that holds things, at a pipe. Others change it as well, so it is looked through again and again. */
final class ChestSource implements Source {
	private final ServerLevel level;
	private final GlobalPos at;
	private final Supplier<@Nullable Storage<ItemVariant>> chest;
	private final Filter filter;
	private final boolean gives, takes, onlyMore;
	private Object2LongMap<ItemVariant> seen = Object2LongMaps.emptyMap();
	private long looked = -1;
	private final Set<Consumer<ItemVariant>> watchers = new LinkedHashSet<>();

	/** @param onlyMore whether only such things go in that are there already */
	ChestSource(ServerLevel level, GlobalPos at, Supplier<@Nullable Storage<ItemVariant>> chest, Filter filter, boolean gives, boolean takes, boolean onlyMore) {
		this.level = level;
		this.at = at;
		this.chest = chest;
		this.filter = filter;
		this.gives = gives;
		this.takes = takes;
		this.onlyMore = onlyMore;
	}

	@Override
	public GlobalPos at() {
		return at;
	}

	@Override
	public void look() {
		if (looked == level.getGameTime()) {
			return;
		}
		looked = level.getGameTime();
		Object2LongMap<ItemVariant> now = new Object2LongOpenHashMap<>();
		Storage<ItemVariant> storage = chest.get();
		if (storage != null) {
			for (StorageView<ItemVariant> view : storage.nonEmptyViews()) {
				ItemVariant what = view.getResource();
				now.mergeLong(what, view.getAmount(), Long::sum);
			}
		}
		Object2LongMap<ItemVariant> before = seen;
		seen = now;
		if (!watchers.isEmpty()) {
			for (Object2LongMap.Entry<ItemVariant> e : now.object2LongEntrySet()) {
				if (before.getLong(e.getKey()) != e.getLongValue()) {
					tell(e.getKey());
				}
			}
			for (ItemVariant what : before.keySet()) {
				if (!now.containsKey(what)) {
					tell(what);
				}
			}
		}
	}

	private void tell(ItemVariant what) {
		watchers.forEach(w -> w.accept(what));
	}

	@Override
	public long count(ItemVariant what) {
		look();
		return gives && filter.passes(what) ? seen.getLong(what) : 0;
	}

	@Override
	public void each(ObjLongConsumer<ItemVariant> to) {
		look();
		if (gives) {
			for (Object2LongMap.Entry<ItemVariant> e : seen.object2LongEntrySet()) {
				if (filter.passes(e.getKey())) {
					to.accept(e.getKey(), e.getLongValue());
				}
			}
		}
	}

	@Override
	public int wants(ItemVariant what) {
		if (!takes || !filter.passes(what)) {
			return 0;
		}
		look();
		boolean has = seen.getLong(what) > 0;
		return onlyMore ? has || filter.wants(what) ? 5 : 0 : filter.wants(what) ? 6 : has ? 4 : 2;
	}

	/** Also asked while a hopper is about to put something into the ledger. */
	@SuppressWarnings("deprecation")
	@Override
	public long room(ItemVariant what) {
		Storage<ItemVariant> storage = chest.get();
		return storage == null ? 0 : StorageUtil.simulateInsert(storage, what, Long.MAX_VALUE, Transaction.getCurrentUnsafe());
	}

	@Override
	public long put(ItemVariant what, long most) {
		Storage<ItemVariant> storage = chest.get();
		if (storage == null || most <= 0) {
			return 0;
		}
		try (Transaction t = Transaction.openOuter()) {
			long n = storage.insert(what, most, t);
			t.commit();
			looked = -1;
			if (n > 0) {
				look();
			}
			return n;
		}
	}

	@Override
	public long take(ItemVariant what, long most) {
		Storage<ItemVariant> storage = chest.get();
		if (storage == null || !gives || most <= 0 || !filter.passes(what)) {
			return 0;
		}
		try (Transaction t = Transaction.openOuter()) {
			long n = storage.extract(what, most, t);
			t.commit();
			looked = -1;
			if (n > 0) {
				look();
			}
			return n;
		}
	}

	@Override
	public void watch(Consumer<ItemVariant> watcher) {
		watchers.add(watcher);
	}

	@Override
	public void unwatch(Consumer<ItemVariant> watcher) {
		watchers.remove(watcher);
	}
}
