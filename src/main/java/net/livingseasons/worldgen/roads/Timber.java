package net.livingseasons.worldgen.roads;

import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** A kind of wood for bridges, fences and lamp posts. */
enum Timber {
	OAK(Blocks.OAK_PLANKS, Blocks.OAK_LOG, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE, Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_TRAPDOOR),
	BIRCH(Blocks.BIRCH_PLANKS, Blocks.BIRCH_LOG, Blocks.STRIPPED_BIRCH_LOG, Blocks.BIRCH_FENCE, Blocks.BIRCH_FENCE_GATE, Blocks.BIRCH_SLAB, Blocks.BIRCH_STAIRS, Blocks.BIRCH_TRAPDOOR),
	DARK_OAK(Blocks.DARK_OAK_PLANKS, Blocks.DARK_OAK_LOG, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_FENCE, Blocks.DARK_OAK_FENCE_GATE, Blocks.DARK_OAK_SLAB, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_TRAPDOOR),
	JUNGLE(Blocks.JUNGLE_PLANKS, Blocks.JUNGLE_LOG, Blocks.STRIPPED_JUNGLE_LOG, Blocks.JUNGLE_FENCE, Blocks.JUNGLE_FENCE_GATE, Blocks.JUNGLE_SLAB, Blocks.JUNGLE_STAIRS, Blocks.JUNGLE_TRAPDOOR),
	SPRUCE(Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_FENCE, Blocks.SPRUCE_FENCE_GATE, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_TRAPDOOR),
	ACACIA(Blocks.ACACIA_PLANKS, Blocks.ACACIA_LOG, Blocks.STRIPPED_ACACIA_LOG, Blocks.ACACIA_FENCE, Blocks.ACACIA_FENCE_GATE, Blocks.ACACIA_SLAB, Blocks.ACACIA_STAIRS, Blocks.ACACIA_TRAPDOOR),
	// The kinds from here on are only used in worlds with the fourth layout of roads, or later.
	CHERRY(Blocks.CHERRY_PLANKS, Blocks.CHERRY_LOG, Blocks.STRIPPED_CHERRY_LOG, Blocks.CHERRY_FENCE, Blocks.CHERRY_FENCE_GATE, Blocks.CHERRY_SLAB, Blocks.CHERRY_STAIRS, Blocks.CHERRY_TRAPDOOR),
	MANGROVE(Blocks.MANGROVE_PLANKS, Blocks.MANGROVE_LOG, Blocks.STRIPPED_MANGROVE_LOG, Blocks.MANGROVE_FENCE, Blocks.MANGROVE_FENCE_GATE, Blocks.MANGROVE_SLAB, Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_TRAPDOOR),
	PALE_OAK(Blocks.PALE_OAK_PLANKS, Blocks.PALE_OAK_LOG, Blocks.STRIPPED_PALE_OAK_LOG, Blocks.PALE_OAK_FENCE, Blocks.PALE_OAK_FENCE_GATE, Blocks.PALE_OAK_SLAB, Blocks.PALE_OAK_STAIRS, Blocks.PALE_OAK_TRAPDOOR),
	BAMBOO(Blocks.BAMBOO_PLANKS, Blocks.BAMBOO_BLOCK, Blocks.STRIPPED_BAMBOO_BLOCK, Blocks.BAMBOO_FENCE, Blocks.BAMBOO_FENCE_GATE, Blocks.BAMBOO_SLAB, Blocks.BAMBOO_STAIRS, Blocks.BAMBOO_TRAPDOOR),
	POPLAR(Blocks.POPLAR_PLANKS, Blocks.POPLAR_LOG, Blocks.STRIPPED_POPLAR_LOG, Blocks.POPLAR_FENCE, Blocks.POPLAR_FENCE_GATE, Blocks.POPLAR_SLAB, Blocks.POPLAR_STAIRS, Blocks.POPLAR_TRAPDOOR),
	// These belong to Biomes O' Plenty. Without that mod they stand for oak and are never picked.
	FIR("fir"), PINE("pine"), MAPLE("maple"), REDWOOD("redwood"), MAHOGANY("mahogany"), JACARANDA("jacaranda"), PALM("palm"), WILLOW("willow"), DEAD("dead"), MAGIC("magic"), UMBRAN("umbran"), ORIGIN_OAK("origin_oak");

	/** False for wood of a mod that is not installed. */
	final boolean here;
	final BlockState planks;
	final BlockState log;
	final BlockState stripped;
	final Block fence;
	final Block gate;
	final BlockState slab;
	/** A slab in the upper half of its block. */
	final BlockState topSlab;
	final Block stairs;
	final Block trapdoor;

	Timber(Block planks, Block log, Block stripped, Block fence, Block gate, Block slab, Block stairs, Block trapdoor) {
		here = true;
		this.planks = planks.defaultBlockState();
		this.log = log.defaultBlockState();
		this.stripped = stripped.defaultBlockState();
		this.fence = fence;
		this.gate = gate;
		this.slab = slab.defaultBlockState();
		this.topSlab = this.slab.setValue(SlabBlock.TYPE, SlabType.TOP);
		this.stairs = stairs;
		this.trapdoor = trapdoor;
	}

