package net.livingseasons.worldgen.roads;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

/** What a mine through a mountain looks like. Picked once for the whole mine from the biome, then saved with the road, so only add at the end. */
enum MineDesign {
	/** Thick timber pillars wrapped in trapdoors, with rock showing between them. */
	MEDIEVAL(Frame.TIMBER, Frame.PILLARS, 0.45, 0),
	/** Walls of cobbles and andesite with squat log posts. */
	COBBLED(Frame.POSTS, Frame.TIMBER, 0.9, 0.12),
	/** Stone pillars under heavy beams, overgrown with leaves and glow berries. */
	LUSH(Frame.PILLARS, Frame.VAULT, 0.6, 0.5),
	/** A vaulted passage of worn bricks. */
	VAULT(Frame.VAULT, Frame.POSTS, 0.92, 0.22),
	/** Dark stone pillars and dark timber, for cold mountains. */
	DEEP(Frame.PILLARS, Frame.TIMBER, 0.65, 0);

	enum Frame {
		TIMBER, POSTS, PILLARS, VAULT
	}

	/** The frames of a mine take turns between two kinds, a stretch of each. */
	final Frame first;
	final Frame second;
	/** Share of the bare rock that is walled up. */
	final double lining;
	/** Share of the ceiling that is overgrown. */
	final double green;

	MineDesign(Frame first, Frame second, double lining, double green) {
		this.first = first;
		this.second = second;
		this.lining = lining;
		this.green = green;
	}

	/** Picks a design for every mine of a new road. */
	static void choose(Road road, RoadNetwork network) {
		for (int i = 0; i < road.length; i++) {
			if (road.mine(i) && road.mineStart[i] == i) {
				MineDesign design = pick(network.biome(road, i), roll(network.seed(), road, i, 61));
				for (int j = i; j < i + road.mineLength[i]; j++) {
					road.look[j] = (byte) (design.ordinal() + 1);
				}
			}
		}
	}

	private static MineDesign pick(Holder<Biome> biome, double roll) {
		float temperature = biome.value().getBaseTemperature();
		if (biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS) || temperature >= 1.5f) {
			return roll < 0.45 ? MEDIEVAL : roll < 0.75 ? VAULT : COBBLED;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return roll < 0.75 ? LUSH : VAULT;
		}
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || temperature < 0.3f) {
			return roll < 0.35 ? DEEP : roll < 0.65 ? MEDIEVAL : roll < 0.85 ? COBBLED : VAULT;
		}
		return roll < 0.35 ? LUSH : roll < 0.6 ? MEDIEVAL : roll < 0.8 ? COBBLED : VAULT;
	}

	/** A random number from 0 to 1 that is the same for the whole mine. */
	static double roll(long seed, Road road, int index, int salt) {
		int start = road.mineStart[index];
		return RoadBuilder.hash(seed, (int) Math.floor(road.x[start]), (int) Math.floor(road.z[start]), salt);
	}
}
