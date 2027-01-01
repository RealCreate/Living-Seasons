package net.livingseasons.villagers;

import net.livingseasons.compat.PersonalChests;
import net.livingseasons.paths.PathPerk;
import net.livingseasons.paths.Paths;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Fights;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * What villages think of players. Everyone has a reputation in every village they have been to. It starts in the middle, goes up
 * for helping and down for harm, and nearby villages hear a little of it. It only looks at villages the world made, so that
 * trading halls and farms that players build elsewhere are left alone.
 */
public final class Villages {
	public static final AttachmentType<Renown> RENOWN = AttachmentRegistry.<Renown>create(LivingSeasons.id("renown"), b -> b
		.persistent(Renown.CODEC).copyOnDeath().initializer(() -> Renown.NONE).syncWith(Renown.STREAM_CODEC, AttachmentSyncPredicate.targetOnly()));
	/** How many things in a container belong to the village. What players put in on top is their own, and they may take it back. */
	private static final AttachmentType<Integer> OF_VILLAGE = AttachmentRegistry.<Integer>create(LivingSeasons.id("of_village"), b -> b.persistent(com.mojang.serialization.Codec.INT));

	/** A raid's effect lasts this long when it begins. */
	private static final int RAID_EFFECT = 48000;
	private static final int GOLEM_SEES = 20;

	/** What a player is doing now. Nothing here has to outlive the server. */
	private static final class Visit {
		@Nullable String town;
		/** Changes that the player has not been shown yet, and from where they began. */
		@Nullable String changed;
		int before;
		@Nullable String why;
		int quiet;
		long raid = -1000;
		/** An open chest of a village. */
		@Nullable BlockPos chest;
		/** With Lootr: what is in that chest for this player, and how much that was. */
		@Nullable Container box;
		int had;
	}

	private static final Map<ServerPlayer, Visit> VISITS = new WeakHashMap<>();

	private Villages() {
	}

