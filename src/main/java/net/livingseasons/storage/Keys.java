package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Whom everyone lets use their storage. */
final class Keys extends SavedData {
	private static final SavedDataType<Keys> TYPE = new SavedDataType<>(LivingSeasons.id("storage_keys"), Keys::new,
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING)).fieldOf("keys").codec().xmap(Keys::new, k -> k.keys), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Map<UUID, String>> keys = new HashMap<>();

	private Keys() {
	}

	private Keys(Map<UUID, Map<UUID, String>> keys) {
		keys.forEach((owner, friends) -> this.keys.put(owner, new LinkedHashMap<>(friends)));
	}

	static Keys of(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	/** The friends of an owner, with the names they had when they got their key. */
	Map<UUID, String> of(UUID owner) {
		return keys.getOrDefault(owner, Map.of());
	}

	/** Whether someone may use what belongs to an owner. What belongs to nobody is for everyone. */
	boolean allows(@Nullable UUID owner, UUID who) {
		return owner == null || owner.equals(who) || of(owner).containsKey(who);
	}

	void set(UUID owner, UUID friend, @Nullable String name) {
		if (name == null) {
			Map<UUID, String> friends = keys.get(owner);
			if (friends != null) {
				friends.remove(friend);
			}
		} else if (!owner.equals(friend)) {
			keys.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(friend, name);
		}
		setDirty();
		Nets.changed();
	}
}
