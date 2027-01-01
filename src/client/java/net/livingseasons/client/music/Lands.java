package net.livingseasons.client.music;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Which songs belong to a biome: by its name, and for biomes of other mods by its tags. The first that fits counts. */
public final class Lands {
	private static final Map<String, Pattern> NAMES = new LinkedHashMap<>();

	static {
		name("cave", "cave|cavern|deep_dark|underground");
		name("sea", "ocean|sea$|beach|shore|river|coast|salt_flats");
		name("volcano", "volcan|ash_waste|obsidian");
		name("grove", "amethyst|moonglow|cloudwood|cherry|sakura|blossom|mushroom|crystal|starlit|enchanted|mystic");
		name("snow", "snow|frozen|frost|glacier|ice_|^grove$|jagged_peaks|tundra");
		name("jungle", "jungle|bamboo|palm_grove|cloud_forest|rainforest|tropic");
		name("swamp", "swamp|marsh|bog|mangrove|fen$|wetland");
		name("desert", "desert|badlands|dune|canyon|oasis|mesa|dragon_blood");
		name("savanna", "savanna|baobab|steppe|olive|stone_pine|cypress|shrubland|prairie");
		name("mountain", "taiga|windswept|peak|alpine|highland|larch|granite|crag|redwood|spire|heather|mountain");
		name("forest", "forest|wood|grove|pale_garden|glade");
		name("meadow", "meadow|plain|field|downs|hills");
	}

	private Lands() {
	}

	private static void name(String land, String words) {
		NAMES.put(land, Pattern.compile(words));
	}

	static String of(LocalPlayer player) {
		Level level = player.level();
		if (level.dimension() == Level.NETHER) {
			return "nether";
		}
		if (level.dimension() == Level.END) {
			return "end";
		}
		return player.isUnderWater() ? "under_water" : Band.deep(player) ? "cave" : of(level.getBiome(player.blockPosition()));
	}

	public static String of(Holder<Biome> biome) {
		String path = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		for (Map.Entry<String, Pattern> land : NAMES.entrySet()) {
			if (land.getValue().matcher(path).find()) {
				return land.getKey();
			}
		}
		return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) || biome.is(BiomeTags.IS_RIVER) ? "sea"
			: biome.is(BiomeTags.IS_JUNGLE) ? "jungle"
			: biome.is(BiomeTags.IS_BADLANDS) ? "desert"
			: biome.is(BiomeTags.IS_SAVANNA) ? "savanna"
			: biome.value().getBaseTemperature() < 0.15f ? "snow"
			: biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL) || biome.is(BiomeTags.IS_TAIGA) ? "mountain"
			: biome.is(BiomeTags.IS_FOREST) ? "forest" : "meadow";
	}
}
