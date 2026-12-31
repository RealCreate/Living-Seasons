package net.livingseasons.bars;

import net.livingseasons.halls.House;

/**
 * Whoever a boss calls to its side, each with a mark of its own below the boss bar. The order is that of the columns in
 * textures/gui/bars/marks.png, which tools/bars/build_bars.py draws.
 */
public enum Helper {
	FLOWER(false), TURKEY(false), SHARDLING(true), CRYSTAL(true), PHANTOM(true),
	GUARD_THORN(true), GUARD_CINDER(true), GUARD_HOLLOW(true), GUARD_FROST(true), GUARD_CLOSED(true),
	RAIDER_THORN(true), RAIDER_CINDER(true), RAIDER_HOLLOW(true), RAIDER_FROST(true),
	CAPTAIN_THORN(true), CAPTAIN_CINDER(true), CAPTAIN_HOLLOW(true), CAPTAIN_FROST(true),
	WARLORD_THORN(true), WARLORD_CINDER(true), WARLORD_HOLLOW(true), WARLORD_FROST(true);

	private static final Helper[] ALL = values();

	/** Whether it is gone only when somebody beats it. Flowers wither, and young turkeys run off after a while. */
	final boolean fights;

	Helper(boolean fights) {
		this.fights = fights;
	}

	public static Helper guard(House house) {
		return ALL[GUARD_THORN.ordinal() + house.ordinal()];
	}

	/** What advancements count: guards of every house are the same to them. */
	String kind() {
		String name = name().toLowerCase(java.util.Locale.ROOT);
		int cut = name.indexOf('_');
		return cut < 0 ? name : name.substring(0, cut);
	}
}
