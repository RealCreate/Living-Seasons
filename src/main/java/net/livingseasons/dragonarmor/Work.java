package net.livingseasons.dragonarmor;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** The kinds of work at a dragon forge. */
public enum Work {
	SCALES, WINGS, SHARDS, SPLIT;

	/** The level this work would bring a piece of armor to, or 0 if there is nothing to do on it. */
	public int next(ItemStack stack) {
		EquipmentSlot slot = DragonGear.slot(stack);
		DragonGear gear = DragonGear.of(stack);
		if (slot == null) {
			return 0;
		}
		return switch (this) {
			case SCALES -> gear.scales() < DragonGear.MAX ? gear.scales() + 1 : 0;
			case WINGS -> slot == EquipmentSlot.CHEST && !gear.wings() ? 1 : 0;
			case SHARDS -> slot == EquipmentSlot.CHEST && gear.shards() < DragonGear.MAX ? gear.shards() + 1 : 0;
			case SPLIT -> 0;
		};
	}

	/** Whether what this work builds on is there: wings grow only from dragon armor, and shards go only on wings. */
	public boolean ready(ItemStack stack) {
		DragonGear gear = DragonGear.of(stack);
		return switch (this) {
			case SCALES, SPLIT -> true;
			case WINGS -> gear.scales() > 0;
			case SHARDS -> gear.wings();
		};
	}
}
