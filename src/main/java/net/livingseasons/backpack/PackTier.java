package net.livingseasons.backpack;

import net.livingseasons.carts.CartTier.Cost;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/** The six levels of a backpack. The first is crafted, the next three take metals and gems, and the last two dragon scales. */
public enum PackTier {
	TRAVELER(0.02f, 0xA8432F, List.of()),
	IRONBOUND(0.04f, 0x4F6E8C, List.of(of(Items.IRON_BLOCK, 2), of(Items.LEATHER, 8), of(Items.CHEST, 1))),
	ROYAL(0.06f, 0x7A1FA0, List.of(of(Items.GOLD_BLOCK, 2), of(Items.DIAMOND, 6), of(Items.LEATHER, 12))),
	BLACKFORGED(0.09f, 0x8C2A1C, List.of(of(Items.NETHERITE_INGOT, 2), of(Items.BLAZE_ROD, 8), of(Items.LEATHER, 16))),
	DRAGONSCALE(0.12f, 0x4B2A8C, List.of()),
	ELDER(0.16f, 0x2A2438, List.of());

	/** Two rows of slots more for every level. */
	private static final int ROWS = 18;

	public final String id = name().toLowerCase(Locale.ROOT);
	public final int slots = (ordinal() + 1) * ROWS;
	/** How much less harm it lets through, whatever it is from. Twice as much for what comes from behind. */
	public final float guard;
	/** The color of its cloth before anyone dyes it. */
	public final int cloth;
	/** What it takes to get here from the level before, for the levels that need no dragon. */
	public final List<Cost> costs;

	PackTier(float guard, int cloth, List<Cost> costs) {
		this.guard = guard;
		this.cloth = cloth;
		this.costs = costs;
	}

	private static Cost of(Item item, int n) {
		return new Cost(null, item, n);
	}

	public int level() {
		return ordinal() + 1;
	}

	public @Nullable PackTier next() {
		return this == ELDER ? null : values()[ordinal() + 1];
	}

	public static PackTier of(int ordinal) {
		return values()[Math.clamp(ordinal, 0, values().length - 1)];
	}

	/** How much faster its wearer walks. */
	public float speed() {
		return 0.03f + 0.02f * ordinal();
	}

	/** From here on, hits push its wearer back less. */
	public boolean steady() {
		return ordinal() >= IRONBOUND.ordinal();
	}

	/** From here on, it draws in what lies around, and what no longer fits into the inventory goes into the backpack. */
	public boolean catches() {
		return ordinal() >= ROYAL.ordinal();
	}

	/** From here on, lava and fire do not harm it, and its wearer only half as much. */
	public boolean fireproof() {
		return ordinal() >= BLACKFORGED.ordinal();
	}

	/** Whether it is made of dragon scales, and can take those of the seven kinds. Its wearer walks up whole blocks. */
	public boolean scaled() {
		return ordinal() >= DRAGONSCALE.ordinal();
	}

	/** The best of them also halves falls. */
	public boolean soft() {
		return this == ELDER;
	}

	public Component title() {
		return Component.translatable("item.livingseasons." + id + "_backpack");
	}
}
