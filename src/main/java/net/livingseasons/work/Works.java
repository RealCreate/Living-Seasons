package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a home village has for its workers.
 *
 * @param desk   where its storehouse is run from
 * @param orders how many of a thing should always be in the storehouse
 * @param mines  the mines that belong to it
 * @param told   the day of the world when the players last heard what is missing
 */
record Works(String town, Optional<BlockPos> desk, List<Post> posts, Map<Item, Integer> orders, long told, List<Mine> mines) {
	/**
	 * A place where people work: a square around a post.
	 *
	 * @param grow whether they may make it larger than it is: new fields, new trees, more animals
	 */
	record Post(BlockPos pos, Job job, int radius, boolean grow) {
		static final Codec<Post> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Post::pos),
			Job.CODEC.fieldOf("job").forGetter(Post::job),
			Codec.INT.fieldOf("radius").forGetter(Post::radius),
			Codec.BOOL.optionalFieldOf("grow", true).forGetter(Post::grow)
		).apply(i, Post::new));

		boolean covers(double x, double z) {
			return Math.abs(x - pos.getX() - 0.5) <= radius + 0.5 && Math.abs(z - pos.getZ() - 0.5) <= radius + 0.5;
		}
	}

	private static final Codec<Works> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(Works::town),
		BlockPos.CODEC.optionalFieldOf("desk").forGetter(Works::desk),
		Post.CODEC.listOf().optionalFieldOf("posts", List.of()).forGetter(Works::posts),
		Codec.unboundedMap(BuiltInRegistries.ITEM.byNameCodec(), Codec.INT).optionalFieldOf("orders", Map.of()).forGetter(Works::orders),
		Codec.LONG.optionalFieldOf("told", -1L).forGetter(Works::told),
		Mine.CODEC.listOf().optionalFieldOf("mines", List.of()).forGetter(Works::mines)
	).apply(i, Works::new));

	private static final AttachmentType<Map<String, Works>> ALL = AttachmentRegistry.create(LivingSeasons.id("village_works"), b -> b.persistent(
		CODEC.listOf().xmap(list -> {
			Map<String, Works> out = new LinkedHashMap<>();
			list.forEach(w -> out.put(w.town(), w));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	static void init() {
	}

	static Works of(MinecraftServer server, String town) {
		Works works = server.overworld().getAttachedOrCreate(ALL).get(town);
		return works == null ? new Works(town, Optional.empty(), List.of(), Map.of(), -1, List.of()) : works;
	}

	Works save(MinecraftServer server) {
		Map<String, Works> all = server.overworld().getAttachedOrCreate(ALL);
		all.put(town, this);
		server.overworld().setAttached(ALL, all); // marks it for saving
		return this;
	}

	@Nullable Post post(BlockPos pos) {
		return posts.stream().filter(p -> p.pos().equals(pos)).findFirst().orElse(null);
	}

	Works at(@Nullable BlockPos desk) {
		return new Works(town, Optional.ofNullable(desk), posts, orders, told, mines);
	}

	/** Adds a post, or changes the one that is there. */
	Works with(Post post) {
		List<Post> all = new ArrayList<>(posts);
		all.removeIf(p -> p.pos().equals(post.pos()));
		all.add(post);
		return new Works(town, desk, List.copyOf(all), orders, told, mines);
	}

	Works without(BlockPos pos) {
		return new Works(town, desk, posts.stream().filter(p -> !p.pos().equals(pos)).toList(), orders, told, mines);
	}

	/** The mine that a post stands beside, or null. */
	@Nullable Mine mine(BlockPos post) {
		return mines.stream().filter(m -> Math.abs(m.top().getX() - post.getX()) <= 6 && Math.abs(m.top().getZ() - post.getZ()) <= 6 && Math.abs(m.top().getY() - post.getY()) <= 5).findFirst().orElse(null);
	}

	/** Adds a mine, or changes the one that is there. */
	Works with(Mine mine) {
		List<Mine> all = new ArrayList<>(mines);
		all.removeIf(m -> m.top().equals(mine.top()));
		all.add(mine);
		return new Works(town, desk, posts, orders, told, List.copyOf(all));
	}

	Works order(Item item, int count) {
		Map<Item, Integer> all = new LinkedHashMap<>(orders);
		if (count > 0) {
			all.put(item, count);
		} else {
			all.remove(item);
		}
		return new Works(town, desk, posts, java.util.Collections.unmodifiableMap(all), told, mines);
	}

	Works tell(long day) {
		return new Works(town, desk, posts, orders, day, mines);
	}
}
