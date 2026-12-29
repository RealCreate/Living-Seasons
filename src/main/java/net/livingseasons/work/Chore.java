package net.livingseasons.work;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** One thing to do: harvest a plant, fell a tree, bring everything home. */
abstract class Chore {
	/** Where it is, and the name under which only one worker does it at a time. */
	final BlockPos at;
	/** How long an apprentice takes, how much there is to learn from it, and how much a tool wears. */
	int ticks, xp, wear;
	/** What comes of it, as far as anyone can tell. */
	final @Nullable Item yield;
	/** Who may do it. */
	Rank from = Rank.APPRENTICE;
	/** How close one has to be, in blocks. */
	double reach = 2.6;
	private final String doing;

	Chore(String doing, BlockPos at, int ticks, int xp, int wear, @Nullable Item yield) {
		this.doing = doing;
		this.at = at.immutable();
		this.ticks = ticks;
		this.xp = xp;
		this.wear = wear;
		this.yield = yield;
	}

	/** Whether it still can and has to be done. Asked often, so it only takes a look. */
	abstract boolean ready(Hand hand);

	/** A closer look, once someone has picked it. False if it turns out to be impossible. */
	boolean begin(Hand hand) {
		return true;
	}

	/** While someone works, every tick. */
	void during(Hand hand, int tick, int all) {
	}

	abstract void finish(Hand hand);

	/** Whether there is more of it right away, once it is done. */
	boolean stays() {
		return false;
	}

	/** Something that has to be done even if nobody finds a way there. */
	boolean must() {
		return false;
	}

	/** Counts like so many blocks more to walk, for what can wait until there is nothing better. */
	int later;

	/** The next place on the way there. */
	Vec3 way(Hand hand) {
		return hand.way(where());
	}

	Vec3 where() {
		return Vec3.atBottomCenterOf(at);
	}

	Component doing() {
		return yield == null ? Component.translatable("livingseasons.doing." + doing) : Component.translatable("livingseasons.doing." + doing, yield.getName(new net.minecraft.world.item.ItemStack(yield)));
	}
}
