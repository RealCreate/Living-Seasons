package net.livingseasons.client.wild;

import net.livingseasons.client.end.CreatureShape;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * An animal that can be posed. The same as tools/animals/animal.js, with which every movement was made: poses are plain turns of
 * parts, and legs find their own bend from where the foot stands, so that no foot slides over the ground.
 */
final class Rig extends EntityModel<WildState> {
	static final String[] LEGS = {"left_hind", "left_front", "right_hind", "right_front"};
	private static final double[] NONE = {0, 0, 0, 0};

	/** A leg and what it hangs from, from the body outwards. */
	private record Leg(ModelPart up, ModelPart low, ModelPart foot, ModelPart[] above, boolean front, float x, float y, float z) {
	}

	private record Haunch(ModelPart part, ModelPart leg) {
	}

	final float scale;
	private final Map<String, ModelPart> parts;
	/** The legs of a beast in the order of {@link #LEGS}, or those of a bird, left and right. */
	private final Leg[] legs = new Leg[4];
	private final List<Haunch> haunches = new ArrayList<>();
	private final ModelPart[] all;
	private final float[] kept;
	private final boolean[] keptVisible;
	private final Moves.Pose pose;
	private final Matrix4f to = new Matrix4f();
	private final Vector3f v = new Vector3f();

	Rig(String name, Moves.Pose pose) {
		this(CreatureShape.read("wild_" + name), pose, name.endsWith("_jelly"));
	}

	private Rig(CreatureShape shape, Moves.Pose pose, boolean clear) {
		super(shape.root, clear ? RenderTypes::entityTranslucent : RenderTypes::entityCutoutCull); // or the two sides of a thin wing flicker
		this.pose = pose;
		scale = shape.scale;
		parts = shape.parts();
		all = parts.values().stream().toArray(ModelPart[]::new);
		kept = new float[all.length * 9];
		keptVisible = new boolean[all.length];
		boolean bird = parts.containsKey("left_shin");
		for (int i = 0; i < 4; i++) {
			String n = bird ? i == 0 ? "left_leg" : "right_leg" : LEGS[i], low = bird ? n.replace("_leg", "_shin") : n + "_low", end = bird ? n.replace("_leg", "_foot") : n + "_foot";
			if (!parts.containsKey(end) || !parts.containsKey(low) || bird && i > 1) {
				continue;
			}
			float x = 0, y = 0, z = 0;
			for (String p = end; p != null; p = shape.parent(p)) {
				ModelPart part = parts.get(p);
				x += part.getInitialPose().x();
				y += part.getInitialPose().y();
				z += part.getInitialPose().z();
			}
			List<ModelPart> above = new ArrayList<>();
			for (String p = shape.parent(n); p != null; p = shape.parent(p)) {
				above.addFirst(parts.get(p));
			}
			legs[i] = new Leg(parts.get(n), parts.get(low), parts.get(end), above.toArray(ModelPart[]::new), n.endsWith("front"), x, y, z);
			if (parts.containsKey(n + "_haunch")) {
				haunches.add(new Haunch(parts.get(n + "_haunch"), parts.get(n)));
			}
		}
	}

	@Override
	public void setupAnim(WildState state) {
		reset();
		pose.set(this, state);
		// Shoulders and thighs follow their legs, but only part of the way.
		for (Haunch h : haunches) {
			h.part.setRotation(h.leg.xRot * 0.42f, h.leg.yRot * 0.5f, h.leg.zRot * 0.5f);
		}
	}

	void reset() {
		for (ModelPart p : all) {
			p.resetPose();
			p.visible = true;
		}
		if (parts.containsKey("nut")) {
			parts.get("nut").visible = false;
		}
	}

	boolean has(String name) {
		return parts.containsKey(name);
	}

	ModelPart part(String name) {
		return parts.get(name);
	}

	void turn(String name, double x) {
		turn(name, x, 0, 0);
	}

	void turn(String name, double x, double y, double z) {
		ModelPart p = parts.get(name);
		if (p != null) {
			p.xRot += (float) x;
			p.yRot += (float) y;
			p.zRot += (float) z;
		}
	}

	void move(String name, double x, double y, double z) {
		ModelPart p = parts.get(name);
		if (p != null) {
			p.x += (float) x;
			p.y += (float) y;
			p.z += (float) z;
		}
	}

	void size(String name, double x, double y, double z) {
		ModelPart p = parts.get(name);
		if (p != null) {
			p.xScale = (float) x;
			p.yScale = (float) y;
			p.zScale = (float) z;
		}
	}

