package net.livingseasons.runes;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Every runestone of a world. Saved with the Overworld. */
public final class StoneBook {
	/** @param owner who placed it, and may name it. Empty for stones that were always there */
	public record Stone(UUID id, String name, ResourceKey<Level> dimension, BlockPos pos, RuneKind kind, RuneRock rock, Optional<UUID> owner) {
		private static final Codec<RuneKind> KIND = named(RuneKind.values(), k -> k.id, RuneKind.RUNESTONE);
		private static final Codec<RuneRock> ROCK = named(RuneRock.values(), r -> r.id, RuneRock.STONE);

		static final Codec<Stone> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Stone::id),
			Codec.STRING.fieldOf("name").forGetter(Stone::name),
			Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Stone::dimension),
			BlockPos.CODEC.fieldOf("pos").forGetter(Stone::pos),
			KIND.fieldOf("kind").forGetter(Stone::kind),
			ROCK.fieldOf("rock").forGetter(Stone::rock),
			UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(Stone::owner)
		).apply(i, Stone::new));

		private static <T> Codec<T> named(T[] values, java.util.function.Function<T, String> id, T fallback) {
			return Codec.STRING.xmap(s -> {
				for (T value : values) {
					if (id.apply(value).equals(s)) {
						return value;
					}
				}
				return fallback;
			}, id);
		}

		boolean at(ResourceKey<Level> dimension, BlockPos pos) {
			return this.dimension == dimension && this.pos.equals(pos);
		}

		Stone named(String name) {
			return new Stone(id, name, dimension, pos, kind, rock, owner);
		}
	}

	static final Codec<StoneBook> CODEC = Stone.CODEC.listOf().xmap(StoneBook::new, book -> List.copyOf(book.stones.values()));

	private final Map<UUID, Stone> stones = new LinkedHashMap<>();

	StoneBook() {
	}

	private StoneBook(List<Stone> list) {
		list.forEach(this::put);
	}

	public @Nullable Stone get(UUID id) {
		return stones.get(id);
	}

	public Collection<Stone> all() {
		return stones.values();
	}

	void put(Stone stone) {
		stones.put(stone.id(), stone);
	}

	void remove(UUID id) {
		stones.remove(id);
	}
}
