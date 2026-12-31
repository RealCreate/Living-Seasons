package net.livingseasons.together;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.livingseasons.carts.Cart;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.ships.Ship;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Who leaves the game takes along what they sit on if no other player sits there, and comes back on it. That is right
 * for one's own dragon. It is not for the dragon of a friend, for a caravan, or for a cart with everyone's things on it, so from those
 * a player gets off first.
 */
public final class Seats {
	private Seats() {
	}

	public static void init() {
		// When a server closes, it saves everyone before they leave.
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> List.copyOf(server.getPlayerList().getPlayers()).forEach(Seats::leave));
	}

	/** Called just before this player is saved for the last time. */
	public static void leave(ServerPlayer player) {
		if (!player.isPassenger()) {
			return;
		}
		Entity mount = player.getRootVehicle();
		MinecraftServer server = player.level().getServer();
		boolean stays = switch (mount) {
			// With a friend aboard the game would put its owner back into the empty air.
			case Dragon dragon -> dragon.getControllingPassenger() != player || dragon.getPassengers().stream().anyMatch(e -> e instanceof Player && e != player);
			case Cart cart -> cart.isGuided() || server.isDedicatedServer() || server.getPlayerCount() > 1;
			case Ship ship -> server.isDedicatedServer() || server.getPlayerCount() > 1;
			default -> false;
		};
		if (stays) {
			player.stopRiding();
		}
	}
}