	void show(String name, boolean visible) {
		ModelPart p = parts.get(name);
		if (p != null) {
			p.visible = visible;
		}
	}

	static void both(BiConsumer<String, Integer> side) {
		side.accept("left", 1);
		side.accept("right", -1);
	}

	// --- One pose into the next ---

	/** Remembers the pose it has now, for {@link #from}. */
	void keep() {
		for (int i = 0, k = 0; i < all.length; i++) {
			ModelPart p = all[i];
			keptVisible[i] = p.visible;
			kept[k++] = p.x;
			kept[k++] = p.y;
			kept[k++] = p.z;
			kept[k++] = p.xRot;
			kept[k++] = p.yRot;
			kept[k++] = p.zRot;
			kept[k++] = p.xScale;
			kept[k++] = p.yScale;
			kept[k++] = p.zScale;
		}
	}

	/** Lets only this much of the new pose through, and the rest of it stays the one that was kept. */
	void from(float much) {
		for (int i = 0, k = 0; i < all.length; i++, k += 9) {
			ModelPart p = all[i];
			p.visible = much < 0.5f ? keptVisible[i] : p.visible;
			p.x = kept[k] + (p.x - kept[k]) * much;
			p.y = kept[k + 1] + (p.y - kept[k + 1]) * much;
			p.z = kept[k + 2] + (p.z - kept[k + 2]) * much;
			p.xRot = kept[k + 3] + (p.xRot - kept[k + 3]) * much;
			p.yRot = kept[k + 4] + (p.yRot - kept[k + 4]) * much;
			p.zRot = kept[k + 5] + (p.zRot - kept[k + 5]) * much;
			p.xScale = kept[k + 6] + (p.xScale - kept[k + 6]) * much;
			p.yScale = kept[k + 7] + (p.yScale - kept[k + 7]) * much;
			p.zScale = kept[k + 8] + (p.zScale - kept[k + 8]) * much;
		}
	}

	// --- Legs ---

	/** Puts a foot at a place in the animal's own space (y down, the ground at 24). Front knees point forward, hind ones back. */
	private void foot(Leg leg, double x, double y, double z, double pitch) {
		to.identity();
		for (ModelPart p : leg.above) {
			to.translate(p.x, p.y, p.z).rotateZYX(p.zRot, p.yRot, p.xRot).scale(p.xScale, p.yScale, p.zScale);
		}
		to.invert().transformPosition(v.set((float) x, (float) y, (float) z)).sub(leg.up.x, leg.up.y, leg.up.z);
		double a = leg.low.y, b = leg.foot.y;
		double side = Math.atan2(-v.x, v.y); // legs spread a little to reach a foot beside them
		double vy = Math.hypot(v.x, v.y), far = Math.hypot(vy, v.z), reach = (a + b) * 0.9995;
		// A leg that is almost straight stretches by a hair, instead of bending at the knee whenever the body passes over the foot.
		double l = Math.clamp(far, Math.abs(a - b) + 0.5, reach), phi = Math.atan2(v.z, vy);
		leg.up.yScale = (float) Math.clamp(far / reach, 1, 1.14);
		double hip = Math.acos(Math.clamp((a * a + l * l - b * b) / (2 * a * l), -1, 1)), knee = Math.PI - Math.acos(Math.clamp((a * a + b * b - l * l) / (2 * a * b), -1, 1));
		int s = leg.front ? -1 : 1;
		leg.up.setRotation((float) (phi + s * hip), 0, (float) side);
		leg.low.setRotation((float) (-s * knee), 0, 0);
		double sum = leg.up.xRot + leg.low.xRot;
		for (ModelPart p : leg.above) {
			sum += p.xRot;
		}
		leg.foot.setRotation((float) (pitch - sum), 0, 0);
	}

	/** How a gait goes: how long a foot stays down, how high it lifts, when each begins, and how far feet land before or behind their place. */
	record Steps(double duty, double lift, double[] phases, double front, double hind) {
		Steps(double duty, double lift, double... phases) {
			this(duty, lift, phases, 0, 0);
		}
	}

	/** Sets all feet for a point in the round of steps. stride is how far a round gets, in blocks. */
	void gait(double step, double stride, Steps o, double amount) {
		feet(4, step, stride, o, amount);
	}

	/** The same on two legs. */
	void strut(double step, double stride, Steps o, double amount) {
		feet(2, step, stride, o, amount);
	}

