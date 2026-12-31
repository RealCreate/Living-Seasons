package net.livingseasons.storage;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Something that belongs to the player who placed it. */
interface Owned {
	@Nullable UUID owner();
}
