package net.livingseasons.robbers;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.Ally;
import net.livingseasons.band.BandPayloads.News.Sign;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.guards.Guard;
import net.livingseasons.people.People;
import net.livingseasons.robbers.Camp.Origin;
import net.livingseasons.robbers.Camp.Stage;
import net.livingseasons.robbers.Robber.Rank;
import net.livingseasons.story.Stories;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Robbers who camp beside the roads and hold someone from a village. A camp is put up out of sight while someone travels, on
 * untouched land and far from villages and from where players live, and later taken down again without a trace. So it needs nothing
 * from the world's own building of land, and works in every world that has roads.
 */
public final class RobberCamps {
	private static final AttachmentType<List<Camp>> CAMPS = AttachmentRegistry.create(LivingSeasons.id("robber_camps"), b -> b.persistent(Camp.CODEC.listOf()));

	/** How far apart camps are, and how far from villages, homes and villagers that someone keeps. */
	private static final int APART = 500, FROM_VILLAGE = 130, FROM_BED = 160, FROM_VILLAGERS = 72;
	/** How far away from the player it comes up. */
	private static final int NEAR = 60, FAR = 150;
	private static final int FROM_ROAD = 17, FROM_ROAD_MOST = 36;
	/** Land where players have spent more than this many ticks is theirs. */
	private static final int LIVED_IN = 20 * 60 * 25;
	private static final int SEEN = 46, HEARD = 220;
	/** Days until robbers move on, and until an empty camp is gone. */
	private static final int DAY = 24000, STAYS = 4 * DAY;

	private record Wait(UUID player, CompletableFuture<List<Trip>> trips, @Nullable CommandSourceStack source) {
	}

	private static final List<Wait> WAITING = new ArrayList<>();
	private static final Map<UUID, Long> NEXT = new HashMap<>();

	private static final ResourceKey<Item> EGG_KEY = ResourceKey.create(Registries.ITEM, LivingSeasons.id("robber_spawn_egg"));
	private static final Item EGG = Registry.register(BuiltInRegistries.ITEM, EGG_KEY, new SpawnEggItem(new Item.Properties().setId(EGG_KEY).spawns(Robber.TYPE)));