	public static void init() {
		VillagerConfig.load();
		Towns.init();
		Quests.init();
		PayloadTypeRegistry.clientboundPlay().register(VillagePayloads.News.TYPE, VillagePayloads.News.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VillagePayloads.Counter.TYPE, VillagePayloads.Counter.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VillagePayloads.Offers.TYPE, VillagePayloads.Offers.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(VillagePayloads.Ask.TYPE, VillagePayloads.Ask.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(VillagePayloads.Ask.TYPE, (payload, context) -> Quests.asked(context.player(), payload));

		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				Visit visit = VISITS.get(player);
				if (visit != null && visit.chest != null) {
					watchChest(player, visit);
				}
				if ((player.tickCount + player.getId()) % 20 == 0 && !player.isSpectator()) {
					look(player);
				}
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> VISITS.clear());
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (entity instanceof Villager && taken > 0 && entity.isAlive() && source.getEntity() instanceof ServerPlayer player) {
				change(player, entity, VillagerConfig.INSTANCE.villagerHurt, "hurt");
			}
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (!(killer instanceof ServerPlayer player)) {
				return;
			}
			if (killed instanceof Villager) {
				change(player, killed, VillagerConfig.INSTANCE.villagerKilled, "murder");
			} else if (killed instanceof IronGolem golem) {
				// One that a player built, or that is shut in a farm, is nobody's guard.
				if (!golem.isPlayerCreated() && Fights.hasRoom(level, golem)) {
					change(player, killed, VillagerConfig.INSTANCE.golemKilled, "golem");
				}
			} else if (killed instanceof Enemy && Fights.rewardLevel(killed) >= 0) {
				Quests.slew(player, killed);
				defended(player, killed);
			}
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (player instanceof ServerPlayer p && VillagerConfig.INSTANCE.reputation && !p.isCreative() && !p.isSpectator() && !p.isSecondaryUseActive()) {
				touch(p, p.level(), hit.getBlockPos());
			}
			return InteractionResult.PASS;
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
			if (entity != null && player instanceof ServerPlayer p && VillagerConfig.INSTANCE.reputation && !p.isCreative() && ofVillage(p.level(), pos, entity)
				&& entity instanceof Container c && (treasure(entity) || !c.isEmpty())
				// Lootr only lets those break its chests who sneak.
				&& (!PersonalChests.is(state) || p.isShiftKeyDown())) {
				change(p, p.level(), pos, VillagerConfig.INSTANCE.stolen, "theft");
			}
			return true;
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("village")
			.executes(c -> tell(c.getSource(), c.getSource().getPlayerOrException()))
			.then(Commands.literal("reputation").requires(Compat.operators()).then(Commands.argument("player", EntityArgument.player())
				.then(Commands.argument("points", Compat.integer(0, Standing.MOST)).executes(c -> set(c.getSource(), EntityArgument.getPlayer(c, "player"), Compat.getInteger(c, "points"))))))));
	}

	// --- Reputation ---

	public static Renown renown(Player player) {
		return player.getAttachedOrElse(RENOWN, Renown.NONE);
	}

	public static long today(MinecraftServer server) {
		return server.overworld().getOverworldClockTime() / 24000L;
	}

	/** What a village thinks of a player. At the first visit it has only heard what they did nearby. */
	static Renown.Entry entry(ServerPlayer player, Town town) {
		Renown renown = renown(player);
		Renown.Entry known = renown.get(town.id());
		if (known != null) {
			return known;
		}
		MinecraftServer server = player.level().getServer();
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		float heard = 0;
		for (Town other : Towns.near(server, town, cfg.newsTravels)) {
			Renown.Entry there = renown.get(other.id());
			if (there != null && Math.abs(there.points() - cfg.start) * cfg.newsShare > Math.abs(heard)) {
				heard = (there.points() - cfg.start) * cfg.newsShare;
			}
		}
		Renown.Entry fresh = new Renown.Entry(town.name(), Math.clamp(Math.round(cfg.start + heard), 0, Standing.MOST), today(server), 0, 0, 0);
		player.setAttached(RENOWN, renown.with(town.id(), fresh));
		return fresh;
	}

	public static Standing standing(ServerPlayer player, Town town) {
		return entry(player, town).standing();
	}

	/** Someone who founded a place is at least this well liked there. */
	public static void founder(ServerPlayer player, Town town, int points) {
		Renown.Entry entry = entry(player, town);
		if (entry.points() < points) {
			player.setAttached(RENOWN, renown(player).with(town.id(), entry.withPoints(points)));
		}
	}

	/** The village a player and a villager are in, if it cares about reputation. */
	static @Nullable Town townOf(Entity villager) {
		return VillagerConfig.INSTANCE.reputation && villager.level() instanceof ServerLevel level ? Towns.at(level, villager.blockPosition()) : null;
	}

	private static void change(ServerPlayer player, Entity where, int points, String why) {
		change(player, (ServerLevel) where.level(), where.blockPosition(), points, why);
	}

	private static void change(ServerPlayer player, ServerLevel level, BlockPos pos, int points, String why) {
		if (!VillagerConfig.INSTANCE.reputation || player.isCreative() || player.isSpectator()) {
			return;
		}
		Town town = Towns.at(level, pos);
		if (town != null) {
			change(player, town, points, why);
		}
	}

	/** Changes what a village thinks of a player, and by a part of it what those nearby do. */
	static void change(ServerPlayer player, Town town, int points, String why) {
		if (points > 0 && Paths.has(player, PathPerk.GOOD_NEIGHBOR)) {
			points = Math.round(points * 1.25f);
		}
		Renown.Entry before = entry(player, town);
		Renown renown = renown(player).with(town.id(), before.withPoints(before.points() + points));
		int share = Math.round(points * VillagerConfig.INSTANCE.newsShare);
		if (share != 0) {
			for (Town other : Towns.near(player.level().getServer(), town, VillagerConfig.INSTANCE.newsTravels)) {
				Renown.Entry there = renown.get(other.id());
				if (there != null) {
					renown = renown.with(other.id(), there.withPoints(there.points() + share));
				}
			}
		}
		player.setAttached(RENOWN, renown);
		Visit visit = VISITS.computeIfAbsent(player, p -> new Visit());
		if (visit.changed != null && !visit.changed.equals(town.id())) {
			showChange(player, visit);
		}
		if (visit.changed == null) {
			visit.changed = town.id();
			visit.before = before.points();
		}
		visit.why = why;
		visit.quiet = 0;
	}

	private static void showChange(ServerPlayer player, Visit visit) {
		Renown.Entry now = visit.changed == null ? null : renown(player).get(visit.changed);
		if (now != null && now.points() != visit.before) {
			send(player, new VillagePayloads.News(now.name(), visit.before, now.points(), visit.why == null ? "" : visit.why, levels()));
		}
		visit.changed = null;
	}

	static int[] levels() {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		return new int[]{cfg.distrustedFrom, cfg.strangerFrom, cfg.friendFrom, cfg.heroFrom};
	}

	private static void send(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
		if (ServerPlayNetworking.canSend(player, payload.type())) {
			ServerPlayNetworking.send(player, payload);
		}
	}

	/** Once a second. */
	private static void look(ServerPlayer player) {
		if (!VillagerConfig.INSTANCE.reputation) {
			return;
		}
		Visit visit = VISITS.computeIfAbsent(player, p -> new Visit());
		// Several small things in a row are shown as one.
		if (visit.changed != null && ++visit.quiet >= 2) {
			showChange(player, visit);
		}
		Town town = Towns.at(player.level(), player.blockPosition());
		if (town == null) {
			visit.town = null;
			return;
		}
		Renown.Entry entry = newDay(player, town, entry(player, town));
		if (!town.id().equals(visit.town)) {
			visit.town = town.id();
			visit.changed = null;
			send(player, new VillagePayloads.News(entry.name(), entry.points(), entry.points(), "", levels()));
		}
		MobEffectInstance hero = player.getEffect(MobEffects.HERO_OF_THE_VILLAGE);
		long now = player.level().getGameTime();
		if (hero != null && hero.getDuration() > RAID_EFFECT - 60 && now - visit.raid > 200) {
			visit.raid = now;
			change(player, town, VillagerConfig.INSTANCE.raidWon, "raid");
		}
		if (player.isCreative()) {
			return;
		}
		Standing standing = entry.standing();
		if (standing == Standing.OUTLAW) {
			hunt(player);
		} else if (standing == Standing.HERO && Math.abs(today(player.level().getServer()) - entry.gift()) >= VillagerConfig.INSTANCE.giftDays) {
			gift(player, town);
		}
	}

	/** Forgives a little for every day gone by, and starts the counters of the day again. */
	private static Renown.Entry newDay(ServerPlayer player, Town town, Renown.Entry entry) {
		long today = today(player.level().getServer());
		if (entry.day() == today) {
			return entry;
		}
		int stranger = Standing.STRANGER.from();
		Renown.Entry fresh = entry.onDay(today);
		if (entry.points() < stranger && today > entry.day()) {
			fresh = fresh.withPoints((int) Math.min(stranger, entry.points() + (today - entry.day()) * VillagerConfig.INSTANCE.forgivenPerDay));
		}
		player.setAttached(RENOWN, renown(player).with(town.id(), fresh));
		return fresh;
	}

	/** The golems of a village go after an outlaw they can see. */
	private static void hunt(ServerPlayer player) {
		for (IronGolem golem : player.level().getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(GOLEM_SEES), g -> !g.isPlayerCreated())) {
			if (golem.getTarget() == null && golem.hasLineOfSight(player) && golem.canAttack(player)) {
				golem.setPersistentAngerTarget(EntityReference.of(player));
				golem.startPersistentAngerTimer();
				golem.setTarget(player);
			}
		}
	}

	private static void gift(ServerPlayer player, Town town) {
		ServerLevel level = player.level();
		for (Villager villager : level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(8), v -> !v.isSleeping() && !v.isTrading())) {
			if (!villager.hasLineOfSight(player)) {
				continue;
			}
			String job = Quests.job(villager);
			ResourceKey<LootTable> table = villager.isBaby() ? BuiltInLootTables.BABY_VILLAGER_GIFT
				: ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("gameplay/hero_of_the_village/" + job + "_gift"));
			BehaviorUtils.lookAtEntity(villager, player);
			if (villager.dropFromGiftLootTable(level, table, (l, stack) -> BehaviorUtils.throwItem(villager, stack, player.position()))) {
				player.setAttached(RENOWN, renown(player).with(town.id(), entry(player, town).gifted(today(level.getServer()))));
				player.sendSystemMessage(Component.translatable("livingseasons.village.gift", town.name()), true);
				return;
			}
		}
	}

	// --- Good and bad deeds ---

	private static void defended(ServerPlayer player, Entity monster) {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		Town town = townOf(monster);
		if (town == null || player.isCreative()) {
			return;
		}
		Renown.Entry entry = newDay(player, town, entry(player, town));
		int points = Math.min(cfg.monster, cfg.mostFromMonstersPerDay - entry.defended());
		if (points > 0) {
			player.setAttached(RENOWN, renown(player).with(town.id(), entry.counted(entry.traded(), entry.defended() + points)));
			change(player, town, points, "defence");
		}
	}

	/** A caravan has arrived, and its trader tells who helped. */
	public static void caravanSafe(ServerPlayer player, Town town, int points) {
		if (VillagerConfig.INSTANCE.reputation && !player.isCreative()) {
			change(player, town, points, "caravan");
		}
	}

	/** A village was saved from an army, or got a dragon to watch over it. The reason is the end of a livingseasons.village.why key. */
	public static void thank(ServerPlayer player, Town town, int points, String why) {
		if (VillagerConfig.INSTANCE.reputation && !player.isCreative()) {
			change(player, town, points, why);
		}
	}

	/** Someone laid hands on a caravan that belongs to this village. */
	public static void caravanHarmed(ServerPlayer player, Town town, int points) {
		if (VillagerConfig.INSTANCE.reputation && !player.isCreative()) {
			change(player, town, points, "robbery");
		}
	}

	/** Called for every trade and every cure, anywhere. */
	public static void onReputationEvent(net.minecraft.world.entity.ai.village.ReputationEventType type, Entity source, Entity villager) {
		if (!(source instanceof ServerPlayer player) || !(villager instanceof Villager) || player.isCreative()) {
			return;
		}
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		Town town = townOf(villager);
		if (town == null) {
			return;
		}
		if (type == net.minecraft.world.entity.ai.village.ReputationEventType.ZOMBIE_VILLAGER_CURED) {
			change(player, town, cfg.villagerCured, "cure");
		} else if (type == net.minecraft.world.entity.ai.village.ReputationEventType.TRADE) {
			Renown.Entry entry = newDay(player, town, entry(player, town));
			int points = Math.min(cfg.trade, cfg.mostFromTradesPerDay - entry.traded());
			if (points > 0) {
				player.setAttached(RENOWN, renown(player).with(town.id(), entry.counted(entry.traded() + points, entry.defended())));
				change(player, town, points, "trade");
			}
		}
	}

	private static boolean treasure(BlockEntity entity) {
		return entity instanceof RandomizableContainer r && r.getLootTable() != null;
	}

	private static boolean ofVillage(ServerLevel level, BlockPos pos, BlockEntity entity) {
		return entity.getAttachedOrElse(OF_VILLAGE, 0) > 0 || treasure(entity) && Towns.inHouse(level, pos);
	}

	/** Someone is about to open a chest. Looking is free, taking is not. */
	private static void touch(ServerPlayer player, ServerLevel level, BlockPos pos) {
		BlockEntity entity = level.getBlockEntity(pos);
		if (!(entity instanceof Container container) || !ofVillage(level, pos, entity)) {
			return;
		}
		Town town = Towns.at(level, pos);
		if (town == null) {
			return;
		}
		if (PersonalChests.is(entity.getBlockState())) {
			// What is in it for this player shows when it is open.
			Visit visit = VISITS.computeIfAbsent(player, p -> new Visit());
			visit.chest = pos.immutable();
			visit.box = null;
			return;
		}
		boolean fresh = treasure(entity);
		if (fresh) {
			((RandomizableContainer) entity).unpackLootTable(player);
		}
		int theirs = fresh ? count(container) : Math.min(count(container), entity.getAttachedOrElse(OF_VILLAGE, 0));
		entity.setAttached(OF_VILLAGE, theirs);
		if (theirs > 0) {
			Visit visit = VISITS.computeIfAbsent(player, p -> new Visit());
			visit.chest = pos.immutable();
			visit.box = null;
			player.sendSystemMessage(Component.translatable("livingseasons.village.chest", town.name()).withStyle(net.minecraft.ChatFormatting.GOLD), true);
		}
	}

	private static int count(Container container) {
		int n = 0;
		for (int i = 0; i < container.getContainerSize(); i++) {
			n += container.getItem(i).getCount();
		}
		return n;
	}

	/** Waits until the chest is closed again, and then counts what is missing. */
	private static void watchChest(ServerPlayer player, Visit visit) {
		if (player.hasContainerOpen()) {
			if (visit.box == null && player.level().isLoaded(visit.chest) && PersonalChests.is(player.level().getBlockState(visit.chest))) {
				visit.box = player.containerMenu.getSlot(0).container;
				visit.had = count(visit.box);
				Town town = Towns.at(player.level(), visit.chest);
				if (visit.had > 0 && town != null) {
					player.sendSystemMessage(Component.translatable("livingseasons.village.chest", town.name()).withStyle(net.minecraft.ChatFormatting.GOLD), true);
				}
			}
			return;
		}
		BlockPos pos = visit.chest;
		visit.chest = null;
		if (visit.box != null) {
			if (count(visit.box) < visit.had) {
				change(player, player.level(), pos, VillagerConfig.INSTANCE.stolen, "theft");
			}
			visit.box = null;
			return;
		}
		if (!player.level().isLoaded(pos) || !(player.level().getBlockEntity(pos) instanceof Container container)) {
			return;
		}
		BlockEntity entity = (BlockEntity) container;
		int left = count(container);
		if (left < entity.getAttachedOrElse(OF_VILLAGE, 0)) {
			entity.setAttached(OF_VILLAGE, left);
			change(player, player.level(), pos, VillagerConfig.INSTANCE.stolen, "theft");
		}
	}

	// --- Commands ---

	private static int tell(CommandSourceStack source, ServerPlayer player) {
		Town town = VillagerConfig.INSTANCE.reputation ? Towns.at(player.level(), player.blockPosition()) : null;
		if (town == null) {
			source.sendSuccess(() -> Component.translatable("livingseasons.village.none"), false);
			return 0;
		}
		Renown.Entry entry = entry(player, town);
		source.sendSuccess(() -> Component.literal(entry.name() + ": ").append(Component.translatable(entry.standing().key())).append(" (" + entry.points() + "/" + Standing.MOST + ")"), false);
		return entry.points();
	}

	private static int set(CommandSourceStack source, ServerPlayer player, int points) {
		Town town = Towns.at(player.level(), player.blockPosition());
		if (town == null) {
			source.sendFailure(Component.translatable("livingseasons.village.none"));
			return 0;
		}
		Renown.Entry entry = entry(player, town);
		change(player, town, points - entry.points(), "");
		return tell(source, player);
	}

	static String path(net.minecraft.world.entity.EntityType<?> type) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
	}
}
