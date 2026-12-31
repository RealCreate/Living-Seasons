package net.livingseasons.carts;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.ships.Ship;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/**
 * Animals, villagers, monsters and dragons that are carried: on the bed of a cart, or in a {@link Cage} that stands on the
 * ground, on a cart, or hangs under a flying dragon. Whoever is carried stays the same entity. They keep still, nothing
 * hurts them, and no one attacks them.
 */
public final class Cargo {
	/** Never carried, whatever their size: bosses and the like. */
	public static final TagKey<EntityType<?>> NEVER = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("never_carried"));
	/** Animals that only let themselves be loaded by someone they trust. */
	public static final TagKey<EntityType<?>> PROUD = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("carried_by_friends"));

	/** On an animal on the bed of a cart: how long it is. This also tells it from the ones that pull and from the driver. */
	public static final AttachmentType<Float> STOWED = AttachmentRegistry.<Float>create(LivingSeasons.id("stowed"), b -> b
		.persistent(com.mojang.serialization.Codec.FLOAT).syncWith(ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all()));

	/** Asked whether someone comes along with a player. TRUE and FALSE decide it, DEFAULT leaves it to the usual rules. */
	@FunctionalInterface
	public interface Willing {
		TriState comes(Player player, Mob mob);
	}

	public static final Event<Willing> WILLING = EventFactory.createArrayBacked(Willing.class, all -> (player, mob) -> {
		for (Willing one : all) {
			TriState answer = one.comes(player, mob);
			if (answer != TriState.DEFAULT) {
				return answer;
			}
		}
		return TriState.DEFAULT;
	});

	private Cargo() {
	}

	static void init() {
		Beast.init();
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !isCarried(entity) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
	}

	/** Whether this one is on the bed of a cart, on a ship or in a cage. */
	public static boolean isCarried(Entity entity) {
		Entity on = entity.getVehicle();
		return on instanceof Cage || (on instanceof Cart || on instanceof Ship) && isStowed(entity);
	}

	public static boolean isStowed(Entity entity) {
		return entity instanceof Cage || entity.hasAttached(STOWED);
	}

	/** The cart, the flying animal or the lone cage that it is on, or null. */
	public static @Nullable Entity carrier(Entity entity) {
		return isCarried(entity) ? entity.getRootVehicle() : null;
	}

	/** The player who drives or flies it right now, or null. */
	public static @Nullable Player handler(Entity entity) {
		Entity carrier = carrier(entity);
		return carrier != null && carrier.getControllingPassenger() instanceof Player player ? player : null;
	}

	/** Puts it on firm ground next to whatever carries it, out of its cage too. */
	public static void setDown(Entity entity) {
		if (entity.getVehicle() instanceof Cage cage && cage.isPassenger()) {
			cage.stopRiding();
		}
		if (isCarried(entity)) {
			entity.stopRiding();
		}
	}

	/** How heavy someone is, roughly: the space they fill, in blocks. */
	public static double weight(Entity entity) {
		if (entity instanceof Cage cage) {
			Mob inside = cage.occupant();
			return Cage.WEIGHT + (inside == null ? 0 : weight(inside));
		}
		return entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight();
	}

	/** How heavy a cage this animal can carry in flight. */
	public static double lifts(Entity entity) {
		return Beast.of(entity).lifts() * weight(entity);
	}

	/** From chest to rump, in blocks. */
	public static float length(Entity entity) {
		return entity instanceof Cage cage ? cage.depth() : Beast.of(entity).length() * entity.getBbWidth();
	}

	/** Why this one does not come along with the player, as the end of a message, or null if it does. */
	public static @Nullable String refusal(Player player, Mob mob) {
		if (mob.is(NEVER) || !mob.isAlive()) {
			return "never";
		}
		if (mob.isVehicle()) {
			return "ridden";
		}
		TriState answer = WILLING.invoker().comes(player, mob);
		if (answer != TriState.DEFAULT) {
			return answer == TriState.TRUE ? null : "trust";
		}
		if (mob instanceof OwnableEntity pet && pet.getOwnerReference() != null) {
			return pet.getOwnerReference().getUUID().equals(player.getUUID()) ? null : "not_yours";
		}
		if (mob instanceof Dragon || mob.is(PROUD) && !(mob instanceof TamableAnimal pet && pet.isTame())) {
			return "trust";
		}
		if (mob instanceof Enemy && !player.isCreative() && mob.getHealth() > mob.getMaxHealth() / 2) {
			return "too_strong";
		}
		return null;
	}

	/** What everyone does who gets on: stops, lets go of the lead, and sits if they know how. */
	public static void settle(LivingEntity entity) {
		if (entity instanceof Mob mob) {
			mob.ejectPassengers();
			mob.setTarget(null);
			mob.getNavigation().stop();
			mob.setPersistenceRequired();
		}
		if (entity instanceof TamableAnimal pet && pet.isTame()) {
			pet.setOrderedToSit(true);
			pet.setInSittingPose(true);
		}
		if (entity instanceof Dragon dragon) {
			dragon.setFlying(false);
		}
		entity.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
	}

	/** And when they get off again. */
	public static void wake(Entity entity) {
		if (entity instanceof TamableAnimal pet && pet.isTame()) {
			pet.setOrderedToSit(false);
			pet.setInSittingPose(false);
		}
		entity.resetFallDistance();
	}
}
