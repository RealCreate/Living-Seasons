package net.livingseasons.skills;

import net.livingseasons.season.Season;

import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * A trial guards the step to the next title. It counts something that happened (a tree felled, an ore mined, a mob
 * slain), either how many times or how many different kinds.
 */
public record Trial(String id, String text, int goal, Kind kind, ToIntFunction<Event> counter, Function<Event, String> distinctKey) {
	public enum Kind {
		TREE_FELLED, BLOCK_MINED, ORE_MINED, DUG, HARVEST, KILL, ARROW_HIT, ARROW_KILL, DAMAGE_TAKEN, BLIZZARD,
		CATCH, BREED, TAME, MOVE, FALL, CHEST, BLOCK, SMASH, BIOME, STRUCTURE, RIDE, CARVE, GRAFT, WINGS, WING_GUARD, DRAGON, BREW
	}

	/**
	 * Something a player did. key names what (log kind, ore, block, crop or mob id, kind of place), amount is how much
	 * (logs, damage, seconds, blocks run or ridden) and distance is a number that some trials look at (shot distance, y level, hit size, height of a fall).
	 */
	public record Event(Kind kind, String key, int amount, double distance, Season season) {
	}

	public static Trial count(String id, String text, int goal, Kind kind, ToIntFunction<Event> counter) {
		return new Trial(id, text, goal, kind, counter, null);
	}

	public static Trial distinct(String id, String text, int goal, Kind kind, Function<Event, String> key) {
		return new Trial(id, text, goal, kind, e -> 0, key);
	}

	public boolean isDistinct() {
		return distinctKey != null;
	}
}
