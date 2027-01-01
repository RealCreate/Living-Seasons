package net.livingseasons.storage;

import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.core.GlobalPos;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.ObjLongConsumer;

/** A place where the things of a network are: a coffer in a vault, or a chest at a pipe. */
interface Source {
	/** From where things are sent, and where they are sent to: the vault, or the pipe at the chest. */
	GlobalPos at();

	/** How many there are that may be taken. */
	long count(ItemVariant what);

	void each(ObjLongConsumer<ItemVariant> to);

	/** How well something belongs here: 0 if it may not go in, more is better. */
	int wants(ItemVariant what);

	/** How many of these fit, at least for the first stack. */
	long room(ItemVariant what);

	long put(ItemVariant what, long most);

	long take(ItemVariant what, long most);

	/** Looks whether someone has changed something by hand. */
	default void look() {
	}

	/** Is told whatever changes from now on. */
	void watch(Consumer<ItemVariant> watcher);

	void unwatch(Consumer<ItemVariant> watcher);

	/** The coffer, if it is one. */
	default @Nullable Coffer coffer() {
		return null;
	}
}