	private void feet(int count, double step, double stride, Steps o, double amount) {
		double way = stride * 16 / scale * o.duty;
		for (int i = 0; i < count; i++) {
			Leg leg = legs[i];
			double u = Moves.frac(step + o.phases[i]), dz, lift, pitch;
			if (u < o.duty) {
				dz = Moves.mix(-way / 2, way / 2, u / o.duty);
				pitch = amount * 0.5 * Moves.ease(u / o.duty, 0.72, 1);
				lift = pitch * 1.6;
			} else {
				double v = (u - o.duty) / (1 - o.duty);
				// Leaves and lands at the speed of the ground.
				double m = way * (1 - o.duty) / o.duty, h = v * v * (3 - 2 * v);
				dz = way / 2 - way * h + m * (v * (1 - v) * (1 - v)) + m * (v * v * (v - 1));
				lift = amount * o.lift * Math.sin(Math.PI * Math.pow(v, 0.85)) + amount * 0.8 * (1 - Moves.ease(v, 0, 0.3));
				pitch = amount * (Moves.mix(0.5, 0.95, Math.sin(Math.PI * v)) * (1 - v) - 0.12 * Math.sin(Math.PI * v));
			}
			foot(leg, leg.x, leg.y - lift, leg.z + dz + (leg.front ? o.front : o.hind) * amount, pitch);
		}
	}

	/** Pulls up one foot of a bird, this far up and back. */
	void lift(int leg, double up, double back, double pitch) {
		foot(legs[leg], legs[leg].x, legs[leg].y - up, legs[leg].z + back, pitch);
	}

	/** All feet on the ground, each moved by x, up and z and maybe tipped, in the order of {@link #LEGS}. */
	void plant(double[]... by) {
		for (int i = 0; i < 4; i++) {
			double[] d = i < by.length && by[i] != null ? by[i] : NONE;
			foot(legs[i], legs[i].x + d[0], legs[i].y - d[1], legs[i].z + d[2], d.length > 3 ? d[3] : 0);
		}
	}

	/** Lets a front leg go from the ground and hang like this instead. */
	void hang(String leg, double up, double low, double foot, double much) {
		ModelPart a = parts.get(leg), b = parts.get(leg + "_low"), c = parts.get(leg + "_foot");
		a.xRot = (float) Moves.mix(a.xRot, up, much);
		b.xRot = (float) Moves.mix(b.xRot, low, much);
		c.xRot = (float) Moves.mix(c.xRot, foot, much);
	}

	// --- Wings ---

	/** Wings: open 0 to 1, up in radians, bend droops the outer parts, sweep turns them back. */
	void wings(double open, double up, double bend, double sweep, double twist) {
		both((s, k) -> {
			double shut = 1 - open;
			show(s + "_wing", open > 0.02);
			show(s + "_fold", open < 0.35);
			size(s + "_wing", Moves.mix(0.45, 1, open), 1, Moves.mix(0.75, 1, open));
			parts.get(s + "_wing").setRotation((float) -twist, (float) (-k * (sweep * 0.3 + shut * 1.1)), (float) (-k * up));
			parts.get(s + "_wing_mid").setRotation((float) (-twist * 0.5), (float) (k * (sweep * 0.5 - shut * 0.4)), (float) (k * bend * 0.55));
			parts.get(s + "_wing_tip").setRotation((float) (-twist * 0.8), (float) (-k * (sweep * 1.3 + shut * 1.2)), (float) (k * bend));
		});
	}

	/** Keeps wings flat to the air on a body that leans forward this much. */
	void level(double lean) {
		both((s, k) -> {
			ModelPart w = parts.get(s + "_wing");
			to.rotationX((float) -lean).rotateZYX(w.zRot, w.yRot, w.xRot).getEulerAnglesZYX(v);
			w.setRotation(v.x, v.y, v.z);
		});
	}

	/** One beat: a strong stroke down with stretched wings, and a quick one up with folded wings. Gives how the body goes with it. */
	double beat(double phase, double size, double open, double rise, double bend, double sweep) {
		double f = Moves.frac(phase), w = f < 0.56 ? f / 0.56 * Math.PI : Math.PI + (f - 0.56) / 0.44 * Math.PI;
		double rising = w > Math.PI ? Math.sin(w - Math.PI) : 0, falling = w < Math.PI ? Math.sin(w) : 0;
		wings(open, size * Math.cos(w) + rise, rising * 0.75 * size - falling * 0.3 * size + bend, rising * 0.7 * size + sweep, (falling * 0.22 - rising * 0.25) * Math.min(1, size * 1.5));
		return -Math.sin(w - 0.35) * size;
	}
}
