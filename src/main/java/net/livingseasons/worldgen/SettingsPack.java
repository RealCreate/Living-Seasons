package net.livingseasons.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A data pack kept in memory that sits right above Living Worlds 2 and changes the numbers a world's settings ask for.
 * It is made again from the settings every time a world loads, out of the running version's own files, so a world with
 * custom settings can move to a newer Minecraft version like any other.
 */
final class SettingsPack implements PackResources {
	private static final String DENSITY = "worldgen/density_function/overworld/";
	private static final int MIN_Y = -64;
	/** Mountains keep their shape and are squeezed or stretched above this height, see terrain_v2.py. */
	static final double FIXED_BELOW = 90, DEFAULT_PEAK = 455;

	/** Beds of flowers in our own biomes, and what grows there instead in a world with the blocks of Biomes O' Plenty. */
	private static final Map<String, String> PLENTY_FLOWERS = Map.of("lavender", "lavender", "heather", "violet", "violet_flowers", "violet",
			"blue_flowers", "glowflower", "bluebells", "blue_hydrangea", "daisies", "white_petals", "poppies", "orange_cosmos");

	private final PackResources base;
	private final Map<Identifier, byte[]> files = new HashMap<>();
	private final PackLocationInfo location = new PackLocationInfo("livingseasons/world_settings",
			Component.literal("Living Seasons world settings"), PackSource.BUILT_IN, Optional.empty());

	SettingsPack(PackResources base, WorldSettings s) throws IOException {
		this.base = base;
		number("mountain_height", 3.1 * s.mountainHeight);
		number("river_band", 0.009 * s.riverWidth);
		number("river_band_low", -0.009 * s.riverWidth);
		number("height_scale", heightScale(s.worldTop));
		// Vanilla is 0.27; higher means less open space.
		number("cave_bias", 0.2 + 0.1 * (1 - s.caveSize));
		scale(vanilla(DENSITY + "continents.json"), 1 / s.continentSize);
		if (s.mountainSteepness < 1 && s.slopeShapes >= 2) {
			gentleSlopes(s);
		} else {
			scale(LivingSeasons.id(DENSITY + "v2/ridges_raw.json"), s.mountainSteepness);
		}
		if (s.riverShapes >= 2) {
			rivers(s);
		}
		scale(LivingSeasons.id(DENSITY + "v2/temperature_raw.json"), 1 / s.biomeSize);
		scale(vanilla(DENSITY + "vegetation.json"), 1 / s.biomeSize);
		// 26.1 and 26.2 keep these inside the noise settings, later versions in their own files.
		Identifier noiseId = vanilla("worldgen/noise_settings/overworld.json");
		JsonObject noise = read(noiseId).getAsJsonObject();
		if (noise.getAsJsonObject("noise_router").get("vegetation") instanceof JsonObject vegetation) {
			scale(vegetation, 1 / s.biomeSize);
		}
		int top = s.worldTop + 1;
		noise.getAsJsonObject("noise").addProperty("height", top - MIN_Y);
		moveTop(noise, top);
		put(noiseId, noise);
		for (String name : new String[]{"depth", "final_density", "preliminary_surface_level"}) {
			Identifier id = vanilla(DENSITY + name + ".json");
			JsonElement json = read(id);
			if (json != null) {
				moveTop(json, top);
				put(id, json);
			}
		}
		if (s.reliefShapes >= 1) {
			hillsides(s);
		}
		Identifier dimensionId = vanilla("dimension_type/overworld.json");
		JsonObject dimension = read(dimensionId).getAsJsonObject();
		dimension.addProperty("height", top - MIN_Y);
		dimension.addProperty("logical_height", top - MIN_Y);
		put(dimensionId, dimension);
		if (WorldgenBlocks.usePlenty()) {
			plentyFlowers();
		}
	}

