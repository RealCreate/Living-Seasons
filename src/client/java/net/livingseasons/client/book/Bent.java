package net.livingseasons.client.book;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * The pose of something that is drawn onto a bent surface. While {@link #on} runs, everything a screen draws gets one of these
 * instead of a normal pose, and when its corners are written, {@link #consumer} cuts it into small pieces and bends them. So
 * pages are drawn like any other screen, text and items included.
 */
public final class Bent extends Matrix3x2f {
	private static @Nullable Surface now;
	private static float @Nullable [] window;

	private final Surface surface;
	private final float @Nullable [] clip;

	private Bent(Matrix3x2fc pose, Surface surface, float @Nullable [] clip) {
		super(pose);
		this.surface = surface;
		this.clip = clip;
	}

	/** Draws on a surface, in its own coordinates. */
	static void on(Surface surface, Runnable drawing) {
		Surface before = now;
		now = surface;
		try {
			drawing.run();
		} finally {
			now = before;
			window = null;
		}
	}

	/** Cuts off what lies outside of this area. The normal scissor only knows straight rectangles. */
	static void clipped(float x0, float y0, float x1, float y1, Runnable drawing) {
		window = new float[]{x0, y0, x1, y1};
		try {
			drawing.run();
		} finally {
			window = null;
		}
	}

	/** The pose for something new: a bent one while drawing on a surface. */
	public static Matrix3x2f pose(Matrix3x2fc pose) {
		return now == null ? new Matrix3x2f(pose) : new Bent(pose, now, window);
	}

	/** Bends what is written to it. Call {@link Bend#finish} after the last corner. */
	public Bend consumer(VertexConsumer target) {
		return new Bend(target, surface, clip);
	}
}
