package net.livingseasons.challenges;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.challenges.Challenge.Slot;
import net.livingseasons.challenges.ChallengeLog.Open;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Danger;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.paths.Path;
import net.livingseasons.paths.Paths;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.story.Stories;
import net.livingseasons.together.Owed;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Three challenges for every season: one to go out, one to be brave, one for what the time of the year is good for. Everyone in a
 * world gets the same three, but how much they ask for grows with the player. A finished one pays at once, and all three pay extra.
 */
public final class Challenges {
	public static final AttachmentType<ChallengeLog> LOG = AttachmentRegistry.<ChallengeLog>create(LivingSeasons.id("challenges"), b -> b
		.persistent(ChallengeLog.CODEC).copyOnDeath().initializer(() -> ChallengeLog.EMPTY).syncWith(ChallengeLog.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	/**
	 * Which season of this world it is, because the calendar only knows the time of the year.
	 *
	 * @param number counts up with every season
	 * @param been   how often each season was there, by name
	 */
	record Turn(int number, String season, Map<String, Integer> been) {
		static final Codec<Turn> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("number").forGetter(Turn::number),
			Codec.STRING.fieldOf("season").forGetter(Turn::season),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("been", Map.of()).forGetter(Turn::been)
		).apply(i, Turn::new));

		Turn next(Season to) {
			Map<String, Integer> more = new HashMap<>(been);
			more.merge(to.id(), 1, Integer::sum);
			return new Turn(number + 1, to.id(), Map.copyOf(more));
		}
	}

	private static final AttachmentType<Turn> TURN = AttachmentRegistry.create(LivingSeasons.id("challenge_season"), b -> b.persistent(Turn.CODEC));

	/** From these levels of their best path on, a player gets bigger challenges and rewards. */
	private static final int[] RANKS = {10, 30};
	/** The part of a path level that a challenge is worth. */
	private static final float PATH_XP = 0.25f;
	/** Monsters this far out count as far, from 1700 blocks on. */
	private static final int FAR = 2;

	private Challenges() {
	}