	/**
	 * Other functions for the mountains, see gentle_functions in terrain_v2.py. The higher the mountains of this world are,
	 * the wider they get, so that a high build limit does not make them steep again.
	 */
	private void gentleSlopes(WorldSettings s) throws IOException {
		double high = Math.max(1, s.mountainHeight * heightScale(s.worldTop));
		double valleys = 1.2 * Math.pow(high, 0.9);
		double crests = 1.3 * Math.pow(high, 1.2);
		number("gentle_river", valleys - 0.9);
		// No ragged peaks.
		put(vanilla(DENSITY + "jaggedness.json"), new JsonPrimitive(0.0));
		scale(LivingSeasons.id(DENSITY + "v2/gentle/continents.json"), 1 / s.continentSize);
		// Their edges get wider too.
		scale(LivingSeasons.id(DENSITY + "v2/gentle/massifs.json"), 1 / (s.slopeShapes >= 3 ? Math.pow(high, 0.6) : high));
		for (String name : new String[] {"ridges_raw", "ridges_banded", "mountain_mask", "mountains", "highland", "erosion", "factor"}) {
			JsonElement json = read(LivingSeasons.id(DENSITY + "v2/gentle/" + name + ".json"));
			if (name.equals("ridges_raw")) {
				scale(json, s.mountainSteepness / valleys);
			} else if (name.equals("mountains") || name.equals("highland")) {
				scale(json, 1 / crests);
			}
			put(name.equals("factor") ? vanilla(DENSITY + "factor.json") : LivingSeasons.id(DENSITY + "v2/" + name + ".json"), json);
		}
		if (s.slopeShapes >= 3) {
			pointedPeaks(s);
		}
	}

	/** Summits with a tip on top of soft foothills, see PeakNetwork. Their feet are as wide as the summits are high. */
	private void pointedPeaks(WorldSettings s) throws IOException {
		double height = Math.min(3, 2.7 * s.mountainHeight);
		number("mountain_height", height);
		number("coast_rise", 5.5 / Math.pow(Math.max(1, height / 2.7 * heightScale(s.worldTop)), 0.8));
		double foot = 4.0 * 128 * height * Math.max(0.5, heightScale(s.worldTop)) * 0.7 / s.mountainSteepness;
		for (String name : new String[] {"mountain_mask", "mountains", "natural_land"}) {
			JsonObject json = read(LivingSeasons.id(DENSITY + "v2/peaks/" + name + ".json")).getAsJsonObject();
			if (name.equals("mountain_mask")) {
				JsonObject peaks = json.getAsJsonObject("input");
				peaks.addProperty("foot", foot);
				peaks.addProperty("spacing", Math.max(500, 0.58 * foot));
			}
			put(LivingSeasons.id(DENSITY + "v2/" + name + ".json"), json);
		}
	}

	/** Rivers that join each other and reach the sea, in valleys as wide as the slopes ask for. */
	private void rivers(WorldSettings s) throws IOException {
		// Gentle slopes rise by about 0.6 blocks a block beside a river.
		double reach = s.mountainSteepness < 1 ? 720 * Math.max(0.6, heightScale(s.worldTop)) * 0.7 / s.mountainSteepness : 330 / s.mountainSteepness;
		Identifier id = LivingSeasons.id(DENSITY + "v2/rivers/valley.json");
		JsonObject json = read(id).getAsJsonObject(), rivers = json.getAsJsonObject("input");
		rivers.addProperty("spacing", 500 * Math.pow(s.continentSize, 0.7));
		rivers.addProperty("reach", reach);
		rivers.addProperty("width", s.riverWidth);
		if (s.riverShapes >= 3) {
			rivers.addProperty("mountains", LivingSeasons.id("overworld/v2/rivers/" + (s.mountainSteepness < 1 && s.slopeShapes >= 3 ? "peaks" : "mountains")).toString());
		}
		put(id, json);
		put(LivingSeasons.id(DENSITY + "v2/ridges.json"), read(LivingSeasons.id(DENSITY + "v2/rivers/ridges.json")));
	}

