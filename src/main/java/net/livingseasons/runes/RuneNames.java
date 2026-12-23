package net.livingseasons.runes;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.Set;

/** Names for stones and villages, such as Ravenford. */
public final class RuneNames {
	private static final String[] FIRST = {"Raven", "Ash", "Oak", "Elder", "Thorn", "Wolf", "Stag", "Amber", "Moss", "Iron", "Silver", "Storm", "Mist", "Fox", "Hazel",
		"Rowan", "Heather", "Crow", "Stone", "Winter", "Summer", "Harvest", "Bram", "Alder", "Falcon", "Badger", "Otter", "Linden", "Birch", "Hart"};
	private static final String[] LAST = {"ford", "stead", "watch", "mere", "fell", "crag", "hollow", "barrow", "gate", "rest", "haven", "moor", "wick", "holt", "dale", "ridge"};
	private static final String[] NETHER_FIRST = {"Cinder", "Ember", "Soul", "Brim", "Scorch", "Smoke", "Gloam", "Dread", "Slag", "Pyre"};
	private static final String[] NETHER_LAST = {"maw", "pit", "forge", "scar", "gate", "hold", "spire", "hearth"};
	private static final String[] END_FIRST = {"Void", "Star", "Pale", "Hush", "Drift", "Far", "Veil", "Lone"};
	private static final String[] END_LAST = {"reach", "edge", "fall", "isle", "gate", "watch", "rest"};

	private RuneNames() {
	}

	/** A name that no other stone has. The same place always gets the same one if it is free. */
	static String name(ServerLevel level, BlockPos pos) {
		return name(level, pos, Set.of());
	}

	/** @param others more names that are taken */
	public static String name(ServerLevel level, BlockPos pos, Set<String> others) {
		String[] first = level.dimension() == Level.NETHER ? NETHER_FIRST : level.dimension() == Level.END ? END_FIRST : FIRST;
		String[] last = level.dimension() == Level.NETHER ? NETHER_LAST : level.dimension() == Level.END ? END_LAST : LAST;
		Set<String> taken = new HashSet<>(others);
		Runestones.book(level.getServer()).all().forEach(stone -> taken.add(stone.name()));
		RandomSource random = RandomSource.create(level.getSeed() ^ pos.asLong() * 31);
		String name = "";
		for (int tries = 0; tries < 40; tries++) {
			name = first[random.nextInt(first.length)] + last[random.nextInt(last.length)];
			if (!taken.contains(name)) {
				return name;
			}
		}
		for (int n = 2; ; n++) {
			if (!taken.contains(name + " " + n)) {
				return name + " " + n;
			}
		}
	}
}
