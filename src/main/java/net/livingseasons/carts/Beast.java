package net.livingseasons.carts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.util.List;
import java.util.Map;

/**
 * How long an animal is and what it can carry through the air. Read from {@code data/<any>/livingseasons/beasts/*.json},
 * so that a mod with dragons, or a data pack, can say it of its own:
 * <pre>{"beast": "some_mod:griffin", "length": 2.0, "lifts": 0.5}</pre>
 * The beast is an entity type or a #tag of them.
 *
 * @param length from chest to rump, for every block that its box is wide
 * @param lifts  how heavy a cage it can carry in flight, as a part of its own weight. 0 if it can't
 */
public record Beast(String beast, float length, float lifts) {
	/** For everyone without a file: most animals are a little longer than wide. */
	private static final Beast OTHER = new Beast("", 1.3f, 0);
	private static final Codec<Beast> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("beast").validate(Beast::checkName).forGetter(Beast::beast),
		Codec.floatRange(0.1f, 10).optionalFieldOf("length", OTHER.length).forGetter(Beast::length),
		Codec.floatRange(0, 10).optionalFieldOf("lifts", OTHER.lifts).forGetter(Beast::lifts)
	).apply(i, Beast::new));

	private static List<Beast> all = List.of();

	static void init() {
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LivingSeasons.id("beasts"),
			new SimpleJsonResourceReloadListener<Beast>(CODEC, FileToIdConverter.json("livingseasons/beasts")) {
				@Override
				protected void apply(Map<Identifier, Beast> read, ResourceManager manager, ProfilerFiller profiler) {
					all = List.copyOf(read.values());
				}
			});
	}

	private static DataResult<String> checkName(String name) {
		return Identifier.tryParse(name.startsWith("#") ? name.substring(1) : name) != null
			? DataResult.success(name) : DataResult.error(() -> "Not an entity type or tag: " + name);
	}

	/** Only the server knows the files. */
	static Beast of(Entity entity) {
		for (Beast b : all) {
			if (b.fits(entity)) {
				return b;
			}
		}
		return OTHER;
	}

	private boolean fits(Entity entity) {
		return beast.startsWith("#")
			? entity.is(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(beast.substring(1))))
			: Identifier.parse(beast).equals(EntityType.getKey(entity.getType()));
	}
}
