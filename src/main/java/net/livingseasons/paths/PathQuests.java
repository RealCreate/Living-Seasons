package net.livingseasons.paths;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.challenges.Challenges;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.paths.PathGoals.Event;
import net.livingseasons.paths.PathGoals.Goal;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Three quests are open on every path: a small, a medium and a big one. A finished one makes room for the next, without end. */
public final class PathQuests {
	/** Ticks before a quest on the same path can be swapped again. */
	public static final long SWAP_REST = 24000;

	/**
	 * @param goal  {@link Goal#id()}
	 * @param size  0 to 2
	 * @param level the path level it came up at, which sets what it asks for and what it pays
	 */
	public record Open(String goal, int size, int level, int progress) {
		static final Codec<Open> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("goal").forGetter(Open::goal),
			Codec.INT.fieldOf("size").forGetter(Open::size),
			Codec.INT.fieldOf("level").forGetter(Open::level),
			Codec.INT.fieldOf("progress").forGetter(Open::progress)
		).apply(i, Open::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Open> STREAM_CODEC = StreamCodec.of((buf, o) -> {
			buf.writeUtf(o.goal);
			buf.writeVarInt(o.size);
			buf.writeVarInt(o.level);
			buf.writeVarInt(o.progress);
		}, buf -> new Open(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

		public @Nullable Goal what() {
			return PathGoals.get(goal);
		}

		public int amount() {
			Goal what = what();
			return what == null ? 1 : what.amount(size, level);
		}

		public boolean ready() {
			return progress >= amount();
		}

		public int pay() {
			return PathGoals.pay(size, level);
		}
	}

	/**
	 * @param open    path ordinal times three plus size, always complete once the player has joined
	 * @param swapped path id to the game time of the last swap
	 */
	public record Log(List<Open> open, Map<String, Long> swapped) {
		static final Log EMPTY = new Log(List.of(), Map.of());
		static final Codec<Log> CODEC = RecordCodecBuilder.create(i -> i.group(
			Open.CODEC.listOf().optionalFieldOf("open", List.of()).forGetter(Log::open),
			Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("swapped", Map.of()).forGetter(Log::swapped)
		).apply(i, Log::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Log> STREAM_CODEC = StreamCodec.composite(
			Open.STREAM_CODEC.apply(ByteBufCodecs.list()), Log::open,
			ByteBufCodecs.<RegistryFriendlyByteBuf, String, Long, Map<String, Long>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_LONG), Log::swapped,
			Log::new);

		public Log {
			open = List.copyOf(open);
			swapped = Map.copyOf(swapped);
		}

		/** The quests of a path, small to big. Empty before the first ones are drawn. */
		public List<Open> of(Path path) {
			int from = path.ordinal() * PathGoals.COUNT;
			return open.size() < from + PathGoals.COUNT ? List.of() : open.subList(from, from + PathGoals.COUNT);
		}

		Log with(int index, Open quest) {
			List<Open> list = new ArrayList<>(open);
			list.set(index, quest);
			return new Log(list, swapped);
		}
	}

	public static final AttachmentType<Log> LOG = AttachmentRegistry.<Log>create(LivingSeasons.id("path_quests"), b -> b
		.persistent(Log.CODEC).copyOnDeath().initializer(() -> Log.EMPTY).syncWith(Log.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private PathQuests() {
	}

	static void init() {
	}

	public static Log log(Player player) {
		return player.getAttachedOrElse(LOG, Log.EMPTY);
	}

	/** Draws whatever is missing: everything the first time, and later the place of a quest that is gone from the mod. */
	static void fill(ServerPlayer player) {
		Log log = log(player);
		Path[] paths = Path.values();
		List<Open> list = new ArrayList<>();
		boolean changed = log.open.size() != paths.length * PathGoals.COUNT;
		for (int i = 0; i < paths.length * PathGoals.COUNT; i++) {
			Path path = paths[i / PathGoals.COUNT];
			Open old = i < log.open.size() ? log.open.get(i) : null;
			Goal what = old == null ? null : old.what();
			if (what == null || what.path() != path || old.size != i % PathGoals.COUNT) {
				old = draw(player, path, i % PathGoals.COUNT, list.subList(i / PathGoals.COUNT * PathGoals.COUNT, i), null);
				changed = true;
			}
			list.add(old);
		}
		if (changed) {
			player.setAttached(LOG, new Log(list, log.swapped));
		}
	}

	private static Open draw(ServerPlayer player, Path path, int size, List<Open> others, @Nullable Open last) {
		Set<String> not = new HashSet<>();
		others.forEach(o -> not.add(o.goal));
		if (last != null) {
			not.add(last.goal);
		}
		int level = Paths.data(player).level(path);
		return new Open(PathGoals.pick(path, level, not, player.getRandom()).id(), size, level, 0);
	}

	/** Something that quests count. */
	public static void happened(ServerPlayer player, Event event, String key, int amount) {
		Challenges.happened(player, "path/" + event, key, amount);
		if (!Paths.on() || amount <= 0 || player.isCreative() || player.isSpectator()) {
			return;
		}
		Log log = log(player);
		Log now = log;
		for (int i = 0; i < log.open.size(); i++) {
			Open quest = log.open.get(i);
			Goal goal = quest.what();
			if (goal == null || goal.event() != event || !goal.keys().isEmpty() && !goal.keys().contains(key)) {
				continue;
			}
			int all = quest.amount();
			if (quest.progress >= all) {
				continue;
			}
			Open changed = new Open(quest.goal, quest.size, quest.level, Math.min(all, quest.progress + amount));
			now = now.with(i, changed);
			if (changed.ready()) {
				player.sendSystemMessage(Component.literal(goal.path().displayName + " quest done: ").withStyle(ChatFormatting.GREEN)
					.append(Component.literal(goal.text(all) + ". ").withStyle(ChatFormatting.WHITE))
					.append(Component.literal("Press K and turn to Paths for your reward.").withStyle(ChatFormatting.GRAY)));
				player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
			}
		}
		if (now != log) {
			player.setAttached(LOG, now);
		}
	}

	/** Takes the reward of a finished quest and draws the next. */
	static boolean collect(ServerPlayer player, Path path, int size) {
		List<Open> quests = log(player).of(path);
		if (quests.isEmpty() || !quests.get(size).ready()) {
			return false;
		}
		Open done = quests.get(size);
		// First the XP, so that the next quest fits the new level.
		Paths.add(player, path, done.pay());
		Deeds.event(player, "path_quest", path.id, 1);
		replace(player, path, size, done);
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.2f);
		return true;
	}

	/** Draws another quest in the place of one, once a day on each path. */
	static boolean swap(ServerPlayer player, Path path, int size) {
		Log log = log(player);
		if (log.of(path).isEmpty() || log.of(path).get(size).ready() || !maySwap(player, path)) {
			return false;
		}
		Map<String, Long> swapped = new HashMap<>(log.swapped);
		swapped.put(path.id, player.level().getGameTime());
		player.setAttached(LOG, new Log(log.open, swapped));
		replace(player, path, size, log.of(path).get(size));
		return true;
	}

	/** Works on both sides. */
	public static boolean maySwap(Player player, Path path) {
		Long last = log(player).swapped.get(path.id);
		long now = player.level().getGameTime();
		return last == null || now < last || now - last >= SWAP_REST;
	}

	private static void replace(ServerPlayer player, Path path, int size, Open last) {
		Log log = log(player);
		List<Open> others = new ArrayList<>(log.of(path));
		others.remove(size);
		player.setAttached(LOG, log.with(path.ordinal() * PathGoals.COUNT + size, draw(player, path, size, others, last)));
	}
}
