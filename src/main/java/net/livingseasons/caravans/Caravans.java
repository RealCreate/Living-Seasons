package net.livingseasons.caravans;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.Carts;
import net.livingseasons.caravans.Journey.Part;
import net.livingseasons.caravans.Journey.Place;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Fights;
import net.livingseasons.guards.Guard;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Traders who travel the roads between villages in a cart, with goods from the lands they came through. They come on top of the
 * game's own wandering trader, who is left as he is. A caravan only exists while somebody is around: it sets off out of sight on a
 * road near a player.
 */
public final class Caravans {
	public static final AttachmentType<Journey> JOURNEY = AttachmentRegistry.<Journey>create(LivingSeasons.id("journey"), b -> b.persistent(Journey.CODEC));

	/** Two caravans are never closer than this when one sets off. */
	private static final int APART = 400;
	private static final int ROAD_NEAR = 64;

	private static final Map<Cart, Caravan> ALL = new LinkedHashMap<>();
	/** When each player can meet the next one, in game time. */
	private static final Map<UUID, Long> NEXT = new HashMap<>();

	/** Someone is waiting for the roads around them to be looked up. */
	private record Wait(UUID player, CompletableFuture<List<Trip>> trips, @Nullable CommandSourceStack source) {
	}

	private static final List<Wait> WAITING = new ArrayList<>();

	private Caravans() {
	}

