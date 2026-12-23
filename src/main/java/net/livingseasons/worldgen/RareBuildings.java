package net.livingseasons.worldgen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.livingseasons.LivingSeasons;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A data pack kept in memory that moves the rare buildings on the land and the sea monuments closer together, as much as
 * {@link WorldSettings#rareBuildings} asks for. It starts from the files that the world would use without it, so data
 * packs that change them still count. Villages, and what lies underground, keep their distances.
 *
 * <p>Worlds depend on these numbers: a change would move the buildings in land that is not explored yet.
 */
final class RareBuildings implements PackResources {
	private static final String MONUMENTS = "betteroceanmonuments:ocean_monument";
	/** YUNG's own versions stand next to the ones they replace; a world only uses one of the two. */
	private static final List<Identifier> SETS = List.of("minecraft:pillager_outposts", "minecraft:desert_pyramids", "minecraft:jungle_temples",
			"minecraft:igloos", "minecraft:swamp_huts", "minecraft:ocean_monuments", "minecraft:woodland_mansions", "betterdeserttemples:desert_temples",
			"betterjungletemples:jungle_temples", "betterwitchhuts:witch_hut", "betterwitchhuts:witch_circle", MONUMENTS).stream().map(Identifier::parse).toList();
	/** Chunks between a village and a building that does not keep its distance by itself, where there are more than usual. */
	private static final int FROM_VILLAGES = 5;

	private final Map<Identifier, byte[]> files = new HashMap<>();
	private final PackLocationInfo location = new PackLocationInfo("livingseasons/rare_buildings",
			Component.literal("Living Seasons rare buildings"), PackSource.BUILT_IN, Optional.empty());

	RareBuildings(List<PackResources> packs, double howMany) throws IOException {
		for (Identifier set : SETS) {
			Identifier file = set.withPath("worldgen/structure_set/" + set.getPath() + ".json");
			JsonObject json = read(packs, file);
			if (json == null || !(json.get("placement") instanceof JsonObject placement) || !placement.has("spacing") || !placement.has("separation")) {
				continue;
			}
			if (set.toString().equals(MONUMENTS)) {
				// YUNG's stand much further apart than the game's, which would leave few places for a guardian farm.
				placement.addProperty("spacing", 32);
				placement.addProperty("separation", 5);
			}
			double closer = 1 / Math.sqrt(howMany);
			int spacing = Math.max(2, (int) Math.round(placement.get("spacing").getAsInt() * closer));
			placement.addProperty("spacing", spacing);
			placement.addProperty("separation", Math.min(spacing - 1, (int) Math.round(placement.get("separation").getAsInt() * closer)));
			// The game keeps clear of every place where a village could be, also where there is none. At sea that is no use.
			if (howMany > 1 && !set.toString().equals(MONUMENTS) && !set.getPath().equals("ocean_monuments") && !placement.has("exclusion_zone") && !placement.has("enhanced_exclusion_zone")) {
				JsonObject zone = new JsonObject();
				zone.addProperty("other_set", "minecraft:villages");
				zone.addProperty("chunk_count", FROM_VILLAGES);
				placement.add("exclusion_zone", zone);
			}
			files.put(file, json.toString().getBytes(StandardCharsets.UTF_8));
		}
	}

	/** The file as the highest of the packs has it. */
	private static @Nullable JsonObject read(List<PackResources> packs, Identifier file) throws IOException {
		for (PackResources pack : packs.reversed()) {
			IoSupplier<InputStream> in = pack.getResource(PackType.SERVER_DATA, file);
			if (in != null) {
				try (Reader reader = new InputStreamReader(in.get(), StandardCharsets.UTF_8)) {
					return JsonParser.parseReader(reader).getAsJsonObject();
				}
			}
		}
		LivingSeasons.LOGGER.debug("No file {}", file);
		return null;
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
		return type == PackType.SERVER_DATA ? files.keySet().stream().map(Identifier::getNamespace).collect(Collectors.toSet()) : Set.of();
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
