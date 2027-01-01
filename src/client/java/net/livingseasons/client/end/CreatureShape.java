package net.livingseasons.client.end;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** The shape of a creature as tools/end/build_creatures.py wrote it down, next to the skin that it painted for it. */
public final class CreatureShape {
	public final ModelPart root;
	/** How large it is in the world, for shapes that say so. */
	public final float scale;
	private final Map<String, ModelPart> parts = new java.util.LinkedHashMap<>();
	private final Map<String, String> parents = new HashMap<>();

	private CreatureShape(JsonObject json) {
		scale = json.has("scale") ? json.get("scale").getAsFloat() : 1;
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> made = new HashMap<>();
		for (JsonElement e : json.getAsJsonArray("parts")) {
			JsonObject part = e.getAsJsonObject();
			CubeListBuilder cubes = CubeListBuilder.create();
			for (JsonElement b : part.getAsJsonArray("boxes")) {
				JsonObject box = b.getAsJsonObject();
				JsonArray uv = box.getAsJsonArray("uv"), from = box.getAsJsonArray("from"), size = box.getAsJsonArray("size");
				cubes.texOffs(uv.get(0).getAsInt(), uv.get(1).getAsInt()).mirror(box.has("mirror"))
					.addBox(number(from, 0), number(from, 1), number(from, 2), number(size, 0), number(size, 1), number(size, 2), new CubeDeformation(box.has("grow") ? box.get("grow").getAsFloat() : 0));
			}
			JsonArray at = part.getAsJsonArray("at"), turn = part.getAsJsonArray("turn");
			PartDefinition parent = part.has("parent") ? made.get(part.get("parent").getAsString()) : mesh.getRoot();
			String name = part.get("name").getAsString();
			made.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(number(at, 0), number(at, 1), number(at, 2), number(turn, 0), number(turn, 1), number(turn, 2))));
		}
		root = LayerDefinition.create(mesh, json.get("width").getAsInt(), json.get("height").getAsInt()).bakeRoot();
		for (JsonElement e : json.getAsJsonArray("parts")) {
			JsonObject part = e.getAsJsonObject();
			String name = part.get("name").getAsString();
			if (part.has("parent")) {
				parents.put(name, part.get("parent").getAsString());
			}
			parts.put(name, (part.has("parent") ? parts.get(part.get("parent").getAsString()) : root).getChild(name));
		}
	}

	private static float number(JsonArray a, int i) {
		return a.get(i).getAsFloat();
	}

	public static CreatureShape read(String name) {
		try (Reader in = new InputStreamReader(Objects.requireNonNull(CreatureShape.class.getResourceAsStream("/assets/livingseasons/creatures/" + name + ".json")), StandardCharsets.UTF_8)) {
			return new CreatureShape(JsonParser.parseReader(in).getAsJsonObject());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	public ModelPart part(String name) {
		return Objects.requireNonNull(parts.get(name), name);
	}

	/** Every part by its name. */
	public Map<String, ModelPart> parts() {
		return parts;
	}

	public @Nullable String parent(String name) {
		return parents.get(name);
	}
}
