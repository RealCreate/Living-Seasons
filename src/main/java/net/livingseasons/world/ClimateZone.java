package net.livingseasons.world;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBiomeTags;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;

/**
 * What kind of year a biome has. Real climates differ in how far summer and winter are apart, not only
 * in how warm they are: the sea evens the year out, the tropics hardly have one, the tundra thaws for a
 * short summer and the ice caps never do.
 */
public enum ClimateZone {
	/** Deserts, savannas, badlands: no rain or snow, so no seasonal shift to the weather. */
	DRY(0.15f),
	/** Jungles, mangroves, warm seas: the same all year, never any snow. */
	TROPICAL(0.1f),
	/** Hot grassland with rain: mild, snow-free winters, but trees still turn. */
	WARM(0.9f),
	/** Seas, beaches and swamps: water stores warmth, so winters are mild with a little snow at most. */
	COASTAL(0.9f),
	/** Plains and leaf forests: four full seasons. */
	TEMPERATE(1f),
	/** Taiga and windswept hills: long snowy winters, cool green summers. */
	COLD(1f),
	/** Snowy plains and snowy taiga: snow most of the year, then a short summer thaw. */
	TUNDRA(1f),
	/** Glaciers, ice spikes, frozen oceans, high peaks: ice all year. */
	POLAR(1f),
	/** A river has the climate of the land it runs through, see {@link Climate#localBiome}. */
	RIVER(1f);

	/** How strongly trees feel the seasons here, 0..1. */
	public final float leafSwing;

	ClimateZone(float leafSwing) {
		this.leafSwing = leafSwing;
	}

	/** Implemented by every Biome (see BiomeMixin): its zone, worked out once per loaded world. */
	public interface Holding {
		ClimateZone livingseasons$zone();

		void livingseasons$setZone(ClimateZone zone);
	}

	public static ClimateZone of(Biome biome) {
		return ((Holding) (Object) biome).livingseasons$zone();
	}

	public static ClimateZone classify(Holder<Biome> holder) {
		Biome biome = holder.value();
		float base = biome.getBaseTemperature();
		String path = holder.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		boolean ocean = holder.is(BiomeTags.IS_OCEAN) || holder.is(BiomeTags.IS_DEEP_OCEAN);
		if (ocean) {
			return base < 0.2f ? POLAR : path.contains("warm") ? TROPICAL : COASTAL;
		}
		if (holder.is(BiomeTags.IS_RIVER) && base >= 0.15f) {
			return RIVER;
		}
		if (!biome.hasPrecipitation()) {
			return DRY;
		}
		if (holder.is(BiomeTags.IS_JUNGLE) || holder.is(ConventionalBiomeTags.IS_JUNGLE) || path.contains("mangrove")) {
			return TROPICAL;
		}
		if (base >= 0.9f && holder.is(BiomeTags.IS_BEACH)) {
			return TROPICAL;
		}
		if (base >= 0.15f && (holder.is(BiomeTags.IS_BEACH) || path.equals("stony_shore") || path.equals("mushroom_fields")
			|| holder.is(ConventionalBiomeTags.IS_SWAMP))) {
			return COASTAL;
		}
		if (path.equals("snowy_plains") || path.equals("snowy_taiga") || path.equals("frost_fir_forest") || path.equals("snowy_beach") || path.equals("frozen_river")) {
			return TUNDRA;
		}
		// Biomes O' Plenty calls its snowy lowland biomes this cold too. They thaw in summer like ours, only peaks don't.
		if (base < 0.15f && holder.unwrapKey().map(k -> k.identifier().getNamespace().equals("biomesoplenty")).orElse(false)) {
			return TUNDRA;
		}
		return classify(base, true);
	}

	/** Best guess from the numbers alone, for biomes that were never looked up. */
	public static ClimateZone classify(float base, boolean precipitation) {
		if (!precipitation) {
			return DRY;
		}
		return base < 0.15f ? POLAR : base < 0.3f ? COLD : base < 0.9f ? TEMPERATE : WARM;
	}

	/** Seasonal temperature shift at sea level. {@code raw} is the temperate year, -1 mid winter to +0.15 mid summer. */
	public float offset(float raw, float base) {
		return switch (this) {
			case DRY -> 0f;
			case TROPICAL -> raw * 0.1f;
			case WARM -> raw * 0.35f;
			// Lands just under freezing in mid winter, whatever the biome's own temperature.
			case COASTAL -> raw < 0f ? raw * Math.max(0.3f, base - 0.11f) : raw;
			case RIVER -> raw < 0f ? raw * 0.35f : raw;
			case TEMPERATE -> raw;
			case COLD -> summerThaw(raw, base, raw, 0.6f);
			case TUNDRA -> summerThaw(raw, base, Math.min(raw, 0f) * 0.4f, 0.45f);
			case POLAR -> Math.min(raw, 0.05f);
		};
	}

	/** Blends from the winter shift to a fixed summer temperature as the year warms up. */
	private static float summerThaw(float raw, float base, float winter, float summer) {
		float w = Math.clamp((raw + 0.2f) / 0.25f, 0f, 1f);
		return Mth.lerp(w, winter, Math.max(winter, summer - base));
	}

	/** Can still water freeze over here in winter? */
	public boolean lakesFreeze() {
		return this == TEMPERATE || this == COLD || this == TUNDRA || this == POLAR;
	}

	/** Moving water only freezes where winters are really cold. */
	public boolean riversFreeze() {
		return this == COLD || this == TUNDRA || this == POLAR;
	}
}
