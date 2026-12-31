package net.livingseasons.client.ships;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.ships.Ship;
import net.livingseasons.ships.ShipPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Clicks on a ship count from bow to stern. The game itself knows only a box around its middle. And the key for the cannons. */
public final class ShipTouch {
	private ShipTouch() {
	}

	private static @Nullable Ship find(Minecraft game) {
		LocalPlayer me = game.player;
		if (me == null || game.level == null || me.isSpectator() || me.isPassenger() || game.hitResult instanceof EntityHitResult) {
			return null;
		}
		Vec3 eye = me.getEyePosition(), way = me.getViewVector(1);
		HitResult hit = game.hitResult;
		double best = hit != null && hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(eye) : Double.MAX_VALUE;
		Ship found = null;
		for (Ship ship : game.level.getEntitiesOfClass(Ship.class, me.getBoundingBox().inflate(12))) {
			Vec3 at = ship.touched(eye, way, me.entityInteractionRange() + 1);
			if (at != null && at.distanceTo(eye) < best) {
				best = at.distanceTo(eye);
				found = ship;
			}
		}
		return found;
	}

	/** A click that the game itself would have missed. True if it went to a ship. */
	public static boolean click(Minecraft game, boolean hit) {
		Ship ship = find(game);
		if (ship == null || !hit && game.player.getMainHandItem().getUseDuration(game.player) > 0) {
			return false;
		}
		ClientPlayNetworking.send(new ShipPayloads.Touch(ship.getId(), hit));
		game.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		return true;
	}

	/** Every press counts, also one that is over before the tick. Presses from before boarding are thrown away as they come. */
	static void tick(Minecraft game) {
		boolean pressed = false;
		while (game.options.keyJump.consumeClick()) {
			pressed = true;
		}
		if (pressed && game.player != null && game.gui.screen() == null && game.player.getVehicle() instanceof Ship ship && ship.tier().cannons() > 0) {
			ClientPlayNetworking.send(new ShipPayloads.Fire());
		}
	}
}
