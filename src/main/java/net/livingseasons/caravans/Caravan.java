package net.livingseasons.caravans;

import net.livingseasons.LivingSeasons;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.Carts;
import net.livingseasons.caravans.Journey.Part;
import net.livingseasons.caravans.Journey.Place;
import net.livingseasons.danger.Danger;
import net.livingseasons.danger.Fights;
import net.livingseasons.guards.Guard;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.worldgen.roads.RoadTrips;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.goal.UseItemGoal;
import net.minecraft.world.entity.animal.equine.TraderLlama;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** One caravan on its way: a trader in a cart with two llamas and two guards, from village to village. */
final class Caravan {
	/** Blocks per tick: a player on foot keeps up with it. */
	private static final double PACE = 0.17;
	/** With players on board and nobody who walks along. */
	private static final double FAST_PACE = 0.25;
	private static final int EVERY = 5;
	/** Nobody has to see it for this long, in ticks, before it is gone. */
	private static final int FORGET = 20 * 40;
	private static final int FAR = 150;
	private static final int REST = 20 * 240;

	final Cart cart;
	private Journey journey;
	private @Nullable Trip trip;
	private @Nullable CompletableFuture<List<Trip>> asked;
	private int index = -1;
	/** The way through a village. */
	private @Nullable List<Vec3> way;
	private int step;
	/** How far it had got when it last got on. */
	private int reached = -1;
	private int stuck;
	/** Where it stood last, for how many ticks it has not moved from there, and how often it backed up in this place. */
	private Vec3 stood = Vec3.ZERO;
	private int still;
	private int backed;
	private int trouble;
	private int noAnimals;
	/** How long it has stood because of a fight, in ticks. */
	private int fighting;
	private long alarm = -1000;
	private long robbers = -1;
	private boolean ours;
	private boolean hurried;
	private final Set<UUID> greeted = new HashSet<>();

	Caravan(Cart cart, Journey journey) {
		this.cart = cart;
		this.journey = journey;
	}

	Caravan(Cart cart, Journey journey, Trip trip, int index) {
		this(cart, journey);
		this.trip = trip;
		this.index = index;
	}

	Journey journey() {
		return journey;
	}

	private void set(Journey next) {
		journey = next;
		cart.setAttached(Caravans.JOURNEY, next);
	}

	@Nullable WanderingTrader trader() {
		for (Entity e : cart.getPassengers()) {
			if (e instanceof WanderingTrader trader && trader.isAlive()) {
				return trader;
			}
		}
		return null;
	}

	private List<Guard> guards(ServerLevel level) {
		return level.getEntitiesOfClass(Guard.class, cart.getBoundingBox().inflate(48), g -> g.post() == cart);
	}

	/** Whether someone or something belongs to this caravan. */
	boolean has(Entity entity) {
		return entity == cart || entity.getVehicle() == cart || entity instanceof Guard guard && guard.post() == cart;
	}