	/** Gullies, ledges, uneven steps and bare rock on hillsides, see Relief. */
	private void hillsides(WorldSettings s) throws IOException {
		JsonObject offset = read(LivingSeasons.id(DENSITY + "v2/relief/offset.json")).getAsJsonObject();
		// Under a low build limit mountains are squeezed, and so is this. Slopes that are not gentle have less need of it.
		offset.getAsJsonObject("input").addProperty("strength", Math.min(1, heightScale(s.worldTop)) * (s.mountainSteepness < 1 ? 1 : 0.7));
		put(LivingSeasons.id(DENSITY + "v2/offset.json"), offset);
		Identifier id = vanilla(DENSITY + "final_density.json");
		// Not read(): the build limit has already changed it.
		JsonElement density = JsonParser.parseString(new String(files.get(id), StandardCharsets.UTF_8));
		if (!roughen(density)) {
			throw new IOException("No place for uneven steps in " + id);
		}
		put(id, density);
		for (String name : new String[] {"biome_surface", "under_biome_surface"}) {
			Identifier rule = vanilla("worldgen/material_rule/overworld/" + name + ".json");
			JsonElement ground = read(rule);
			bareRock(ground);
			put(rule, ground);
		}
	}

	/** Adds the bumps after the game has worked out the density between the corners of its cells, which would smooth them away. */
	private static boolean roughen(JsonElement json) {
		if (!(json instanceof JsonObject o)) {
			return false;
		}
		if (is(o, "minecraft:squeeze")) {
			JsonObject sum = new JsonObject();
			sum.addProperty("type", "minecraft:add");
			sum.add("left", o.get("input"));
			sum.addProperty("right", LivingSeasons.id("overworld/v2/relief/bumps").toString());
			o.add("input", sum);
			return true;
		}
		for (JsonElement inner : o.asMap().values()) {
			if (roughen(inner)) {
				return true;
			}
		}
		return false;
	}

	/** Rock shows in patches instead of on north and east sides, and the granite of the Dragon Blood Hills is mixed with other ground. */
	private static void bareRock(JsonElement json) {
		if (json instanceof JsonArray a) {
			a.forEach(SettingsPack::bareRock);
		} else if (json instanceof JsonObject o) {
			if (o.get("if_true") instanceof JsonObject when && is(when, "minecraft:steep") && o.get("then_run") instanceof JsonObject rock
					&& rock.get("result_state") instanceof JsonPrimitive block && block.getAsString().equals("minecraft:granite")) {
				JsonArray mix = new JsonArray();
				mix.add(patch(-9, -0.22, "minecraft:stone"));
				mix.add(patch(0.12, 0.3, "minecraft:coarse_dirt"));
				mix.add(rock);
				JsonObject all = new JsonObject();
				all.addProperty("type", "minecraft:sequence");
				all.add("sequence", mix);
				o.add("then_run", all);
			}
			if (is(o, "minecraft:steep")) {
				o.addProperty("type", LivingSeasons.id("hillside").toString());
			}
			o.asMap().values().forEach(SettingsPack::bareRock);
		}
	}

	/** A block where a noise has values between these. */
	private static JsonObject patch(double from, double to, String block) {
		JsonObject noise = new JsonObject(), then = new JsonObject(), rule = new JsonObject();
		noise.addProperty("type", "minecraft:noise_threshold");
		noise.addProperty("noise", "minecraft:surface");
		noise.addProperty("min_threshold", from);
		noise.addProperty("max_threshold", to);
		then.addProperty("type", "minecraft:block");
		then.addProperty("result_state", block);
		rule.addProperty("type", "minecraft:condition");
		rule.add("if_true", noise);
		rule.add("then_run", then);
		return rule;
	}

	private static boolean is(JsonObject o, String type) {
		return o.get("type") instanceof JsonPrimitive p && p.getAsString().equals(type);
	}

	private void plentyFlowers() throws IOException {
		for (Map.Entry<String, String> bed : PLENTY_FLOWERS.entrySet()) {
			Identifier flower = Identifier.fromNamespaceAndPath("biomesoplenty", bed.getValue()), id = LivingSeasons.id("worldgen/feature/" + bed.getKey() + ".json");
			if (read(id) instanceof JsonObject feature && BuiltInRegistries.BLOCK.containsKey(flower)) {
				JsonObject block = new JsonObject();
				block.addProperty("id", flower.toString());
				feature.add("to_place", block);
				put(id, feature);
			}
		}
	}

