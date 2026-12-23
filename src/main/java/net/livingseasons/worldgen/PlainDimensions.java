package net.livingseasons.worldgen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A data pack kept in memory that gives a new world the game's own Nether or End where that was picked. Our terrain packs make new
 * worlds with our own land there. An existing world has its generators saved, so it never looks at this file.
 */
final class PlainDimensions implements PackResources {
	private static final Identifier PRESET = Identifier.withDefaultNamespace("worldgen/world_preset/normal.json");
	/** Generators as the game's own preset has them. */
	static final Map<String, String> GAME = Map.of(
		"minecraft:the_end", "{\"type\":\"minecraft:noise\",\"biome_source\":{\"type\":\"minecraft:the_end\"},\"settings\":\"minecraft:end\"}",
		"minecraft:the_nether", "{\"type\":\"minecraft:noise\",\"biome_source\":{\"type\":\"minecraft:multi_noise\",\"preset\":\"minecraft:nether\"},\"settings\":\"minecraft:nether\"}");

	private final byte[] preset;
	private final PackLocationInfo location = new PackLocationInfo("livingseasons/plain_dimensions",
			Component.literal("Living Seasons plain dimensions"), PackSource.BUILT_IN, Optional.empty());

	/** @param dimensions which of {@link #GAME} the world gets */
	PlainDimensions(List<PackResources> packs, List<String> dimensions) throws IOException {
		JsonObject json = RareBuildings.read(packs, PRESET);
		if (json == null) {
			throw new IOException("No " + PRESET);
		}
		for (String dimension : dimensions) {
			json.getAsJsonObject("dimensions").getAsJsonObject(dimension).add("generator", JsonParser.parseString(GAME.get(dimension)));
		}
		preset = json.toString().getBytes(StandardCharsets.UTF_8);
	}

	@Override
	public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
		return null;
	}

	@Override
	public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier id) {
		return type == PackType.SERVER_DATA && id.equals(PRESET) ? () -> new ByteArrayInputStream(preset) : null;
	}

	@Override
	public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
		if (type == PackType.SERVER_DATA && namespace.equals(PRESET.getNamespace()) && PRESET.getPath().startsWith(directory + "/")) {
			output.accept(PRESET, () -> new ByteArrayInputStream(preset));
		}
	}

	@Override
	public Set<String> getNamespaces(PackType type) {
		return type == PackType.SERVER_DATA ? Set.of(PRESET.getNamespace()) : Set.of();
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
