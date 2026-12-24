package net.livingseasons.client.dragon;

import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;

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
	private final ModelPart[][] whiskers = new ModelPart[2][3];

	public ElderModel(ModelPart root) {
		super(root);
		lower = new Wing[]{new Wing(body, "b", "left", 1), new Wing(body, "b", "right", -1)};
		ring = head.getChild("halo").getChild("ring");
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
	public void setupAnim(DragonRenderState state) {
		super.setupAnim(state);
		ElderState s = (ElderState) state;
		float air = Mth.smoothstep(s.air);
		float time = s.ageInTicks;
		float sleep = Mth.smoothstep(s.sleep);

		// Asleep it lies coiled, with its head by its side and the tail around it.
		for (int i = 0; i < neck.length; i++) {
			add(neck[i], sleep * (i < 3 ? 0.36f : i < 5 ? 0.02f : -0.24f), sleep * 0.3f, 0);
		}
		for (int i = 0; i < tail.length; i++) {
			add(tail[i], 0, sleep * 0.16f, 0);
		}
		head.xRot += sleep * 0.05f;

		// The lower wings beat a little after the upper ones, and not as far.
		float beat = Dragon.swing(s.wing) - 0.95f;
		float breath = Mth.sin(time * 0.05f);
		for (Wing w : lower) {
			wings(w, air, beat, s.beat * 0.8f, time + 40, breath, s.sit);
			w.wing.zRot += w.sign * (air * 0.16f + (1 - air) * 0.22f);
			w.wing.yRot -= w.sign * air * 0.2f;
		}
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
		for (ModelPart part : neck) {
			bow += part.xRot;
		}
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
		}
		for (int side = 0; side < 2; side++) {
			for (int k = 0; k < 3; k++) {
				float k1 = side == 0 ? 1 : -1;
				add(whiskers[side][k], Mth.sin(time * 0.07f + side - k * 0.9f) * 0.13f + (k == 0 ? -0.1f * air : 0), k1 * (Mth.sin(time * 0.055f + side * 2 - k * 0.8f) * 0.14f - air * (k == 0 ? 0.55f : 0)), 0);
			}
		}
		star.zRot = Mth.sin(time * 0.04f) * 0.15f - air * s.roll * Mth.DEG_TO_RAD * 0.5f;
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
