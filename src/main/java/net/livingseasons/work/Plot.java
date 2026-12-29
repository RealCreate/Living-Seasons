package net.livingseasons.work;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.worldgen.villages.Blueprint.Drawing;
import net.livingseasons.worldgen.villages.Blueprint.Spot;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Something that is being built.
 *
 * @param chest   where the builder's chest stands, which is also its name
 * @param columns how many columns of ground are level already
 * @param parts   how many blocks of the drawing are up
 * @param given   how much of each material has been brought, in the order of {@link Stuff}
 */
record Plot(String town, BlockPos chest, Spot spot, BoundingBox box, int columns, int parts, List<Integer> given) {
	private static final Codec<Plot> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("town").forGetter(Plot::town),
		BlockPos.CODEC.fieldOf("chest").forGetter(Plot::chest),
		Spot.CODEC.fieldOf("spot").forGetter(Plot::spot),
		BoundingBox.CODEC.fieldOf("box").forGetter(Plot::box),
		Codec.INT.optionalFieldOf("columns", 0).forGetter(Plot::columns),
		Codec.INT.optionalFieldOf("parts", 0).forGetter(Plot::parts),
		Codec.INT.listOf().fieldOf("given").forGetter(Plot::given)
	).apply(i, Plot::new));
	private static final AttachmentType<Map<BlockPos, Plot>> ALL = AttachmentRegistry.create(LivingSeasons.id("building_sites"), b -> b.persistent(
		CODEC.listOf().xmap(list -> {
			Map<BlockPos, Plot> out = new LinkedHashMap<>();
			list.forEach(p -> out.put(p.chest(), p));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	static void init() {
	}

	static List<Plot> of(MinecraftServer server, String town) {
		return server.overworld().getAttachedOrCreate(ALL).values().stream().filter(p -> p.town.equals(town)).toList();
	}

	static @Nullable Plot at(MinecraftServer server, BlockPos chest) {
		return server.overworld().getAttachedOrCreate(ALL).get(chest);
	}

	Plot save(MinecraftServer server) {
		Map<BlockPos, Plot> all = server.overworld().getAttachedOrCreate(ALL);
		all.put(chest, this);
		server.overworld().setAttached(ALL, all); // marks it for saving
		return this;
	}

	void delete(MinecraftServer server) {
		Map<BlockPos, Plot> all = server.overworld().getAttachedOrCreate(ALL);
		all.remove(chest);
		server.overworld().setAttached(ALL, all);
	}

	static Plot begin(String town, BlockPos chest, Spot spot) {
		return new Plot(town, chest.immutable(), spot, spot.box(), 0, 0, java.util.Collections.nCopies(Stuff.values().length, 0));
	}

	Plot at(int columns, int parts) {
		return new Plot(town, chest, spot, box, columns, parts, given);
	}

	Plot give(Stuff stuff, int much) {
		List<Integer> now = new ArrayList<>(given);
		now.set(stuff.ordinal(), now.get(stuff.ordinal()) + much);
		return new Plot(town, chest, spot, box, columns, parts, List.copyOf(now));
	}

	Drawing drawing() {
		return spot.print().drawing();
	}

	int needs(Stuff stuff) {
		return drawing().cost(stuff, VillagerConfig.INSTANCE.buildingCost);
	}

	/** How much of something nobody has brought yet. */
	int lacks(Stuff stuff) {
		return Math.max(0, needs(stuff) - given.get(stuff.ordinal()));
	}

	/** What is missing for the first so many blocks, or null if there is enough. */
	@Nullable Stuff lacks(int parts) {
		for (Stuff stuff : Stuff.values()) {
			if (given.get(stuff.ordinal()) < drawing().cost(stuff, parts, VillagerConfig.INSTANCE.buildingCost)) {
				return stuff;
			}
		}
		return null;
	}

	boolean isGround() {
		return columns < drawing().feet().size();
	}

	boolean isUp() {
		return !isGround() && parts >= drawing().parts().size();
	}

	/** In percent. */
	int done() {
		int all = drawing().feet().size() + drawing().parts().size() * 4;
		return (columns + parts * 4) * 100 / Math.max(1, all);
	}
}
