package net.livingseasons.dragonarmor;

import net.livingseasons.dragon.DragonKind;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The kinds of work at a dragon forge. */
public enum Work {
	/** Scales of the Ender Dragon onto armor. */
	SCALES,
	WINGS,
	/** Shards onto the wings. */
	SHARDS,
	/** A scale into shards. */
	SPLIT,
	/** A scale of one of the seven kinds onto armor. */
	ELEMENT,
	/** Scales of the elder dragon onto armor, a tool or a weapon. */
	ELDER,
	/** Shards of a kind into dust. */
	GRIND,
	/** Dust of a kind into a tool or a weapon. */
	INFUSE,
	/** Takes the dust of a kind off a tool again. */
	SCRAPE,
	/** One step more on netherite armor, see {@link Tempering}. */
	TEMPER;

	/** Whether this makes one material into another, and needs no gear. */
	public boolean isMill() {
		return this == SPLIT || this == GRIND;
	}

	/** Whether it is done with one of the seven kinds. A scale can be split either way. */
	public boolean needsKind() {
		return this == ELEMENT || this == GRIND || this == INFUSE || this == SCRAPE;
	}

	/** The level this work would bring a piece of gear to, or 0 if there is nothing to do on it. */
	public int next(ItemStack stack, @Nullable DragonKind kind) {
		if (isMill() || needsKind() && kind == null) {
			return 0;
		}
		DragonEssence essence = DragonEssence.of(stack);
		if (this == INFUSE || this == SCRAPE) {
			int level = DragonTools.fits(stack) ? essence.level(kind) : 0;
			return this == SCRAPE ? essence.elder() ? 0 : level : DragonTools.fits(stack) && level < DragonEssence.MAX ? level + 1 : 0;
		}
		EquipmentSlot slot = DragonGear.slot(stack);
		DragonGear gear = DragonGear.of(stack);
		if (slot == null) {
			return this == ELDER && DragonTools.fits(stack) && !essence.elder() ? 1 : 0;
		}
		return switch (this) {
			case SCALES -> gear.scales() < DragonGear.MAX ? gear.scales() + 1 : 0;
			case WINGS -> slot == EquipmentSlot.CHEST && !gear.wings() ? 1 : 0;
			case SHARDS -> slot == EquipmentSlot.CHEST && gear.shards() < DragonGear.MAX ? gear.shards() + 1 : 0;
			// Counted over all kinds: each one on the same piece is harder than the one before.
			case ELEMENT -> essence.has(kind) ? 0 : essence.size() + 1;
			case ELDER -> essence.elder() ? 0 : 1;
			case TEMPER -> Tempering.next(stack);
			default -> 0;
		};
	}

	/**
	 * Whether what this work builds on is there. Armor climbs step by step: scales of the Ender Dragon up to III, then those
	 * of the seven kinds, then those of the elder dragon. A tool needs all seven kinds of dust at III for them. Wings grow only from dragon armor, and shards go only on wings.
	 */
	public boolean ready(ItemStack stack, @Nullable DragonKind kind) {
		DragonGear gear = DragonGear.of(stack);
		DragonEssence essence = DragonEssence.of(stack);
		return switch (this) {
			case SCALES, SPLIT, GRIND, SCRAPE, INFUSE, TEMPER -> true;
			case WINGS -> gear.scales() > 0;
			case SHARDS -> gear.wings();
			case ELEMENT -> gear.scales() >= DragonGear.MAX;
			case ELDER -> DragonGear.slot(stack) == null ? essence.mastered() : gear.scales() >= DragonGear.MAX && essence.whole();
		};
	}
}
