package net.livingseasons.paths;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * How far a player is on each path. Immutable, like the data of skills.
 *
 * @param xp    path id to XP
 * @param main  id of the main path, empty until one is chosen
 * @param gifts path id to the last level whose gift was taken
 */
public record PathData(Map<String, Long> xp, Optional<String> main, Map<String, Integer> gifts) {
	public static final PathData EMPTY = new PathData(Map.of(), Optional.empty(), Map.of());

	static final Codec<PathData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("xp", Map.of()).forGetter(PathData::xp),
		Codec.STRING.optionalFieldOf("main").forGetter(PathData::main),
		Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("gifts", Map.of()).forGetter(PathData::gifts)
	).apply(i, PathData::new));

	static final StreamCodec<RegistryFriendlyByteBuf, PathData> STREAM_CODEC = StreamCodec.of((buf, d) -> {
		for (Path p : Path.values()) {
			buf.writeVarLong(d.xp(p));
			buf.writeVarInt(d.gift(p));
		}
		Path main = d.mainPath();
		buf.writeVarInt(main == null ? 0 : main.ordinal() + 1);
	}, buf -> {
		Map<String, Long> xp = new HashMap<>();
		Map<String, Integer> gifts = new HashMap<>();
		for (Path p : Path.values()) {
			xp.put(p.id, buf.readVarLong());
			gifts.put(p.id, buf.readVarInt());
		}
		int main = buf.readVarInt();
		return new PathData(xp, main < 1 || main > Path.values().length ? Optional.empty() : Optional.of(Path.values()[main - 1].id), gifts);
	});

	public PathData {
		xp = Map.copyOf(xp);
		gifts = Map.copyOf(gifts);
	}

	public long xp(Path path) {
		return xp.getOrDefault(path.id, 0L);
	}

	public int level(Path path) {
		return Path.levelFor(xp(path));
	}

	public @Nullable Path mainPath() {
		return main.map(Path::byId).orElse(null);
	}

	/** The last level whose gift was taken. Nobody gets a gift for level 1. */
	public int gift(Path path) {
		return Math.max(1, gifts.getOrDefault(path.id, 1));
	}

	/** How many gifts wait. */
	public int waiting(Path path) {
		return Math.max(0, level(path) - gift(path));
	}

	public String title(Path path) {
		return path.title(level(path));
	}

	/** Perks are for good: they work whatever the main path is. */
	public boolean has(PathPerk perk) {
		return level(perk.path) >= perk.level;
	}

	PathData withXp(Path path, long value) {
		Map<String, Long> m = new HashMap<>(xp);
		m.put(path.id, Math.max(0, value));
		return new PathData(m, main, gifts);
	}

	PathData withMain(Path path) {
		return new PathData(xp, Optional.of(path.id), gifts);
	}

	PathData withGift(Path path, int level) {
		Map<String, Integer> m = new HashMap<>(gifts);
		m.put(path.id, level);
		return new PathData(xp, main, m);
	}
}