	private RobberCamps() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(Robber.TYPE, Robber.attributes());
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(output -> output.accept(EGG));
		Captives.init();
		ServerTickEvents.END_SERVER_TICK.register(server -> tick(server.overworld()));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			WAITING.clear();
			NEXT.clear();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(source.getEntity() instanceof Robber) || Robber.mayHarm(entity));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (entity instanceof Robber robber && robber.camp() != 0 && player(source.getEntity()) instanceof ServerPlayer player) {
				Camp camp = get(player.level(), robber.camp());
				if (camp != null && camp.helpers.add(player.getUUID())) {
					save(player.level());
				}
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Robber robber && robber.level() instanceof ServerLevel level) {
				ServerPlayer player = player(source.getEntity());
				if (player != null) {
					Deeds.event(player, "robber", robber.rank().name().toLowerCase(java.util.Locale.ROOT), 1);
					var halls = net.livingseasons.halls.HallConfig.INSTANCE;
					if (robber.rank() == Rank.CHIEF && halls.halls && halls.maps && level.getRandom().nextInt(4) == 0) {
						robber.spawnAtLocation(level, net.livingseasons.halls.HallItems.CHART);
					}
				}
				Camp camp = get(level, robber.camp());
				if (camp != null && robber.rank() == Rank.CHIEF && camp.stage == Stage.HELD) {
					unlock(level, camp);
				}
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("robbers").requires(Compat.operators())
			.then(Commands.literal("camp").executes(c -> call(c.getSource())))
			.then(Commands.literal("here").executes(c -> here(c.getSource())))
			.then(Commands.literal("leave").executes(c -> leave(c.getSource())))));
	}

	/** The player who is behind a blow. */
	private static @Nullable ServerPlayer player(@Nullable Entity attacker) {
		return attacker instanceof ServerPlayer p ? p : attacker instanceof Ally ally ? ally.leader() : attacker instanceof TamableAnimal pet && pet.getOwner() instanceof ServerPlayer owner ? owner : null;
	}

	// --- The list ---

	static List<Camp> all(ServerLevel level) {
		return level.getServer().overworld().getAttachedOrElse(CAMPS, List.of());
	}

	static @Nullable Camp get(ServerLevel level, int id) {
		return id == 0 ? null : all(level).stream().filter(c -> c.id == id).findFirst().orElse(null);
	}

	/** Marks the list for saving. */
	static void save(ServerLevel level) {
		level.getServer().overworld().setAttached(CAMPS, List.copyOf(all(level)));
	}

	static void move(ServerLevel level, Camp camp, Stage stage) {
		camp.stage = stage;
		camp.changed = level.getGameTime();
		save(level);
	}

	static List<Robber> robbers(ServerLevel level, Camp camp) {
		return level.getEntitiesOfClass(Robber.class, new AABB(camp.center).inflate(64), r -> r.camp() == camp.id);
	}

	static @Nullable Villager captive(ServerLevel level, Camp camp) {
		return level.getEntity(camp.captive) instanceof Villager v ? v : null;
	}

	// --- Every tick ---

	private static void tick(ServerLevel level) {
		Captives.tick(level);
		for (Wait wait : List.copyOf(WAITING)) {
			if (wait.trips.isDone()) {
				WAITING.remove(wait);
				if (level.getServer().getPlayerList().getPlayer(wait.player) instanceof ServerPlayer player && player.level() == level) {
					List<Trip> trips = wait.trips.isCompletedExceptionally() ? List.of() : wait.trips.join();
					boolean came = setUp(level, player, trips, wait.source != null);
					if (came) {
						NEXT.put(player.getUUID(), level.getGameTime() + pause(level));
					}
					if (wait.source != null && !came) {
						wait.source.sendFailure(Component.translatable("livingseasons.robbers.no_place"));
					}
				}
			}
		}
		long now = level.getGameTime();
		if (now % 20 == 4) {
			for (Camp camp : List.copyOf(all(level))) {
				if (level.isPositionEntityTicking(camp.center)) {
					look(level, camp);
				}
			}
		}
		if (now % 300 == 150 && VillagerConfig.INSTANCE.robberCamps && level.getDifficulty() != Difficulty.PEACEFUL) {
			level.players().forEach(player -> maybe(level, player));
		}
	}

	private static long pause(ServerLevel level) {
		return (long) (VillagerConfig.INSTANCE.robberMinutes * 1200L * (0.6 + level.getRandom().nextDouble() * 0.8));
	}

	private static void maybe(ServerLevel level, ServerPlayer player) {
		long now = level.getGameTime();
		long next = NEXT.computeIfAbsent(player.getUUID(), id -> now + pause(level) / 3);
		if (now < next || player.isSpectator() || player.isCreative() || all(level).size() >= VillagerConfig.INSTANCE.mostRobberCamps || crowded(level, player.position())
			|| WAITING.stream().anyMatch(w -> w.player.equals(player.getUUID())) || !RoadTrips.roadNear(level, player.chunkPosition().x(), player.chunkPosition().z(), 5)) {
			return;
		}
		WAITING.add(new Wait(player.getUUID(), RoadTrips.passing(level, player.getX(), player.getZ(), 90), null));
	}

	private static boolean crowded(ServerLevel level, Vec3 at) {
		return all(level).stream().anyMatch(c -> Math.hypot(c.center.getX() - at.x, c.center.getZ() - at.z) < APART);
	}

	private static void look(ServerLevel level, Camp camp) {
		long now = level.getGameTime();
		Vec3 middle = Vec3.atCenterOf(camp.center);
		for (ServerPlayer player : level.players()) {
			if (camp.stage == Stage.HELD && !player.isSpectator() && player.position().distanceToSqr(middle) < SEEN * SEEN && camp.told.add(player.getUUID())) {
				Stories.news(player, "livingseasons.robbers.found", "livingseasons.robbers.found.text", camp.name, Sign.ARMY);
				Deeds.event(player, "robber_camp", "", 1);
				save(level);
			}
		}
		Villager captive = captive(level, camp);
		if (camp.stage == Stage.HELD) {
			// They were taken away by something that is not a fight, such as a peaceful world.
			camp.empty = robbers(level, camp).isEmpty() ? camp.empty + 1 : 0;
			if (camp.empty > 5) {
				unlock(level, camp);
			} else if (captive != null && now / 20 % 7 == 0 && level.getNearestPlayer(captive, 24) != null) {
				captive.playSound(SoundEvents.VILLAGER_NO, 0.7f, captive.getVoicePitch() * 1.1f);
			}
		} else if (camp.stage == Stage.OPEN && captive == null) {
			move(level, camp, Stage.LEFT);
		}
		boolean over = camp.stage == Stage.HELD ? now - camp.since > STAYS : now - camp.changed > DAY;
		if (over && level.players().stream().noneMatch(p -> p.position().distanceToSqr(middle) < 80 * 80) && loaded(level, camp)) {
			giveUp(level, camp);
		}
	}

	private static boolean loaded(ServerLevel level, Camp camp) {
		return level.isPositionEntityTicking(camp.center.offset(16, 0, 16)) && level.isPositionEntityTicking(camp.center.offset(-16, 0, -16))
			&& level.isPositionEntityTicking(camp.center.offset(16, 0, -16)) && level.isPositionEntityTicking(camp.center.offset(-16, 0, 16));
	}

	private static void unlock(ServerLevel level, Camp camp) {
		move(level, camp, Stage.OPEN);
		Villager captive = captive(level, camp);
		if (captive != null) {
			captive.setGlowingTag(true);
			captive.playSound(SoundEvents.VILLAGER_YES, 1.5f, captive.getVoicePitch());
		}
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerThan(camp.center, 64)) {
				Stories.news(player, "livingseasons.robbers.key", "livingseasons.robbers.key.text", camp.name, Sign.DONE);
			}
		}
	}

	/** Everyone moves on, and the land is as it was. */
	private static void giveUp(ServerLevel level, Camp camp) {
		robbers(level, camp).forEach(Entity::discard);
		Villager captive = captive(level, camp);
		if (captive != null && (camp.stage == Stage.OPEN || camp.stage == Stage.FREE)) {
			Captives.send(level, camp, captive, null);
		} else if (captive != null && captive.hasAttached(Captives.HELD)) {
			captive.discard();
		}
		if (!CampBuilder.isTaken(level, camp)) {
			CampBuilder.remove(level, camp);
		}
		level.getServer().overworld().setAttached(CAMPS, all(level).stream().filter(c -> c.id != camp.id).toList());
	}

	// --- Setting up ---

	private static boolean setUp(ServerLevel level, ServerPlayer player, List<Trip> trips, boolean called) {
		if (!called && (crowded(level, player.position()) || trips.isEmpty())) {
			return false;
		}
		RandomSource random = level.getRandom();
		for (int tries = 0; tries < 400 && !trips.isEmpty(); tries++) {
			Trip trip = trips.get(random.nextInt(trips.size()));
			int i = Math.clamp(trip.nearest(player.getX(), player.getZ()) + random.nextIntBetweenInclusive(-FAR, FAR), 0, trip.length() - 1);
			double away = Math.hypot(trip.x()[i] - player.getX(), trip.z()[i] - player.getZ());
			if (away < NEAR || away > FAR || !trip.onLand(i)) {
				continue;
			}
			int j = Math.min(trip.length() - 1, i + 4), k = Math.max(0, i - 4);
			double dx = trip.x()[j] - trip.x()[k], dz = trip.z()[j] - trip.z()[k], n = Math.hypot(dx, dz);
			if (n < 1) {
				continue;
			}
			double off = (FROM_ROAD + random.nextInt(FROM_ROAD_MOST - FROM_ROAD + 1)) * (random.nextBoolean() ? 1 : -1);
			int x = Mth.floor(trip.x()[i] - dz / n * off), z = Mth.floor(trip.z()[i] + dx / n * off);
			Direction road = Direction.getApproximateNearest(trip.x()[i] - x, 0, trip.z()[i] - z);
			if (!level.isPositionEntityTicking(new BlockPos(x + 16, 0, z + 16)) || !level.isPositionEntityTicking(new BlockPos(x - 16, 0, z - 16))) {
				continue;
			}
			BlockPos center = CampBuilder.ground(level, x, z);
			if (Math.abs(center.getY() - trip.y()[i]) > 13 || Math.hypot(x - player.getX(), z - player.getZ()) < NEAR - 5 || !isWild(level, center, trip)) {
				continue;
			}
			center = CampBuilder.site(level, center, road);
			if (center == null) {
				continue;
			}
			RoadTrips.Stop stop = i < trip.length() / 2 ? trip.from() : trip.to();
			if (build(level, center, road, new Origin(stop.chunkX(), stop.chunkZ(), stop.x(), stop.z())) != null) {
				return true;
			}
		}
		return false;
	}

	/** Far from villages, and from whatever players have built or live in. */
	static boolean isWild(ServerLevel level, BlockPos center, Trip trip) {
		return tame(level, center, trip) == null;
	}

	/** What keeps robbers away from here, or null. */
	static @Nullable String tame(ServerLevel level, BlockPos center, Trip trip) {
		for (RoadTrips.Stop stop : List.of(trip.from(), trip.to())) {
			if (Math.hypot(stop.x() - center.getX(), stop.z() - center.getZ()) < FROM_VILLAGE) {
				return "village";
			}
		}
		if (Towns.isNear(level, center, FROM_VILLAGE)) {
			return "known village";
		}
		if (crowded(level, Vec3.atCenterOf(center))) {
			return "other camp";
		}
		int cx = center.getX() >> 4, cz = center.getZ() >> 4;
		for (int x = cx - 2; x <= cx + 2; x++) {
			for (int z = cz - 2; z <= cz + 2; z++) {
				if (!level.hasChunk(x, z) || level.getChunk(x, z).getInhabitedTime() > LIVED_IN) {
					return "lived in";
				}
				if (Math.abs(x - cx) <= 1 && Math.abs(z - cz) <= 1) {
					for (StructureStart start : Compat.structuresAt(level.structureManager(), new ChunkPos(x, z))) {
						// Its own parts count, not the whole box around a village or a mineshaft.
						if (start.getPieces().stream().anyMatch(p -> p.getBoundingBox().maxY() > center.getY() - 6 && p.getBoundingBox().inflatedBy(4).intersects(center.getX() - 10, center.getZ() - 10, center.getX() + 10, center.getZ() + 10))) {
							return "structure " + level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure());
						}
					}
				}
			}
		}
		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
			if (bed != null && bed.respawnData().dimension() == level.dimension() && bed.respawnData().pos().closerThan(center, FROM_BED)) {
				return "bed";
			}
		}
		return level.getEntitiesOfClass(AbstractVillager.class, new AABB(center).inflate(FROM_VILLAGERS, 64, FROM_VILLAGERS)).isEmpty() ? null : "villagers";
	}

	static @Nullable Camp build(ServerLevel level, BlockPos center, Direction road, Origin origin) {
		int id = 1 + all(level).stream().mapToInt(c -> c.id).max().orElse((int) (level.getGameTime() / 20 % 1_000_000) * 100);
		CampBuilder builder = new CampBuilder(level, center, road, level.getRandom());
		List<Camp.Placed> blocks = builder.build();
		Villager captive = Captives.capture(level, builder.cage, road.toYRot(), id);
		if (captive == null) {
			return null;
		}
		int danger = Danger.level(level, center);
		Camp camp = new Camp(id, center, road, danger, level.getGameTime(), origin, captive.getUUID(), People.of(captive).fullName(), blocks, Stage.HELD, level.getGameTime(), new HashSet<>(), new HashSet<>());
		List<Camp> list = new ArrayList<>(all(level));
		list.add(camp);
		level.getServer().overworld().setAttached(CAMPS, List.copyOf(list));
		int friends = (int) level.players().stream().filter(p -> !p.isSpectator() && p.blockPosition().closerThan(center, HEARD)).count() - 1;
		float size = 3 + danger * 0.3f + Math.max(0, friends) * 2;
		if (net.livingseasons.config.SeasonsConfig.INSTANCE.cozy()) {
			size *= 0.6f;
		}
		int many = Math.clamp(Math.round(size), 2, 12);
		RandomSource random = level.getRandom();
		int look = random.nextInt(Robber.LOOKS);
		Direction right = road.getClockWise();
		enter(level, camp, Rank.CHIEF, look, false, Guard.placeNear(level, center.relative(road.getOpposite(), 2), 1));
		enter(level, camp, Rank.ARCHER, look, true, Vec3.atBottomCenterOf(builder.watch));
		for (int i = 1; i < many; i++) {
			// On the open ground between the fire and the gate, where nothing is overhead.
			BlockPos spot = center.relative(right, random.nextIntBetweenInclusive(-2, 2)).relative(road, random.nextIntBetweenInclusive(4, 7));
			enter(level, camp, i % 3 == 0 ? Rank.ARCHER : Rank.CUTTHROAT, look + i, false, Guard.placeNear(level, CampBuilder.ground(level, spot.getX(), spot.getZ()), 1));
		}
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerThan(center, HEARD)) {
				player.sendSystemMessage(Component.translatable("livingseasons.robbers.heard." + compass(player, center)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
			}
		}
		LivingSeasons.LOGGER.debug("Robbers camp at {}", center);
		return camp;
	}

	private static String compass(ServerPlayer player, BlockPos to) {
		double angle = Math.atan2(to.getZ() - player.getZ(), to.getX() - player.getX());
		// 0 is east and it goes round by south.
		return List.of("east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast").get(Math.floorMod((int) Math.round(angle / (Math.PI / 4)), 8));
	}

	private static void enter(ServerLevel level, Camp camp, Rank rank, int look, boolean posted, @Nullable Vec3 at) {
		Robber robber = Robber.TYPE.create(level, EntitySpawnReason.EVENT);
		if (robber == null) {
			return;
		}
		Vec3 spot = at != null ? at : Vec3.atBottomCenterOf(camp.center.relative(camp.road, 1));
		robber.snapTo(spot.x, spot.y, spot.z, level.getRandom().nextFloat() * 360, 0);
		robber.enlist(rank, look, camp.id, posted);
		robber.setHomeTo(camp.center, 8);
		// They were never in a farm, and are as strong as this land is dangerous.
		Fights.setFought(robber, camp.danger);
		level.addFreshEntity(robber);
	}

	// --- Commands ---

	private static int call(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (player.level().dimension() != Level.OVERWORLD) {
			source.sendFailure(Component.translatable("livingseasons.robbers.no_place"));
			return 0;
		}
		WAITING.add(new Wait(player.getUUID(), RoadTrips.passing(player.level(), player.getX(), player.getZ(), 200), source));
		return 1;
	}

	/** Right in front of a player, if the ground allows it. Its captive comes from a village at the spawn, as there may be no road. */
	private static int here(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Direction ahead = player.getDirection();
		BlockPos at = player.blockPosition().relative(ahead, 16);
		BlockPos center = player.level().dimension() != Level.OVERWORLD ? null : CampBuilder.site(player.level(), CampBuilder.ground(player.level(), at.getX(), at.getZ()), ahead.getOpposite());
		if (center == null) {
			source.sendFailure(Component.translatable("livingseasons.robbers.no_place"));
			return 0;
		}
		return build(player.level(), center, ahead.getOpposite(), new Origin(0, 0, 0, 0)) == null ? 0 : 1;
	}

	private static int leave(CommandSourceStack source) {
		List<Camp> camps = List.copyOf(all(source.getLevel()));
		ServerLevel level = source.getServer().overworld();
		int n = 0;
		for (Camp camp : camps) {
			if (loaded(level, camp)) {
				giveUp(level, camp);
				n++;
			}
		}
		return n;
	}
}
