package net.livingseasons.villagers;

/** What a village thinks of a player, from worst to best. */
public enum Standing {
	OUTLAW, DISTRUSTED, STRANGER, FRIEND, HERO;

	public static final int MOST = 1000;

	/** Where this level begins, by the server's own rules. */
	public int from() {
		VillagerConfig cfg = VillagerConfig.INSTANCE;
		return switch (this) {
			case OUTLAW -> 0;
			case DISTRUSTED -> cfg.distrustedFrom;
			case STRANGER -> cfg.strangerFrom;
			case FRIEND -> cfg.friendFrom;
			case HERO -> cfg.heroFrom;
		};
	}

	public int to() {
		return this == HERO ? MOST : values()[ordinal() + 1].from();
	}

	public static Standing of(int points) {
		Standing out = OUTLAW;
		for (Standing s : values()) {
			if (points >= s.from()) {
				out = s;
			}
		}
		return out;
	}

	public String key() {
		return "livingseasons.standing." + name().toLowerCase(java.util.Locale.ROOT);
	}

	public boolean atLeast(Standing other) {
		return ordinal() >= other.ordinal();
	}
}
