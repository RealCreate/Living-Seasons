package net.livingseasons.client.book;

/** Something flat that is bent in space: tells for every place on it where that is on the screen. */
interface Surface {
	/** @param out gets the place on the screen, x and y, and how bright it is there, 1 is normal */
	void at(float x, float y, float[] out);

	/** Whether both sides of it can be seen. Of a page only the side that faces you is drawn. */
	default boolean twoSided() {
		return false;
	}
}
