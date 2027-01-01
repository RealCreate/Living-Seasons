package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.GlobalPos;

import java.util.function.Consumer;
import java.util.function.ObjLongConsumer;

record CofferSource(GlobalPos at, Coffer coffer, CofferTier tier, Filter filter) implements Source {
	@Override
	public long count(ItemVariant what) {
		return coffer.count(what);
	}

	@Override
	public void each(ObjLongConsumer<ItemVariant> to) {
		coffer.all().forEach(e -> to.accept(e.getKey(), e.getLongValue()));
	}

	@Override
	public int wants(ItemVariant what) {
		return !filter.passes(what) || !Vaults.fits(what) ? 0 : filter.wants(what) ? 6 : coffer.count(what) > 0 ? 4 : 3;
	}

	@Override
	public long room(ItemVariant what) {
		return coffer.room(tier, what);
	}

	@Override
	public long put(ItemVariant what, long most) {
		return coffer.put(tier, what, most);
	}

	@Override
	public long take(ItemVariant what, long most) {
		return coffer.take(what, most);
	}

	@Override
	public void watch(Consumer<ItemVariant> watcher) {
		coffer.watch(watcher);
	}

	@Override
	public void unwatch(Consumer<ItemVariant> watcher) {
		coffer.unwatch(watcher);
	}
}
