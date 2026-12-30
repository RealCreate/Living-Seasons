package net.livingseasons.storage;

import java.util.Locale;

/** The six sizes of a coffer, named like the levels of a backpack. Each holds four times as much as the one before. */
public enum CofferTier {
	OAK(64, 0x9A7443),
	IRONBOUND(96, 0xB9C2CC),
	ROYAL(128, 0xE8B93A),
	BLACKFORGED(192, 0x5A4A50),
	DRAGONSCALE(256, 0x8A5BD0),
	ELDER(384, 0x3FC7B4);

	public final String id = name().toLowerCase(Locale.ROOT);
	/** How many things fit into it, whatever they are. */
	public final long room = 1024L << 2 * ordinal();
	/** How many different things it can keep apart. */
	public final int kinds;
	public final int color;

	CofferTier(int kinds, int color) {
		this.kinds = kinds;
		this.color = color;
	}

	public int level() {
		return ordinal() + 1;
	}
}
