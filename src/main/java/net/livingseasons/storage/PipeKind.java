package net.livingseasons.storage;

import java.util.Locale;

/** What a pipe does with the things that pass through it. */
public enum PipeKind {
	/** Carries things along, and spreads them where it branches. */
	WOODEN(Group.PLAIN),
	/** Pulls things out of what it touches. */
	COPPER(Group.PLAIN),
	/** The same, but whole stacks, and fast. */
	DRAGON(Group.PLAIN),
	/** Makes things faster. */
	GOLDEN(Group.PLAIN),
	/** Sends everything one way. */
	IRON(Group.PLAIN),
	/** Sorts by side. */
	AMETHYST(Group.PLAIN),
	/** Fills what it touches before it lets anything pass. */
	LAPIS(Group.PLAIN),
	/** Drops, throws, plants or shoots what comes to its open end. */
	SPOUT(Group.PLAIN),
	/** Burns whatever comes in. */
	EMBER(Group.PLAIN),

	/** Knows the way to all the others. */
	RUNE(Group.RUNE),
	/** What is in the chest can be taken from anywhere. */
	OFFER(Group.RUNE),
	/** Opens the ledger and has things brought here. */
	REQUEST(Group.RUNE),
	/** Keeps so and so many of something in the chest. */
	STOCK(Group.RUNE),
	/** Takes in more of what the chest has already. */
	MATCH(Group.RUNE),
	/** Makes the chest a part of the storage, for taking and for putting in. */
	STORAGE(Group.RUNE),
	/** Makes things from scrolls at a crafting table or a furnace. */
	CRAFT(Group.RUNE),

	FLUID(Group.FLUID),
	FLUID_PULL(Group.FLUID),
	FLUID_GUIDE(Group.FLUID),
	FLUID_SORT(Group.FLUID),
	FLUID_FILL(Group.FLUID),
	FLUID_SPOUT(Group.FLUID),
	FLUID_DRAIN(Group.FLUID);

	public enum Group {
		PLAIN, RUNE, FLUID
	}

	public final Group group;
	public final String id;

	PipeKind(Group group) {
		this.group = group;
		String name = name().toLowerCase(Locale.ROOT);
		id = name.equals("fluid") ? "fluid_pipe" : name + "_pipe";
	}

	public boolean fluid() {
		return group == Group.FLUID;
	}

	public boolean smart() {
		return group == Group.RUNE;
	}

	public boolean pulls() {
		return this == COPPER || this == DRAGON || this == FLUID_PULL;
	}

	public boolean guides() {
		return this == IRON || this == FLUID_GUIDE;
	}

	public boolean sorts() {
		return this == AMETHYST || this == FLUID_SORT;
	}

	boolean fills() {
		return this == LAPIS || this == FLUID_FILL;
	}

	boolean spouts() {
		return this == SPOUT || this == FLUID_SPOUT;
	}

	boolean destroys() {
		return this == EMBER || this == FLUID_DRAIN;
	}

	/** Whether the network goes on through it. */
	boolean joins() {
		return !fluid() && !destroys();
	}

	/** Whether it has a filter of nine things. */
	public boolean filters() {
		return pulls() || this == OFFER || this == STORAGE || this == MATCH;
	}
}
