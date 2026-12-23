package net.livingseasons.end;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.world.item.ItemStack;

/** Everything that our End adds to the game, apart from its land (net.livingseasons.worldgen.end). */
public final class TheEnd {
	/** Chance of ender amber in a chest of an end city, in worlds that have none of the places where it belongs. */
	private static final float CITY_AMBER = 0.3f;

	private TheEnd() {
	}

	public static void init() {
		EndBlocks.init();
		EndItems.init();
		EndCreatures.init();
		Endling.init();
		VoidCharmItem.init();
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			// Without it nobody could make dragon armor in a world with the game's own End.
			if (WorldSettings.active().end == WorldSettings.END_GAME && table.unwrapKey().filter(k -> k.identifier().getPath().equals("chests/end_city_treasure")).isPresent()
					&& context.getRandom().nextFloat() < CITY_AMBER) {
				drops.add(new ItemStack(EndItems.ENDER_AMBER));
			}
		});
	}
}
