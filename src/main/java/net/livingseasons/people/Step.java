package net.livingseasons.people;

import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.server.level.ServerLevel;

import java.util.Locale;

/** How large a village is, by its homes. */
public enum Step {
	CAMP(0), FARMSTEAD(1), HAMLET(5), VILLAGE(9), TOWN(17), CITY(31);

	/** The homes it begins with, when the world makes it. */
	public final int from;

	Step(int from) {
		this.from = from;
	}

	/** What a village is: as large as it was found, or as large as its players have made it. */
	public static Step of(ServerLevel level, Town town) {
		Growth growth = Growth.of(level.getServer(), town.id());
		return growth != null ? growth.step() : found(level, town);
	}

	/** How large a village is by its homes alone. */
	static Step found(ServerLevel level, Town town) {
		int homes = Towns.homes(level, town);
		Step step = CAMP;
		for (Step s : values()) {
			if (homes >= s.from && (s != FARMSTEAD || !town.isFounded() || homes >= 3)) {
				step = s;
			}
		}
		return step;
	}

	public String key() {
		return "livingseasons.step." + name().toLowerCase(Locale.ROOT);
	}
}
