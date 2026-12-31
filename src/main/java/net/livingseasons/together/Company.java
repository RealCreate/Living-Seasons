package net.livingseasons.together;

import net.livingseasons.carts.Cart;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.ships.Ship;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What friends do together, for the chapter Side by Side. */
public final class Company {
	private static final String WITH = "with_friends";
	/** Two elder dragons this close fly together. */
	private static final double WING_TO_WING = 96;

	/** Where someone's cart was a second ago. The cart itself doesn't know its speed here while a player drives it. */
	private static final Map<ServerPlayer, Vec3> CARTS = new WeakHashMap<>();

	private static final Map<ServerPlayer, Vec3> SHIPS = new WeakHashMap<>();

	private Company() {
	}

	/** Once a second, for every player. */
	public static void look(ServerPlayer player) {
		if (player.getVehicle() instanceof Dragon dragon && dragon.isFlying()) {
			if (players(dragon.getPassengers()) > 1) {
				Deeds.event(player, "together", dragon.getControllingPassenger() == player ? "pilot" : "guest", 1);
				Deeds.add(player, "together_aloft", 1);
			}
			if (dragon instanceof ElderDragon && dragon.getControllingPassenger() == player && !player.level().getEntitiesOfClass(ElderDragon.class,
				dragon.getBoundingBox().inflate(WING_TO_WING), d -> d != dragon && d.isFlying() && d.getControllingPassenger() instanceof Player).isEmpty()) {
				Deeds.event(player, "together", "elders", 1);
			}
		}
		ship(player);
		if (!(player.getVehicle() instanceof Cart cart)) {
			CARTS.remove(player);
		} else {
			Vec3 before = CARTS.put(player, cart.position());
			int crew = players(cart.getPassengers());
			if (crew > 1 && before != null && before.distanceToSqr(cart.position()) > 1) {
				Deeds.max(player, "max/cart_crew", crew);
				Deeds.add(player, "together_cart", 1);
			}
		}
	}

	private static void ship(ServerPlayer player) {
		if (!(player.getVehicle() instanceof Ship ship)) {
			SHIPS.remove(player);
			return;
		}
		Vec3 before = SHIPS.put(player, ship.position());
		int crew = players(ship.getPassengers());
		if (crew > 1 && before != null && before.distanceToSqr(ship.position()) > 1) {
			Deeds.max(player, "max/ship_crew", crew);
			Deeds.add(player, "together_ship", 1);
		}
	}

	private static int players(List<Entity> aboard) {
		return (int) aboard.stream().filter(e -> e instanceof Player).count();
	}

	/** Writes down that so many beat it, for what each of them is owed. */
	public static CompoundTag won(CompoundTag about, int winners) {
		about.putBoolean(WITH, winners > 1);
		return about;
	}

	/** Pays that out: what they beat side by side. */
	public static void paid(ServerPlayer player, CompoundTag about, String what) {
		if (about.getBooleanOr(WITH, false)) {
			Deeds.event(player, "together", what, 1);
		}
	}
}
