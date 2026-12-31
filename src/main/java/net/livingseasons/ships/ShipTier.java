package net.livingseasons.ships;

import net.livingseasons.carts.CartTier.Cost;
import net.livingseasons.dragonarmor.DragonArmor;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * The six levels of a ship. Sizes are in blocks. x is to the left, y up from the keel and z ahead, all from the middle.
 * Rivers in caves are at least 16 wide, so that even the longest ship can turn around there.
 */
public enum ShipTier {
	ROWBOAT(3, 1, 1.0f, 3.2f, 1.5f, 0.28f, 0.36f, 0.42f, 4.2f, new Hold(0.35f, 1.25f, 0.95f, 1.3f), List.of(),
		List.of(at(0, -0.25), at(0, -1.0)), List.of()),
	FISHING_BOAT(6, 1, 1.15f, 5.0f, 2.0f, 0.34f, 0.44f, 0.5f, 3.6f, new Hold(0.2f, 1.75f, 1.5f, 2.2f), List.of(new Mast(-0.05f, 5.2f, 3.3f)),
		List.of(at(0, -1.75), at(0.45, -0.95), at(-0.45, -0.95)), List.of(planks(48), wool(8), of(Items.IRON_INGOT, 8), of(Items.LEAD, 2))),
	RIVER_BARGE(12, 3, 1.3f, 7.6f, 2.9f, 0.36f, 0.46f, 0.55f, 3.0f, new Hold(-1.4f, 2.7f, 2.3f, 2.4f), List.of(new Mast(-1.6f, 6.7f, 4.7f)),
		List.of(at(0, -3.0), at(0.85, -2.2), at(-0.85, -2.2), at(0, -2.2)), List.of(planks(96), wool(12), of(Items.IRON_INGOT, 24), of(Items.CHEST, 2))),
	TRADING_SHIP(15, 4, 1.5f, 9.4f, 3.3f, 0.5f, 0.62f, 0.85f, 2.6f, new Hold(-1.9f, 2.3f, 2.5f, 2.4f), List.of(new Mast(2.45f, 7.6f, 5.0f)),
		List.of(at(0, -3.9), at(0.9, -3.0), at(-0.9, -3.0), at(0, -3.0), at(0.5, 3.2), at(-0.5, 3.2)),
		List.of(planks(128), wool(24), of(Items.IRON_BLOCK, 6), of(Items.GOLD_INGOT, 16), of(Items.CHEST, 3))),
	LONGSHIP(18, 4, 1.75f, 11.6f, 3.0f, 0.5f, 0.62f, 0.7f, 2.4f, new Hold(-2.0f, 2.2f, 2.3f, 2.4f), List.of(new Mast(2.4f, 8.4f, 5.8f)),
		List.of(at(0, -4.6), at(0.75, -3.8), at(-0.75, -3.8), at(0.75, -2.9), at(-0.75, -2.9), at(0.55, 3.35), at(-0.55, 3.35), at(0, 4.25)),
		List.of(planks(160), wool(32), of(Items.IRON_BLOCK, 12), of(Items.GOLD_BLOCK, 6), of(Items.DIAMOND, 8))),
	/** With a deck wide and long enough for a small dragon. */
	DRAGON_SHIP(24, 6, 2.0f, 13.6f, 3.7f, 0.55f, 0.68f, 0.85f, 2.2f, new Hold(-2.7f, 2.7f, 3.0f, 2.9f), List.of(new Mast(2.95f, 9.8f, 6.6f), new Mast(-3.0f, 7.6f, 4.4f)),
		List.of(at(0, -5.5), at(0.95, -4.6), at(-0.95, -4.6), at(0.95, -3.7), at(-0.95, -3.7), at(0.9, 3.75), at(-0.9, 3.75), at(0.6, 4.6), at(-0.6, 4.6), at(0, 5.3)),
		List.of(planks(256), wool(48), of(Items.IRON_BLOCK, 20), of(Items.DIAMOND_BLOCK, 3), of(DragonArmor.SCALE, 4)));

	/** Where the load and the animals are: from z to z, how wide, and how high someone there may be. */
	public record Hold(float from, float to, float width, float head) {
		public float length() {
			return to - from;
		}
	}

	/** A mast: where it stands, how high it reaches above the keel, and how wide its sail is. */
	public record Mast(float z, float top, float sail) {
	}

	/** The most slots any level has. A ship always has room for this many in its save, so that nothing can get lost. */
	public static final int MOST_SLOTS = 24 * 9;

	public final int slots;
	/** How many animals, monsters or cages it takes. */
	public final int animals;
	/** 1 is as fast as a boat of the game itself. */
	public final float pace;
	public final float length;
	public final float beam;
	/** How deep it lies in the water. */
	public final float draft;
	/** Height of the deck above the keel. A little above the water, so that the deck is dry. */
	public final float floor;
	/** How high the sides are above the deck. */
	public final float side;
	/** The sharpest it turns, in degrees each tick. */
	public final float turn;
	public final Hold hold;
	public final List<Mast> masts;
	/** Who sits where. The first seat is the one at the helm. */
	public final List<Vec3> seats;
	/** What it takes to get to this level from the one before. */
	public final List<Cost> costs;

	ShipTier(int rows, int animals, float pace, float length, float beam, float draft, float floor, float side, float turn, Hold hold, List<Mast> masts, List<Vec3> seats, List<Cost> costs) {
		this.slots = rows * 9;
		this.animals = animals;
		this.pace = pace;
		this.length = length;
		this.beam = beam;
		this.draft = draft;
		this.floor = floor;
		this.side = side;
		this.turn = turn;
		this.hold = hold;
		this.masts = masts;
		this.seats = seats;
		this.costs = costs;
	}

	private static Vec3 at(double x, double z) {
		return new Vec3(x, 0, z);
	}

	private static Cost planks(int n) {
		return new Cost(ItemTags.PLANKS, Items.OAK_PLANKS, n);
	}

	private static Cost wool(int n) {
		return new Cost(ItemTags.WOOL, Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE), n);
	}

	private static Cost of(Item item, int n) {
		return new Cost(null, item, n);
	}

	public int level() {
		return ordinal() + 1;
	}

	public @Nullable ShipTier next() {
		return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null;
	}

	public Component title() {
		return Component.translatable("livingseasons.ship.tier." + name().toLowerCase(Locale.ROOT));
	}

	/** Half its width at a place along it: full in the middle, narrow at both ends. */
	public float half(float z) {
		float t = Math.min(1, Math.abs(z) / (length / 2));
		// A barge is a box, the others are pointed.
		float power = this == RIVER_BARGE ? 7 : this == TRADING_SHIP ? 3.6f : 2.6f;
		return beam / 2 * (1 - (this == RIVER_BARGE ? 0.35f : 0.93f) * (float) Math.pow(t, power));
	}

	/** Too light for a winter storm at sea. */
	public boolean capsizes() {
		return ordinal() < TRADING_SHIP.ordinal();
	}

	/** Heavy enough to break thin ice in its way. */
	public boolean breaksIce() {
		return ordinal() >= RIVER_BARGE.ordinal();
	}

	/** The damage of its cannons, or 0 if it has none. */
	public float cannons() {
		return this == LONGSHIP ? 14 : this == DRAGON_SHIP ? 20 : 0;
	}

	/** Where the cannons stand along it, one on each side. */
	public float cannonAt() {
		return hold.to + 0.75f;
	}

	/** Blocks per tick at full speed. A boat of the game itself does 0.4. */
	public double speed() {
		return 0.4 * pace;
	}
}
