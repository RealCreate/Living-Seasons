package net.livingseasons.client.dragon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The shape of a dragon and how it moves. The shape comes from tools/dragon/build_dragon.py, which paints the textures too. */
public class DragonModel extends EntityModel<DragonRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("dragon"), "main");
	private static final int TEXTURE_WIDTH = 256;
	private static final int TEXTURE_HEIGHT = 144;
	/** The horns and the tail end of every kind. The names are the beginnings of bones. */
	private static final Map<DragonKind, String[]> FINERY = Map.of(
		DragonKind.VOID, new String[]{"swept", "tail_spade"},
		DragonKind.EMBER, new String[]{"swept", "tail_spikes"},
		DragonKind.FROST, new String[]{"crown", "tail_spikes"},
		DragonKind.BLOOM, new String[]{"antler", "tail_spade"},
		DragonKind.SUN, new String[]{"crown", "tail_fan"},
		DragonKind.SOUL, new String[]{"ram", "tail_spade"},
		DragonKind.TIDE, new String[]{"fin", "tail_fan"});

	protected final ModelPart body;
	protected final ModelPart head;
	protected final ModelPart jaw;
	private final ModelPart saddle;
	/** As many as the shape has: the elder dragon's are longer. */
	protected final ModelPart[] neck;
	protected final ModelPart[] tail;
	private final Side[] sides = new Side[2];
	private final Map<String, ModelPart> finery = new HashMap<>();

	/** A wing, and how it is held. */
	protected static class Wing {
		final float sign;
		final ModelPart wing;
		final ModelPart mid;
		final ModelPart tip;
		final ModelPart[] sails = new ModelPart[3];

		/** The tag tells one pair of wings from another. */
		Wing(ModelPart body, String tag, String side, float sign) {
			this.sign = sign;
			wing = body.getChild("wing" + tag + "_" + side);
			mid = wing.getChild("mid" + tag + "_" + side);
			tip = mid.getChild("tip" + tag + "_" + side);
			sails[0] = wing.getChild("sail" + tag + "1_" + side);
			sails[1] = mid.getChild("sail" + tag + "2_" + side);
			sails[2] = tip.getChild("sail" + tag + "3_" + side);
		}
	}

	private static final class Side extends Wing {
		final ModelPart arm;
		final ModelPart forearm;
		final ModelPart hand;
		final ModelPart thigh;
		final ModelPart shin;
		final ModelPart foot;

		Side(ModelPart body, String side, float sign) {
			super(body, "", side, sign);
			arm = body.getChild("arm_" + side);
			forearm = arm.getChild("forearm_" + side);
			hand = forearm.getChild("hand_" + side);
			thigh = body.getChild("thigh_" + side);
			shin = thigh.getChild("shin_" + side);
			foot = shin.getChild("foot_" + side);
		}
	}

	public DragonModel(ModelPart root) {
		super(root);
		body = root.getChild("body");
		saddle = body.getChild("saddle");
		neck = chain(body, "neck");
		tail = chain(body, "tail");
		head = neck[neck.length - 1].getChild("head");
		jaw = head.getChild("jaw");
		sides[0] = new Side(body, "left", 1);
		sides[1] = new Side(body, "right", -1);
		for (String name : new String[]{"swept_left", "swept_right", "crown_left", "crown_right", "crown_side_left", "crown_side_right", "crown_top_left", "crown_top_right",
			"antler_left", "antler_right", "ram_left", "ram_right", "fin_left", "fin_right", "fin_top"}) {
			if (head.hasChild(name)) {
				finery.put(name, head.getChild(name));
			}
		}
		for (String name : new String[]{"tail_spade", "tail_spikes", "tail_fan"}) {
			if (tail[tail.length - 1].hasChild(name)) {
				finery.put(name, tail[tail.length - 1].getChild(name));
			}
		}
	}

	/** Bones that hang one on the other: neck1, neck2 and so on. */
	protected static ModelPart[] chain(ModelPart from, String name) {
		List<ModelPart> found = new ArrayList<>();
		for (ModelPart on = from; on.hasChild(name + (found.size() + 1)); ) {
			on = on.getChild(name + (found.size() + 1));
			found.add(on);
		}
		return found.toArray(ModelPart[]::new);
	}

	public static LayerDefinition create() {
		return create("model", TEXTURE_WIDTH, TEXTURE_HEIGHT);
	}

	/** Reads a shape. It is not part of the resource packs, because the bones have to be the ones that this class moves. */
	protected static LayerDefinition create(String file, int width, int height) {
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> parts = new HashMap<>();
		try (InputStream in = DragonModel.class.getResourceAsStream("/assets/livingseasons/dragon/" + file + ".json")) {
			for (JsonElement element : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) {
				JsonObject bone = element.getAsJsonObject();
				CubeListBuilder cubes = CubeListBuilder.create();
				for (JsonElement e : bone.getAsJsonArray("boxes")) {
					JsonObject box = e.getAsJsonObject();
					float[] at = floats(box.getAsJsonArray("at"));
					float[] size = floats(box.getAsJsonArray("size"));
					float[] uv = floats(box.getAsJsonArray("uv"));
					cubes.texOffs((int) uv[0], (int) uv[1]).mirror(box.has("mirror"));
					if (box.has("face")) {
						cubes.addBox(at[0], at[1], at[2], size[0], size[1], size[2], Set.of(Direction.byName(box.get("face").getAsString())));
					} else {
						cubes.addBox(at[0], at[1], at[2], size[0], size[1], size[2]);
					}
				}
				float[] pivot = floats(bone.getAsJsonArray("pivot"));
				float[] turn = bone.has("turn") ? floats(bone.getAsJsonArray("turn")) : new float[3];
				PartDefinition parent = bone.has("parent") ? parts.get(bone.get("parent").getAsString()) : mesh.getRoot();
				String name = bone.get("name").getAsString();
				parts.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2], turn[0], turn[1], turn[2])));
			}
		} catch (IOException e) {
			throw new IllegalStateException("The shape of the dragon is missing from the mod's file", e);
		}
		return LayerDefinition.create(mesh, width, height);
	}

	private static float[] floats(JsonArray array) {
		float[] out = new float[array.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = array.get(i).getAsFloat();
		}
		return out;
	}

	/** The turn of one of so many bones, from a pose that was made for another number of them. */
	private static float share(float[] pose, int i, int bones) {
		float at = bones < 2 ? 0 : i * (pose.length - 1f) / (bones - 1);
		int k = Math.min((int) at, pose.length - 2);
		return Mth.lerp(at - k, pose[k], pose[k + 1]) * pose.length / bones;
	}

	protected static float mix(float t, float ground, float air) {
		return ground + (air - ground) * t;
	}

	protected static void add(ModelPart part, float x, float y, float z) {
		part.xRot += x;
		part.yRot += y;
		part.zRot += z;
	}

	@Override
	public void setupAnim(DragonRenderState s) {
		super.setupAnim(s);
		String[] fine = FINERY.get(s.kind);
		finery.forEach((name, part) -> part.visible = belongs(name, fine));
		saddle.visible = s.saddled;

		float air = Mth.smoothstep(s.air);
		float ground = 1 - air;
		float sit = s.sit * ground;
		float time = s.ageInTicks;
		float breath = Mth.sin(time * 0.07f);
		float beat = Dragon.swing(s.wing);
		float power = s.beat;

		// The walk. At 0 the left hind foot comes down, then the left front one, and half a turn later the two on the right.
		float turn = s.stride * Mth.TWO_PI;
		float gait = s.gait * ground * (1 - sit);
		float haste = s.haste;
		float prowl = gait * (1 - s.jaw) * (1 - 0.6f * s.childish);

		// The body rises against the beat of the wings, and lies down when it sits. Walking it sinks onto each front foot and leans over to the side that carries it.
		body.y += air * Dragon.dip(beat) * power + sit * 12 - ground * breath * 0.25f + ground * Dragon.CROUCH + gait * (0.6f + (0.9f + haste) * Mth.cos(2 * turn - 4.1f));
		body.x += gait * 1.4f * Mth.cos(turn - 2.9f);
		body.xRot += gait * (0.03f + 0.05f * haste * Mth.sin(2 * turn));
		body.yRot += gait * 0.07f * Mth.cos(turn - 1.57f);
		body.zRot += gait * (1 - 0.5f * haste) * 0.055f * Mth.cos(turn - 6);

		// Neck: an S on the ground, low and reaching ahead at a walk, stretched out in the air.
		float[] stand = {-0.55f, -0.45f, -0.05f, 0.35f, 0.45f};
		float[] stalk = {-0.06f, -0.24f, -0.12f, 0.14f, 0.2f};
		float[] fly = {-0.12f, -0.1f, 0.02f, 0.08f, 0.1f};
		float yaw = s.yRot * Mth.DEG_TO_RAD * mix(air, 1, 0.6f);
		float nod = s.xRot * Mth.DEG_TO_RAD * mix(air, 1, 0.3f);
		float swayed = body.yRot;
		float bowed = 0;
		for (int i = 0; i < neck.length; i++) {
			float wave = Mth.sin(time * 0.05f - i * 0.6f) * 0.025f + air * Mth.sin(beat - i * 0.5f) * 0.05f * power;
			float weave = gait * 0.075f * Mth.sin(turn - 1.2f - i * 0.75f);
			float bow = gait * 0.04f * Mth.cos(2 * turn - 4.6f - i * 0.5f);
			swayed += weave;
			bowed += bow;
			float low = Mth.lerp(prowl, share(stand, i, neck.length), share(stalk, i, neck.length));
			add(neck[i], mix(air, low + sit * (i < 2 ? 0.28f : -0.08f), share(fly, i, neck.length)) + wave + bow + nod * 0.08f, yaw * 0.13f + weave, 0);
		}
		// The head keeps its eyes on the way while the neck moves under it.
		add(head, mix(air, Mth.lerp(prowl, 0.28f, 0.12f) - sit * 0.25f, 0.02f) + nod * 0.6f - s.jaw * 0.18f - bowed * 0.8f, yaw * 0.35f - swayed * 0.8f, -body.zRot * 0.8f);
		jaw.xRot += 0.06f + s.jaw * 0.6f + breath * 0.02f;

		// Tail: a wave runs down it when it walks, it trails when it flies, and curls round when it sits.
		float[] hang = {-0.24f, -0.12f, 0.04f, 0.1f, 0.12f, 0.06f, 0.03f, 0.01f};
		float[] lie = {0.35f, 0.1f, -0.15f, -0.3f, 0, 0, 0, 0};
		for (int i = 0; i < tail.length; i++) {
			float sway = Mth.sin(time * 0.045f - i * 0.45f) * (0.05f + 0.012f * i) * (1 - 0.7f * gait) + Mth.sin(turn - 2 - i * 0.6f) * (0.1f + 0.012f * i) * gait;
			float whip = Mth.sin(beat - 0.9f - i * 0.55f) * 0.055f * power * air;
			add(tail[i], mix(air, share(hang, i, tail.length) * (1 - sit) * (1 - 0.6f * haste * gait) - sit * share(lie, i, tail.length), 0) + whip, sway + sit * 0.3f - air * s.roll * Mth.DEG_TO_RAD * 0.12f, i == 0 ? -body.zRot * 0.7f : 0);
		}

		for (Side side : sides) {
			front(side, s, air, sit, gait, beat, power);
			hind(side, s, air, sit, gait, beat, power);
			wings(side, air, beat, power, time, breath, sit);
			// The folded wings ride on the shoulders.
			side.wing.y += (side.arm.y - side.arm.getInitialPose().y()) * 0.6f;
			side.wing.zRot += side.sign * gait * 0.07f * Mth.sin(turn - (side.sign > 0 ? 0 : Mth.PI));
		}
		childish(s.childish);
	}

	private static boolean belongs(String name, String[] fine) {
		for (String prefix : fine) {
			if (name.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	/** Where a foot is: how far behind the middle of its step, how high, and how far its toes point down. */
	private record Foot(float back, float up, float toes) {
	}

	private static Foot step(DragonRenderState s, int leg, float gait) {
		float on = Mth.positiveModulo(s.stride + Dragon.legPhase(leg, s.haste), 1);
		float footing = Dragon.footing(s.haste);
		float reach = Dragon.strideLength(s.haste) * footing / 2 * s.ahead * gait;
		if (on < footing) {
			// It stands still on the ground, and the body goes over it. In the end the heel comes up.
			float t = on / footing;
			return new Foot(Mth.lerp(t, -reach, reach), 0, 0.5f * gait * Mth.smoothstep(Math.clamp((t - 0.7f) / 0.3f, 0, 1)));
		}
		// Quickly up, ahead in a bow, and heavily down.
		float t = (on - footing) / (1 - footing);
		float toes = t < 0.3f ? Mth.lerp(t / 0.3f, 0.5f, 0.95f) : t < 0.85f ? Mth.lerp(Mth.smoothstep((t - 0.3f) / 0.55f), 0.95f, -0.25f) : Mth.lerp((t - 0.85f) / 0.15f, -0.25f, 0);
		return new Foot(Mth.lerp(Mth.smoothstep(t), reach, -reach), gait * (6.5f + 2 * s.haste) * Mth.sin(Mth.PI * (float) Math.pow(t, 0.85)), gait * toes);
	}

	/** The height of the ground, and of the ankle above it, in the model. */
	private static final float GROUND = 24;
	private static final float ANKLE = 2;

	/** The upper wing on the left (0) or on the right (1). */
	protected Wing upper(int side) {
		return sides[side];
	}

	private void front(Side side, DragonRenderState s, float air, float sit, float gait, float beat, float power) {
		Foot foot = step(s, side.sign > 0 ? 2 : 3, gait);
		float dangle = Mth.sin(beat - 0.8f) * 0.08f * power;
		// The shoulder blade goes ahead with the foot, and is pushed up when the leg carries the weight.
		float reach = Math.max(1, Dragon.strideLength(s.haste) * Dragon.footing(s.haste) / 2);
		side.arm.z += foot.back / reach * 2;
		side.arm.y += foot.up * 0.18f - gait * 1.1f * (1 - Math.min(1, Math.abs(foot.back) / reach));
		bend(side.arm, side.forearm, side.hand, side.sign, -14.5f - sit * 3 + foot.back, foot, 1, air,
			1.3f + dangle, -1.45f, 1.15f);
	}

	private void hind(Side side, DragonRenderState s, float air, float sit, float gait, float beat, float power) {
		Foot foot = step(s, side.sign > 0 ? 0 : 1, gait);
		float dangle = Mth.sin(beat - 0.8f) * 0.08f * power;
		side.thigh.zRot -= side.sign * sit * 0.25f * (1 - air);
		bend(side.thigh, side.shin, side.foot, side.sign, 9 - sit * 5 + foot.back, foot, -1, air,
			0.9f + dangle, 0.7f, 0.45f);
	}

	/** Bends a leg so that its foot comes to a place on the ground. The knee goes back for 1 and ahead for -1. In the air it takes the three turns given last. */
	private void bend(ModelPart upper, ModelPart lower, ModelPart foot, float sign, float z, Foot step, float knee, float air, float flyUpper, float flyLower, float flyFoot) {
		float sin = Mth.sin(body.xRot);
		float cos = Mth.cos(body.xRot);
		float hipY = body.y + upper.y * cos - upper.z * sin + upper.x * Mth.sin(body.zRot);
		float hipZ = upper.y * sin + upper.z * cos - upper.x * Mth.sin(body.yRot);
		// With the toes down the ankle is lifted over them.
		float toY = GROUND - ANKLE - step.up - 6 * Math.max(0, Mth.sin(step.toes)) - hipY;
		float toZ = z - 6 * (1 - Mth.cos(step.toes)) - hipZ;
		float a = Mth.sqrt(lower.y * lower.y + lower.z * lower.z);
		float b = Mth.sqrt(foot.y * foot.y + foot.z * foot.z);
		float far = Math.clamp(Mth.sqrt(toY * toY + toZ * toZ), Math.abs(a - b) + 0.1f, a + b - 0.05f);
		float line = (float) Mth.atan2(toZ, toY);
		float first = line + knee * (float) Math.acos(Math.clamp((a * a + far * far - b * b) / (2 * a * far), -1, 1));
		float second = line - knee * (float) Math.acos(Math.clamp((b * b + far * far - a * a) / (2 * b * far), -1, 1));
		first -= (float) Mth.atan2(lower.z, lower.y);
		second -= (float) Mth.atan2(foot.z, foot.y);
		upper.xRot = mix(air, first - body.xRot, flyUpper);
		lower.xRot = mix(air, second - first, flyLower);
		foot.xRot = mix(air, step.toes - second, flyFoot);
		foot.zRot = -body.zRot * (1 - air);
	}

	protected static void wings(Wing side, float air, float beat, float power, float time, float breath, float sit) {
		float k = side.sign;
		float down = Mth.sin(beat);
		float late = Mth.sin(beat - 0.9f);
		float later = Mth.sin(beat - 1.7f);
		// Gliding they are held up a little and tremble in the wind.
		float tremble = Mth.sin(time * 0.35f) * 0.012f * (1 - power);
		// Down with the whole sail stretched, the outer parts bent up by the air. Up with the hand hanging and drawn in.
		float flyZ = -0.14f - down * 0.8f * power + tremble;
		float flyMidZ = 0.1f - late * 0.55f * power + tremble;
		float flyTipZ = 0.12f - later * 0.62f * power + tremble * 2;
		float fold = Math.max(0, Mth.cos(beat - 0.2f)) * power;
		// Folded at rest: the arm back and up, the middle down again and ahead, the fingers along the back.
		add(side.wing, mix(air, 0.25f, down * 0.1f * power), k * mix(air, -1.02f, 0.12f - fold * 0.14f), k * mix(air, -0.72f - breath * 0.015f + sit * 0.1f, flyZ));
		add(side.mid, mix(air, 0, 0), k * mix(air, 2.35f, -0.22f + fold * 0.45f), k * mix(air, 0.12f, flyMidZ));
		add(side.tip, 0, k * mix(air, -2.5f, -0.16f - fold * 0.75f), k * mix(air, -0.06f, flyTipZ));
		float[] narrow = {0.5f, 0.3f, 0.42f};
		for (int i = 0; i < 3; i++) {
			side.sails[i].zScale = mix(air, narrow[i], 1);
			side.sails[i].y += (1 - air) * 0.4f * (i - 1);
		}
	}

	/** A hatchling has a large head on a short neck, small wings and thick legs. */
	private void childish(float t) {
		if (t <= 0) {
			return;
		}
		head.xScale = head.yScale = head.zScale = 1 + 0.75f * t;
		for (ModelPart part : neck) {
			part.z *= 1 - 0.28f * t;
		}
		for (ModelPart part : tail) {
			part.z *= 1 - 0.25f * t;
		}
		tail[0].z = 13;
		neck[0].z = -18;
		for (Side side : sides) {
			side.wing.xScale = side.wing.zScale = 1 - 0.38f * t;
			side.arm.xScale = side.arm.zScale = side.thigh.xScale = side.thigh.zScale = 1 + 0.15f * t;
		}
		for (Map.Entry<String, ModelPart> e : finery.entrySet()) {
			if (!e.getKey().startsWith("tail")) {
				ModelPart horn = e.getValue();
				horn.xScale = horn.yScale = horn.zScale = 1 - 0.5f * t;
			}
		}
	}
}
