package net.livingseasons.storage;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.Object2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongMaps;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.LivingSeasons;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * What is in one coffer. The item only carries its number, the contents are a file of their own in the world, so that a million
 * things in a pocket weigh as little as a stone, and only coffers that have changed are written again.
 */
public final class Coffer extends SavedData {
	private record Entry(ItemVariant what, long count) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
			ItemVariant.CODEC.fieldOf("what").forGetter(Entry::what), Codec.LONG.fieldOf("count").forGetter(Entry::count)).apply(i, Entry::new));
	}

	/** What can't be read, for example because a mod is gone, is kept as it is and comes back with the mod. */
	private static final Codec<Coffer> CODEC = Codec.either(Entry.CODEC, Codec.PASSTHROUGH).listOf().fieldOf("items").codec().xmap(Coffer::new, Coffer::entries);

	private final Object2LongLinkedOpenHashMap<ItemVariant> items = new Object2LongLinkedOpenHashMap<>();
	private final List<Dynamic<?>> unknown = new ArrayList<>();
	private long count;
	private int version;
	private final Set<Consumer<ItemVariant>> watchers = new CopyOnWriteArraySet<>();

	private Coffer() {
	}

	private Coffer(List<Either<Entry, Dynamic<?>>> entries) {
		for (Either<Entry, Dynamic<?>> e : entries) {
			e.ifLeft(entry -> {
				if (entry.count > 0 && !entry.what.isBlank()) {
					items.addTo(entry.what, entry.count);
					count += entry.count;
				}
			}).ifRight(unknown::add);
		}
	}

	private List<Either<Entry, Dynamic<?>>> entries() {
		List<Either<Entry, Dynamic<?>>> out = new ArrayList<>(items.size() + unknown.size());
		items.object2LongEntrySet().fastForEach(e -> out.add(Either.left(new Entry(e.getKey(), e.getLongValue()))));
		unknown.forEach(u -> out.add(Either.right(u)));
		return out;
	}

	static Coffer of(MinecraftServer server, UUID id) {
		return server.getDataStorage().computeIfAbsent(new SavedDataType<>(LivingSeasons.id("coffers/" + id), Coffer::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE));
	}

	public long count() {
		return count;
	}

	public int kinds() {
		return items.size() + unknown.size();
	}

	/** Goes up with every change. */
	int version() {
		return version;
	}

	public long count(ItemVariant what) {
		return items.getLong(what);
	}

	Iterable<Object2LongMap.Entry<ItemVariant>> all() {
		return Object2LongMaps.fastIterable(items);
	}

	/** How many of these still fit. */
	long room(CofferTier tier, ItemVariant what) {
		return !items.containsKey(what) && kinds() >= tier.kinds ? 0 : Math.max(0, tier.room - count);
	}

	long put(CofferTier tier, ItemVariant what, long most) {
		long n = Math.min(most, room(tier, what));
		if (n <= 0) {
			return 0;
		}
		items.addTo(what, n);
		count += n;
		changed(what);
		return n;
	}

	long take(ItemVariant what, long most) {
		long there = items.getLong(what), n = Math.min(most, there);
		if (n <= 0) {
			return 0;
		}
		if (n == there) {
			items.removeLong(what);
		} else {
			items.put(what, there - n);
		}
		count -= n;
		changed(what);
		return n;
	}

	private void changed(ItemVariant what) {
		version++;
		setDirty();
		for (Consumer<ItemVariant> watcher : watchers) {
			watcher.accept(what);
		}
	}

	void watch(Consumer<ItemVariant> watcher) {
		watchers.add(watcher);
	}

	void unwatch(Consumer<ItemVariant> watcher) {
		watchers.remove(watcher);
	}
}
