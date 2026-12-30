package net.livingseasons.danger;

import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.dragon.Elder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelData;
import org.jspecify.annotations.Nullable;

/**
 * How dangerous a place is, from 0 around the world's spawn point to 20 far out. The one place that decides it: mobs, their
 * drops and treasure chests all ask here, and so should anything else that gets better or harder with distance.
 *
 * <p>The levels go with those of enchantments: at danger V, a weapon with a level V enchantment feels as it always did.
 */
public final class Danger {
	public static final int MAX = 20;
	/** As far as it goes for those who beat the elder dragon again and again: C. */
	public static final int WORST = 100;
	/** How many levels every win over the elder dragon adds for whoever won. */
	public static final int PER_WIN = 5;
	/** Loot comes in this many tiers: four of five levels each up to XX, and four of twenty levels each up to C. */
	public static final int TIERS = 8;
	/** The Nether and the End are dangerous from the first step, and get worse from there. */
	public static final int NETHER_START = 2, END_START = 5;
	/** How many blocks of the Overworld a block in the Nether counts for: III begins 400 blocks from home, V at 1350, X at 4600, XX at 14850. */
	private static final double NETHER_PACE = 2;
	private static final String[] TENS = {"", "X", "XX", "XXX", "XL", "L", "LX", "LXX", "LXXX", "XC", "C"};
	private static final String[] ONES = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};

	private Danger() {
	}

	public static boolean on() {
		return SeasonsConfig.INSTANCE.dangerByDistance;
	}

	/** Blocks from the spawn point where a level begins: I at 800, V at 5000, X at 12500, XX at 35000. */
	public static double start(int level) {
		return level <= 0 ? 0 : 800 + 800.0 * (level - 1) + 50.0 * level * (level - 1);
	}

	/** The level at this many blocks from the spawn point, with the config's own scale left out. */
	public static int levelAt(double distance) {
		int level = 0;
		while (level < MAX && distance >= start(level + 1)) {
			level++;
		}
		return level;
	}

	/** How dangerous this place is, 0 to {@link #MAX}. Safe to call from world generation. */
	public static int level(ServerLevel level, BlockPos pos) {
		return level(level, pos.getX(), pos.getZ());
	}

	public static int level(ServerLevel level, double x, double z) {
		if (!on()) {
			return 0;
		}
		double scale = level.dimensionType().coordinateScale();
		LevelData.RespawnData spawn = level.getServer().getRespawnData();
		// The End begins in its middle, wherever home is.
		boolean home = spawn.dimension() == Level.OVERWORLD && level.dimension() != Level.END;
		double dx = x * scale - (home ? spawn.pos().getX() : 0);
		double dz = z * scale - (home ? spawn.pos().getZ() : 0);
		double far = Math.sqrt(dx * dx + dz * dz) / SeasonsConfig.INSTANCE.dangerDistance;
		if (level.dimension() == Level.NETHER) {
			// A block here is eight in the Overworld. Counted like that a level would be over after a few steps, so it counts for two.
			far *= NETHER_PACE / scale;
			return Math.min(MAX, NETHER_START + levelAt(far));
		}
		return Math.min(MAX, (level.dimension() == Level.END ? END_START : 0) + levelAt(far));
	}

	/** How dangerous a place is for this player: worse with every elder dragon they beat, but never in the home lands. */
	public static int level(ServerPlayer player) {
		return feltBy(player, level(player.level(), player.blockPosition()));
	}

	/** What a player makes of the danger of a place, or of a mob from there. */
	public static int feltBy(@Nullable ServerPlayer player, int level) {
		return level <= 0 || player == null || !on() || !SeasonsConfig.INSTANCE.worldGrowsStronger ? level : Math.max(level, Math.min(WORST, level + PER_WIN * Elder.wins(player)));
	}

	/** The loot tier of a level: 0 for none at level 0, then 1 to {@link #TIERS}. */
	public static int tier(int level) {
		return level <= MAX ? (Math.max(level, 0) + 4) / 5 : Math.min(TIERS, (level - MAX + 19) / 20 + 4);
	}

	/** What a level counts for in the chances of loot. Above XX it grows more slowly, because the things themselves get better too. */
	public static int worth(int level) {
		return (int) eased(level, 0.25f);
	}

	/** The level itself up to XX, and only this part of what is above. */
	private static float eased(int level, float above) {
		return level <= MAX ? level : MAX + (level - MAX) * above;
	}

	/** How much more a fight at this level teaches. */
	static float lesson(int level) {
		return 1f + 0.1f * eased(level, 0.5f);
	}

	/** How many times harder a mob is to kill for a player. Falls, lava and everything else hurt it as always. */
	static float toughness(int level) {
		return 1f + 0.125f * eased(level, 0.5f) * strength();
	}

	/** How many times harder a mob hits a player. */
	static float power(int level) {
		return 1f + 0.07f * eased(level, 0.3f) * strength();
	}

	private static float strength() {
		return SeasonsConfig.INSTANCE.dangerStrength * (SeasonsConfig.INSTANCE.cozy() ? 0.5f : 1f);
	}

	public static String roman(int level) {
		return level == 0 ? "0" : TENS[level / 10] + ONES[level % 10];
	}
}
