package net.livingseasons.caravans;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.Carts;
import net.livingseasons.people.People;
import net.livingseasons.worldgen.roads.RoadTrips.Trip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * What can be seen of a trader of a home village on the road: a cart with llamas, and someone on it who looks just like them. The real
 * one waits unseen at home, so nothing that happens out here can lose them. It is only there while a player is near.
 */
public final class TradeCart {
	private static final AttachmentType<Boolean> STAND_IN = AttachmentRegistry.<Boolean>create(LivingSeasons.id("stand_in"), b -> b.persistent(com.mojang.serialization.Codec.BOOL));
	/** Those that were made while the game runs. Any other was left over when it stopped, and goes. */
	private static final Set<Entity> LIVE = Collections.newSetFromMap(new IdentityHashMap<>());
	private static final double PACE = 0.17;
	private static final int EVERY = 5, NEAR = 110, FAR = 150;

	private final Cart cart;
	private final Villager driver;
	private final Trip trip;
	private int index, reached, stuck, trouble, unseen, fight;
	private long alarm = -1000;
	private boolean fell;

	private TradeCart(Cart cart, Villager driver, Trip trip, int index) {
		this.cart = cart;
		this.driver = driver;
		this.trip = trip;
		this.index = reached = index;
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity.hasAttached(STAND_IN) && !LIVE.contains(entity)) {
				level.getServer().execute(entity::discard);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> LIVE.remove(entity));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LIVE.clear());
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !entity.hasAttached(STAND_IN) || !(source.getEntity() instanceof ServerPlayer));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (!(entity instanceof Villager) || !entity.hasAttached(STAND_IN)) {
				return true;
			}
			// Beaten, but not dead: Errands sees to it that a part of the load is gone.
			entity.setHealth(entity.getMaxHealth());
			entity.setPermanentlyInvulnerable(true);
			return false;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || !entity.hasAttached(STAND_IN) || entity instanceof Cart) {
				return InteractionResult.PASS;
			}
			if (entity instanceof Villager v && player instanceof ServerPlayer p && hand == net.minecraft.world.InteractionHand.MAIN_HAND && People.of(v) != null) {
				p.sendSystemMessage(Component.translatable("livingseasons.trade.on_the_road", People.of(v).name()), true);
			}
			return InteractionResult.SUCCESS_SERVER;
		});
		Carts.GUESTS.register((cart, player) -> cart.hasAttached(STAND_IN) ? Carts.WELCOME : null);
		Carts.ABOARD.register((cart, player) -> {
			if (cart.hasAttached(STAND_IN)) {
				net.livingseasons.deeds.Deeds.event(player, "trade", "ride", 1);
			}
		});
	}

	/** Puts it on the road, if a player is near enough to see it. */
	public static @Nullable TradeCart appear(ServerLevel level, Trip trip, int at, Villager who, List<ItemStack> load) {
		if (!trip.onLand(at)) {
			return null;
		}
		int x = Mth.floor(trip.x()[at]), z = Mth.floor(trip.z()[at]);
		BlockPos pos = new BlockPos(x, trip.y()[at], z);
		if (level.players().stream().noneMatch(p -> !p.isSpectator() && p.distanceToSqr(x, p.getY(), z) < NEAR * NEAR) || !level.isPositionEntityTicking(pos) || !level.isPositionEntityTicking(pos.offset(16, 0, 16))
			|| !level.isPositionEntityTicking(pos.offset(-16, 0, -16))) {
			return null;
		}
		int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		if (Math.abs(y - trip.y()[at]) > 5) {
			return null;
		}
		Villager driver = EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT);
		Cart cart = driver == null ? null : Carts.spawn(level, new Vec3(trip.x()[at], y, trip.z()[at]), Caravans.yaw(trip, at, Math.min(trip.length() - 1, at + 6)), Land.of(trip.from().biome()).cart());
		if (cart == null) {
			return null;
		}
		mark(cart);
		cart.setGuided(true);
		driver.setVillagerData(who.getVillagerData());
		if (People.of(who) != null) {
			People.set(driver, People.of(who).livesIn(""));
		}
		driver.snapTo(cart.getX(), cart.getY(), cart.getZ(), cart.getYRot(), 0);
		driver.setNoAi(true);
		driver.setPersistenceRequired();
		mark(driver);
		level.addFreshEntity(driver);
		driver.startRiding(cart, true, true);
		Caravan.harness(level, cart);
		cart.animals().forEach(TradeCart::mark);
		for (int i = 0; i < Math.min(cart.getContainerSize(), load.size()); i++) {
			cart.setItem(i, load.get(i).copy());
		}
		level.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 1, cart.getZ(), 16, 1.2, 0.5, 1.2, 0.02);
		return new TradeCart(cart, driver, trip, at);
	}

	private static void mark(Entity entity) {
		LIVE.add(entity);
		entity.setAttached(STAND_IN, true);
	}

	/** How far along the way it is. */
	public int index() {
		return index;
	}

	public Cart cart() {
		return cart;
	}

	public Villager driver() {
		return driver;
	}

	/** Whether robbers have just beaten the one on it. True only once. */
	public boolean fell() {
		if (!fell && driver.isPermanentlyInvulnerable()) {
			fell = true;
			cart.clearContent();
			return true;
		}
		return false;
	}

	/** Robbers come out of the bushes. */
	public boolean ambush(ServerLevel level) {
		if (Caravan.ambush(level, cart, driver) == 0) {
			return false;
		}
		alarm = level.getGameTime();
		return true;
	}

	/** Whether there is a fight around it now. */
	public boolean isAlarmed(ServerLevel level) {
		return level.getGameTime() - alarm < 60;
	}

	/** @return false when it is gone, or no longer needed */
	public boolean tick(ServerLevel level) {
		if (cart.isRemoved() || driver.isRemoved() || driver.getVehicle() != cart) {
			return false;
		}
		if ((cart.tickCount + cart.getId()) % EVERY != 0) {
			return true;
		}
		unseen = level.players().stream().anyMatch(p -> p.distanceToSqr(cart) < FAR * FAR) ? 0 : unseen + EVERY;
		if (unseen > 200) {
			return false;
		}
		if (!fell && level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, cart.getBoundingBox().inflate(24), m -> m.isAlive() && m.getTarget() == driver).size() > 0) {
			alarm = level.getGameTime();
		}
		if (isAlarmed(level) && !fell && fight < 20 * 90) {
			fight += EVERY;
			cart.halt();
			return true;
		}
		int end = trip.length() - 1;
		while (index < end && Math.hypot(trip.x()[index] - cart.getX(), trip.z()[index] - cart.getZ()) < 6.5) {
			index++;
		}
		if (index > reached) {
			reached = index;
			stuck = trouble = 0;
		} else if (index < end && (stuck += EVERY) % 60 == 0) {
			if (stuck % 180 != 0) {
				cart.backUp(30);
			} else if (++trouble > 3) {
				return false;
			} else if (level.getNearestPlayer(cart, 12) == null) {
				int to = Math.min(end, index + 3);
				double y = trip.onLand(to) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(trip.x()[to]), Mth.floor(trip.z()[to])) : trip.y()[to] + 1.1;
				cart.teleportTo(level, trip.x()[to], y, trip.z()[to], Set.of(), Caravans.yaw(trip, to, Math.min(end, to + 6)), 0, false);
			}
			return true;
		}
		double x = trip.x()[index], z = trip.z()[index], top = cart.topSpeed();
		boolean turning = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(cart.getX() - x, z - cart.getZ())) - cart.getYRot())) > 50;
		cart.driveTo(new Vec3(x, cart.getY(), z), top <= 0 ? 0 : Math.min(1, PACE * (turning ? 0.1 : 1) / top));
		return true;
	}

	/** Goes, and nothing stays behind. Whoever rode along gets off. */
	public void vanish() {
		if (cart.level() instanceof ServerLevel level && !cart.isRemoved()) {
			level.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 1, cart.getZ(), 16, 1.2, 0.5, 1.2, 0.02);
		}
		cart.guests().forEach(Entity::stopRiding);
		cart.clearContent();
		cart.animals().forEach(Entity::discard);
		driver.discard();
		cart.discard();
	}
}
