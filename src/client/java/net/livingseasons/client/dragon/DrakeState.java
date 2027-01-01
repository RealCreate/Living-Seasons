package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Species;
import net.livingseasons.season.Season;

/** What the drawing of a dragon from the wild needs besides what every dragon does. */
public class DrakeState extends DragonRenderState {
	Species species = Species.GALEWING;
	String coat = "";
	/** The garden on the back of a mossback: whether there is one now, and the season that it shows. */
	boolean garden;
	Season season = Season.SUMMER;
	/** How far a cragback is rolled up, and how far the ball has turned. */
	float curl, spin;
	/** How far the tail of an emberlash is on its way round, 0 when it does not strike. */
	float whip;
}
