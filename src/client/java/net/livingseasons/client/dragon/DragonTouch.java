package net.livingseasons.client.dragon;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonSaddle;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.dragon.ElderDragon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Clicks on a dragon count wherever you see it: on its neck, its tail or a foot. The game knows only a box around its
 * middle, which is far under the belly of a large one. And a small card shows how your dragon is and what a click does.
 */
public final class DragonTouch {
	/** The dragon that you look at from close by, found anew every tick. */
	private static @Nullable Dragon aimed;
	private static float shown;

	private DragonTouch() {
	}

	/** The dragon that a click would touch. */
	public static @Nullable Dragon find(Minecraft game) {
		LocalPlayer me = game.player;
		if (me == null || game.level == null || me.isSpectator() || me.isPassenger()) {
			return null;
		}
		HitResult hit = game.hitResult;
		if (hit instanceof EntityHitResult entity) {
			return entity.getEntity() instanceof Dragon dragon ? dragon : null;
		}
		Vec3 eye = me.getEyePosition(), way = me.getViewVector(1);
		double block = hit != null && hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(eye) : Double.MAX_VALUE;
		Dragon found = null;
		double best = block;
		for (Dragon dragon : game.level.getEntitiesOfClass(Dragon.class, me.getBoundingBox().inflate(32), d -> d.isAlive() && d.isTame() && !d.isPassenger())) {
			Vec3 at = dragon.touched(eye, way, dragon.touchReach());
			if (at != null && at.distanceTo(eye) < best) {
				best = at.distanceTo(eye);
				found = dragon;
			}
		}
		return found;
	}

	/** Whether you look at the bags of your own dragon. */
	private static boolean bags(Minecraft game, @Nullable Dragon dragon) {
		LocalPlayer me = game.player;
		if (dragon == null || me == null || me.isShiftKeyDown() || !dragon.opensBags(me)) {
			return false;
		}
		Vec3 eye = me.getEyePosition(), way = me.getViewVector(1);
		Vec3 at = dragon.touchedBags(eye, way, dragon.touchReach());
		HitResult hit = game.hitResult;
		return at != null && (hit == null || hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceTo(eye) > at.distanceTo(eye));
	}

	/** A click of the use key. True if it went to a dragon that the game itself would have missed. */
	public static boolean click(Minecraft game) {
		if (game.player == null || game.player.isHandsBusy()) {
			return false;
		}
		Dragon dragon = find(game);
		if (dragon == null) {
			return false;
		}
		ItemStack held = game.player.getMainHandItem();
		boolean bags = bags(game, dragon) && !dragon.isFood(held) && !held.is(Items.BRUSH) && !held.is(Items.SHEARS) && !held.is(Items.SADDLE) && DragonSaddle.look(held) == null;
		if (!bags && game.hitResult instanceof EntityHitResult) {
			return false;
		}
		if (held.getUseDuration(game.player) > 0 && !dragon.isFood(held) && !held.is(Items.BRUSH)) {
			return false; // a bow, a shield, a meal of your own
		}
		ClientPlayNetworking.send(new Dragons.Touch(dragon.getId(), bags));
		game.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		return true;
	}

	static void tick(Minecraft game) {
		Dragon now = find(game);
		if (now != null && now.isOwnedBy(game.player)) {
			aimed = now;
			shown = Math.min(1, shown + 0.2f);
		} else {
			shown = Math.max(0, shown - 0.1f);
			if (shown == 0) {
				aimed = null;
			}
		}
	}

	/** Its name and health, and under it what the use key does. */
	static void draw(GuiGraphicsExtractor g) {
		Minecraft game = Minecraft.getInstance();
		Dragon dragon = aimed;
		if (dragon == null || shown <= 0.1f || game.player == null) {
			return;
		}
		Font font = game.font;
		int alpha = Math.round(255 * shown);
		List<Component> lines = new ArrayList<>();
		Component use = game.options.keyUse.getTranslatedKeyMessage(), sneak = game.options.keyShift.getTranslatedKeyMessage();
		if (dragon.isGrown() && dragon.isSaddled()) {
			lines.add(Component.translatable(bags(game, dragon) ? "livingseasons.dragon_saddle.card" : "livingseasons.dragon.card.ride", use));
		}
		lines.add(Component.translatable(dragon.isOrderedToSit() ? "livingseasons.dragon.card.come" : "livingseasons.dragon.card.stay", sneak, use));
		if (dragon.getHealth() < dragon.getMaxHealth()) {
			lines.add(Component.translatable(dragon instanceof net.livingseasons.dragon.Drake drake ? "livingseasons.dragon.card.food." + drake.species().id : "livingseasons.dragon.card.food"));
		}
		Component name = dragon.getDisplayName();
		String health = Mth.ceil(dragon.getHealth()) + " / " + Mth.ceil(dragon.getMaxHealth());
		int wide = Math.max(110, font.width(name) + font.width(health) + 14);
		for (Component line : lines) {
			wide = Math.max(wide, font.width(line));
		}
		int x = g.guiWidth() / 2 + 14, y = g.guiHeight() / 2 + 10, high = 20 + 10 * lines.size();
		g.fill(x - 4, y - 4, x + wide + 4, y + high, ARGB.color(alpha * 170 / 255, 0x14100c));
		g.fill(x - 4, y - 4, x + wide + 4, y - 3, ARGB.color(alpha, 0xb98a3c));
		g.text(font, name, x, y, ARGB.color(alpha, 0xf4e3bd), false);
		g.text(font, health, x + wide - font.width(health), y, ARGB.color(alpha, 0xd8c8a4), false);
		float part = Math.clamp(dragon.getHealth() / dragon.getMaxHealth(), 0, 1);
		g.fill(x, y + 11, x + wide, y + 14, ARGB.color(alpha, 0x3a2a20));
		g.fill(x, y + 11, x + Math.round(wide * part), y + 14, ARGB.color(alpha, part > 0.5f ? 0x6fbf4a : part > 0.25f ? 0xe0a030 : 0xd03a2a));
		for (int i = 0; i < lines.size(); i++) {
			g.text(font, lines.get(i), x, y + 18 + 10 * i, ARGB.color(alpha, 0xc9b88f), false);
		}
	}

	/** How much the camera shakes now, from the breath of an elder dragon. */
	public static float shake(Minecraft game) {
		float most = 0;
		if (game.level != null && game.player != null) {
			for (ElderDragon elder : game.level.getEntitiesOfClass(ElderDragon.class, game.player.getBoundingBox().inflate(90))) {
				most = Math.max(most, elder.shake(game.player.position()));
			}
		}
		return most;
	}
}
