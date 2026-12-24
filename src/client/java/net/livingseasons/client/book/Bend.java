package net.livingseasons.client.book;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jspecify.annotations.Nullable;

/** Takes flat quads, cuts them into a grid of small ones, and writes those where the surface has them. */
public final class Bend implements VertexConsumer {
	/** The size of the pieces. Narrow across the page, because that is the way it curves. */
	private static final float ACROSS = 5f, DOWN = 36f;
	private static final int X = 0, Y = 1, U = 2, V = 3, R = 4, G = 5, B = 6, A = 7, SIZE = 8;

	private final VertexConsumer target;
	private final Surface surface;
	private final float @Nullable [] clip;
	private final float[][] corners = new float[4][SIZE];
	private int count;
	private boolean hasUv;
	private boolean hasLight;
	private int light;
	private int light2;

	Bend(VertexConsumer target, Surface surface, float @Nullable [] clip) {
		this.target = target;
		this.surface = surface;
		this.clip = clip;
	}

	@Override
	public VertexConsumer addVertex(float x, float y, float z) {
		if (count == 4) {
			finish();
		}
		corners[count][X] = x;
		corners[count][Y] = y;
		count++;
		return this;
	}

	@Override
	public VertexConsumer setColor(int r, int g, int b, int a) {
		float[] c = corners[count - 1];
		c[R] = r;
		c[G] = g;
		c[B] = b;
		c[A] = a;
		return this;
	}

	@Override
	public VertexConsumer setColor(int color) {
		return setColor(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24);
	}

	@Override
	public VertexConsumer setUv(float u, float v) {
		corners[count - 1][U] = u;
		corners[count - 1][V] = v;
		hasUv = true;
		return this;
	}

	@Override
	public VertexConsumer setUv1(int u, int v) {
		return this;
	}

	@Override
	public VertexConsumer setUv2(int u, int v) {
		hasLight = true;
		light = u;
		light2 = v;
		return this;
	}

	@Override
	public VertexConsumer setUv3(float u, float v) {
		return this;
	}

	@Override
	public VertexConsumer setNormal(float x, float y, float z) {
		return this;
	}

	@Override
	public VertexConsumer setLineWidth(float width) {
		return this;
	}

	/** A value at a place in the quad. s goes from the first corner to the last, t from the first to the second. */
	private float mix(int part, float s, float t) {
		return (corners[0][part] * (1 - t) + corners[1][part] * t) * (1 - s) + (corners[3][part] * (1 - t) + corners[2][part] * t) * s;
	}

	/** Writes the quad that was collected. */
	public void finish() {
		if (count < 4) {
			count = 0;
			return;
		}
		count = 0;
		float s0 = 0, s1 = 1, t0 = 0, t1 = 1;
		float w = corners[3][X] - corners[0][X];
		float h = corners[1][Y] - corners[0][Y];
		boolean straight = Math.abs(corners[1][X] - corners[0][X]) < 0.01f && Math.abs(corners[3][Y] - corners[0][Y]) < 0.01f;
		if (clip != null && straight && w != 0 && h != 0) {
			float a = (clip[0] - corners[0][X]) / w, b = (clip[2] - corners[0][X]) / w;
			s0 = Math.max(0, Math.min(a, b));
			s1 = Math.min(1, Math.max(a, b));
			a = (clip[1] - corners[0][Y]) / h;
			b = (clip[3] - corners[0][Y]) / h;
			t0 = Math.max(0, Math.min(a, b));
			t1 = Math.min(1, Math.max(a, b));
			if (s0 >= s1 || t0 >= t1) {
				return;
			}
		}
		// Cut across the page wherever the quad is wide there, also when it was turned around.
		float wide = Math.max(Math.abs(w), Math.abs(corners[2][X] - corners[1][X])) * (s1 - s0), high = Math.abs(corners[3][Y] - corners[0][Y]) * (s1 - s0);
		int n = Math.max(1, (int) Math.ceil(Math.max(wide / ACROSS, high / DOWN)));
		wide = Math.abs(corners[1][X] - corners[0][X]) * (t1 - t0);
		high = Math.abs(h) * (t1 - t0);
		int m = Math.max(1, (int) Math.ceil(Math.max(wide / ACROSS, high / DOWN)));
		float[][] row = new float[m + 1][3], next = new float[m + 1][3];
		place(row, s0, t0, t1);
		for (int i = 0; i < n; i++) {
			float a = s0 + (s1 - s0) * i / n, b = s0 + (s1 - s0) * (i + 1) / n;
			place(next, b, t0, t1);
			for (int j = 0; j < m; j++) {
				float c = t0 + (t1 - t0) * j / m, d = t0 + (t1 - t0) * (j + 1) / m;
				float[] p = row[j], q = row[j + 1], r = next[j + 1], o = next[j];
				// Both diagonals tell which way it faces. The first corner to the second goes down, so a visible one turns left.
				float turn = (r[0] - p[0]) * (o[1] - q[1]) - (r[1] - p[1]) * (o[0] - q[0]);
				if (turn >= 0 && !surface.twoSided()) {
					continue;
				}
				if (turn >= 0) {
					write(o, b, c);
					write(r, b, d);
					write(q, a, d);
					write(p, a, c);
				} else {
					write(p, a, c);
					write(q, a, d);
					write(r, b, d);
					write(o, b, c);
				}
			}
			float[][] swap = row;
			row = next;
			next = swap;
		}
	}

	private void place(float[][] column, float s, float t0, float t1) {
		for (int j = 0; j < column.length; j++) {
			float t = t0 + (t1 - t0) * j / (column.length - 1);
			surface.at(mix(X, s, t), mix(Y, s, t), column[j]);
		}
	}

	private void write(float[] at, float s, float t) {
		target.addVertex(at[0], at[1], 0f);
		float bright = at[2];
		if (hasUv) {
			target.setUv(mix(U, s, t), mix(V, s, t));
		}
		target.setColor(tone(mix(R, s, t) * bright), tone(mix(G, s, t) * bright), tone(mix(B, s, t) * bright), tone(mix(A, s, t)));
		if (hasLight) {
			target.setUv2(light, light2);
		}
	}

	private static int tone(float value) {
		return Math.clamp(Math.round(value), 0, 255);
	}
}
