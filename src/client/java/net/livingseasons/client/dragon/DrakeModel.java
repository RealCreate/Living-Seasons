package net.livingseasons.client.dragon;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.livingseasons.LivingSeasons;
import net.livingseasons.dragon.Species;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A dragon from the wild. It moves as all of them do; here is what its feathers, quills, fans and ears do on the way. The shapes come from tools/dragon/species_shapes.py. */
public class DrakeModel extends DragonModel {
	/** Something loose, by the beginning of its name: how far it sways, and how far it opens or lies back. */
	private record Loose(ModelPart part, String kind, int number, float side) {
	}

	private static final List<String> KINDS = List.of("quill", "brush", "eartip", "ear", "mask", "crest", "frill", "train", "vane", "rudder", "tassel", "sunsail", "beard", "sapling", "plant", "hair", "horn", "root", "spur", "brow",
		"veil", "headplume", "headbplume", "gill", "wick", "rattle");

	private final List<Loose> loose = new ArrayList<>();
	private final ModelPart garden;

	public DrakeModel(ModelPart root, Species species) {
		this(root, species, DragonModel.size(species.id));
	}

	private DrakeModel(ModelPart root, Species species, int[] size) {
		super(root, species.flies() ? skins(species.id, size[0], size[1], "") : new Membrane[0], species.build(), Rest.read(species.id));
		find(species, root);
		garden = body.hasChild("garden") ? body.getChild("garden") : null;
	}

	/** The one for this species. Some move in ways of their own. */
	static DrakeModel of(ModelPart root, Species species) {
		return switch (species) {
			case CRAGBACK -> new CragbackModel(root);
			case EMBERLASH -> new EmberlashModel(root);
			case TWINREED -> new TwinreedModel(root);
			default -> new DrakeModel(root, species);
		};
	}

	static ModelLayerLocation layer(Species species) {
		return new ModelLayerLocation(LivingSeasons.id(species.id), "main");
	}

	static LayerDefinition create(Species species) {
		int[] size = DragonModel.size(species.id);
		return create(species.id, size[0], size[1]);
	}

	private void find(Species species, ModelPart root) {
		Map<String, ModelPart> parts = new HashMap<>();
		for (JsonElement element : read(species.id)) {
			JsonObject bone = element.getAsJsonObject();
			String name = bone.get("name").getAsString();
			ModelPart part = (bone.has("parent") ? parts.get(bone.get("parent").getAsString()) : root).getChild(name);
			parts.put(name, part);
			for (String kind : KINDS) {
				if (name.startsWith(kind)) {
					loose.add(new Loose(part, kind, loose.size(), name.endsWith("_right") ? -1 : 1));
					break;
				}
			}
		}
	}

	@Override
	protected void pose(DragonRenderState state) {
		super.pose(state);
		DrakeState s = (DrakeState) state;
		float air = Mth.smoothstep(s.air), time = s.ageInTicks, race = s.gait * s.haste;
		float wind = Math.max(air, 0.6f * race);
		if (garden != null) {
			garden.visible = s.garden && s.childish < 0.3f;
		}
		for (Loose l : loose) {
			ModelPart p = l.part;
			PartPose at = p.getInitialPose();
			float slow = Mth.sin(time * 0.055f + l.number * 1.7f), quick = Mth.sin(time * 0.55f + l.number * 1.1f) * wind;
			switch (l.kind) {
				case "quill" -> {
					// A mane that lies closer in the wind, and stands up in anger.
					p.xRot += 0.04f * slow + 0.05f * quick - 0.22f * wind + 0.45f * s.jaw;
				}
				case "brush", "tassel", "wick" -> p.yRot += 0.07f * slow + 0.08f * quick;
				case "ear" -> {
					p.xRot += 0.05f * slow - 0.4f * wind;
					p.yRot += l.side * (0.12f * (float) Math.pow(Math.max(0, Mth.sin(time * 0.021f + l.side)), 12) - 0.15f * s.doze);
				}
				case "headplume", "headbplume" -> p.xRot += 0.05f * slow - 0.35f * wind + 0.3f * s.jaw;
				case "gill" -> p.yRot += l.side * (0.07f * slow - 0.3f * wind + 0.35f * s.jaw);
				case "rattle" -> p.yRot += 0.03f * slow + 0.12f * s.jaw * Mth.sin(time * 2.4f + l.number);
				case "eartip" -> p.xRot += 0.08f * slow + 0.08f * quick;
				case "mask" -> p.yRot += l.side * (0.05f * slow - 0.25f * wind);
				case "frill" -> {
					// Folded back until it threatens.
					float open = Math.clamp(0.25f + 0.75f * s.jaw + 0.06f * slow, 0, 1);
					p.yRot = l.side * Mth.lerp(open, 0.12f, 1.15f);
					p.yScale = 0.65f + 0.35f * open;
				}
				case "train", "vane", "rudder", "veil" -> {
					// The fan of the tail is closed on the ground and opens to steer.
					float open = Mth.lerp(air, l.kind.equals("train") || l.kind.equals("veil") ? 0.3f : 0.55f, 1 + 0.15f * Mth.sin(time * 0.09f));
					p.yRot = at.yRot() * open;
					p.xRot += 0.03f * slow + 0.04f * quick;
					p.zRot -= air * s.roll * Mth.DEG_TO_RAD * 0.35f;
				}
				case "crest" -> p.yRot += 0.03f * slow - air * s.roll * Mth.DEG_TO_RAD * 0.5f;
				case "sunsail" -> {
					p.yScale = 1 - 0.28f * race - 0.35f * Mth.smoothstep(s.doze) + 0.015f * slow;
					p.zRot += 0.02f * slow;
				}
				case "beard" -> p.xRot += 0.05f * slow - jaw.xRot * 0.5f;
				case "sapling" -> p.zRot += 0.025f * slow;
				case "plant" -> p.xRot += 0.06f * slow;
				case "hair" -> p.xRot += 0.06f * slow + 0.06f * quick;
				default -> p.xScale = p.yScale = p.zScale = 1 - 0.5f * s.childish;
			}
		}
	}
}
