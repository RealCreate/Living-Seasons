package net.livingseasons.client.dragon;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The elder dragon: it moves as the others do, and has more to move. Its shape comes from tools/dragon/build_elder.py. */
public class ElderModel extends DragonModel {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("elder_dragon"), "main");

	private final Wing[] lower;
	private final ModelPart ring;
	private final ModelPart heart;
	private final ModelPart star;
	private final ModelPart[] crystals = new ModelPart[14];
	private final List<ModelPart[]> beard = new ArrayList<>();
	/** What stands between the eyes of its rider and the world. */
	private final List<ModelPart> blocking = new ArrayList<>();
	private final ModelPart[][] whiskers = new ModelPart[2][3];

	public ElderModel(ModelPart root) {
		this(root, skins("elder", 320, 224, "", "b"));
	}

	private ElderModel(ModelPart root, Membrane[] skins) {
		super(root, skins);
		lower = new Wing[]{new Wing(body, "b", "left", 1, skins[2]), new Wing(body, "b", "right", -1, skins[3])};
		blocking.add(saddle);
		for (int i = 0; i < 5; i++) {
			blocking.add(body.getChild("blade_body" + i));
		}
		for (int i = 0; i < neck.length; i++) {
			blocking.add(neck[i].getChild("blade_neck" + (i + 1)));
		}
		blocking.add(body.getChild("relic0"));
		blocking.add(body.getChild("relic1"));
		blocking.add(neck[2].getChild("relic3"));
		ring = head.getChild("halo").getChild("ring");
		// Its crystals would sweep through the middle of the view.
		blocking.add(head.getChild("halo"));
		heart = body.getChild("heart");
		star = tail[tail.length - 1].getChild("star");
		for (int i = 0; i < crystals.length; i++) {
			crystals[i] = ring.getChild("crystal" + i);
		}
		for (int i = 0; jaw.hasChild("beard" + i + "_0"); i++) {
			List<ModelPart> strand = new ArrayList<>();
			ModelPart on = jaw;
			for (int k = 0; on.hasChild("beard" + i + "_" + k); k++) {
				on = on.getChild("beard" + i + "_" + k);
				strand.add(on);
			}
			beard.add(strand.toArray(ModelPart[]::new));
		}
		for (int s = 0; s < 2; s++) {
			ModelPart on = head;
			for (int k = 0; k < 3; k++) {
				on = whiskers[s][k] = on.getChild("whisker" + k + (s == 0 ? "_left" : "_right"));
			}
		}
	}

	public static LayerDefinition create() {
		return create("elder", 320, 224);
	}

	@Override
	protected void skins(DragonRenderState s) {
		float air = Mth.smoothstep(s.air), beat = Dragon.swing(s.wing);
		// The upper skin ends over the root of the lower wing.
		stretch(upper(0), air, beat, s.beat, 0.62f, 1.3f);
		stretch(upper(1), air, beat, s.beat, 0.62f, 1.3f);
		for (Wing w : lower) {
			stretch(w, air, beat - LATE, s.beat, 0.8f, 0.5f);
		}
	}

	private static final float[] DUCKED = {0.4f, 0.24f, 0, -0.3f, -0.34f}, NO = new float[5];

	@Override
	protected float[] ducked(DragonRenderState s) {
		return ((ElderState) s).ridden ? DUCKED : NO;
	}

	private static final float[][] CHIN = {{-3, 3, -18}, {3, 3, -18}, {0, 8, -11}, {-4.5f, 4, -5}, {4.5f, 4, -5}, {-11.5f, 4.6f, 12}, {11.5f, 4.6f, 12}};

	@Override
	protected float[][] chin() {
		return CHIN;
	}

	@Override
	protected float tailTip() {
		return 38;
	}

	@Override
	protected float tailEnd(DragonRenderState s) {
		return 9;
	}

	/** So much later the lower wings beat than the upper ones, in radians. */
	private static final float LATE = 0.45f;

	/** Keeps a lower wing under the upper one on its side, part by part, so that they never touch. */
	private static void below(Wing low, Wing high, float air) {
		float k = low.sign;
		float one = high.wing.zRot * k, two = one + high.mid.zRot * k;
		float a = Math.max(low.wing.zRot * k, one + 0.2f);
		float b = Math.max(a + low.mid.zRot * k, Math.max(one, two) + 0.14f);
		float c = Math.max(b + low.tip.zRot * k, two + 0.12f);
		low.wing.zRot = Mth.lerp(air, low.wing.zRot, k * a);
		low.mid.zRot = Mth.lerp(air, low.mid.zRot, k * (b - a));
		low.tip.zRot = Mth.lerp(air, low.tip.zRot, k * (c - b));
	}

	@Override
	protected void pose(DragonRenderState state) {
		super.pose(state);
		ElderState s = (ElderState) state;
		float air = Mth.smoothstep(s.air);
		float time = s.ageInTicks;

		for (ModelPart part : blocking) {
			part.visible = !s.ridden && (part != saddle || s.saddled);
		}

		// The lower wings beat a little after the upper ones, and not as far.
		float beat = Dragon.swing(s.wing) - LATE;
		float breath = Mth.sin(time * 0.05f);
		for (Wing w : lower) {
			lowerWings(w, air, beat, s.beat * 0.8f, time + 40, breath);
			w.wing.yRot -= w.sign * air * 0.2f;
		}
		below(lower[0], upper(0), air);
		below(lower[1], upper(1), air);
		// Racing it folds them all back like a falcon.
		if (s.dash > 0.01f) {
			for (Wing w : lower) {
				sweep(w, s.dash * air, 0.75f);
			}
			sweep(upper(0), s.dash * air, 1);
			sweep(upper(1), s.dash * air, 1);
		}

		// The ring turns, and opens when it calls on its powers. The crystals flare up one after the other.
		ring.zRot = s.ring;
		float open = 1 + 0.32f * s.flare;
		ring.xScale = ring.yScale = open;
		for (int i = 0; i < crystals.length; i += 2) {
			float pulse = 1 + 0.12f * Mth.sin(time * 0.08f + i * 0.45f) + 0.35f * s.flare;
			crystals[i].xScale = crystals[i].zScale = pulse;
		}
		float pound = 1 + 0.07f * (float) Math.pow(Math.max(0, Mth.sin(time * (0.09f + 0.2f * s.flare))), 6) + 0.3f * s.flare;
		heart.xScale = heart.yScale = pound;

		// Hair hangs down however the head is held, and streams back in flight.
		float bow = body.xRot + jaw.xRot + head.xRot;
		Matrix4f skull = hang(new Matrix4f(), body);
		float far = 0;
		Vector3f from = null;
		for (ModelPart part : neck) {
			bow += part.xRot;
			hang(skull, part);
			Vector3f to = skull.getTranslation(new Vector3f());
			far += from == null ? 0 : Mth.sqrt(Mth.square(to.x - from.x) + Mth.square(to.z - from.z));
			from = to;
		}
		hang(skull, head);
		float floor = floor(s.before, far + 8);
		float ground = 1 - air;
		if (ground > 0) {
			floats(skull, floor, ground);
		}
		Matrix4f chin = hang(new Matrix4f(skull), jaw);
		for (int i = 0; i < beard.size(); i++) {
			ModelPart[] strand = beard.get(i);
			for (int k = 0; k < strand.length; k++) {
				float sway = Mth.sin(time * 0.06f + i * 1.3f - k * 0.9f) * (0.05f + 0.05f * k);
				if (k == 0) {
					strand[k].xRot = mix(air, 0.12f - bow, 0.95f - s.pitch * Mth.DEG_TO_RAD * 0.5f);
				}
				strand[k].xRot += sway + air * 0.12f;
				strand[k].zRot += Mth.sin(time * 0.05f + i * 2.1f - k) * 0.06f;
			}
			if (ground > 0) {
				lay(strand, chin, bow, floor, ground);
			}
		}
		for (int side = 0; side < 2; side++) {
			for (int k = 0; k < 3; k++) {
				float k1 = side == 0 ? 1 : -1;
				add(whiskers[side][k], Mth.sin(time * 0.07f + side - k * 0.9f) * 0.13f + (k == 0 ? -0.1f * air : 0), k1 * (Mth.sin(time * 0.055f + side * 2 - k * 0.8f) * 0.14f - air * (k == 0 ? 0.55f : 0)), 0);
			}
		}
		star.zRot = Mth.sin(time * 0.04f) * 0.15f - air * s.roll * Mth.DEG_TO_RAD * 0.5f;
	}

	/** The ring hangs in the air by itself: near the ground it comes up over the head and draws together. */
	private void floats(Matrix4f skull, float floor, float ground) {
		ModelPart halo = head.getChild("halo");
		Vector3f middle = hang(new Matrix4f(skull), halo).getTranslation(new Vector3f());
		float long1 = RING * ring.xScale;
		float in = middle.y + long1 + 1 - floor;
		if (in <= 0) {
			return;
		}
		float small = Math.max(0.55f, 1 - in / long1 * 0.6f);
		in = Math.max(0, in - long1 * (1 - small));
		ring.xScale = ring.yScale = Mth.lerp(ground, ring.xScale, ring.xScale * small);
		Vector3f up = skull.get3x3(new Matrix3f()).invert().transform(new Vector3f(0, -in * ground, 0));
		halo.x += up.x;
		halo.y += up.y;
		halo.z += up.z;
	}

	/** From the middle of the ring to the ends of its crystals. */
	private static final float RING = 30;

	/** Hair that reaches the ground lies down on it. */
	private static void lay(ModelPart[] strand, Matrix4f chin, float bow, float floor, float ground) {
		Matrix4f on = new Matrix4f(chin);
		float angle = bow;
		for (int k = 0; k < strand.length; k++) {
			angle += strand[k].xRot;
			float high = floor - 0.6f - on.transformPosition(strand[k].x, strand[k].y, strand[k].z, new Vector3f()).y;
			float down = (float) Math.acos(Math.clamp(high / 6, -0.2f, 1));
			float more = Math.max(0, down - Math.abs(angle)) * ground;
			strand[k].xRot += more;
			angle += more;
			if (k + 1 < strand.length) {
				strand[k + 1].xRot -= more;
			}
			hang(on, strand[k]);
		}
	}

	private static void sweep(Wing w, float t, float much) {
		w.wing.yRot = Mth.lerp(t, w.wing.yRot, -w.sign * 0.35f * much);
		w.mid.yRot = Mth.lerp(t, w.mid.yRot, -w.sign * 0.3f);
		w.tip.yRot = Mth.lerp(t, w.tip.yRot, -w.sign * 0.55f);
		w.wing.zRot *= 1 - 0.6f * t;
		w.mid.zRot *= 1 - 0.6f * t;
		w.tip.zRot *= 1 - 0.6f * t;
	}
}