	public static void init() {
		Guard.init();
		TradeCart.init();
		PayloadTypeRegistry.clientboundPlay().register(CaravanNews.TYPE, CaravanNews.CODEC);
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Cart cart && !ALL.containsKey(cart)) {
				Journey journey = cart.getAttached(JOURNEY);
				if (journey != null) {
					ALL.put(cart, new Caravan(cart, journey));
				}
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof Cart cart) {
				ALL.remove(cart);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			ALL.clear();
			NEXT.clear();
			WAITING.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> tick(server.overworld()));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (taken > 0 && entity.isAlive() && source.getEntity() instanceof ServerPlayer player && of(entity) instanceof Caravan caravan) {
				caravan.harmed(player, VillagerConfig.INSTANCE.villagerHurt);
			}
		});
		// Before the dead get off the cart.
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (source.getEntity() instanceof ServerPlayer player && of(entity) instanceof Caravan caravan) {
				caravan.harmed(player, VillagerConfig.INSTANCE.villagerKilled);
			}
			return true;
		});
		ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((level, killer, killed, source) -> {
			if (killer instanceof ServerPlayer player && killed instanceof Enemy && Fights.rewardLevel(killed) >= 0) {
				for (Caravan caravan : ALL.values()) {
					if (caravan.cart.level() == level && caravan.cart.distanceToSqr(killed) < 36 * 36) {
						caravan.helped(player);
					}
				}
			}
		});
		Carts.GUESTS.register((cart, player) -> {
			Caravan caravan = ALL.get(cart);
			return caravan == null ? null : caravan.asks(player);
		});
		Carts.ABOARD.register((cart, player) -> {
			if (ALL.get(cart) instanceof Caravan caravan) {
				caravan.aboard(player);
			}
		});
		// Whoever leaves the game on it stays beside the road. Otherwise the game would take the whole caravan along.
		ServerPlayConnectionEvents.DISCONNECT.register((connection, server) -> {
			if (connection.player.getVehicle() instanceof Cart cart && (ALL.containsKey(cart) || cart.isGuided())) {
				connection.player.stopRiding();
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("caravan").requires(Compat.operators())
			.executes(c -> call(c.getSource()))
			.then(Commands.literal("robbers").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				Caravan near = nearest(player);
				if (near == null) {
					c.getSource().sendFailure(Component.translatable("livingseasons.caravan.none"));
					return 0;
				}
				near.robbers(player.level());
				return 1;
			}))));
	}

	/** The caravan that someone belongs to, or null. */
	private static @Nullable Caravan of(Entity entity) {
		if (entity.getVehicle() instanceof Cart cart) {
			return ALL.get(cart);
		}
		return entity instanceof Guard guard && guard.post() instanceof Cart cart ? ALL.get(cart) : null;
	}

	static @Nullable Caravan nearest(ServerPlayer player) {
		Caravan best = null;
		for (Caravan caravan : ALL.values()) {
			if (caravan.cart.level() == player.level() && (best == null || caravan.cart.distanceToSqr(player) < best.cart.distanceToSqr(player))) {
				best = caravan;
			}
		}
		return best;
	}

	/** The caravans that are around, for tests. */
	static List<Caravan> all() {
		return List.copyOf(ALL.values());
	}

	private static void tick(ServerLevel level) {
		for (Caravan caravan : List.copyOf(ALL.values())) {
			if (caravan.cart.level() == level && level.isPositionEntityTicking(caravan.cart.blockPosition()) && !caravan.tick(level)) {
				ALL.remove(caravan.cart);
			}
		}
		Iterator<Wait> waits = WAITING.iterator();
		List<Wait> ready = new ArrayList<>();
		while (waits.hasNext()) {
			Wait wait = waits.next();
			if (wait.trips.isDone()) {
				waits.remove();
				ready.add(wait);
			}
		}
		for (Wait wait : ready) {
			if (level.getServer().getPlayerList().getPlayer(wait.player) instanceof ServerPlayer player && player.level() == level) {
				boolean came = setOff(level, player, Caravan.done(wait.trips), wait.source != null);
				if (wait.source != null) {
					if (came) {
						wait.source.sendSuccess(() -> Component.translatable("livingseasons.caravan.called"), false);
					} else {
						wait.source.sendFailure(Component.translatable("livingseasons.caravan.no_road"));
					}
				}
			}
		}
		if (level.getGameTime() % 400 == 0 && VillagerConfig.INSTANCE.caravans && level.getGameRules().get(GameRules.SPAWN_WANDERING_TRADERS) && level.isBrightOutside()) {
			level.players().forEach(player -> maybe(level, player));
		}
	}

	/** Now and then, one comes along the road that a player is at. */
	private static void maybe(ServerLevel level, ServerPlayer player) {
		long now = level.getGameTime();
		// The first one takes a while too.
		long next = NEXT.computeIfAbsent(player.getUUID(), id -> now + wait(level) / 3);
		if (now < next || player.isSpectator() || crowded(player.position()) || !RoadTrips.roadNear(level, player.chunkPosition().x(), player.chunkPosition().z(), 3)) {
			return;
		}
		NEXT.put(player.getUUID(), now + wait(level));
		WAITING.add(new Wait(player.getUUID(), RoadTrips.passing(level, player.getX(), player.getZ(), ROAD_NEAR), null));
	}

	private static long wait(ServerLevel level) {
		return (long) (VillagerConfig.INSTANCE.caravanMinutes * 1200L * (0.6 + level.getRandom().nextDouble() * 0.8));
	}

	private static boolean crowded(Vec3 at) {
		return ALL.keySet().stream().anyMatch(c -> c.position().distanceToSqr(at) < APART * APART);
	}

	private static int call(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (player.level().dimension() != Level.OVERWORLD) {
			source.sendFailure(Component.translatable("livingseasons.caravan.no_road"));
			return 0;
		}
		WAITING.add(new Wait(player.getUUID(), RoadTrips.passing(player.level(), player.getX(), player.getZ(), 200), source));
		return 1;
	}

	// --- Setting off ---

	private record Start(Trip trip, int at, double rank) {
	}

	/** Finds a place on a road that the player does not see, from where a caravan will come to them, and puts it there. */
	private static boolean setOff(ServerLevel level, ServerPlayer player, List<Trip> trips, boolean called) {
		if (!called && crowded(player.position())) {
			return false;
		}
		Start best = null;
		for (Trip one : trips) {
			for (Trip trip : List.of(one, one.back())) {
				int here = trip.nearest(player.getX(), player.getZ());
				for (int i = Math.max(8, here - 170); i < here - 30; i += 6) {
					BlockPos at = BlockPos.containing(trip.x()[i], trip.y()[i] + 1, trip.z()[i]);
					double far = Math.sqrt(player.distanceToSqr(at.getX(), player.getY(), at.getZ()));
					if (far < 48 || far > 130 || !trip.onLand(i) || !trip.onLand(i - 8) || !level.isPositionEntityTicking(at) || !level.isPositionEntityTicking(at.offset(16, 0, 16)) || !level.isPositionEntityTicking(at.offset(-16, 0, -16))) {
						continue;
					}
					boolean hidden = level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(at).add(0, 1.5, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS;
					if (!hidden && far < 90 && !called) {
						continue;
					}
					double rank = (hidden ? 100 : 0) - Math.abs(far - 80) + level.getRandom().nextDouble() * 30;
					if (best == null || rank > best.rank) {
						best = new Start(trip, i, rank);
					}
				}
			}
		}
		return best != null && spawn(level, best.trip, best.at) != null;
	}

	static Place place(RoadTrips.Stop stop) {
		return new Place(stop.chunkX(), stop.chunkZ(), stop.x(), stop.z(), Land.of(stop.biome()));
	}

	static float yaw(Trip trip, int from, int to) {
		return (float) Math.toDegrees(Math.atan2(trip.x()[from] - trip.x()[to], trip.z()[to] - trip.z()[from]));
	}

	/** Puts a caravan on a road. */
	static @Nullable Caravan spawn(ServerLevel level, Trip trip, int at) {
		int x = Mth.floor(trip.x()[at]);
		int z = Mth.floor(trip.z()[at]);
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (Math.abs(y - trip.y()[at]) > 5) {
			return null;
		}
		Place from = place(trip.from());
		Cart cart = Carts.spawn(level, new Vec3(trip.x()[at], y, trip.z()[at]), yaw(trip, at, Math.min(trip.length() - 1, at + 6)), from.land().cart());
		if (cart == null) {
			return null;
		}
		cart.setGuided(true);
		Journey journey = new Journey(from, place(trip.to()), List.of(from.land()), Part.ROAD, 0, level.getGameTime(), false, Map.of());
		cart.setAttached(JOURNEY, journey);
		WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.EVENT);
		if (trader == null) {
			cart.discard();
			return null;
		}
		trader.snapTo(cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), 0);
		level.addFreshEntity(trader);
		trader.startRiding(cart, true, true);
		Caravan.harness(level, cart);
		Caravan.stock(trader, journey);
		Caravan.load(cart, journey.lands());
		int look = level.getRandom().nextInt(Guard.LOOKS);
		for (int i = 0; i < 2; i++) {
			Guard guard = Guard.TYPE.create(level, EntitySpawnReason.EVENT);
			if (guard != null) {
				guard.snapTo(cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), 0);
				guard.enlist(cart, look + i);
				level.addFreshEntity(guard);
				guard.startRiding(cart, true, true);
			}
		}
		Caravan caravan = new Caravan(cart, journey, trip, at);
		ALL.put(cart, caravan);
		LivingSeasons.LOGGER.debug("A caravan sets off at {}, {}, {}, to {}, {}", x, y, z, trip.to().x(), trip.to().z());
		return caravan;
	}

	/** The village at an end of a trip, once somebody has been there. */
	static Towns.@Nullable Town town(ServerLevel level, Place place, @Nullable BlockPos near) {
		Towns.Town known = Towns.get(level.getServer(), level.dimension().identifier() + "/" + place.chunkX() + "," + place.chunkZ());
		return known != null || near == null ? known : Towns.at(level, new BlockPos(place.x(), near.getY(), place.z()));
	}

	/** A caravan that this player helped has arrived. */
	static void safe(ServerPlayer player) {
		net.livingseasons.deeds.Deeds.event(player, "caravan", "", 1);
	}
}
