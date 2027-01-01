package net.livingseasons.client.dragon;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Build;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Gesture;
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
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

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
	protected final ModelPart saddle;
	/** The spines where people sit. A saddle for dragons covers them. */
	private final ModelPart ridge;
	private final ModelPart[] lids = new ModelPart[2];
	/** As many as the shape has: the elder dragon's are longer. */
	protected final ModelPart[] neck;
	protected final ModelPart[] tail;
	/** None for one without wings. The legs: hind left and right, and front left and right if it walks on four. */
	private final Wing[] wings;
	private final Leg[] legs;
	private final Sculpture sculpture;
	protected final Membrane[] skins;
	protected final Build build;
	protected final Rest rest;
	private final Map<String, ModelPart> finery = new HashMap<>();

	/** A wing, and how it is held. */
	protected static class Wing {
		final float sign;
		final ModelPart wing;
		final ModelPart mid;
		final ModelPart tip;
		/** Thin bones in the last part of the skin, if it has any that are more than painted on. */
		final ModelPart[] fingers = new ModelPart[2];
		final Membrane skin;
		Membrane.Fold folded;

		/** The tag tells one pair of wings from another. */
		Wing(ModelPart body, String tag, String side, float sign, Membrane skin) {
			this.skin = skin;
			this.sign = sign;
			wing = body.getChild("wing" + tag + "_" + side);
			mid = wing.getChild("mid" + tag + "_" + side);
			tip = mid.getChild("tip" + tag + "_" + side);
			ModelPart last = tip.getChild("sail" + tag + "3_" + side);
			for (int i = 0; i < 2; i++) {
				String name = "finger" + tag + i + "_" + side;
				fingers[i] = last.hasChild(name) ? last.getChild(name) : null;
			}
		}
	}

	/** A leg: shoulder or hip, elbow or knee, and the foot. */
	private record Leg(ModelPart upper, ModelPart lower, ModelPart foot, float sign) {
		static Leg of(ModelPart body, String upper, String lower, String foot, int side) {
			String end = side == 0 ? "_left" : "_right";
			ModelPart a = body.getChild(upper + end), b = a.getChild(lower + end);
			return new Leg(a, b, b.getChild(foot + end), side == 0 ? 1 : -1);
		}
	}

	/** How it holds itself when it does nothing: turns of the neck on the ground, low at a walk, and in the air, of the head, and of the tail. And the sizes that are needed to keep it out of the ground. */
	protected record Rest(float[] neck, float[] stalk, float[] neckFly, float head, float headStalk, float[] tail, Vector3f mouth, float[][] chin, float[] neckThick, float[] tailThick, float tailTip, float tailEnd) {
		static final Rest HATCHED = new Rest(new float[]{-0.55f, -0.45f, -0.05f, 0.35f, 0.45f}, new float[]{-0.06f, -0.24f, -0.12f, 0.14f, 0.2f}, new float[]{-0.12f, -0.1f, 0.02f, 0.08f, 0.1f}, 0.28f, 0.12f,
			new float[]{-0.24f, -0.12f, 0.04f, 0.1f, 0.12f, 0.06f, 0.03f, 0.01f}, new Vector3f(0, 2, -17), new float[][]{{-3, 2, -15}, {3, 2, -15}, {-4, 3, -5}, {4, 3, -5}, {-4, 3, 1}, {4, 3, 1}},
			new float[]{6.5f, 5}, new float[]{6.5f, 2.5f}, 18, 2);

		/** Reads what tools/dragon/build_species.py has written. */
		static Rest read(String file) {
			JsonObject r = shape(file).getAsJsonObject().getAsJsonObject("rest");
			float[] neck = floats(r.getAsJsonArray("neck")), stalk = neck.clone(), mouth = floats(r.getAsJsonArray("mouth"));
			for (int i = 0; i < stalk.length; i++) {
				stalk[i] *= 0.5f;
			}
			float[][] chin = new float[r.getAsJsonArray("chin").size()][];
			for (int i = 0; i < chin.length; i++) {
				chin[i] = floats(r.getAsJsonArray("chin").get(i).getAsJsonArray());
			}
			float head = r.get("head").getAsFloat();
			return new Rest(neck, stalk, floats(r.getAsJsonArray("neck_fly")), head, head * 0.5f, floats(r.getAsJsonArray("tail")), new Vector3f(mouth[0], mouth[1], mouth[2]), chin,
				floats(r.getAsJsonArray("neck_thick")), floats(r.getAsJsonArray("tail_thick")), r.get("tail_tip").getAsFloat(), r.get("tail_end").getAsFloat());
		}
	}

	public DragonModel(ModelPart root) {
		this(root, "model", "");
	}

	/** tags: one for each pair of wings. */
	protected DragonModel(ModelPart root, String file, String... tags) {
		this(root, skins(file, size(file)[0], size(file)[1], tags), sculpture(file, root), Build.HATCHED, Rest.HATCHED);
	}

	/** The skins of the wings are not part of any bone, because each of them hangs on several. So is the round skin of the rest. */
	protected DragonModel(ModelPart root, Membrane[] skins, Sculpture sculpture, Build build, Rest rest) {
		super(new ModelPart(cubes(skins, sculpture), Map.of("body", root.getChild("body"))));
		this.sculpture = sculpture;
		this.skins = skins;
		if (sculpture.ribs) {
			for (Membrane skin : skins) {
				skin.ribs = true;
			}
		}
		this.build = build;
		this.rest = rest;
		body = root.getChild("body");
		saddle = body.getChild("saddle");
		ridge = body.hasChild("ridge") ? body.getChild("ridge") : null;
		neck = chain(body, "neck");
		tail = chain(body, "tail");
		head = neck[neck.length - 1].getChild("head");
		jaw = head.getChild("jaw");
		lids[0] = head.getChild("lid_left");
		lids[1] = head.getChild("lid_right");
		wings = skins.length == 0 ? new Wing[0] : new Wing[]{new Wing(body, "", "left", 1, skins[0]), new Wing(body, "", "right", -1, skins[1])};
		legs = new Leg[build.legs()];
		for (int i = 0; i < legs.length; i++) {
			legs[i] = i < 2 ? Leg.of(body, "thigh", "shin", "foot", i) : Leg.of(body, "arm", "forearm", "hand", i - 2);
		}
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

	private static List<ModelPart.Cube> cubes(Membrane[] skins, Sculpture sculpture) {
		List<ModelPart.Cube> cubes = new ArrayList<>(List.of(skins));
		cubes.add(sculpture);
		return cubes;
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
		return create("model");
	}

	/** The bones of a dragon, for a texture of the size that its skin needs. */
	protected static LayerDefinition create(String file) {
		return create(file, size(file)[0], size(file)[1]);
	}

	/** Reads a shape that one of the tools in tools/dragon has written, whatever it belongs to. */
	public static LayerDefinition create(String file, int width, int height) {
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> parts = new HashMap<>();
		for (JsonElement element : read(file)) {
			JsonObject bone = element.getAsJsonObject();
			String name = bone.get("name").getAsString();
			CubeListBuilder cubes = CubeListBuilder.create();
			for (JsonElement e : name.startsWith("sail") ? new JsonArray() : bone.getAsJsonArray("boxes")) {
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
			parts.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(pivot[0], pivot[1], pivot[2], turn[0], turn[1], turn[2])));
		}
		return LayerDefinition.create(mesh, width, height);
	}

	/** The skins for the left and the right wing, for every tag of a pair of wings: "" and "b". */
	protected static Membrane[] skins(String file, int width, int height, String... tags) {
		Map<String, JsonObject> sails = new HashMap<>();
		for (JsonElement element : read(file)) {
			JsonObject bone = element.getAsJsonObject();
			if (bone.get("name").getAsString().startsWith("sail")) {
				sails.put(bone.get("name").getAsString(), bone.getAsJsonArray("boxes").get(0).getAsJsonObject());
			}
		}
		List<Membrane> skins = new ArrayList<>();
		for (String tag : tags) {
			for (int side = 0; side < 2; side++) {
				Membrane.Sheet[] sheets = new Membrane.Sheet[3];
				for (int i = 0; i < 3; i++) {
					// Both sides use the same picture.
					JsonObject box = sails.get("sail" + tag + (i + 1) + "_left");
					float[] at = floats(box.getAsJsonArray("at")), size = floats(box.getAsJsonArray("size")), uv = floats(box.getAsJsonArray("uv"));
					// Where the game would look for the lower face of this box.
					sheets[i] = new Membrane.Sheet(uv[0] + size[2] + size[0], uv[1], size[0], size[2], at[0], at[2]);
				}
				skins.add(new Membrane(sheets, width, height));
			}
		}
		return skins.toArray(Membrane[]::new);
	}

	/** The bones of a shape. It is not part of the resource packs, because they have to be the ones that this class moves. */
	static JsonArray read(String file) {
		JsonElement shape = shape(file);
		return shape.isJsonArray() ? shape.getAsJsonArray() : shape.getAsJsonObject().getAsJsonArray("bones");
	}

	/** The round skin that belongs to a shape. */
	protected static Sculpture sculpture(String file, ModelPart root) {
		int[] size = size(file);
		return new Sculpture(shape(file + "_skin").getAsJsonObject(), read(file), root, size[0], size[1]);
	}

	/** The size of the texture of a dragon. */
	static int[] size(String file) {
		float[] size = floats(shape(file + "_skin").getAsJsonObject().getAsJsonArray("size"));
		return new int[]{(int) size[0], (int) size[1]};
	}

	private static JsonElement shape(String file) {
		try (InputStream in = DragonModel.class.getResourceAsStream("/assets/livingseasons/dragon/" + file + ".json")) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new IllegalStateException("The shape of the dragon is missing from the mod's file", e);
		}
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

	/**
	 * Makes every bone of a chain turn to the side around the upright, and not around the one before it. Otherwise a tail
	 * that hangs down and curls round would come up again on the other side.
	 */
	private static void level(ModelPart[] chain, float body) {
		Matrix3f before = new Matrix3f().rotationX(body), now = new Matrix3f(), local = new Matrix3f();
		Vector3f turns = new Vector3f();
		float up = body, round = 0;
		for (ModelPart part : chain) {
			up += part.xRot;
			round += part.yRot;
			now.rotationY(round).rotateX(up);
			before.transpose(local).mul(now).getEulerAnglesZYX(turns);
			part.setRotation(turns.x, turns.y, turns.z + part.zRot);
			before.set(now);
		}
	}

	@Override
	public final void setupAnim(DragonRenderState s) {
		super.setupAnim(s);
		pose(s);
		skins(s);
		sculpture.follow();
	}

	private static final float[] NOT_DUCKED = new float[5];

	/** By how much more each bone of the neck bends down. */
	protected float[] ducked(DragonRenderState s) {
		return NOT_DUCKED;
	}

	/** The skins of the wings, once the bones are in their places. */
	protected void skins(DragonRenderState s) {
		for (Wing side : wings) {
			stretch(side, Mth.smoothstep(s.air), Dragon.swing(s.wing), s.beat, 0.8f, 1);
		}
	}

	/** Moves a stack that stands at the model onto its body. */
	void toBody(PoseStack stack) {
		body.translateAndRotate(stack);
	}

	/** Where its mouth is now, on a stack that stands at the model. */
	public Vector3f mouth(PoseStack stack) {
		stack.pushPose();
		body.translateAndRotate(stack);
		for (ModelPart part : neck) {
			part.translateAndRotate(stack);
		}
		head.translateAndRotate(stack);
		Vector3f at = stack.last().pose().transformPosition(rest.mouth.x / 16, rest.mouth.y / 16, rest.mouth.z / 16, new Vector3f());
		stack.popPose();
		return at;
	}

	protected void pose(DragonRenderState s) {
		String[] fine = FINERY.get(s.kind);
		finery.forEach((name, part) -> part.visible = belongs(name, fine));
		saddle.visible = s.saddled;
		if (ridge != null) {
			ridge.visible = s.look == null;
		}

		float air = Mth.smoothstep(s.air);
		float ground = 1 - air;
		float sit = Mth.smoothstep(s.lie) * ground;
		float haunch = Mth.smoothstep(s.haunch) * ground;
		float doze = Mth.smoothstep(s.doze) * ground;
		float time = s.ageInTicks;
		float breath = Mth.sin(time * 0.07f);
		float beat = Dragon.swing(s.wing);
		float power = s.beat;

		// The walk. At 0 the left hind foot comes down, then the left front one, and half a turn later the two on the right.
		float turn = s.stride * Mth.TWO_PI;
		float gait = s.gait * ground * (1 - sit) * (1 - haunch);
		float haste = s.haste;
		float low = s.carry * ground;
		float prowl = Math.max(gait, low) * (1 - s.jaw * (1 - low)) * (1 - 0.6f * s.childish);

		// The body rises against the beat of the wings, and lies down when it sits. Walking it sinks onto each front foot and leans over to the side that carries it.
		body.y += air * Dragon.dip(beat) * power + sit * build.lies() - ground * breath * 0.25f + ground * build.crouch() + gait * (0.6f + (0.9f + haste) * Mth.cos(2 * turn - 4.1f));
		body.x += gait * 1.4f * Mth.cos(turn - 2.9f);
		body.xRot += gait * (0.03f + 0.05f * haste * Mth.sin(2 * turn));
		body.yRot += gait * 0.07f * Mth.cos(turn - 1.57f);
		body.zRot += gait * (1 - 0.5f * haste) * 0.055f * Mth.cos(turn - 6);

		// On its haunches it sits up like a dog. And on a slope the body lies along the ground.
		float slope = s.slope * ground;
		body.y += haunch * build.sits() + s.sink * ground;
		body.xRot -= haunch * 0.55f + slope + build.stance() * (1 - haunch) * (1 - sit) * ground;
		body.zRot -= s.lean * ground;
		body.xRot -= s.rear * 0.3f;
		body.y -= s.rear * 2;

		// Neck: an S on the ground, low and reaching ahead at a walk, stretched out in the air.
		float yaw = s.yRot * Mth.DEG_TO_RAD * mix(air, 1, 0.6f) * (1 - doze);
		float nod = s.xRot * Mth.DEG_TO_RAD * mix(air, 1, 0.3f) * (1 - doze);
		// Asleep the neck lies on the ground, with the head at its side.
		float[] asleep = {0.27f, 0.1f, -0.04f, -0.16f, -0.17f};
		// The neck makes up for most of the turns of the body, so that the head at its end swings only a little.
		float held = body.yRot * 0.6f;
		float swayed = body.yRot - held;
		float bowed = 0;
		int first = Math.clamp(neck.length * 2 / 5, 1, 2);
		for (int i = 0; i < neck.length; i++) {
			float wave = Mth.sin(time * 0.05f - i * 0.6f) * 0.025f + air * Mth.sin(beat - i * 0.5f) * 0.05f * power;
			float weave = gait * 0.2f / neck.length * Mth.sin(turn - 1.2f - i * 0.75f);
			float bow = gait * 0.04f * Mth.cos(2 * turn - 4.6f - i * 0.5f);
			swayed += weave;
			bowed += bow;
			float up = Mth.lerp(prowl, share(rest.neck, i, neck.length), share(rest.stalk, i, neck.length));
			// While it sits or stands uphill the neck makes up for the turn of the body.
			up += sit * (i < first ? 0.28f : -0.08f) + (i < first ? haunch * 0.27f : 0) + slope * 0.7f / neck.length;
			up = Mth.lerp(doze, up, share(asleep, i, neck.length));
			// Before the eyes of its rider it holds its head lower, or they would see nothing else.
			float duck = share(ducked(s), i, neck.length);
			add(neck[i], duck + mix(air, up, share(rest.neckFly, i, neck.length)) + (wave + bow) * (1 - doze) + nod * 0.08f, yaw * 0.65f / neck.length + weave - (i == 0 ? held : 0) + doze * 1.6f / neck.length, 0);
		}
		level(neck, body.xRot);
		// The head keeps its eyes on the way while the neck moves under it.
		add(head, mix(air, Mth.lerp(doze, Mth.lerp(prowl, rest.head, rest.headStalk) - sit * 0.25f, 0), 0.02f) + nod * 0.6f - s.jaw * 0.18f - bowed * 0.8f, yaw * 0.35f - swayed * 0.8f, -body.zRot * 0.8f * (1 - doze));
		jaw.xRot += (0.06f + breath * 0.02f) * (1 - doze) + s.jaw * 0.6f;

		// Tail: a wave runs down it when it walks, it trails when it flies, and curls round when it sits.
		float[] lie = {0.35f, 0.1f, -0.15f, -0.3f, 0, 0, 0, 0};
		for (int i = 0; i < tail.length; i++) {
			float sway = Mth.sin(time * 0.045f - i * 0.45f) * (0.05f + 0.012f * i) * (1 - 0.7f * gait) + Mth.sin(turn - 2 - i * 0.6f) * (0.1f + 0.012f * i) * gait;
			float whip = Mth.sin(beat - 0.9f - i * 0.55f) * 0.055f * power * air;
			add(tail[i], mix(air, share(rest.tail, i, tail.length) * (1 - sit) * (1 - haunch) * (1 - 0.6f * haste * gait) - sit * share(lie, i, tail.length), 0) + whip + (i == 1 ? haunch * 0.5f : 0) + (i == 0 ? slope * 0.35f : 0), sway * (1 - 0.8f * doze) + sit * 0.3f * (1 + 0.35f * doze) + haunch * 0.24f - air * s.roll * Mth.DEG_TO_RAD * 0.12f, i == 0 ? -body.zRot * 0.7f : 0);
		}
		level(tail, body.xRot);

		for (int i = 0; i < legs.length; i++) {
			if (i < 2) {
				hind(legs[i], i, s, air, sit, haunch, gait, beat, power);
			} else {
				front(legs[i], i, s, air, sit, haunch, gait, beat, power);
			}
		}
		for (int i = 0; i < wings.length; i++) {
			Wing side = wings[i];
			wings(side, folded(), air, beat, power, time, breath);
			// The folded wings ride on the shoulders.
			if (legs.length == 4) {
				ModelPart arm = legs[2 + i].upper;
				side.wing.y += (arm.y - arm.getInitialPose().y()) * 0.6f;
			}
			side.wing.zRot += side.sign * gait * 0.07f * Mth.sin(turn - (side.sign > 0 ? 0 : Mth.PI));
		}
		childish(s.childish);
		gesture(s, ground);
		if (s.gesture == Gesture.SHUFFLE || s.gesture == Gesture.STRETCH) {
			// The folded wings are lifted. When it stretches they open halfway.
			float on = Mth.sin(Mth.PI * s.gestureAt) * ground;
			for (int i = 0; i < wings.length; i++) {
				lift(wings[i], s.gesture == Gesture.STRETCH ? on * 0.55f : on * 0.16f * (0.7f + 0.3f * Mth.sin(s.gestureAt * 25)));
			}
		}
		rise(s, ground);
		for (ModelPart lid : lids) {
			lid.visible = s.lids > 0.05f;
			lid.yScale = Math.max(0.05f, s.lids);
		}
	}

	/** The lowest corners of the jaw, in its own place. */
	protected float[][] chin() {
		return rest.chin;
	}

	/** How long the last bone of the tail is, with what it ends in. */
	protected float tailTip() {
		return rest.tailTip;
	}

	/** How far the end of the tail reaches down. */
	protected float tailEnd(DragonRenderState s) {
		return switch (FINERY.get(s.kind)[1]) {
			case "tail_fan" -> 10;
			case "tail_spikes" -> 6;
			default -> 2;
		};
	}

	/** The height of the ground at a distance from the first place where the dragon felt for it. Larger is lower, as in the model. */
	protected static float floor(float[] felt, float far) {
		float at = Math.clamp(far / Dragon.FEEL_STEP, 0, felt.length - 1.001f);
		// The ground comes nearer while it walks, so it counts a little before it is there.
		float next = Math.min(at + 0.6f, felt.length - 1.001f);
		int i = (int) at, k = (int) next;
		return GROUND - Math.max(Mth.lerp(at - i, felt[i], felt[i + 1]), Mth.lerp(next - k, felt[k], felt[k + 1]));
	}

	/** Places of the bones of a chain in the model, the last one is its end. */
	private static void places(ModelPart[] chain, Matrix4f from, Vector3f[] places, Matrix4f[] turned) {
		Matrix4f on = new Matrix4f(from);
		for (int i = 0; i < chain.length; i++) {
			hang(on, chain[i]);
			on.getTranslation(places[i]);
			turned[i].set(on);
		}
	}

	/** Goes on to the place of a part that hangs on this one. In pixels, unlike what the game does to draw it. */
	protected static Matrix4f hang(Matrix4f on, ModelPart part) {
		return on.translate(part.x, part.y, part.z).rotateZYX(part.zRot, part.yRot, part.xRot).scale(part.xScale, part.yScale, part.zScale);
	}

	private static float across(Vector3f a, Vector3f b) {
		return Mth.sqrt(Mth.square(a.x - b.x) + Mth.square(a.z - b.z));
	}

	/** Bends the neck and the tail up wherever they would go into the ground, however it stands and looks. The last thing to do to them. */
	private void rise(DragonRenderState s, float ground) {
		if (ground <= 0) {
			return;
		}
		Matrix4f trunk = hang(new Matrix4f(), body);
		int bones = neck.length;
		ModelPart[] chain = java.util.Arrays.copyOf(neck, bones + 1);
		chain[bones] = head;
		Vector3f[] at = new Vector3f[Math.max(chain.length, tail.length + 1)];
		Matrix4f[] turned = new Matrix4f[at.length];
		for (int i = 0; i < at.length; i++) {
			at[i] = new Vector3f();
			turned[i] = new Matrix4f();
		}
		float was = head.xRot;
		float[] old = new float[Math.max(bones, tail.length)];
		for (int i = 0; i < bones; i++) {
			old[i] = neck[i].xRot;
		}
		Vector3f corner = new Vector3f();
		for (int pass = 0; pass < 10; pass++) {
			places(chain, trunk, at, turned);
			// The joint that is deepest in the ground for the length of the neck before it.
			int worst = 0;
			float turn = 0, deep = 0, far = 0;
			for (int i = 1; i <= bones; i++) {
				far += across(at[i - 1], at[i]);
				float thick = Mth.lerp(i / (float) bones, rest.neckThick[0], rest.neckThick[1]);
				float in = at[i].y + thick - floor(s.before, far);
				float reach = reach(at, i);
				if (in > 0.05f && in / reach > turn) {
					worst = i;
					turn = in / reach;
				}
			}
			// The jaw hangs lower than the neck.
			Matrix4f jawAt = hang(new Matrix4f(turned[bones]), jaw);
			float tip = 0;
			for (float[] c : chin()) {
				jawAt.transformPosition(c[0], c[1], c[2], corner);
				float along = across(at[bones], corner);
				float in = corner.y - floor(s.before, far + along);
				if (in > deep) {
					deep = in;
					// Behind the joint it would only go deeper if the head was lifted.
					tip = c[2] < 0 ? Math.max(8, along) : 0;
				}
			}
			if (deep > 0.05f) {
				// The neck does one half of it and the head the other.
				turn = Math.max(turn, deep * (tip > 0 ? 0.6f : 1) / reach(at, bones));
				worst = bones;
				if (tip > 0) {
					head.xRot -= Math.min(0.3f, deep * 0.4f / tip);
				}
			}
			if (worst == 0) {
				break;
			}
			turn = Math.min(turn, 0.3f);
			for (int i = 0; i < worst; i++) {
				neck[i].xRot -= turn;
			}
			// The head goes on looking where it looked.
			(worst == bones ? head : neck[worst]).xRot += turn * worst;
		}
		for (int i = 0; i < bones; i++) {
			neck[i].xRot = Mth.lerp(ground, old[i], neck[i].xRot);
		}
		head.xRot = Mth.lerp(ground, was, head.xRot);

		for (int i = 0; i < tail.length; i++) {
			old[i] = tail[i].xRot;
		}
		for (int pass = 0; pass < 10; pass++) {
			places(tail, trunk, at, turned);
			turned[tail.length - 1].transformPosition(0, 0, tailTip(), at[tail.length]);
			int worst = 0;
			float turn = 0, far = 0;
			for (int i = 1; i <= tail.length; i++) {
				far += across(at[i - 1], at[i]);
				float thick = i == tail.length ? tailEnd(s) : Mth.lerp(i / (float) tail.length, rest.tailThick[0], rest.tailThick[1]);
				float in = at[i].y + thick - floor(s.behind, far);
				float reach = reach(at, i);
				if (in > 0.05f && in / reach > turn) {
					worst = i;
					turn = in / reach;
				}
			}
			if (worst == 0) {
				break;
			}
			turn = Math.min(turn, 0.3f);
			for (int i = 0; i < worst; i++) {
				tail[i].xRot += turn;
			}
			if (worst < tail.length) {
				tail[worst].xRot -= turn * worst;
			}
		}
		for (int i = 0; i < tail.length; i++) {
			tail[i].xRot = Mth.lerp(ground, old[i], tail[i].xRot);
		}
	}

	/** By how much a joint moves up when every bone before it turns a little. */
	private static float reach(Vector3f[] at, int joint) {
		float sum = 0;
		for (int i = 0; i < joint; i++) {
			sum += Math.max(3, across(at[i], at[joint]));
		}
		return sum;
	}

	/** Opens a folded wing by a part, without beating it. */
	private static void lift(Wing side, float t) {
		float k = side.sign;
		side.wing.yRot = Mth.lerp(t, side.wing.yRot, k * 0.1f);
		side.wing.zRot = Mth.lerp(t, side.wing.zRot, k * -0.9f);
		side.mid.yRot = Mth.lerp(t, side.mid.yRot, 0);
		side.mid.zRot = Mth.lerp(t, side.mid.zRot, k * 0.2f);
		side.tip.yRot = Mth.lerp(t, side.tip.yRot, k * -0.2f);
		side.tip.zRot = Mth.lerp(t, side.tip.zRot, k * 0.2f);
	}

	/** The small things that it does when it has nothing to do, see Gesture. */
	private void gesture(DragonRenderState s, float ground) {
		if (s.gesture == Gesture.NONE) {
			return;
		}
		float t = s.gestureAt, k = s.gestureSide;
		// It comes and goes softly.
		float on = Mth.smoothstep(Math.clamp(t * 4, 0, 1)) * Mth.smoothstep(Math.clamp((1 - t) * 4, 0, 1)) * ground;
		int bones = neck.length;
		switch (s.gesture) {
			case Gesture.TILT -> {
				head.zRot += k * 0.55f * on;
				head.yRot += k * 0.12f * on;
				neck[bones - 1].zRot += k * 0.12f * on;
			}
			case Gesture.YAWN -> {
				float wide = Mth.smoothstep(Math.clamp((t - 0.15f) * 4, 0, 1)) * Mth.smoothstep(Math.clamp((0.85f - t) * 5, 0, 1)) * ground;
				jaw.xRot += 0.85f * wide;
				head.xRot -= 0.35f * wide;
				for (int i = bones / 2; i < bones; i++) {
					neck[i].xRot -= 0.35f * wide / bones;
				}
			}
			case Gesture.SHAKE -> {
				// It runs from the head to the tail.
				float turn = t * Mth.TWO_PI * 5;
				head.zRot += 0.4f * on * Mth.sin(turn);
				for (int i = 0; i < bones; i++) {
					neck[i].zRot += 0.1f * on * Mth.sin(turn - (bones - i) * 0.5f);
				}
				body.zRot += 0.06f * on * Mth.sin(turn - 3);
				for (int i = 0; i < tail.length; i++) {
					tail[i].yRot += 0.12f * on * Mth.sin(turn - 4 - i * 0.6f);
				}
			}
			case Gesture.STRETCH -> {
				for (int i = 0; i < bones; i++) {
					neck[i].xRot += (i < 2 ? 0.2f : -0.05f) * on;
				}
				head.xRot -= 0.15f * on;
				tail[0].xRot += 0.35f * on;
				tail[1].xRot += 0.15f * on;
			}
			case Gesture.LOOK -> {
				float far = Mth.sin(t * Mth.TWO_PI) * k * ground;
				for (ModelPart part : neck) {
					part.yRot += 0.75f * far / bones;
				}
				head.yRot += 0.3f * far;
			}
			case Gesture.SNIFF -> {
				for (int i = 0; i < bones; i++) {
					neck[i].xRot += (i < bones / 2 ? 2.4f : -0.4f) * on / bones;
					neck[i].yRot += 0.35f * on * Mth.sin(t * Mth.TWO_PI) * k / bones;
				}
				head.xRot += (0.1f + 0.06f * Mth.sin(t * 60)) * on;
				jaw.xRot += 0.04f * on * (1 + Mth.sin(t * 60));
			}
			case Gesture.WAG, Gesture.GREET -> {
				for (int i = 0; i < tail.length; i++) {
					tail[i].yRot += 0.16f * on * Mth.sin(t * Mth.TWO_PI * 4 - i * 0.55f);
				}
				if (s.gesture == Gesture.GREET) {
					head.zRot += k * 0.4f * on;
					head.xRot -= 0.12f * on;
				}
			}
			default -> {
			}
		}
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

	private Foot step(DragonRenderState s, int leg, float gait) {
		float on = Mth.positiveModulo(s.stride + Dragon.legPhase(leg, s.haste), 1);
		float footing = Dragon.footing(s.haste);
		float reach = Dragon.strideLength(s.haste) * build.stride() * footing / 2 * s.ahead * gait;
		if (on < footing) {
			// It stands still on the ground, and the body goes over it. In the end the heel comes up.
			float t = on / footing;
			return new Foot(Mth.lerp(t, -reach, reach), 0, 0.5f * gait * Mth.smoothstep(Math.clamp((t - 0.7f) / 0.3f, 0, 1)));
		}
		// Quickly up, ahead in a bow, and heavily down.
		float t = (on - footing) / (1 - footing);
		float toes = t < 0.3f ? Mth.lerp(t / 0.3f, 0.5f, 0.95f) : t < 0.85f ? Mth.lerp(Mth.smoothstep((t - 0.3f) / 0.55f), 0.95f, -0.25f) : Mth.lerp((t - 0.85f) / 0.15f, -0.25f, 0);
		return new Foot(Mth.lerp(Mth.smoothstep(t), reach, -reach), gait * build.stride() * (6.5f + 2 * s.haste) * Mth.sin(Mth.PI * (float) Math.pow(t, 0.85)), gait * toes);
	}

	/** The height of the ground, and of the ankle above it, in the model. */
	private static final float GROUND = 24;

	/** The upper wing on the left (0) or on the right (1). */
	protected Wing upper(int side) {
		return wings[side];
	}

	private void front(Leg side, int leg, DragonRenderState s, float air, float sit, float haunch, float gait, float beat, float power) {
		Foot step = step(s, leg, gait), foot = s.rear <= 0 ? step : new Foot(step.back, step.up + 11 * s.rear, step.toes + 0.5f * s.rear);
		float dangle = Mth.sin(beat - 0.8f) * 0.08f * power;
		float stretch = s.gesture == Gesture.STRETCH ? Mth.smoothstep(Math.clamp(s.gestureAt * 4, 0, 1)) * Mth.smoothstep(Math.clamp((1 - s.gestureAt) * 4, 0, 1)) * (1 - air) : 0;
		// The shoulder blade goes ahead with the foot, and is pushed up when the leg carries the weight.
		float reach = Math.max(1, Dragon.strideLength(s.haste) * build.stride() * Dragon.footing(s.haste) / 2);
		side.upper.z += foot.back / reach * 2;
		side.upper.y += foot.up * 0.18f - gait * 1.1f * (1 - Math.min(1, Math.abs(foot.back) / reach));
		bend(side.upper, side.lower, side.foot, side.sign, s.stand[leg], -build.front() + (-sit * 7 + haunch * 2 + stretch * -7) * build.stride() + foot.back, foot, 1, air,
			1.3f + dangle, -1.45f, 1.15f);
	}

	private void hind(Leg side, int leg, DragonRenderState s, float air, float sit, float haunch, float gait, float beat, float power) {
		Foot foot = step(s, leg, gait);
		float dangle = Mth.sin(beat - 0.8f) * 0.08f * power;
		side.upper.zRot -= side.sign * (sit * 0.25f + haunch * 0.3f) * (1 - air);
		side.lower.zRot += side.sign * haunch * 0.3f * (1 - air);
		bend(side.upper, side.lower, side.foot, side.sign, s.stand[leg], build.hind() - (sit * 5 + haunch * 7) * build.stride() + foot.back, foot, -1, air,
			0.9f + dangle, 0.7f, 0.45f);
	}

	/** Bends a leg so that its foot comes to a place on the ground, which is so high here. The knee goes back for 1 and ahead for -1. In the air it takes the three turns given last. */
	private void bend(ModelPart upper, ModelPart lower, ModelPart foot, float sign, float high, float z, Foot step, float knee, float air, float flyUpper, float flyLower, float flyFoot) {
		float sin = Mth.sin(body.xRot);
		float cos = Mth.cos(body.xRot);
		float hipY = body.y + upper.y * cos - upper.z * sin + upper.x * Mth.sin(body.zRot);
		float hipZ = upper.y * sin + upper.z * cos - upper.x * Mth.sin(body.yRot);
		// With the toes down the ankle is lifted over them.
		float toY = GROUND - build.ankle() - high * (1 - air) - step.up - 9 * Math.max(0, Mth.sin(step.toes)) - hipY;
		float toZ = z - 6 * (1 - Mth.cos(step.toes)) - hipZ;
		float a = Mth.sqrt(lower.y * lower.y + lower.z * lower.z);
		float b = Mth.sqrt(foot.y * foot.y + foot.z * foot.z);
		float far = Math.clamp(Mth.sqrt(toY * toY + toZ * toZ), Math.abs(a - b) + 0.1f, a + b - 0.05f);
		float line = (float) Mth.atan2(toZ, toY);
		float first = line + knee * (float) Math.acos(Math.clamp((a * a + far * far - b * b) / (2 * a * far), -1, 1));
		float second = line - knee * (float) Math.acos(Math.clamp((b * b + far * far - a * a) / (2 * b * far), -1, 1));
		// Lying down, an elbow or a knee would go into the ground. It is put on the ground instead, and the foot in front of it.
		float room = toY + build.ankle() - 3.5f;
		if (a * Mth.cos(first) > room) {
			first = knee * (float) Math.acos(Math.clamp(room / a, -1, 1));
			second = -knee * (float) Math.acos(Math.clamp((toY - a * Mth.cos(first)) / b, -1, 1));
		}
		first -= (float) Mth.atan2(lower.z, lower.y);
		second -= (float) Mth.atan2(foot.z, foot.y);
		upper.xRot = mix(air, first - body.xRot, flyUpper);
		lower.xRot = mix(air, second - first, flyLower);
		foot.xRot = mix(air, step.toes - second, flyFoot);
		foot.zRot = -body.zRot * (1 - air);
	}

	/** Three turns, for the arm, the middle and the tip of a wing. */
	protected static final class Folded {
		final Vector3f wing, mid, tip;
		final Membrane.Fold skin;

		/** Takes the directions of the three bones on the left side: x away from the body, y down and z back. */
		Folded(Vector3f wing, Vector3f mid, Vector3f tip, Membrane.Fold skin) {
			this.wing = turns(wing);
			Matrix3f one = matrix(this.wing);
			this.mid = turns(one.transpose(new Matrix3f()).transform(new Vector3f(mid)));
			Matrix3f two = one.mul(matrix(this.mid));
			this.tip = turns(two.transpose(new Matrix3f()).transform(new Vector3f(tip)));
			this.skin = skin;
		}

		private static Matrix3f matrix(Vector3f turns) {
			return new Matrix3f().rotationZYX(turns.z, turns.y, turns.x);
		}

		/** The turns that point a bone, which runs along x, in a direction. */
		private static Vector3f turns(Vector3f to) {
			to.normalize();
			return new Vector3f(0, (float) Math.asin(Math.clamp(-to.z, -1, 1)), (float) Mth.atan2(to.y, to.x));
		}
	}

	/**
	 * Folded like the wing of a bird: the arm goes back along the flank, the middle comes ahead again over it to the
	 * shoulder, and from there the long fingers lie back over both of them, close together.
	 */
	private static final Folded FOLDED = new Folded(new Vector3f(0.17f, 0.14f, 0.97f), new Vector3f(0.1f, -0.24f, -0.96f), new Vector3f(0.045f, 0.13f, 0.99f),
		new Membrane.Fold(new Vector3f(0, 0.2f, 1), new Vector3f(0.05f, 0.35f, 0.94f), new Vector3f(0.05f, 0.6f, 0.8f), 0.6f, 0.36f, 0.6f, 0.62f));
	/** The lower pair of the elder dragon is folded under the upper one. */
	private static final Folded FOLDED_LOWER = new Folded(new Vector3f(0.2f, 0.05f, 0.97f), new Vector3f(0.06f, -0.12f, -0.99f), new Vector3f(0.0f, 0.1f, 0.99f),
		new Membrane.Fold(new Vector3f(0, 0.15f, 1), new Vector3f(0.02f, 0.25f, 0.96f), new Vector3f(0, 0.4f, 0.9f), 0.5f, 0.35f, 0.5f, 0.55f));

	/** How its wings lie when they are folded. */
	protected Folded folded() {
		return FOLDED;
	}

	/** The lower pair of wings. */
	protected static void lowerWings(Wing side, float air, float beat, float power, float time, float breath) {
		wings(side, FOLDED_LOWER, air, beat, power, time, breath);
	}

	private static void wings(Wing side, Folded folded, float air, float beat, float power, float time, float breath) {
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
		turn(side.wing, k, air, folded.wing, down * 0.1f * power, 0.12f - fold * 0.14f, flyZ);
		turn(side.mid, k, air, folded.mid, 0, -0.22f + fold * 0.45f, flyMidZ);
		turn(side.tip, k, air, folded.tip, 0, -0.16f - fold * 0.75f, flyTipZ);
		side.wing.zRot -= k * (1 - air) * breath * 0.015f;
		side.folded = folded.skin;
	}

	private static void turn(ModelPart part, float k, float air, Vector3f ground, float x, float y, float z) {
		part.xRot += air * x;
		part.yRot += k * mix(air, ground.y, y);
		part.zRot += k * mix(air, ground.z, z);
	}

	/** Stretches the skin over the bones of a wing. The last thing to do, when all bones are where they belong. */
	protected void stretch(Wing side, float air, float beat, float power, float rootLength, float lift) {
		PoseStack stack = new PoseStack();
		body.translateAndRotate(stack);
		Matrix4f trunk = new Matrix4f(stack.last().pose());
		side.wing.translateAndRotate(stack);
		Matrix4f wing = new Matrix4f(stack.last().pose());
		side.mid.translateAndRotate(stack);
		Matrix4f mid = new Matrix4f(stack.last().pose());
		side.tip.translateAndRotate(stack);
		Matrix4f tip = new Matrix4f(stack.last().pose());
		// The way down presses the skin up, and on the way up it hangs through.
		float puff = lift * (1.6f - 3.4f * Mth.cos(beat - 0.3f) * power);
		side.skin.stretch(trunk, wing, mid, tip, side.sign, air, side.folded, rootLength, puff, side.wing.zScale);
		Matrix3f in = tip.get3x3(new Matrix3f()).invert();
		for (int i = 0; i < 2; i++) {
			ModelPart finger = side.fingers[i];
			if (finger != null) {
				int cut = 2 + 2 * i;
				Vector3f way = in.transform(new Vector3f(side.skin.fingers[cut])).mul(side.sign);
				Vector3f turns = Folded.turns(way);
				finger.setRotation(0, turns.y, turns.z);
				finger.xScale = side.skin.lengths[cut] / side.wing.zScale;
			}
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
		if (tail.length > 0) {
			tail[0].z = tail[0].getInitialPose().z();
		}
		neck[0].z = neck[0].getInitialPose().z();
		for (Wing side : wings) {
			side.wing.xScale = side.wing.zScale = 1 - 0.38f * t;
		}
		for (Leg leg : legs) {
			leg.upper.xScale = leg.upper.zScale = 1 + 0.15f * t;
		}
		for (Map.Entry<String, ModelPart> e : finery.entrySet()) {
			if (!e.getKey().startsWith("tail")) {
				ModelPart horn = e.getValue();
				horn.xScale = horn.yScale = horn.zScale = 1 - 0.5f * t;
			}
		}
	}
}
