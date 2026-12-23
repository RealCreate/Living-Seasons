package net.livingseasons.runes;

import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.livingseasons.world.ClimateZone;
import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;

/** What the season puts on a runestone: a creeper that blooms, greens and turns red, or snow. */
public enum Dress implements StringRepresentable {
	NONE, BLOOM, GREEN, LEAVES, SNOW;

	private final String id = name().toLowerCase(java.util.Locale.ROOT);

	@Override
	public String getSerializedName() {
		return id;
	}

	/** @param top    the block above the stone
	 *  @param grown  whether the stone has stood long enough for a creeper to climb it */
	static Dress of(Level level, BlockPos pos, BlockPos top, boolean grown) {
		if (level.dimension() != Level.OVERWORLD || !level.canSeeSky(top)) {
			return NONE;
		}
		ClimateZone zone = Climate.zone(level, pos);
		if (zone == ClimateZone.DRY) {
			return NONE;
		}
		if (Climate.isFreezing(level, pos)) {
			return SNOW;
		}
		if (!grown || zone == ClimateZone.POLAR) {
			return NONE;
		}
		Season season = SeasonClock.season();
		return switch (season) {
			case SPRING -> BLOOM;
			case SUMMER -> GREEN;
			case FALL -> zone == ClimateZone.TROPICAL ? GREEN : LEAVES;
			case WINTER -> zone == ClimateZone.TROPICAL ? GREEN : NONE;
		};
	}
}
