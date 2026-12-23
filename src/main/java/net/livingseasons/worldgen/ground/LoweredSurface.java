package net.livingseasons.worldgen.ground;

/** On the game's MaterialRuleContext. */
public interface LoweredSurface {
	/** Treat the current column's surface as being this low, or Integer.MAX_VALUE to leave it alone. */
	void livingseasons$surfaceAt(int y);
}