	/** Wood from Biomes O' Plenty, looked up by name. */
	Timber(String name) {
		here = Stream.of(name + "_planks", name + "_log", "stripped_" + name + "_log", name + "_fence", name + "_fence_gate", name + "_slab", name + "_stairs",
				name + "_trapdoor").allMatch(part -> BuiltInRegistries.BLOCK.containsKey(id(part)));
		planks = find(name + "_planks", Blocks.OAK_PLANKS).defaultBlockState();
		log = find(name + "_log", Blocks.OAK_LOG).defaultBlockState();
		stripped = find("stripped_" + name + "_log", Blocks.STRIPPED_OAK_LOG).defaultBlockState();
		fence = find(name + "_fence", Blocks.OAK_FENCE);
		gate = find(name + "_fence_gate", Blocks.OAK_FENCE_GATE);
		slab = find(name + "_slab", Blocks.OAK_SLAB).defaultBlockState();
		topSlab = slab.setValue(SlabBlock.TYPE, SlabType.TOP);
		stairs = find(name + "_stairs", Blocks.OAK_STAIRS);
		trapdoor = find(name + "_trapdoor", Blocks.OAK_TRAPDOOR);
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("biomesoplenty", path);
	}

	private static Block find(String name, Block otherwise) {
		return BuiltInRegistries.BLOCK.getOptional(id(name)).orElse(otherwise);
	}

	/** Wood that suits the biome, from every kind there is. The first three layouts of roads keep the choice they were made with. */
	static Timber in(Holder<Biome> biome, double roll, boolean everyKind) {
		if (!everyKind) {
			return in(biome, roll);
		}
		// Most bridges take the wood that grows around them, the rest any that goes with the climate.
		List<Timber> local = FOUND.computeIfAbsent(biome.unwrapKey().map(k -> k.identifier().getPath()).orElse(""), Timber::local);
		double share = local.isEmpty() ? 0 : 0.65;
		if (roll < share) {
			return local.get((int) (roll / share * local.size()));
		}
		double rest = (roll - share) / (1 - share);
		if (rest >= 0.3) {
			return in(biome, (rest - 0.3) / 0.7);
		}
		float temperature = biome.value().getBaseTemperature();
		List<Timber> guests = here(temperature < 0.3f ? new Timber[] {SPRUCE, PALE_OAK, FIR, PINE} : temperature < 0.9f
				? new Timber[] {POPLAR, CHERRY, MAPLE, WILLOW, REDWOOD} : new Timber[] {MANGROVE, ACACIA, MAHOGANY, PALM});
		return guests.get((int) (rest / 0.3 * guests.size()));
	}

	private static List<Timber> local(String biome) {
		for (Object[] row : LOCAL) {
			if (((Pattern) row[0]).matcher(biome).find()) {
				List<Timber> found = here((Timber[]) row[1]);
				if (!found.isEmpty()) {
					return found;
				}
			}
		}
		return List.of();
	}

	private static List<Timber> here(Timber... kinds) {
		return Stream.of(kinds).filter(t -> t.here).toList();
	}

	private static Object[] row(String biomes, Timber... kinds) {
		return new Object[] {Pattern.compile(biomes), kinds};
	}

	private static final Map<String, List<Timber>> FOUND = new ConcurrentHashMap<>();
	/** What grows where, by the names of biomes: Minecraft's, ours and those of Biomes O' Plenty. The first row that fits counts. */
	private static final Object[][] LOCAL = {
		row("cherry|sakura|blossom", CHERRY),
		row("pale_garden", PALE_OAK),
		row("ominous", UMBRAN),
		row("mystic", MAGIC),
		row("origin", ORIGIN_OAK),
		row("maple", MAPLE),
		row("redwood", REDWOOD),
		row("lavender|jacaranda", JACARANDA, CHERRY),
		row("aspen|dappled", POPLAR),
		row("birch", BIRCH),
		row("swamp|marsh|bayou|bog|wetland|floodplain", MANGROVE, WILLOW),
		row("bamboo", BAMBOO),
		row("jungle|rainforest|tropics|karst", JUNGLE, BAMBOO, MAHOGANY),
		row("palm|beach|dune|desert|oasis", PALM),
		row("volcan|wasteland|dead", DEAD),
		row("badlands|canyon", MANGROVE, ACACIA),
		row("taiga|fir|pine|conifer|shield", SPRUCE, FIR, PINE)};

	/** Wood that suits the biome. The roll, 0 to 1, picks between the kinds that do. */
	static Timber in(Holder<Biome> biome, double roll) {
		if (biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS)) {
			return roll < 0.3 ? ACACIA : roll < 0.7 ? OAK : DARK_OAK;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return JUNGLE;
		}
		if (biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.value().getBaseTemperature() < 0.3f) {
			return roll < 0.65 ? SPRUCE : DARK_OAK;
		}
		return roll < 0.4 ? OAK : roll < 0.65 ? DARK_OAK : roll < 0.85 ? SPRUCE : BIRCH;
	}

	/** A darker or lighter wood that goes with this one, for frames against decks. */
	Timber partner() {
		return switch (this) {
			case OAK, JUNGLE -> SPRUCE;
			case BIRCH, ACACIA -> DARK_OAK;
			case DARK_OAK, SPRUCE -> OAK;
			case CHERRY, PALE_OAK, MAPLE, JACARANDA, MAGIC, DEAD, ORIGIN_OAK, WILLOW, MANGROVE, REDWOOD, MAHOGANY -> DARK_OAK;
			case BAMBOO, POPLAR, FIR, PINE, PALM -> SPRUCE;
			case UMBRAN -> BIRCH;
		};
	}

	/** Dark enough for ropes and roof tiles that stand out against oak and birch. */
	boolean dark() {
		return switch (this) {
			case SPRUCE, DARK_OAK, UMBRAN -> true;
			default -> false;
		};
	}

	BlockState beam(Direction.Axis axis) {
		return log.setValue(RotatedPillarBlock.AXIS, axis);
	}

	BlockState strippedBeam(Direction.Axis axis) {
		return stripped.setValue(RotatedPillarBlock.AXIS, axis);
	}
}