	/**
	 * How high the highest peaks reach under a build limit. Vanilla's top slide starts 40 blocks under the limit, so they
	 * stay below that. Worlds depend on these numbers: 319 gives 279, 511 gives 455 and 703 gives 663.
	 */
	static double peak(int worldTop) {
		int top = Math.min(worldTop, WorldSettings.TALLEST_TERRAIN_TOP);
		if (top <= WorldSettings.DEFAULT_TOP) {
			return DEFAULT_PEAK + (top - WorldSettings.DEFAULT_TOP) * (DEFAULT_PEAK - 279) / (WorldSettings.DEFAULT_TOP - WorldSettings.VANILLA_TOP);
		}
		return Math.min(top - 40, DEFAULT_PEAK + (top - WorldSettings.DEFAULT_TOP) * 208.0 / 192);
	}

	/** How much the land above {@link #FIXED_BELOW} is squeezed or stretched. */
	static double heightScale(int worldTop) {
		return (peak(worldTop) - FIXED_BELOW) / (DEFAULT_PEAK - FIXED_BELOW);
	}

	private static Identifier vanilla(String path) {
		return Identifier.withDefaultNamespace(path);
	}

	private void number(String name, double value) {
		put(LivingSeasons.id(DENSITY + "v2/setting/" + name + ".json"), new JsonPrimitive(value));
	}

	private void put(Identifier id, JsonElement json) {
		files.put(id, json.toString().getBytes(StandardCharsets.UTF_8));
	}

	private @Nullable JsonElement read(Identifier id) throws IOException {
		IoSupplier<InputStream> in = base.getResource(PackType.SERVER_DATA, id);
		if (in == null) {
			return null;
		}
		try (Reader reader = new InputStreamReader(in.get(), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader);
		}
	}

	private void scale(Identifier id, double factor) throws IOException {
		JsonElement json = read(id);
		if (json != null && factor != 1) {
			scale(json, factor);
			put(id, json);
		}
	}

	private static void scale(JsonElement json, double factor) {
		if (json instanceof JsonObject o) {
			if (o.has("xz_scale")) {
				o.addProperty("xz_scale", o.get("xz_scale").getAsDouble() * factor);
			}
			o.asMap().values().forEach(v -> scale(v, factor));
		}
	}

	/** Moves everything that build_worldgen_v2.py's move_top placed for the default build limit. */
	private static void moveTop(JsonElement json, int top) {
		int old = WorldSettings.DEFAULT_TOP + 1;
		if (json instanceof JsonArray a) {
			a.forEach(e -> moveTop(e, top));
		} else if (json instanceof JsonObject o) {
			String from = o.has("from_coordinate") ? "from_coordinate" : "from_y", to = o.has("to_coordinate") ? "to_coordinate" : "to_y";
			if (is(o, to, old) && is(o, "from_value", 1.5)) {
				o.addProperty(to, top);
				o.addProperty("to_value", 1.5 - 3.0 * (top - MIN_Y) / 384);
			} else if (is(o, from, old - 40) && is(o, to, old - 16)) {
				o.addProperty(from, top - 40);
				o.addProperty(to, top - 16);
			}
			if (o.get("upper_bound") instanceof JsonObject bound && is(bound, "max", old - 1)) {
				bound.addProperty("max", top - 1.0);
			}
			o.asMap().values().forEach(v -> moveTop(v, top));
		}
	}

	private static boolean is(JsonObject o, String key, double value) {
		return o.get(key) instanceof JsonPrimitive p && p.isNumber() && Math.abs(p.getAsDouble() - value) < 1e-6;
	}

	@Override
	public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
		return null;
	}

	@Override
	public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier id) {
		byte[] bytes = type == PackType.SERVER_DATA ? files.get(id) : null;
		return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
	}

	@Override
	public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
		if (type == PackType.SERVER_DATA) {
			files.forEach((id, bytes) -> {
				if (id.getNamespace().equals(namespace) && id.getPath().startsWith(directory + "/")) {
					output.accept(id, () -> new ByteArrayInputStream(bytes));
				}
			});
		}
	}

	@Override
	public Set<String> getNamespaces(PackType type) {
		return type == PackType.SERVER_DATA ? Set.of("minecraft", LivingSeasons.MOD_ID) : Set.of();
	}

	@Override
	public <T> @Nullable T getMetadataSection(MetadataSectionType<T> type) {
		return null;
	}

	@Override
	public PackLocationInfo location() {
		return location;
	}

	@Override
	public void close() {
	}
}