	/** @return false when it is over */
	boolean tick(ServerLevel level) {
		if (cart.isRemoved()) {
			return false;
		}
		if ((cart.tickCount + cart.getId()) % EVERY != 0) {
			return true;
		}
		WanderingTrader trader = trader();
		if (trader == null) {
			fallApart(level);
			return false;
		}
		if (!ours) {
			ours = true;
			// With guards at hand there is no need to become invisible every evening.
			trader.removeAllGoals(goal -> goal instanceof UseItemGoal);
		}
		long now = level.getGameTime();
		// Those who only watch count too.
		if (level.players().stream().anyMatch(p -> p.distanceToSqr(cart) < FAR * FAR)) {
			if (now - journey.seen() > 100) {
				set(journey.seenAt(now));
			}
		} else if (now - journey.seen() > FORGET) {
			vanish();
			return false;
		}
		greet(level);
		hurried = !cart.guests().isEmpty() && level.players().stream().noneMatch(p -> p.getVehicle() != cart && !p.isSpectator() && p.distanceToSqr(cart) < 24 * 24);
		llamas(level);
		if (robbers >= 0 && now >= robbers) {
			robbers = -1;
			robbers(level);
		}
		if (trader.getLastHurtByMob() != null && trader.tickCount - trader.getLastHurtByMobTimestamp() < 60 || guards(level).stream().anyMatch(g -> g.getTarget() != null || !g.isPassenger())) {
			alarm = now;
			fighting += EVERY;
			// Some fights have no end, such as one with a monster that nobody can get to.
			if (fighting > 20 * 90) {
				guards(level).forEach(Guard::recall);
				alarm = -1000;
				fighting = 0;
			}
		} else {
			fighting = 0;
			if (cart.tickCount % 60 < EVERY) {
				trader.heal(1);
			}
		}
		if (journey.part() == Part.RESTING) {
			cart.halt();
			rest(level, trader, now);
			return true;
		}
		if (trader.isTrading() || now - alarm < 30) {
			cart.halt();
			stuck = 0;
			return true;
		}
		if (trip == null) {
			findTrip(level);
			return true;
		}
		switch (journey.part()) {
			case LEAVING -> through(level, new Vec3(trip.x()[0], cart.getY(), trip.z()[0]));
			case ROAD -> road(level);
			default -> through(level, new Vec3(journey.to().x() + 0.5, cart.getY(), journey.to().z() + 0.5));
		}
		return watch(level);
	}

	// --- The way ---

	/** After the world was loaded again, it looks up where it was going. */
	private void findTrip(ServerLevel level) {
		cart.halt();
		Place from = journey.from();
		if (asked == null) {
			asked = RoadTrips.from(level, from.chunkX(), from.chunkZ(), from.x(), from.z());
		}
		if (!asked.isDone()) {
			return;
		}
		for (Trip found : done(asked)) {
			if (found.to().is(journey.to().chunkX(), journey.to().chunkZ())) {
				trip = found;
				index = trip.nearest(cart.getX(), cart.getZ());
			}
		}
		asked = null;
		if (trip == null) {
			set(journey.at(Part.RESTING, level.getGameTime() + 200));
		}
	}

	static List<Trip> done(CompletableFuture<List<Trip>> asked) {
		return asked.isCompletedExceptionally() ? List.of() : asked.join();
	}

