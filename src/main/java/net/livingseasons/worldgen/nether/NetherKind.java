package net.livingseasons.worldgen.nether;

import org.jspecify.annotations.Nullable;

/** Which biome lies where. The same rules are written as climate ranges in tools/worldgen/nether.py; NetherTest compares the two. */
public enum NetherKind {
	NETHER_WASTES("minecraft:nether_wastes"),
	SOUL_SAND_VALLEY("minecraft:soul_sand_valley"),
	CRIMSON_FOREST("minecraft:crimson_forest"),
	WARPED_FOREST("minecraft:warped_forest"),
	BASALT_DELTAS("minecraft:basalt_deltas"),
	MOLTEN_SEA("livingseasons:molten_sea"),
	ASH_WASTE("livingseasons:ash_waste"),
	DUSK_FOREST("livingseasons:dusk_forest"),
	CRYSTAL_GROVE("livingseasons:crystal_grove"),
	OBSIDIAN_CRAGS("livingseasons:obsidian_crags"),
	FROSTFIRE_HOLLOW("livingseasons:frostfire_hollow");

	/** Where one step of warmth or damp ends and the next begins. */
	static final double EDGE = 0.25;
	/** A lake is a biome of its own from here on, and above this a guest from another mod takes the place of ours. */
	static final double SEA = 0.6, GUEST = 0.3;

	public final String biome;

	NetherKind(String biome) {
		this.biome = biome;
	}

	/** @param guests whether biomes of Biomes O' Plenty are on the map; null means that one of them is here */
	static @Nullable NetherKind of(NetherLand.Column c, boolean guests) {
		if (c.lake() >= SEA) {
			return MOLTEN_SEA;
		}
		boolean odd = c.strange() < 0, guest = guests && c.rare() >= GUEST;
		if (c.heat() < -EDGE) {
			return c.damp() < -EDGE ? odd ? FROSTFIRE_HOLLOW : SOUL_SAND_VALLEY : c.damp() < EDGE ? guest ? null : SOUL_SAND_VALLEY : WARPED_FOREST;
		}
		if (c.heat() < EDGE) {
			return c.damp() < -EDGE ? odd ? ASH_WASTE : guest ? null : NETHER_WASTES : c.damp() < EDGE ? NETHER_WASTES : guest ? null : odd ? DUSK_FOREST : CRYSTAL_GROVE;
		}
		return c.damp() < -EDGE ? guest ? null : BASALT_DELTAS : c.damp() < EDGE ? odd ? OBSIDIAN_CRAGS : NETHER_WASTES : CRIMSON_FOREST;
	}
}
