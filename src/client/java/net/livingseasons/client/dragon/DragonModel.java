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
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The shape of a dragon and how it moves. The shape comes from tools/dragon/build_dragon.py, which paints the textures too. */
public class DragonModel extends EntityModel<DragonRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(LivingSeasons.id("dragon"), "main");
	private static final int TEXTURE_WIDTH = 256;
	private static final int TEXTURE_HEIGHT = 128;
	/** The horns and the tail end of every kind. The names are the beginnings of bones. */
	private static final Map<DragonKind, String[]> FINERY = Map.of(
		DragonKind.VOID, new String[]{"swept", "tail_spade"},
		DragonKind.EMBER, new String[]{"swept", "tail_spikes"},
		DragonKind.FROST, new String[]{"crown", "tail_spikes"},
		DragonKind.BLOOM, new String[]{"antler", "tail_spade"},
		DragonKind.SUN, new String[]{"crown", "tail_fan"},
		DragonKind.SOUL, new String[]{"ram", "tail_spade"},
		DragonKind.TIDE, new String[]{"fin", "tail_fan"});

	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart jaw;
	private final ModelPart saddle;
	private final ModelPart[] neck = new ModelPart[5];
	private final ModelPart[] tail = new ModelPart[8];
	private final Side[] sides = new Side[2];
	private final Map<String, ModelPart> finery = new HashMap<>();

	private static final class Side {
		final float sign;
		final ModelPart wing;
		final ModelPart mid;
		final ModelPart tip;
		final ModelPart[] sails = new ModelPart[3];
		final ModelPart arm;
		final ModelPart forearm;
		final ModelPart hand;
		final ModelPart thigh;
		final ModelPart shin;
		final ModelPart foot;

		Side(ModelPart body, String side, float sign) {
			this.sign = sign;
			wing = body.getChild("wing_" + side);
			mid = wing.getChild("mid_" + side);
			tip = mid.getChild("tip_" + side);
			sails[0] = wing.getChild("sail1_" + side);
			sails[1] = mid.getChild("sail2_" + side);
			sails[2] = tip.getChild("sail3_" + side);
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
		ModelPart on = body;
		for (int i = 0; i < neck.length; i++) {
			on = neck[i] = on.getChild("neck" + (i + 1));
		}
		head = on.getChild("head");
		jaw = head.getChild("jaw");
		on = body;
		for (int i = 0; i < tail.length; i++) {
			on = tail[i] = on.getChild("tail" + (i + 1));
		}
		sides[0] = new Side(body, "left", 1);
		sides[1] = new Side(body, "right", -1);
		for (String name : new String[]{"swept_left", "swept_right", "crown_left", "crown_right", "crown_side_left", "crown_side_right", "crown_top_left", "crown_top_right",
			"antler_left", "antler_right", "ram_left", "ram_right", "fin_left", "fin_right", "fin_top"}) {
			finery.put(name, head.getChild(name));
		}
		for (String name : new String[]{"tail_spade", "tail_spikes", "tail_fan"}) {
			finery.put(name, tail[7].getChild(name));
		}
	}

	/** Reads the shape. It is not part of the resource packs, because the bones have to be the ones that this class moves. */
	public static LayerDefinition create() {
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> parts = new HashMap<>();
		try (InputStream in = DragonModel.class.getResourceAsStream("/assets/livingseasons/dragon/model.json")) {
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
		return LayerDefinition.create(mesh, TEXTURE_WIDTH, TEXTURE_HEIGHT);
	}

	private static float[] floats(JsonArray array) {
		float[] out = new float[array.size()];
		for (int i = 0; i < out.length; i++) {
			out[i] = array.get(i).getAsFloat();
		}
		return out;
	}

	private static float mix(float t, float ground, float air) {
		return ground + (air - ground) * t;
	}

	private static void add(ModelPart part, float x, float y, float z) {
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

		// The body rises against the beat of the wings, and lies down when it sits.
		body.y += air * Dragon.dip(beat) * power + sit * 9.5f - ground * breath * 0.25f;

		// Neck: an S on the ground, stretched out in the air.
		float[] stand = {-0.55f, -0.45f, -0.05f, 0.35f, 0.45f};
		float[] fly = {-0.12f, -0.1f, 0.02f, 0.08f, 0.1f};
		float yaw = s.yRot * Mth.DEG_TO_RAD * mix(air, 1, 0.6f);
		float nod = s.xRot * Mth.DEG_TO_RAD * mix(air, 1, 0.3f);
		for (int i = 0; i < neck.length; i++) {
			float wave = Mth.sin(time * 0.05f - i * 0.6f) * 0.025f + air * Mth.sin(beat - i * 0.5f) * 0.05f * power;
			add(neck[i], mix(air, stand[i] + sit * (i < 2 ? 0.28f : -0.08f), fly[i]) + wave + nod * 0.08f, yaw * 0.13f, 0);
		}
		add(head, mix(air, 0.28f - sit * 0.25f, 0.02f) + nod * 0.6f - s.jaw * 0.18f, yaw * 0.35f, 0);
		jaw.xRot += 0.06f + s.jaw * 0.6f + breath * 0.02f;

		// Tail: swings when it walks, trails when it flies, and curls round when it sits.
		float walk = s.walkAnimationPos * 0.3f / Math.max(0.5f, Mth.sqrt(s.size));
		float pace = s.walkAnimationSpeed * ground;
		float[] hang = {-0.28f, -0.14f, 0.04f, 0.1f, 0.12f, 0.08f, 0.05f, 0.03f};
		for (int i = 0; i < tail.length; i++) {
			float sway = Mth.sin(time * 0.045f - i * 0.45f) * (0.05f + 0.012f * i) + Mth.sin(walk - i * 0.5f) * 0.06f * pace;
			float whip = Mth.sin(beat - 0.9f - i * 0.55f) * 0.055f * power * air;
			add(tail[i], mix(air, hang[i] * (1 - sit) - sit * (i == 0 ? 0.1f : i == 1 ? -0.12f : 0), 0) + whip, sway + sit * 0.3f - air * s.roll * Mth.DEG_TO_RAD * 0.12f, 0);
		}

		for (Side side : sides) {
			legs(side, s, air, sit, walk, pace, beat, power);
			wings(side, air, beat, power, time, breath, sit);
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

	private static void legs(Side side, DragonRenderState s, float air, float sit, float walk, float pace, float beat, float power) {
		float phase = side.sign > 0 ? 0 : Mth.PI;
		float front = Mth.cos(walk + phase) * 0.75f * pace;
		float back = Mth.cos(walk + phase + Mth.PI * 0.85f) * 0.65f * pace;
		float liftFront = Math.max(0, -Mth.sin(walk + phase)) * 0.7f * pace;
		float liftBack = Math.max(0, -Mth.sin(walk + phase + Mth.PI * 0.85f)) * 0.6f * pace;
		float dangle = Mth.sin(beat - 0.8f) * 0.08f * power * air;
		// Sitting: elbows back and forearms ahead, haunches folded.
		add(side.arm, front + air * 0.95f + dangle + sit * 0.75f, 0, -side.sign * sit * 0.12f);
		add(side.forearm, -liftFront - air * 0.75f - sit * 1.6f, 0, 0);
		add(side.hand, liftFront * 0.6f + air * 0.8f + sit * 0.85f, 0, 0);
		add(side.thigh, back + air * 1.45f + dangle - sit * 0.75f, 0, -side.sign * sit * 0.2f);
		add(side.shin, liftBack - air * 0.35f + sit * 1.15f, 0, 0);
		add(side.foot, -liftBack * 0.6f + air * 0.95f - sit * 0.4f, 0, 0);
	}

	private static void wings(Side side, float air, float beat, float power, float time, float breath, float sit) {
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