	private void go(double x, double z) {
		double top = cart.topSpeed();
		double pace = journey.part() == Part.ROAD && hurried ? FAST_PACE : PACE;
		if (Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(cart.getX() - x, z - cart.getZ())) - cart.getYRot())) > 50) {
			// It turns on the spot. Between houses a wide bend ends at a wall.
			pace *= 0.1;
		}
		cart.driveTo(new Vec3(x, cart.getY(), z), top <= 0 ? 0 : Math.min(1, pace / top));
	}

	/** Goes there, and if a corner of the road is in the way, tries it further left and further right. */
	private void aim(double x, double z) {
		double far = flat(x, z);
		if (stuck < 30 || far < 1) {
			go(x, z);
			return;
		}
		double side = stuck / 40 % 2 == 0 ? 2.5 : -2.5;
		go(x - (z - cart.getZ()) / far * side, z + (x - cart.getX()) / far * side);
	}

	private double flat(double x, double z) {
		return Math.hypot(x - cart.getX(), z - cart.getZ());
	}

	private void road(ServerLevel level) {
		int end = trip.length() - 1;
		while (index < end && flat(trip.x()[index], trip.z()[index]) < 6.5) {
			index++;
		}
		if (index >= end && flat(trip.x()[end], trip.z()[end]) < 7) {
			way = null;
			set(journey.at(Part.ENTERING, 0));
			return;
		}
		aim(trip.x()[index], trip.z()[index]);
		if (!journey.robbed() && robbers < 0 && index > 120 && end - index > 120 && trip.onLand(index) && (cart.tickCount / EVERY) % 20 == 0) {
			Player near = level.getNearestPlayer(cart, 40);
			// About one try for every trip, somewhere on the way.
			if (near != null && !near.isCreative() && !near.isSpectator() && level.getRandom().nextInt(25) == 0) {
				set(journey.robbedNow());
				if (level.getRandom().nextFloat() < VillagerConfig.INSTANCE.caravanRobbers) {
					robbers(level);
				}
			}
		}
	}

	/** Between the houses. */
	private void through(ServerLevel level, Vec3 to) {
		boolean in = journey.part() == Part.ENTERING;
		if (way == null) {
			way = VillageWay.find(level, cart.getX(), cart.getZ(), to.x, to.z, in ? 11 : 2.5);
			step = 0;
			if (way == null) {
				// No way for a cart. It stays at the gate, or takes the road it knows.
				if (in) {
					arrive(level);
				} else if (flat(to.x, to.z) < 24) {
					way = List.of(to);
				} else {
					skipTo(level, 0);
				}
				return;
			}
		}
		int end = way.size() - 1;
		while (step < end && flat(way.get(step).x, way.get(step).z) < 4.2) {
			step++;
		}
		if (step >= end && flat(way.get(end).x, way.get(end).z) < 4.5) {
			if (in) {
				arrive(level);
			} else {
				way = null;
				index = 0;
				set(journey.at(Part.ROAD, 0));
			}
			return;
		}
		go(way.get(step).x, way.get(step).z);
	}

	/** Notices when it does not get on. @return false when it gave up */
	private boolean watch(ServerLevel level) {
		// Going round in circles is no better than standing still.
		int now = journey.part().ordinal() * 100_000 + (journey.part() == Part.ROAD ? index : step);
		if (now != reached) {
			reached = now;
			stuck = 0;
			still = 0;
			backed = 0;
			return true;
		}
		stuck += EVERY;
		if (cart.position().distanceToSqr(stood) > 0.04) {
			stood = cart.position();
			still = 0;
		} else if ((still += EVERY) >= 30) {
			// The llamas stand with their noses at a wall. A little back, and then there is room to turn, each time a bit more.
			cart.backUp(30 + 15 * Math.min(backed++, 3));
			still = 0;
		}
		if (stuck < 200) {
			return true;
		}
		stuck = 0;
		trouble++;
		LivingSeasons.LOGGER.debug("Caravan is stuck at {}, {}, for the {}. time", cart.blockPosition(), journey.part(), trouble);
		if (journey.part() == Part.ROAD) {
			if (trouble > 12 && level.getNearestPlayer(cart, 48) == null) {
				vanish();
				return false;
			}
			if (trouble % 4 == 0) {
				// Someone built across the road, or a tree fell. Back to where it came from.
				trip = trip.back();
				index = trip.nearest(cart.getX(), cart.getZ());
				set(new Journey(journey.to(), journey.from(), journey.lands(), Part.ROAD, 0, journey.seen(), true, journey.helpers()));
			} else if (level.getNearestPlayer(cart, 12) == null) {
				skipTo(level, Math.min(trip.length() - 1, index + 3));
			}
		} else if (journey.part() == Part.ENTERING) {
			way = null;
			if (trouble % 2 == 0) {
				arrive(level);
			}
		} else {
			way = null;
			if (trouble % 3 == 0) {
				skipTo(level, 0);
			}
		}
		return true;
	}

	/** Puts it on a point of the road. */
	private void skipTo(ServerLevel level, int i) {
		int next = Math.min(trip.length() - 1, i + 6);
		double y = trip.onLand(i) && level.getChunkSource().getChunkNow(Mth.floor(trip.x()[i]) >> 4, Mth.floor(trip.z()[i]) >> 4) != null
			? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(trip.x()[i]), Mth.floor(trip.z()[i])) : trip.y()[i] + 1.1;
		cart.teleportTo(level, trip.x()[i], y, trip.z()[i], Set.of(), Caravans.yaw(trip, i, next), 0, false);
		index = i;
		way = null;
		if (journey.part() != Part.ROAD) {
			set(journey.at(Part.ROAD, 0));
		}
	}

	// --- In the village ---

	private void arrive(ServerLevel level) {
		way = null;
		trip = null;
		trouble = 0;
		cart.halt();
		List<Land> lands = new ArrayList<>(journey.lands());
		Land here = journey.to().land();
		lands.remove(here);
		lands.addFirst(here);
		while (lands.size() > 3) {
			lands.removeLast();
		}
		Towns.Town town = Caravans.town(level, journey.to(), cart.blockPosition());
		WanderingTrader trader = trader();
		for (Map.Entry<UUID, Integer> help : journey.helpers().entrySet()) {
			if (level.getServer().getPlayerList().getPlayer(help.getKey()) instanceof ServerPlayer player) {
				if (town != null) {
					Villages.caravanSafe(player, town, help.getValue());
				}
				if (trader != null && player.level() == level && player.distanceToSqr(trader) < 32 * 32) {
					List<ItemStack> goods = journey.lands().getFirst().cargo();
					ItemStack gift = goods.get(level.getRandom().nextInt(goods.size())).copyWithCount(4);
					BehaviorUtils.throwItem(trader, gift, player.position());
				}
				Caravans.safe(player);
			}
		}
		cart.playSound(SoundEvents.BELL_BLOCK, 1, 1.1f);
		set(journey.through(lands).helpedBy(Map.of()).at(Part.RESTING, level.getGameTime() + REST));
	}

	private void rest(ServerLevel level, WanderingTrader trader, long now) {
		if (now < journey.until() || trader.isTrading() || level.isDarkOutside()) {
			return;
		}
		Place here = journey.to();
		if (asked == null) {
			asked = RoadTrips.from(level, here.chunkX(), here.chunkZ(), here.x(), here.z());
		}
		if (!asked.isDone()) {
			return;
		}
		List<Trip> trips = new ArrayList<>(done(asked));
		asked = null;
		if (trips.isEmpty()) {
			set(journey.at(Part.RESTING, now + REST));
			return;
		}
		Collections.shuffle(trips, new java.util.Random(level.getRandom().nextLong()));
		Place from = journey.from();
		// Not straight back, if there is another way.
		setOff(trader, trips.stream().filter(t -> !t.to().is(from.chunkX(), from.chunkZ())).findFirst().orElse(trips.getFirst()));
	}

	/** Leaves the village where it rests. */
	void setOff(WanderingTrader trader, Trip next) {
		Place here = journey.to();
		trip = next;
		index = 0;
		way = null;
		trouble = 0;
		stuck = 0;
		greeted.clear();
		set(journey.onTo(here, Caravans.place(trip.to())));
		stock(trader, journey);
		load(cart, journey.lands());
	}

	/** The point of the road it is at, or -1 in a village. */
	int along() {
		return journey.part() == Part.ROAD ? index : -1;
	}

	/** How often it could not get on for so long that it looked for another way. */
	int trouble() {
		return trouble;
	}

	/** How far along its road it is, and how often it did not get on. */
	String state() {
		return journey.part() + " " + index + "/" + (trip == null ? -1 : trip.length()) + ", step " + step + "/" + (way == null ? -1 : way.size()) + ", stuck " + stuck + ", trouble " + trouble + ", yaw " + Math.round(cart.getYRot()) + " at " + cart.position();
	}

	/** Ends the rest. */
	void hurry() {
		set(journey.at(journey.part(), 0));
	}

	// --- Goods ---

	/** What it has: the most from the last place, less from those before, some of what every wandering trader has, and what the next place needs. */
	static void stock(WanderingTrader trader, Journey journey) {
		trader.setCustomName(Component.translatable("livingseasons.caravan.trader"));
		MerchantOffers offers = trader.getOffers();
		offers.removeIf(Land::isCaravan);
		List<MerchantOffer> usual = new ArrayList<>(offers);
		offers.clear();
		int most = 5;
		Set<net.minecraft.world.item.Item> have = new HashSet<>();
		for (Land land : journey.lands()) {
			List<MerchantOffer> goods = new ArrayList<>(land.goods());
			Collections.shuffle(goods, new java.util.Random(trader.getRandom().nextLong()));
			goods.stream().filter(o -> have.add(o.getResult().getItem())).limit(most).forEach(offers::add);
			most = 2;
		}
		journey.to().land().wanted().stream().filter(o -> have.add(o.getBaseCostA().getItem())).forEach(offers::add);
		usual.stream().limit(6).forEach(offers::add);
		if (net.livingseasons.halls.HallConfig.INSTANCE.halls && net.livingseasons.halls.HallConfig.INSTANCE.maps) {
			offers.add(Land.hallChart());
		}
	}

	static void load(Cart cart, List<Land> lands) {
		cart.clearContent();
		List<ItemStack> cargo = lands.stream().flatMap(l -> l.cargo().stream()).toList();
		for (int i = 0; i < cart.getContainerSize() * 2 / 3 && !cargo.isEmpty(); i++) {
			cart.setItem(i, cargo.get(i % cargo.size()).copy());
		}
	}

	// --- Players ---

	private void greet(ServerLevel level) {
		if (journey.part() == Part.RESTING) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.distanceToSqr(cart) < 36 * 36 && greeted.add(player.getUUID()) && ServerPlayNetworking.canSend(player, CaravanNews.TYPE)) {
				ServerPlayNetworking.send(player, new CaravanNews(journey.from().land(), name(level, journey.from()), journey.to().land(), name(level, journey.to())));
			}
		}
	}

	private static String name(ServerLevel level, Place place) {
		Towns.Town town = Caravans.town(level, place, null);
		return town == null ? "" : town.name();
	}

	/** Whether a player may ride along, and why not. */
	Component asks(ServerPlayer player) {
		ServerLevel level = player.level();
		for (Place place : List.of(journey.to(), journey.from())) {
			Towns.Town town = Caravans.town(level, place, null);
			if (town != null && !Villages.standing(player, town).atLeast(Standing.STRANGER)) {
				return Component.translatable("livingseasons.caravan.no_guest").withStyle(ChatFormatting.RED);
			}
		}
		return Carts.WELCOME;
	}

	/** Tells someone who just got on where they are going. In the chat, because the game says above the hotbar how to get off. */
	void aboard(ServerPlayer player) {
		String name = name(player.level(), journey.to());
		player.sendSystemMessage(journey.part() == Part.RESTING ? Component.translatable("livingseasons.caravan.aboard.rests")
			: Component.translatable("livingseasons.caravan.aboard", name.isEmpty() ? journey.to().land().title() : name));
	}

	void helped(ServerPlayer player) {
		if (journey.part() == Part.RESTING) {
			return;
		}
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		Map<UUID, Integer> helpers = new HashMap<>(journey.helpers());
		int before = helpers.getOrDefault(player.getUUID(), 0);
		helpers.put(player.getUUID(), Math.min(cfg.mostFromCaravan, before + cfg.caravanHelp));
		set(journey.helpedBy(helpers));
		if (before == 0) {
			player.sendSystemMessage(Component.translatable("livingseasons.caravan.thanks").withStyle(ChatFormatting.GREEN), true);
		}
	}

	/** Both villages hear of it. */
	void harmed(ServerPlayer player, int points) {
		ServerLevel level = player.level();
		for (Place place : List.of(journey.to(), journey.from())) {
			Towns.Town town = Caravans.town(level, place, null);
			if (town != null) {
				Villages.caravanHarmed(player, town, points);
				return;
			}
		}
	}

	// --- Trouble ---

	/** Some come out of the bushes beside the road. */
	void robbers(ServerLevel level) {
		ambush(level, cart, trader());
	}

	/** @return how many came */
	static int ambush(ServerLevel level, Cart cart, net.minecraft.world.entity.@Nullable LivingEntity prey) {
		if (level.getDifficulty() == Difficulty.PEACEFUL) {
			return 0;
		}
		int n = 3 + level.getRandom().nextInt(2);
		double side = level.getRandom().nextBoolean() ? 1 : -1;
		Vec3 ahead = Vec3.directionFromRotation(0, cart.getYRot());
		int came = 0;
		for (int tries = 0; tries < 40 && came < n; tries++) {
			double far = 13 + level.getRandom().nextDouble() * 6;
			double along = 8 + level.getRandom().nextDouble() * 10;
			BlockPos at = BlockPos.containing(cart.getX() + ahead.x * along - ahead.z * far * side, cart.getY(), cart.getZ() + ahead.z * along + ahead.x * far * side);
			at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
			EntityType<? extends Mob> type = came == 0 ? EntityTypes.VINDICATOR : EntityTypes.PILLAGER;
			if (Math.abs(at.getY() - cart.getY()) > 7 || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP) || !level.noCollision(type.getSpawnAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5))) {
				continue;
			}
			Mob robber = type.spawn(level, at, EntitySpawnReason.EVENT);
			if (robber != null) {
				came++;
				robber.setTarget(prey);
				// No farm makes these, wherever they stand and whoever hit them first.
				Fights.setFought(robber, Danger.level(level, at));
			}
		}
		if (came > 0) {
			for (ServerPlayer player : level.players()) {
				if (player.distanceToSqr(cart) < 48 * 48) {
					player.sendSystemMessage(Component.translatable("livingseasons.caravan.robbers").withStyle(ChatFormatting.RED), true);
				}
			}
			cart.playSound(SoundEvents.PILLAGER_CELEBRATE, 1.5f, 1);
		}
		return came;
	}

	/** New ones come when the old ones are dead, or it would stand there forever. */
	private void llamas(ServerLevel level) {
		for (Mob llama : cart.animals()) {
			if (llama.getTarget() instanceof Guard || llama.getTarget() instanceof Player) {
				llama.setTarget(null);
			}
		}
		noAnimals = cart.animals().isEmpty() ? noAnimals + EVERY : 0;
		if (noAnimals > 400) {
			noAnimals = 0;
			harness(level, cart);
			level.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 1, cart.getZ(), 20, 1.5, 0.5, 1.5, 0.02);
		}
	}

	static void harness(ServerLevel level, Cart cart) {
		for (int i = 0; i < 2; i++) {
			TraderLlama llama = EntityTypes.TRADER_LLAMA.create(level, EntitySpawnReason.EVENT);
			if (llama == null) {
				continue;
			}
			llama.snapTo(cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), 0);
			llama.finalizeSpawn(level, level.getCurrentDifficultyAt(cart.blockPosition()), EntitySpawnReason.EVENT, null);
			llama.setDespawnDelay(Integer.MAX_VALUE);
			llama.setChest(true);
			level.addFreshEntity(llama);
			if (!cart.harness(llama)) {
				llama.discard();
			}
		}
	}

	/** Without its trader there is no caravan: the llamas run off, the guards go home, and what was on the cart lies on the road. */
	private void fallApart(ServerLevel level) {
		LivingSeasons.LOGGER.info("A caravan at {} has lost its trader, on board are {}", cart.blockPosition(), cart.getPassengers());
		for (Mob animal : cart.animals()) {
			animal.stopRiding();
			if (animal instanceof TraderLlama llama) {
				llama.setChest(false);
				llama.setDespawnDelay(48000);
			}
		}
		guards(level).forEach(Guard::dismiss);
		level.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 1, cart.getZ(), 30, 1, 0.7, 1, 0.02);
		cart.playSound(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 0.8f, 0.8f);
		cart.ejectPassengers();
		cart.discard();
	}

	/** Goes without a trace. */
	void vanish() {
		if (cart.level() instanceof ServerLevel level) {
			guards(level).forEach(Entity::discard);
		}
		cart.guests().forEach(Entity::stopRiding);
		cart.clearContent();
		List.copyOf(cart.getPassengers()).forEach(Entity::discard);
		cart.discard();
	}
}
