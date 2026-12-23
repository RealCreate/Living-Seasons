package net.livingseasons.yungs;

import com.yungnickyoung.minecraft.betterdeserttemples.BetterDesertTemplesCommon;
import com.yungnickyoung.minecraft.betterdungeons.BetterDungeonsCommon;
import com.yungnickyoung.minecraft.betterendisland.BetterEndIslandCommon;
import com.yungnickyoung.minecraft.betterfortresses.BetterFortressesCommon;
import com.yungnickyoung.minecraft.betterjungletemples.BetterJungleTemplesCommon;
import com.yungnickyoung.minecraft.bettermineshafts.BetterMineshaftsCommon;
import com.yungnickyoung.minecraft.betteroceanmonuments.BetterOceanMonumentsCommon;
import com.yungnickyoung.minecraft.betterstrongholds.BetterStrongholdsCommon;
import com.yungnickyoung.minecraft.betterwitchhuts.BetterWitchHutsCommon;
import com.yungnickyoung.minecraft.travelerstitles.TravelersTitlesCommon;
import com.yungnickyoung.minecraft.yungsapi.YungsApiCommon;
import com.yungnickyoung.minecraft.yungsextras.YungsExtrasCommon;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Starts the ported mods, and knows which of them the running world was made with. A world only ever gets the
 * structures that existed when it was made, so Living Seasons sets {@link #setActive} from the world's own settings.
 */
public final class Yungs implements ModInitializer {
	public static final String DUNGEONS = "betterdungeons";
	public static final String MINESHAFTS = "bettermineshafts";
	public static final String STRONGHOLDS = "betterstrongholds";
	public static final String JUNGLE_TEMPLES = "betterjungletemples";
	public static final String DESERT_TEMPLES = "betterdeserttemples";
	public static final String WITCH_HUTS = "betterwitchhuts";
	public static final String OCEAN_MONUMENTS = "betteroceanmonuments";
	public static final String FORTRESSES = "betterfortresses";
	public static final String END_ISLAND = "betterendisland";
	public static final String EXTRAS = "yungsextras";
	/** Every ported mod that builds something, by the namespace of its structures. New worlds get all of these. */
	public static final List<String> ALL = List.of(DUNGEONS, MINESHAFTS, STRONGHOLDS, JUNGLE_TEMPLES, DESERT_TEMPLES, WITCH_HUTS,
			OCEAN_MONUMENTS, FORTRESSES, END_ISLAND, EXTRAS);

	/** Vanilla structure sets that a ported mod builds its own version of. For fortresses see StructureSetMixin. */
	private static final Map<String, String> REPLACED = Map.of(
			"minecraft:mineshafts", MINESHAFTS,
			"minecraft:strongholds", STRONGHOLDS,
			"minecraft:jungle_temples", JUNGLE_TEMPLES,
			"minecraft:desert_pyramids", DESERT_TEMPLES,
			"minecraft:swamp_huts", WITCH_HUTS,
			"minecraft:ocean_monuments", OCEAN_MONUMENTS);

	private static volatile Set<String> active = Set.of();

	@Override
	public void onInitialize() {
		YungsApiCommon.init();
		BetterDungeonsCommon.init();
		BetterMineshaftsCommon.init();
		BetterStrongholdsCommon.init();
		BetterJungleTemplesCommon.init();
		BetterDesertTemplesCommon.init();
		BetterWitchHutsCommon.init();
		BetterOceanMonumentsCommon.init();
		BetterFortressesCommon.init();
		BetterEndIslandCommon.init();
		YungsExtrasCommon.init();
		TravelersTitlesCommon.init();
	}

	public static void setActive(Iterable<String> mods) {
		Set<String> next = new HashSet<>();
		mods.forEach(next::add);
		active = Set.copyOf(next);
	}

	/** Whether the running world has this mod's structures. World generation threads ask this. */
	public static boolean has(String mod) {
		return active.contains(mod);
	}

	/** False for a structure or set of ours that the running world was made without. */
	public static boolean allows(Identifier id) {
		return !ALL.contains(id.getNamespace()) || has(id.getNamespace());
	}

	/** The same for a set, and also false for vanilla's set if the running world has a ported mod in its place. */
	public static boolean allows(Holder<StructureSet> set) {
		return set.unwrapKey().map(key -> {
			String replacement = REPLACED.get(key.identifier().toString());
			return allows(key.identifier()) && (replacement == null || !has(replacement));
		}).orElse(true);
	}
}
