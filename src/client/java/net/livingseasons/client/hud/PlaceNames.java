package net.livingseasons.client.hud;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** What dimensions are called on maps and signs. */
public final class PlaceNames {
	private PlaceNames() {
	}

	public static Component dimension(ResourceKey<Level> dimension) {
		String path = dimension.identifier().getPath();
		return dimension == Level.OVERWORLD || dimension == Level.NETHER || dimension == Level.END ? Component.translatable("livingseasons.runes." + path)
			: Component.literal(Character.toUpperCase(path.charAt(0)) + path.substring(1).replace('_', ' '));
	}
}