	public static void init() {
		Owed.register("challenge", Challenges::pay);
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 13 && on() && SeasonClock.isActive()) {
				Turn turn = turn(server);
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					// A moment after they came in, so that their own game is ready for the news.
					if (!player.isSpectator() && player.isAlive() && player.tickCount > 60) {
						look(player, turn);
					}
				}
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			var slot = Commands.argument("number", Compat.integer(1, Slot.values().length));
			var finish = Commands.argument("number", Compat.integer(1, Slot.values().length));
			dispatcher.register(Commands.literal("challenges")
				.executes(c -> c.getSource().getEntity() instanceof ServerPlayer player ? show(player) : 0)
				.then(Commands.literal("swap").then(slot.executes(c ->
					c.getSource().getEntity() instanceof ServerPlayer player && swap(player, Compat.getInteger(c, "number") - 1) ? 1 : 0)))
				.then(Commands.literal("finish").requires(Compat.operators()).then(finish.executes(c ->
					c.getSource().getEntity() instanceof ServerPlayer player && finish(player, Compat.getInteger(c, "number") - 1) ? 1 : 0))));
		});
	}

	public static boolean on() {
		return BandConfig.INSTANCE.seasonChallenges;
	}

	public static ChallengeLog log(Player player) {
		return player.getAttachedOrElse(LOG, ChallengeLog.EMPTY);
	}

	/** The season this world is in, counted on if it has changed. */
	private static Turn turn(MinecraftServer server) {
		ServerLevel level = server.overworld();
		Turn turn = level.getAttached(TURN);
		Season now = SeasonClock.season();
		if (turn == null || !turn.season.equals(now.id())) {
			turn = (turn == null ? new Turn(-1, "", Map.of()) : turn).next(now);
			level.setAttached(TURN, turn);
		}
		return turn;
	}

	private static void look(ServerPlayer player, Turn turn) {
		ChallengeLog log = log(player);
		if (log.season() != turn.number || log.open().stream().anyMatch(o -> o.what() == null)) {
			begin(player, turn, log);
		}
		player.level().getBiome(player.blockPosition()).unwrapKey().ifPresent(key -> happened(player, "biome", key.identifier().toString(), 1));
	}

	private static void begin(ServerPlayer player, Turn turn, ChallengeLog before) {
		Season season = SeasonClock.season();
		List<Open> open = new ArrayList<>();
		for (Slot slot : Slot.values()) {
			open.add(new Open(pick(player.level().getServer(), turn, season, slot, 0).id(), 0, List.of()));
		}
		player.setAttached(LOG, new ChallengeLog(turn.number, season.id(), rank(player), open, false, before.done(), before.full(), before.isFull() ? before.streak() : 0));
		Stories.news(player, "livingseasons.challenge.now." + season.id(), "livingseasons.challenge.new", "", Sign.STORY);
	}

	/** They take turns, beginning somewhere else in every world. Whoever swaps gets the one after the next, so that next year is new too. */
	private static Challenge pick(MinecraftServer server, Turn turn, Season season, Slot slot, int further) {
		List<Challenge> all = Challenge.of(season, slot);
		long from = (server.overworld().getSeed() ^ slot.ordinal() * 0x9E3779B97F4A7C15L) * 0x2545F4914F6CDD1DL >>> 33;
		return all.get((int) ((from + turn.been.getOrDefault(season.id(), 1) + further) % all.size()));
	}

	/** How far a player has come: 0 to 2. */
	private static int rank(ServerPlayer player) {
		int best = 0;
		if (Paths.on()) {
			for (Path path : Path.values()) {
				best = Math.max(best, Paths.data(player).level(path));
			}
		}
		int rank = 0;
		while (rank < RANKS.length && best >= RANKS[rank]) {
			rank++;
		}
		return rank;
	}

	// --- What happens ---

	/** A monster was beaten in a real fight, by the player or by those who are with them. Those in farms never come here. */
	public static void slew(ServerPlayer player, Entity monster) {
		String type = BuiltInRegistries.ENTITY_TYPE.getKey(monster.getType()).getPath();
		happened(player, "slew", type, 1);
		if (!Danger.on() || Danger.level(player.level(), monster.blockPosition()) >= FAR) {
			happened(player, "slew_far", type, 1);
		}
	}

	/** Something that challenges may count. Everything that advancements and quests count comes by here. */
	public static void happened(ServerPlayer player, String stat, String key, int amount) {
		if (amount <= 0 || !on() || player.isCreative() || player.isSpectator()) {
			return;
		}
		ChallengeLog log = log(player);
		for (int slot = 0; slot < log.open().size(); slot++) {
			Open open = log.open().get(slot);
			Challenge what = open.what();
			if (what == null || !what.stat().equals(stat) || !what.keys().isEmpty() && !what.keys().contains(key) || open.isDone(log.rank())) {
				continue;
			}
			List<String> seen = open.seen();
			if (what.unit() == Challenge.Unit.KINDS) {
				if (seen.contains(key)) {
					continue;
				}
				seen = new ArrayList<>(seen);
				seen.add(key);
				amount = 1;
			}
			// No stat belongs to two slots of a season.
			set(player, log.with(slot, new Open(open.id(), Math.min(what.amount(log.rank()), open.progress() + amount), seen)), slot, what);
			return;
		}
	}

	private static void set(ServerPlayer player, ChallengeLog log, int slot, Challenge what) {
		if (!log.open().get(slot).isDone(log.rank())) {
			player.setAttached(LOG, log);
			return;
		}
		log = log.finished();
		player.setAttached(LOG, log);
		Stories.news(player, "livingseasons.challenge.done", what.text(), what.told(what.amount(log.rank())), Sign.DONE);
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.2f);
		owe(player, log, slot);
		Deeds.event(player, "challenge", what.slot().name().toLowerCase(java.util.Locale.ROOT), 1);
		if (log.isFull()) {
			Stories.news(player, "livingseasons.challenge.all", "livingseasons.challenge.all.about", "", Sign.DONE);
			owe(player, log, Slot.values().length);
			Deeds.add(player, "challenge_season", 1);
			Deeds.max(player, "max/challenge_streak", log.streak());
			if (SeasonClock.seasonProgress() < 0.5f) {
				Deeds.add(player, "challenge_early", 1);
			}
		}
	}

	// --- Rewards ---

	private static void owe(ServerPlayer player, ChallengeLog log, int slot) {
		CompoundTag about = new CompoundTag();
		about.putString("season", log.name());
		about.putInt("rank", log.rank());
		about.putInt("slot", slot);
		Owed.pay(player.level().getServer(), player.getUUID(), "challenge", about);
	}

	private static void pay(ServerPlayer player, CompoundTag about, boolean late) {
		int slot = about.getIntOr("slot", 0);
		int rank = about.getIntOr("rank", 0);
		Season season = Season.byId(about.getStringOr("season", "spring"));
		for (String line : slot < Slot.values().length ? reward(season, rank) : grandReward(rank)) {
			Stories.give(player, Stories.reward(player.level(), player, line));
		}
		if (slot < Slot.values().length) {
			Path path = Slot.values()[slot].path;
			Paths.add(player, path, Math.round(Path.need(Paths.data(player).level(path)) * PATH_XP));
		}
	}

	/** What every challenge pays, written as in {@link net.livingseasons.story.StoryBook}. */
	public static List<String> reward(Season season, int rank) {
		int more = rank + 2;
		return List.of("emerald x " + 3 * more, switch (season) {
			case SPRING -> "bone_meal x " + 8 * more;
			case SUMMER -> "honey_bottle x " + 2 * more;
			case FALL -> "pumpkin_pie x " + 3 * more;
			case WINTER -> "golden_carrot x " + 3 * more;
		});
	}

	/** What there is on top for all three. */
	public static List<String> grandReward(int rank) {
		return switch (rank) {
			case 0 -> List.of("diamond x 2", "golden_apple", "rune");
			case 1 -> List.of("diamond x 3", "golden_apple x 2", "rune x 2");
			default -> List.of("diamond x 5", "golden_apple x 2", "rune x 2", "greater");
		};
	}

	// --- Commands, also for the book ---

	/** Another challenge instead of one that is not finished, once a season. */
	static boolean swap(ServerPlayer player, int slot) {
		ChallengeLog log = log(player);
		if (!on() || log.swapped() || slot >= log.open().size() || log.open().get(slot).isDone(log.rank())) {
			return false;
		}
		MinecraftServer server = player.level().getServer();
		player.setAttached(LOG, log.swap(slot, pick(server, turn(server), log.which(), Slot.values()[slot], 2).id()));
		return true;
	}

	private static boolean finish(ServerPlayer player, int slot) {
		ChallengeLog log = log(player);
		if (slot >= log.open().size() || log.open().get(slot).isDone(log.rank())) {
			return false;
		}
		Challenge what = log.open().get(slot).what();
		if (what == null) {
			return false;
		}
		set(player, log.with(slot, new Open(what.id(), what.amount(log.rank()), List.of())), slot, what);
		return true;
	}

	private static int show(ServerPlayer player) {
		ChallengeLog log = log(player);
		player.sendSystemMessage(Component.translatable("livingseasons.challenge.title." + log.name()).withStyle(ChatFormatting.GOLD));
		for (Open open : log.open()) {
			Challenge what = open.what();
			if (what != null) {
				int amount = what.amount(log.rank());
				player.sendSystemMessage(Component.translatable(what.text(), what.told(amount)).append("  " + what.told(open.progress(), amount))
					.withStyle(open.isDone(log.rank()) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
			}
		}
		return log.open().size();
	}
}
