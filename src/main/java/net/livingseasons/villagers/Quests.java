package net.livingseasons.villagers;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneDrops;
import net.livingseasons.danger.Danger;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.Paths;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Trial;
import net.livingseasons.story.Stories;
import net.livingseasons.villagers.QuestBook.Quest;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every villager with a job is a master of it, and has quests for those the village trusts. All villagers of one job in a
 * village share them, and think of new ones every few days.
 */
public final class Quests {
	/**
	 * A quest that a player has taken on.
	 *
	 * @param key the village, the job, the days it was given out and its place in the list. No two are the same.
	 */
	public record Active(String key, String town, String townName, String quest, int progress) {
		static final Codec<Active> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("key").forGetter(Active::key),
			Codec.STRING.fieldOf("town").forGetter(Active::town),
			Codec.STRING.fieldOf("town_name").forGetter(Active::townName),
			Codec.STRING.fieldOf("quest").forGetter(Active::quest),
			Codec.INT.fieldOf("progress").forGetter(Active::progress)
		).apply(i, Active::new));

		static final StreamCodec<RegistryFriendlyByteBuf, Active> STREAM_CODEC = StreamCodec.of((buf, a) -> {
			buf.writeUtf(a.key);
			buf.writeUtf(a.town);
			buf.writeUtf(a.townName);
			buf.writeUtf(a.quest);
			buf.writeVarInt(a.progress);
		}, buf -> new Active(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readVarInt()));

		public @Nullable Quest what() {
			return QuestBook.get(quest);
		}

		Active at(int progress) {
			return new Active(key, town, townName, quest, progress);
		}
	}

	/** @param done the keys of quests that were taken, with their period, so that nobody gets the same one twice */
	public record Log(List<Active> active, Map<String, Long> done) {
		static final Log EMPTY = new Log(List.of(), Map.of());
		static final Codec<Log> CODEC = RecordCodecBuilder.create(i -> i.group(
			Active.CODEC.listOf().fieldOf("active").forGetter(Log::active),
			Codec.unboundedMap(Codec.STRING, Codec.LONG).fieldOf("done").forGetter(Log::done)
		).apply(i, Log::new));
		static final StreamCodec<RegistryFriendlyByteBuf, Log> STREAM_CODEC =
			Active.STREAM_CODEC.apply(ByteBufCodecs.list()).map(list -> new Log(List.copyOf(list), Map.of()), log -> log.active);

		public @Nullable Active get(String key) {
			for (Active a : active) {
				if (a.key.equals(key)) {
					return a;
				}
			}
			return null;
		}

		private Log with(Active changed) {
			return new Log(active.stream().map(a -> a.key.equals(changed.key) ? changed : a).toList(), done);
		}

		private Log plus(Active fresh, long period) {
			List<Active> list = new ArrayList<>(active);
			list.add(fresh);
			Map<String, Long> taken = new HashMap<>(done);
			taken.values().removeIf(p -> p != period);
			taken.put(fresh.key, period);
			return new Log(List.copyOf(list), Map.copyOf(taken));
		}

		private Log without(String key) {
			return new Log(active.stream().filter(a -> !a.key.equals(key)).toList(), done);
		}
	}

	public enum State {
		/** To be taken. */
		NEW,
		/** The player has it. */
		TAKEN,
		/** The player has brought or done everything. */
		READY,
		/** Done, and nothing new for a while. */
		DONE,
		/** For those the village likes better. */
		LOCKED
	}

	/** A line in the quest book of a master, with what it pays this player. */
	public record Offer(String key, String quest, State state, int progress, int emeralds, int xp, int points, ItemStack extra) {
		void write(RegistryFriendlyByteBuf buf) {
			buf.writeUtf(key);
			buf.writeUtf(quest);
			buf.writeEnum(state);
			buf.writeVarInt(progress);
			buf.writeVarInt(emeralds);
			buf.writeVarInt(xp);
			buf.writeVarInt(points);
			ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, extra);
		}

		static Offer read(RegistryFriendlyByteBuf buf) {
			return new Offer(buf.readUtf(), buf.readUtf(), buf.readEnum(State.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
				ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
		}
	}

	public static final AttachmentType<Log> LOG = AttachmentRegistry.<Log>create(LivingSeasons.id("quests"), b -> b
		.persistent(Log.CODEC).copyOnDeath().initializer(() -> Log.EMPTY).syncWith(Log.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));

	private static final int[] EMERALDS = {4, 9, 18};
	/** Skill XP: at least this much, and this part of the way to the next level. */
	private static final int[] LEAST_XP = {40, 100, 200};
	private static final float[] XP_SHARE = {0.5f, 0.8f, 1.2f};
	private static final double REACH = 8;

	private Quests() {
	}

	static void init() {
	}

	public static Log log(Player player) {
		return player.getAttachedOrElse(LOG, Log.EMPTY);
	}

	/** What a villager does for a living, such as "librarian". "none" and "nitwit" have no quests. */
	public static String job(Villager villager) {
		return villager.getVillagerData().profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("none");
	}

	public static boolean isMaster(Villager villager) {
		return VillagerConfig.INSTANCE.quests && !villager.isBaby() && !QuestBook.of(job(villager)).isEmpty();
	}

	// --- What a master asks for ---

	private static long period(ServerLevel level) {
		return Villages.today(level.getServer()) / VillagerConfig.INSTANCE.questDays;
	}

	/** The quests of a job in a village for now: two easy ones, two for friends and one for heroes, or one to make up for bad deeds. */
	static List<Offer> offers(ServerPlayer player, Town town, String job) {
		ServerLevel level = player.level();
		Standing standing = Villages.standing(player, town);
		long period = period(level);
		RandomSource random = RandomSource.create(level.getSeed() ^ town.id().hashCode() * 31L ^ job.hashCode() * 7919L ^ period * 341873128712L);
		List<Quest> picked = new ArrayList<>();
		if (standing.atLeast(Standing.STRANGER)) {
			picked.addAll(QuestBook.of(job));
		} else {
			List<Quest> amends = QuestBook.of(QuestBook.ANYONE);
			picked.add(amends.get(random.nextInt(amends.size())));
		}
		List<Offer> out = new ArrayList<>();
		Log log = log(player);
		// What is already under way comes first, also from days ago.
		for (Active a : log.active) {
			Quest quest = a.what();
			if (quest != null && deliversTo(a, quest, town, job)) {
				out.add(offer(player, town, a.key, quest, a.progress, ready(player, a, quest) ? State.READY : State.TAKEN));
			}
		}
		for (Quest quest : picked) {
			String key = town.id() + "|" + job + "|" + period + "|" + quest.id();
			if (log.get(key) != null || log.active.stream().anyMatch(a -> a.town.equals(town.id()) && a.quest.equals(quest.id()))) {
				continue;
			}
			State state = log.done.containsKey(key) ? State.DONE : needs(quest.tier()).ordinal() > standing.ordinal() && !quest.isAmends() ? State.LOCKED : State.NEW;
			out.add(offer(player, town, key, quest, 0, state));
		}
		return out;
	}

	static Standing needs(int tier) {
		return tier == 0 ? Standing.STRANGER : tier == 1 ? Standing.FRIEND : Standing.HERO;
	}

	private static boolean deliversTo(Active a, Quest quest, Town town, String job) {
		if (quest.kind() == QuestBook.Kind.LETTER) {
			return !a.town.equals(town.id());
		}
		// Whoever has wronged a village may bring its due to anyone there.
		return a.town.equals(town.id()) && (quest.isAmends() || quest.job().equals(job));
	}

	private static boolean ready(ServerPlayer player, Active a, Quest quest) {
		return switch (quest.kind()) {
			case BRING -> count(player.getInventory(), quest.item()) >= quest.amount();
			case LETTER -> true; // only shown where it can be handed over
			default -> a.progress >= quest.amount();
		};
	}

	private static Offer offer(ServerPlayer player, Town town, String key, Quest quest, int progress, State state) {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		int shown = quest.kind() == QuestBook.Kind.BRING ? Math.min(quest.amount(), count(player.getInventory(), quest.item())) : progress;
		if (quest.isAmends()) {
			return new Offer(key, quest.id(), state, shown, 0, 0, cfg.amends, ItemStack.EMPTY);
		}
		return new Offer(key, quest.id(), state, shown, Math.round(EMERALDS[quest.tier()] * cfg.questRewards * (Paths.has(player, PathPerk.GOLDEN_TONGUE) ? 1.5f : 1f)), xp(player, quest), cfg.quest[quest.tier()], extra(player.level(), town, key, quest));
	}

	private static int xp(ServerPlayer player, Quest quest) {
		if (quest.skill() == null || !SkillsConfig.INSTANCE.skills) {
			return 0;
		}
		SkillData data = Skills.data(player);
		int level = Math.min(data.level(quest.skill()), Skill.MAX_LEVEL - 1);
		int prestige = data.prestige(quest.skill());
		int step = Leveling.totalXpFor(level + 1, prestige) - Leveling.totalXpFor(level, prestige);
		return Math.round(Math.max(LEAST_XP[quest.tier()], step * XP_SHARE[quest.tier()]) * VillagerConfig.INSTANCE.questRewards);
	}

	/** What a master gives on top. The same key always gives the same rune, so what the book shows is what you get. */
	private static ItemStack extra(ServerLevel level, Town town, String key, Quest quest) {
		if (quest.extra() == null) {
			return ItemStack.EMPTY;
		}
		String[] parts = quest.extra().split(" x ");
		int n = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
		if (parts[0].equals("dust") || parts[0].equals("rune")) {
			if (!RuneConfig.INSTANCE.runes) {
				return new ItemStack(Items.EXPERIENCE_BOTTLE, n * 4);
			}
			if (parts[0].equals("dust")) {
				return new ItemStack(Carving.dust(false), n);
			}
			Holder<Enchantment> rune = RuneDrops.random(level, false, RandomSource.create(level.getSeed() ^ key.hashCode() * 6364136223846793005L));
			// As with every rune, the greater ones lie far from the start.
			boolean greater = quest.tier() == 2 && Danger.levelAt(Math.hypot(town.center().getX(), town.center().getZ())) >= RuneConfig.INSTANCE.greaterRunesFromLevel;
			return rune == null ? ItemStack.EMPTY : Carving.stack(rune, greater, greater ? 1 : n);
		}
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(parts[0])), n);
	}

	/** Only plain things: a renamed or otherwise special item is not taken. */
	private static int count(Inventory inventory, Item item) {
		int n = 0;
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack s = inventory.getItem(i);
			n += s.is(item) && s.getComponentsPatch().isEmpty() ? s.getCount() : 0;
		}
		return n;
	}

	// --- Talking to a master ---

	/** The trading screen has opened: tells it whether there are quests. */
	static void atCounter(ServerPlayer player, Villager villager, Town town) {
		if (!ServerPlayNetworking.canSend(player, VillagePayloads.Counter.TYPE)) {
			return;
		}
		Renown.Entry entry = Villages.entry(player, town);
		boolean master = isMaster(villager);
		boolean waiting = master && offers(player, town, job(villager)).stream().anyMatch(o -> o.state == State.NEW || o.state == State.READY);
		ServerPlayNetworking.send(player, new VillagePayloads.Counter(master ? villager.getId() : -1, town.name(), entry.points(), Villages.levels(), waiting));
	}

	public static void open(ServerPlayer player, Villager villager, Town town) {
		Renown.Entry entry = Villages.entry(player, town);
		String job = job(villager);
		if (ServerPlayNetworking.canSend(player, VillagePayloads.Offers.TYPE)) {
			ServerPlayNetworking.send(player, new VillagePayloads.Offers(villager.getId(), town.id(), entry.name(), job, entry.points(), Villages.levels(), offers(player, town, job)));
		}
	}

	static void asked(ServerPlayer player, VillagePayloads.Ask ask) {
		if (!player.isAlive() || player.isSpectator() || !VillagerConfig.INSTANCE.quests) {
			return;
		}
		if (ask.wish() == VillagePayloads.Wish.GIVE_UP) {
			player.setAttached(LOG, log(player).without(ask.quest()));
			return;
		}
		if (!(player.level().getEntity(ask.villager()) instanceof Villager villager) || !villager.isAlive() || villager.distanceTo(player) > REACH || !isMaster(villager)) {
			return;
		}
		Town town = Villages.townOf(villager);
		if (town == null) {
			return;
		}
		switch (ask.wish()) {
			case OPEN -> {
				if (player.containerMenu instanceof MerchantMenu) {
					player.closeContainer();
				}
				open(player, villager, town);
			}
			case TRADE -> villager.mobInteract(player, InteractionHand.MAIN_HAND);
			case ACCEPT -> {
				accept(player, town, job(villager), ask.quest());
				open(player, villager, town);
			}
			case HAND_IN -> {
				handIn(player, villager, town, ask.quest());
				open(player, villager, town);
			}
			default -> {
			}
		}
	}

	private static void accept(ServerPlayer player, Town town, String job, String key) {
		Log log = log(player);
		if (log.active.size() >= VillagerConfig.INSTANCE.mostQuests) {
			player.sendSystemMessage(Component.translatable("livingseasons.village.too_many").withStyle(ChatFormatting.RED), true);
			return;
		}
		for (Offer offer : offers(player, town, job)) {
			if (offer.key.equals(key) && offer.state == State.NEW) {
				player.setAttached(LOG, log.plus(new Active(key, town.id(), town.name(), offer.quest, 0), period(player.level())));
				player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 0.8f, 1f);
				return;
			}
		}
	}

	private static void handIn(ServerPlayer player, Villager villager, Town town, String key) {
		Active active = log(player).get(key);
		Quest quest = active == null ? null : active.what();
		if (quest == null || !deliversTo(active, quest, town, job(villager)) || !ready(player, active, quest)) {
			return;
		}
		Town from = Towns.get(player.level().getServer(), active.town);
		Offer pay = offer(player, from == null ? town : from, key, quest, active.progress, State.READY);
		if (quest.kind() == QuestBook.Kind.BRING) {
			int left = quest.amount();
			Inventory inventory = player.getInventory();
			for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
				ItemStack s = inventory.getItem(i);
				if (s.is(quest.item()) && s.getComponentsPatch().isEmpty()) {
					int n = Math.min(left, s.getCount());
					s.shrink(n);
					left -= n;
				}
			}
			inventory.setChanged();
		}
		player.setAttached(LOG, log(player).without(key));
		if (pay.emeralds > 0) {
			player.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, pay.emeralds), Prediction.SERVER_ONLY);
		}
		if (!pay.extra.isEmpty()) {
			player.getInventory().placeItemBackInInventory(pay.extra.copy(), Prediction.SERVER_ONLY);
		}
		player.inventoryMenu.broadcastChanges();
		if (quest.skill() != null && pay.xp > 0) {
			Skills.addXp(player, quest.skill(), pay.xp);
		}
		Villages.change(player, from == null ? town : from, pay.points, quest.isAmends() ? "amends" : "quest");
		net.livingseasons.deeds.Deeds.event(player, "quest", quest.job(), 1);
		Stories.helped(player);
		player.level().broadcastEntityEvent(villager, (byte) 14); // happy
		player.level().playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1f, 1f);
	}

	// --- Progress ---

	private static void count(ServerPlayer player, java.util.function.Predicate<Quest> counts, int amount) {
		Log log = log(player);
		if (log.active.isEmpty() || amount <= 0) {
			return;
		}
		boolean changed = false;
		for (Active a : log.active) {
			Quest quest = a.what();
			if (quest != null && a.progress < quest.amount() && counts.test(quest)) {
				int now = Math.min(quest.amount(), a.progress + amount);
				log = log.with(a.at(now));
				changed = true;
				if (now >= quest.amount()) {
					player.sendSystemMessage(Component.translatable("livingseasons.village.quest_ready", quest.text(), a.townName).withStyle(ChatFormatting.GREEN));
					player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
				}
			}
		}
		if (changed) {
			player.setAttached(LOG, log);
		}
	}

	/** Something that skills count too. */
	public static void happened(ServerPlayer player, Trial.Kind kind, String key, int amount) {
		Stories.happened(player, kind, key, amount);
		if (!player.isCreative()) {
			count(player, q -> q.event() == kind && (q.keys().isEmpty() || q.keys().contains(key)), amount);
		}
	}

	static void slew(ServerPlayer player, Entity monster) {
		Stories.slew(player, monster);
		if (!player.isCreative()) {
			String key = Villages.path(monster.getType());
			count(player, q -> q.kind() == QuestBook.Kind.SLAY && (q.keys().isEmpty() || q.keys().contains(key)), 1);
		}
	}
}
