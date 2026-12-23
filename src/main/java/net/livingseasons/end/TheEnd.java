package net.livingseasons.end;

/** Everything that our End adds to the game, apart from its land (net.livingseasons.worldgen.end). */
public final class TheEnd {
	private TheEnd() {
	}

	public static void init() {
		EndBlocks.init();
		EndItems.init();
		EndCreatures.init();
		Endling.init();
		VoidCharmItem.init();
	}
}
