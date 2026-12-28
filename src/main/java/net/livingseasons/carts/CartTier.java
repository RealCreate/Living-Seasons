package net.livingseasons.carts;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * The six levels of a cart. Sizes are in blocks. With its load, its wheels and its roof no cart is wider than 2.4 or
 * higher than 3.3 blocks, because that is what the roads, bridges and mines between villages leave free.
 */
public enum CartTier {
	HANDCART(3, 1, 1, 0, 0, 1f, 1.5f, 1.0f, 0.70f, 1.4f, 1.4f, List.of()),
	FARM_CART(6, 1, 2, 0, 0, 1f, 2.1f, 1.2f, 0.80f, 1.7f, 1.7f, List.of(planks(32), of(Items.IRON_INGOT, 8), of(Items.LEATHER, 4), of(Items.CHEST, 1))),
	WAGON(9, 2, 2, 0, 2, 1.05f, 2.8f, 1.3f, 0.85f, 2.0f, 1.9f, List.of(planks(48), of(Items.IRON_INGOT, 24), of(Items.LEATHER, 8), of(Items.CHEST, 1))),
	MERCHANT_WAGON(12, 2, 2, 1, 2, 1.1f, 3.0f, 1.4f, 0.90f, 2.0f, 1.9f, List.of(planks(64), of(Items.IRON_BLOCK, 4), of(Items.GOLD_INGOT, 12), of(Items.LEATHER, 16), of(Items.CHEST, 2))),
	GRAND_WAGON(18, 2, 2, 2, 2, 1.15f, 3.2f, 1.45f, 0.95f, 2.0f, 1.9f, List.of(planks(96), of(Items.IRON_BLOCK, 8), of(Items.GOLD_BLOCK, 4), of(Items.DIAMOND, 6), of(Items.CHEST, 2))),
	/** Long and open, for large animals and small dragons, with three pairs of animals in front. */
	DRAGON_WAGON(24, 6, 2, 2, 4, 1.15f, 5.2f, 1.8f, 0.92f, 2.1f, 1.9f, List.of(planks(128), of(Items.IRON_BLOCK, 12), of(Items.GOLD_BLOCK, 4), of(Items.SHIELD, 4), of(Items.LEATHER, 32)));

	/** Something that the step up to a level takes: any item of a tag, or this item. */
	public record Cost(@Nullable TagKey<Item> tag, Item item, int count) {
		public boolean matches(ItemStack stack) {
			// Nothing renamed or otherwise special is taken.
			return (tag != null ? stack.is(tag) : stack.is(item)) && stack.getComponentsPatch().isEmpty();
		}

		public int owned(Player player) {
			int n = 0;
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				ItemStack stack = player.getInventory().getItem(i);
				n += matches(stack) ? stack.getCount() : 0;
			}
			return n;
		}

		public void take(Player player) {
			int left = count;
			for (int i = 0; i < player.getInventory().getContainerSize() && left > 0; i++) {
				ItemStack stack = player.getInventory().getItem(i);
				if (matches(stack)) {
					int n = Math.min(left, stack.getCount());
					stack.shrink(n);
					left -= n;
				}
			}
			player.getInventory().setChanged();
		}
	}

	/** The most slots any level has. A cart always has room for this many in its save, so that nothing can get lost. */
	public static final int MOST_SLOTS = 24 * 9;

	public final int slots;
	/** How many animals fit in front, in pairs. */
	public final int animals;
	/** How many can sit on it, the driver included. */
	public final int seats;
	/** Seats at the back, that look at the road behind. */
	public final int tail;
	/** Places to sit between the load. Animals on the cart take them away. */
	public final int bed;
	public final float pace;
	public final float length;
	public final float width;
	/** Height of the floor above the ground. */
	public final float floor;
	public final float boxWidth;
	/** Lower than the roof, so that a lantern over a road only brushes the roof and never stops a cart. */
	public final float boxHeight;
	/** What it takes to get to this level from the one before. */
	public final List<Cost> costs;

	CartTier(int rows, int animals, int bench, int tail, int bed, float pace, float length, float width, float floor, float boxWidth, float boxHeight, List<Cost> costs) {
		this.slots = rows * 9;
		this.animals = animals;
		this.seats = bench + tail + bed;
		this.tail = tail;
		this.bed = bed;
		this.pace = pace;
		this.length = length;
		this.width = width;
		this.floor = floor;
		this.boxWidth = boxWidth;
		this.boxHeight = boxHeight;
		this.costs = costs;
	}

	private static Cost planks(int n) {
		return new Cost(ItemTags.PLANKS, Items.OAK_PLANKS, n);
	}

	private static Cost of(Item item, int n) {
		return new Cost(null, item, n);
	}

	/** The driver's bench. */
	public int benchSeats() {
		return seats - tail - bed;
	}

	public int level() {
		return ordinal() + 1;
	}

	public @Nullable CartTier next() {
		return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
	}

	public Component title() {
		return Component.translatable("livingseasons.cart.tier." + name().toLowerCase(Locale.ROOT));
	}

	/** How far in front of the middle of the cart the middle of its animals is. */
	public float reach() {
		return length / 2 + 1.35f;
	}

	/** How high someone on its bed may be. */
	public float head() {
		return this == DRAGON_WAGON ? 2.6f : 2.3f;
	}

	/** Height of the driver's bench. */
	public float bench() {
		return floor + 0.45f;
	}
}
