package net.livingseasons.deeds;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.livingseasons.challenges.Challenges;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.LivingSeasons;
import net.livingseasons.danger.Fights;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.livingseasons.world.SeasonServer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Counts what players do and grants our advancements for it. Other code reports with {@link #event}, {@link #add} and
 * {@link #max}; {@link Watcher} looks at each player once a second for the rest. A stat only does work when it passes a
 * step that some advancement waits for.
 */
public final class Deeds {
	public static final AttachmentType<Tally> TALLY = AttachmentRegistry.create(LivingSeasons.id("deeds"),
		b -> b.persistent(Tally.CODEC).copyOnDeath().initializer(Tally::new));

	private record Wait(Identifier deed, DeedBook.Goal goal) {
	}

	/** Which advancements wait for a stat. */
	private static final Map<String, List<Wait>> WAITING = new HashMap<>();
	/** The last deed of the chapter, which waits for this one. */
	private static final Map<Identifier, Identifier> FINALE = new HashMap<>();

	/** While a joining player catches up: one line for all of it, not a message and a fanfare for each. */
	private static boolean quiet;
	private static int quietly;

	private static final Identifier OTHER_PACK = Identifier.fromNamespaceAndPath("blazeandcave", "bacap/root");

	private Deeds() {
	}

	public static void init() {
		for (DeedBook.Chapter chapter : DeedBook.CHAPTERS) {
			for (DeedBook.Deed deed : chapter.deeds()) {
				Identifier id = DeedBook.id(chapter, deed);
				if (deed.goals() == null) {
					chapter.deeds().stream().filter(d -> d != deed).forEach(d -> FINALE.put(DeedBook.id(chapter, d), id));
					continue;
				}
				for (DeedBook.Goal goal : deed.goals()) {
					for (String stat : goal.stats()) {
						WAITING.computeIfAbsent(stat, s -> new ArrayList<>()).add(new Wait(id, goal));
					}
				}
			}
		}
		Standings.init();
		Watcher.watchGameStats(WAITING.keySet());
		Explorer.init(WAITING.keySet());

		PayloadTypeRegistry.clientboundPlay().register(StandingsPayload.TYPE, StandingsPayload.CODEC);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			joined(handler.player);
			Standings.refresh(handler.player);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Watcher.forget(handler.player));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((player.tickCount + player.getId()) % 20 == 0 && !player.isSpectator()) {
					Watcher.look(player);
				}
			}
			Standings.tick(server);
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof ServerPlayer player && killed instanceof Enemy) {
				event(player, "kill", BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).getPath(), 1);
				if (SeasonServer.isInBlizzard(player)) {
					add(player, "kill_blizzard", 1);
				}
				int danger = Fights.rewardLevel(killed, player);
				if (danger >= Ventures.FAR) {
					add(player, "kill_far", 1);
				}
				max(player, "max/kill_danger", danger);
				if (source.getDirectEntity() instanceof ElderDragon) {
					add(player, "elder_breath", 1);
				}
			} else if (killer instanceof Dragon dragon && killed instanceof Enemy && dragon.isAvenging(killed) && dragon.getOwner() instanceof ServerPlayer owner) {
				add(owner, "dragon_guarded", 1);
			}
		});
		// Nobody is told who built a golem, so it goes to whoever stands next to a new one.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.tickCount == 0 && BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath().equals("snow_golem")) {
				near(level, entity.blockPosition(), 8, "snow_golem");
			}
		});
	}

	// --- Reporting ---

	/** Something happened n times: counts it as "kind", by season, by key and by both, and counts how many different keys there were. */
	public static void event(ServerPlayer player, String kind, String key, int n) {
		net.livingseasons.paths.Paths.deed(player, kind, key);
		net.livingseasons.music.Songs.onDeed(player, kind, key);
		if (!kind.equals("biome")) { // challenges look for lands themselves, because this is only told once
			Challenges.happened(player, kind, key, n);
		}
		String season = seasonSuffix();
		String byKey = kind + "/" + key;
		Tally tally = tally(player);
		if (tally.get(byKey) == 0) {
			plus(player, tally, "kinds/" + kind, 1);
		}
		if (tally.get(byKey + season) == 0) {
			plus(player, tally, "kinds/" + kind + season, 1);
		}
		plus(player, tally, byKey, n);
		plus(player, tally, byKey + season, n);
		plus(player, tally, kind, n);
		plus(player, tally, kind + season, n);
	}

	/** Counts "stat" and "stat@season". */
	public static void add(ServerPlayer player, String stat, int n) {
		Challenges.happened(player, stat, "", n);
		Tally tally = tally(player);
		plus(player, tally, stat, n);
		plus(player, tally, stat + seasonSuffix(), n);
	}

	/** Remembers the highest value of a stat. */
	public static void max(ServerPlayer player, String stat, int value) {
		Tally tally = tally(player);
		int old = tally.get(stat);
		if (value > old) {
			tally.set(stat, value);
			passed(player, stat, old, value);
		}
	}

	/** Reports for every player close enough to have seen it. */
	public static void near(ServerLevel level, BlockPos pos, double radius, String stat) {
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.blockPosition().distSqr(pos) <= radius * radius) {
				add(player, stat, 1);
			}
		}
	}

	/** The things skills count for their trials. */
	public static void trial(ServerPlayer player, Trial.Kind kind, String key, int amount, double distance) {
		switch (kind) {
			case TREE_FELLED -> {
				event(player, "fell", key, 1);
				max(player, "max/fell", amount);
			}
			case DUG -> {
				if (key.startsWith("snow")) {
					add(player, "dug/snow", 1);
				}
			}
			case HARVEST -> event(player, "harvest", key, 1);
			case CATCH -> {
				if (key.equals("treasure")) {
					add(player, "catch/treasure", 1);
				} else if (!key.equals("junk")) {
					event(player, "catch", key, 1);
				}
			}
			case BREED -> event(player, "breed", key, 1);
			case TAME -> event(player, "tame", key, 1);
			case CHEST -> event(player, "chest", key, 1);
			case ARROW_HIT -> max(player, "max/arrow", (int) distance);
			case FALL -> max(player, "max/fall", (int) distance);
			default -> {
			}
		}
	}

	/** How often a player has done something, by the name it is counted under. */
	public static int count(ServerPlayer player, String stat) {
		return tally(player).get(stat);
	}

	static Tally tally(ServerPlayer player) {
		return player.getAttachedOrCreate(TALLY);
	}

	/** The name that visits to a structure are counted under, so that all villages are villages. */
	public static String placeGroup(String structure) {
		return Explorer.group(structure);
	}

	static String seasonSuffix() {
		return "@" + SeasonClock.season().id();
	}

	private static void plus(ServerPlayer player, Tally tally, String stat, int n) {
		int old = tally.get(stat);
		tally.set(stat, old + n);
		passed(player, stat, old, old + n);
	}

	// --- Granting ---

	/** A stat went from old to now: grants the steps in between. */
	static void passed(ServerPlayer player, String stat, int old, int now) {
		List<Wait> waits = WAITING.get(stat);
		if (waits == null) {
			return;
		}
		for (Wait wait : waits) {
			int from = wait.goal.stepsAt(old);
			int to = wait.goal.stepsAt(now);
			if (to > from) {
				grant(player, wait, from, to);
			}
		}
	}

	private static void grant(ServerPlayer player, Wait wait, int from, int to) {
		AdvancementHolder holder = player.level().getServer().getAdvancements().get(wait.deed);
		if (holder == null || player.getAdvancements().getOrStartProgress(holder).isDone()) {
			return;
		}
		for (int i = from + 1; i <= to; i++) {
			player.getAdvancements().award(holder, wait.goal.name() + i);
		}
	}

	/** Catches up without filling the chat, and says in one line what came of it. */
	public static void joined(ServerPlayer player) {
		quiet = true;
		quietly = 0;
		try {
			catchUp(player);
		} finally {
			quiet = false;
		}
		if (quietly > 0) {
			player.sendSystemMessage(Heralds.summary(quietly));
		}
	}

	/** On joining: opens the chapters, and grants what the numbers already say, such as after an update that adds advancements. */
	private static void catchUp(ServerPlayer player) {
		var all = player.level().getServer().getAdvancements();
		for (DeedBook.Chapter chapter : DeedBook.CHAPTERS) {
			AdvancementHolder root = all.get(DeedBook.root(chapter));
			if (root != null) {
				player.getAdvancements().award(root, "open");
			}
		}
		Watcher.gameStats(player);
		Watcher.skills(player);
		Tally tally = tally(player);
		WAITING.forEach((stat, waits) -> {
			int value = tally.get(stat);
			if (value > 0) {
				waits.forEach(w -> grant(player, w, 0, w.goal.stepsAt(value)));
			}
		});
		FINALE.forEach((deed, finale) -> {
			AdvancementHolder a = all.get(deed);
			if (a != null && player.getAdvancements().getOrStartProgress(a).isDone()) {
				finale(player, deed);
			}
		});
	}

	private static void finale(ServerPlayer player, Identifier deed) {
		Identifier finale = FINALE.get(deed);
		AdvancementHolder holder = finale == null ? null : player.level().getServer().getAdvancements().get(finale);
		if (holder != null) {
			player.getAdvancements().award(holder, deed.getPath().substring(deed.getPath().indexOf('/') + 1));
		}
	}

	public static boolean isQuiet() {
		return quiet;
	}

	/** Called for every advancement a player completes, ours or not. */
	public static void onCompleted(ServerPlayer player, AdvancementHolder holder) {
		if (holder.value().display().isEmpty()) {
			return; // recipes
		}
		Standings.markDirty(player);
		DeedBook.Deed deed = DeedBook.byId(holder.id());
		if (deed == null) {
			return;
		}
		Tally tally = tally(player);
		String given = "given/" + holder.id().getPath();
		if (tally.get(given) == 0) { // once, even if an operator takes the advancement away again
			tally.set(given, 1);
			for (DeedBook.Reward reward : deed.reward()) {
				Skill skill = reward.skill() == null ? null : Skill.byId(reward.skill());
				if (skill != null) {
					Skills.addXp(player, skill, reward.amount(), false);
				} else {
					reward.give(player, stack -> {
						if (!player.getInventory().add(stack)) {
							Block.popResource(player.level(), player.blockPosition(), stack);
						}
					});
				}
			}
		}
		if (quiet) {
			quietly++;
		} else if (deed.frame().equals("challenge")) {
			player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 1f);
		}
		if (!quiet && packTookOverChat(player)) {
			holder.value().display().ifPresent(d ->
				player.level().getServer().getPlayerList().broadcastSystemMessage(Heralds.announce(holder, d, player), false));
		}
		finale(player, holder.id());
	}

	/**
	 * BlazeandCave's Advancements Pack turns the game's own advancement messages off and sends messages for its advancements itself.
	 * Next to it, ours would never be announced.
	 */
	private static boolean packTookOverChat(ServerPlayer player) {
		return !player.level().getGameRules().get(GameRules.SHOW_ADVANCEMENT_MESSAGES)
			&& player.level().getServer().getAdvancements().get(OTHER_PACK) != null;
	}
}
