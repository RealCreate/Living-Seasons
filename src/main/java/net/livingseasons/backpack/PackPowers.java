package net.livingseasons.backpack;

import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What a backpack does for its wearer. Every one lets a little less harm through and makes walking faster, and every level
 * adds something: a firm stand, a magnet that also catches what no longer fits into the inventory, less harm from fire, a
 * step up whole blocks and soft falls. The scales of the seven kinds: ember warms and frost cools, bloom feeds you with what is in it,
 * sun mends the gear in it, soul stays with you when you die, tide holds air, and void makes the magnet reach further.
 */
public final class PackPowers {
	private static final double PULL = 3, FAR_PULL = 7;
	private static final int MEND_EVERY = 200, MEND = 5;
	private static final int HUNGRY = 14;
	private static final Identifier WALK = LivingSeasons.id("backpack");

	private PackPowers() {
	}

	/** How much of a hit gets through. */
	public static float soften(LivingEntity target, DamageSource source, float damage) {
		if (damage <= 0 || !(target instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return damage;
		}
		PackTier tier = Backpacks.tier(Backpacks.worn(player));
		if (tier == null) {
			return damage;
		}
		boolean behind = isBehind(player, source.getSourcePosition());
		if (behind) {
			Deeds.add(player, "backpack_shield", 1);
		}
		if (tier.fireproof() && source.is(DamageTypeTags.IS_FIRE)) {
			damage *= 0.5f;
		}
		return damage * (1 - tier.guard * (behind ? 2 : 1));
	}

	private static boolean isBehind(ServerPlayer player, Vec3 from) {
		if (from == null) {
			return false;
		}
		Vec3 way = from.subtract(player.position()).multiply(1, 0, 1);
		return way.lengthSqr() > 0.01 && way.normalize().dot(Vec3.directionFromRotation(0, player.getYRot())) < -0.3;
	}

	/** How the weather feels with scales of ember or frost on the back. */
	public static float feels(ServerPlayer player, float feel) {
		return Backpacks.works(player, feel < 0 ? DragonKind.EMBER : DragonKind.FROST) ? feel * 0.5f : feel;
	}

	static void tick(ServerPlayer player) {
		ItemStack pack = Backpacks.worn(player);
		PackTier tier = Backpacks.tier(pack);
		if (player.tickCount % 10 == 0) {
			walk(player, tier);
		}
		// While it is open, the page holds what is in it, and nobody else may change that.
		if (tier == null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		PackScales scales = pack.getOrDefault(Backpacks.SCALES, PackScales.NONE);
		if (scales.works(DragonKind.TIDE) && player.isUnderWater() && player.getAirSupply() < player.getMaxAirSupply() && player.tickCount % 4 != 0) {
			player.setAirSupply(player.getAirSupply() + 1);
		}
		int now = player.tickCount + player.getId();
		if (tier.catches() && now % 2 == 0 && !player.isCrouching()) {
			pull(player, scales.works(DragonKind.VOID) ? FAR_PULL : PULL);
		}
		if (player.containerMenu instanceof PackMenu) {
			return;
		}
		if (tier.catches() && now % 5 == 0) {
			gather(player, pack);
		}
		if (scales.works(DragonKind.BLOOM) && now % 40 == 0 && player.getFoodData().getFoodLevel() <= HUNGRY) {
			feed(player, pack);
		}
		if (scales.works(DragonKind.SUN) && now % MEND_EVERY == 0) {
			mend(pack);
		}
	}

	/** How they walk, stand and fall with it, or without one. */
	private static void walk(ServerPlayer player, @Nullable PackTier tier) {
		set(player, Attributes.MOVEMENT_SPEED, tier == null ? 0 : tier.speed(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		set(player, Attributes.KNOCKBACK_RESISTANCE, tier != null && tier.steady() ? 0.3 : 0, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.STEP_HEIGHT, tier != null && tier.scaled() ? 0.45 : 0, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.FALL_DAMAGE_MULTIPLIER, tier != null && tier.soft() ? -0.5 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void set(ServerPlayer player, Holder<Attribute> what, double amount, AttributeModifier.Operation how) {
		AttributeInstance now = player.getAttribute(what);
		if (now == null) {
			return;
		}
		AttributeModifier there = now.getModifier(WALK);
		if (amount == 0 ? there != null : there == null || there.amount() != amount) {
			if (amount == 0) {
				now.removeModifier(WALK);
			} else {
				now.addOrUpdateTransientModifier(new AttributeModifier(WALK, amount, how));
			}
		}
	}

	private static List<ItemEntity> lying(ServerPlayer player, double reach) {
		return player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(reach), i -> i.isAlive() && !i.hasPickUpDelay() && !i.getItem().isEmpty());
	}

	private static boolean hasRoom(ServerPlayer player, ItemStack stack) {
		return player.getInventory().getFreeSlot() >= 0 || player.getInventory().getSlotWithRemainingSpace(stack) >= 0;
	}

	private static void pull(ServerPlayer player, double reach) {
		for (ItemEntity item : lying(player, reach)) {
			Vec3 way = player.position().add(0, 0.4, 0).subtract(item.position());
			if (way.lengthSqr() < reach * reach && (hasRoom(player, item.getItem()) || Backpacks.takes(player, item.getItem()))) {
				item.setDeltaMovement(item.getDeltaMovement().scale(0.6).add(way.normalize().scale(0.16)));
				item.needsSync = true;
			}
		}
	}

	/** Picks up what the inventory has no room for. */
	private static void gather(ServerPlayer player, ItemStack pack) {
		if (player.getInventory().getFreeSlot() >= 0) {
			return;
		}
		for (ItemEntity item : lying(player, 1)) {
			ItemStack stack = item.getItem();
			if (hasRoom(player, stack)) {
				continue;
			}
			int before = stack.getCount();
			ItemStack left = Backpacks.insert(pack, stack.copy());
			int taken = before - left.getCount();
			if (taken > 0) {
				player.take(item, taken);
				Deeds.add(player, "backpack_caught", taken);
				if (left.isEmpty()) {
					item.discard();
				} else {
					item.setItem(left);
				}
			}
		}
	}

	/** Only plain food: nothing that does more than fill you, and nothing for special moments. */
	private static boolean isPlainFood(ItemStack stack) {
		FoodProperties food = stack.get(DataComponents.FOOD);
		Consumable how = stack.get(DataComponents.CONSUMABLE);
		return food != null && how != null && !food.canAlwaysEat() && how.onConsumeEffects().isEmpty() && !stack.has(DataComponents.SUSPICIOUS_STEW_EFFECTS);
	}

	private static void feed(ServerPlayer player, ItemStack pack) {
		Backpacks.change(pack, items -> {
			for (int i = 0; i < items.size(); i++) {
				if (isPlainFood(items.get(i))) {
					// One at a time, so that an empty bowl has a place to go.
					ItemStack bite = items.get(i).split(1);
					ItemStack rest = bite.finishUsingItem(player.level(), player);
					if (!rest.isEmpty() && !Backpacks.insert(items, rest).isEmpty()) {
						player.drop(rest, false, net.minecraft.util.Prediction.SERVER_ONLY);
					}
					player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.4f, 1f);
					Deeds.add(player, "backpack_fed", 1);
					return;
				}
			}
		});
	}

	private static void mend(ItemStack pack) {
		Backpacks.change(pack, items -> {
			for (ItemStack stack : items) {
				if (stack.isDamaged()) {
					stack.setDamageValue(Math.max(0, stack.getDamageValue() - MEND));
				}
			}
		});
	}
}
