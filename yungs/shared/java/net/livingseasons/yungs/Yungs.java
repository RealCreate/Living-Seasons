package net.livingseasons.yungs;

import com.yungnickyoung.minecraft.betterdungeons.BetterDungeonsCommon;
import com.yungnickyoung.minecraft.yungsapi.YungsApiCommon;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Starts the ported mods, and knows which of them the running world was made with. A world only ever gets the
 * structures that existed when it was made, so Living Seasons sets {@link #setActive} from the world's own settings.
 */
public final class Yungs implements ModInitializer {
	public static final String DUNGEONS = "betterdungeons";
	/** Every ported mod that builds something, by the namespace of its structures. New worlds get all of these. */
	public static final List<String> ALL = List.of(DUNGEONS);

	private static volatile Set<String> active = Set.of();

	@Override
	public void onInitialize() {
		YungsApiCommon.init();
		BetterDungeonsCommon.init();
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

	public static boolean allows(Holder<StructureSet> set) {
		return set.unwrapKey().map(key -> allows(key.identifier())).orElse(true);
	}
}
