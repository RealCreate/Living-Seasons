package net.livingseasons.client.distant;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

/**
 * Tells when Distant Horizons asks for the tint of a block. It remembers one tint for each block and biome for as long as
 * it runs, so it gets the plain one, and {@link DistantLand} adds the season afterwards.
 */
public final class FarTints {
	static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("distanthorizons");

	private static final ClassValue<Boolean> THEIRS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return type.getName().startsWith("com.seibel.distanthorizons.");
		}
	};

	private FarTints() {
	}

	public static boolean ask(BlockAndTintGetter level) {
		return INSTALLED && THEIRS.get(level.getClass());
	}
}
