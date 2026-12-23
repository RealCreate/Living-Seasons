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
 * A data pack kept in memory that gives a new world the game's own Nether or End instead of ours. Only the world preset
 * decides that, and only while a world is made, so our files for them can stay loaded.
 */
final class GameDimensions implements PackResources {
	private static final Identifier PRESET = Identifier.withDefaultNamespace("worldgen/world_preset/normal.json");
	/** How the game's own preset describes them. */
	private static final Map<String, String> GENERATORS = Map.of(
		"minecraft:the_end", "{'type': 'minecraft:noise', 'biome_source': {'type': 'minecraft:the_end'}, 'settings': 'minecraft:end'}",
		"minecraft:the_nether", "{'type': 'minecraft:noise', 'biome_source': {'type': 'minecraft:multi_noise', 'preset': 'minecraft:nether'}, 'settings': 'minecraft:nether'}");

	private final Map<Identifier, byte[]> files = new HashMap<>();
	private final PackLocationInfo location = new PackLocationInfo("livingseasons/game_dimensions",
			Component.literal("Minecraft's own dimensions"), PackSource.BUILT_IN, Optional.empty());

	/** @param dimensions which ones are the game's */
	GameDimensions(List<PackResources> packs, List<String> dimensions) throws IOException {
		JsonObject preset = read(packs, PRESET);
		if (preset != null) {
			for (String name : dimensions) {
				preset.getAsJsonObject("dimensions").getAsJsonObject(name).add("generator", JsonParser.parseString(GENERATORS.get(name).replace('\'', '"')));
			}
			files.put(PRESET, preset.toString().getBytes(StandardCharsets.UTF_8));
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
