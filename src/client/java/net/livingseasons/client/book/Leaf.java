package net.livingseasons.client.book;

/**
 * One leaf of the open book, held at the spine and bent in space. Its place along the page is worked out in small steps from the
 * spine to the edge: near the spine it rises steeply, further out it lies nearly straight, and while it is turned it curls. The
 * same shape without a curve is the cover.
 */
final class Leaf {
	/** How far the shape goes on past the edge of the page, for bookmarks that stick out. */
	private static final int REACH = 34;
	private static final int STEPS = OpenBook.PAGE_W + REACH;
	/** The light comes from above, a bit from the left. */
	private static final float LIGHT_X = -0.4f, LIGHT_Z = 0.917f;

	private final Eye eye;
	private final float[] x = new float[STEPS + 1];
	private final float[] z = new float[STEPS + 1];
	private final float[] angle = new float[STEPS + 1];

	/** Where the book is on the screen and how it is held: tilted back a little, with its spine furthest from you. */
	record Eye(float middleX, float middleY, float scale) {
		private static final float TILT = (float) Math.toRadians(24), FAR = 760f;
		private static final float SIN = (float) Math.sin(TILT), COS = (float) Math.cos(TILT);

		/** @param y down from the middle of the page */
		void see(float x, float y, float z, float[] out) {
			float up = -y * COS + z * SIN;
			float near = z * COS + y * SIN;
			float size = FAR / (FAR - near) * scale;
			out[0] = middleX + x * size;
			out[1] = middleY - up * size;
		}
	}

	/**
	 * @param rest   the angle of each half of the book above the table
	 * @param right  how thick the pages lie on the right, and left on the left
	 * @param turned 0 lies on the right, 1 on the left
	 */
	static Leaf page(Eye eye, float rest, float right, float left, float turned) {
		return new Leaf(eye, 1.5f, u -> {
			// The outer edge goes first and the rest follows.
			float t = Math.clamp(turned * 1.55f - 0.55f * (1 - Math.min(1f, u / OpenBook.PAGE_W)), 0f, 1f);
			t = t * t * (3 - 2 * t);
			float here = rest + rise(right, u);
			float there = (float) Math.PI - rest - rise(left, u);
			return here + (there - here) * t;
		});
	}

	static Leaf board(Eye eye, float rest, boolean left) {
		return new Leaf(eye, -1.5f, u -> left ? (float) Math.PI - rest : rest);
	}

	/** Pages arch up from the spine until they are as high as the stack below them. */
	private static float rise(float thick, float u) {
		return Math.min(1.15f, (thick + 4) / 13f) * (float) Math.exp(-u / 13f) - 0.035f * Math.min(1f, u / OpenBook.PAGE_W);
	}

	private interface Curve {
		float angle(float u);
	}

	private Leaf(Eye eye, float base, Curve curve) {
		this.eye = eye;
		z[0] = base;
		for (int u = 0; u <= STEPS; u++) {
			angle[u] = curve.angle(u);
			if (u > 0) {
				float middle = (angle[u] + angle[u - 1]) / 2;
				x[u] = x[u - 1] + (float) Math.cos(middle);
				z[u] = z[u - 1] + (float) Math.sin(middle);
			}
		}
	}

	/** @param u from the spine outward, @param y down the page */
	private void at(float u, float y, boolean verso, float[] out) {
		float at = Math.clamp(u, 0, STEPS - 0.001f);
		int i = (int) at;
		float f = at - i;
		eye.see(x[i] + (x[i + 1] - x[i]) * f, y - OpenBook.PAGE_H / 2f, z[i] + (z[i + 1] - z[i]) * f, out);
		float a = angle[i] + (angle[i + 1] - angle[i]) * f;
		float lit = (float) (-Math.sin(a) * LIGHT_X + Math.cos(a) * LIGHT_Z) * (verso ? -1 : 1);
		// Less light reaches the fold.
		out[2] = Math.min(1.04f, 0.42f + 0.62f * Math.max(0, lit)) * (1 - 0.34f * (float) Math.exp(-at / 6f));
	}

	/** The side that shows while the leaf lies on the right. */
	Surface recto() {
		return (px, py, out) -> at(px, py, false, out);
	}

	/** The side that shows while it lies on the left. */
	Surface verso() {
		return (px, py, out) -> at(OpenBook.PAGE_W - px, py, true, out);
	}

	/** The edges of the pages between two leaves: along the bottom, x from the spine outward and y from 0, the upper leaf, to 1. */
	static Surface below(Leaf upper, Leaf lower, boolean verso) {
		return edge(upper, lower, verso, false);
	}

	/** The same at the outer edge: y down the page and x from 0 to 1. */
	static Surface beside(Leaf upper, Leaf lower, boolean verso) {
		return edge(upper, lower, verso, true);
	}

	private static Surface edge(Leaf upper, Leaf lower, boolean verso, boolean side) {
		float[] other = new float[3];
		return new Surface() {
			@Override
			public void at(float px, float py, float[] out) {
				float u = side ? OpenBook.PAGE_W : px, y = side ? py : OpenBook.PAGE_H, f = side ? px : py;
				upper.at(u, y, verso, out);
				lower.at(u, y, verso, other);
				out[0] += (other[0] - out[0]) * f;
				out[1] += (other[1] - out[1]) * f;
				out[2] = side ? 0.8f : 0.68f;
			}

			@Override
			public boolean twoSided() {
				return true;
			}
		};
	}

	/** Where on a page a place on the screen is, found step by step. */
	static float[] find(Surface surface, double x, double y) {
		float px = OpenBook.PAGE_W / 2f, py = OpenBook.PAGE_H / 2f;
		float[] a = new float[3], b = new float[3], c = new float[3];
		for (int i = 0; i < 12; i++) {
			surface.at(px, py, a);
			surface.at(px + 1, py, b);
			surface.at(px, py + 1, c);
			float dx = (float) x - a[0], dy = (float) y - a[1];
			if (Math.abs(dx) + Math.abs(dy) < 0.05f) {
				break;
			}
			float xu = b[0] - a[0], yu = b[1] - a[1], xv = c[0] - a[0], yv = c[1] - a[1];
			float det = xu * yv - xv * yu;
			if (Math.abs(det) < 1.0e-4f) {
				break;
			}
			px = Math.clamp(px + (dx * yv - dy * xv) / det, -REACH, OpenBook.PAGE_W + REACH);
			py += (dy * xu - dx * yu) / det;
		}
		surface.at(px, py, a);
		// Far off the page there is no such place.
		return Math.hypot(x - a[0], y - a[1]) > 2 ? new float[]{-999, -999} : new float[]{px, py};
	}
}
