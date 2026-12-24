package net.livingseasons.worldgen.villages;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What the houses of a landscape are built of, and in which tradition. The shape of a house and its materials are chosen apart from
 * each other; {@link VillageStyles} says which biome gets what.
 */
record HouseStyle(String name, Form form, Pitch pitch, int over, Mix foot, Mix lower, Mix upper, Block post, Block beam, Tiles tiles, Wood wood, Wood trim,
		Mix chimney, Block chimneyWall, Block lintel, Block lintelSlab, Block glass, DyeColor color, DyeColor color2, Block[] pots, boolean timbered,
		Mix paving, Touch touch, List<Mix> lowers, List<Mix> uppers, List<Tiles> roofs) {
	enum Pitch {
		/** Half a block per block, all blocks: earth stays on it. */
		TURF,
		SHALLOW, NORMAL, STEEP,
		/** Flat at the eaves and steeper towards the ridge. */
		SWEPT
	}

	/** How people build. Each follows houses that real people built in such a climate. */
	enum Form {
		/** Far north: low and long, with thick walls and grass on the roof to keep the warmth in. */
		TURF,
		/** Domes of snow. */
		ICE,
		/** Northern forests: whole logs that cross at the corners. */
		LOG,
		/** High meadows: stone below for the animals, wood above, with a balcony under wide eaves. */
		CHALET,
		/** Windy hills: thick stone, small windows, steep slate. */
		STONE,
		/** Mild forests and plains: a frame of beams filled with plaster or brick, leaning out over the street. */
		TIMBER,
		/** Warm coasts: white walls, low tiled roofs, shutters and shade. */
		PLASTER,
		/** Deserts: thick walls round a shady courtyard, flat roofs, and a tower that catches the wind. */
		COURTYARD,
		/** Dry canyons: stacked rooms of clay with ladders from roof to roof. */
		PUEBLO,
		/** Grasslands: round huts under pointed thatch, and round felt tents on the steppe. */
		ROUND,
		/** Wet and hot: on posts above water and animals, with a veranda and a tall roof that sheds rain. */
		STILT,
		/** Dark frames, white panels, a low veranda all along, and wide hipped roofs. */
		JAPAN,
		/** White walls with stepped gables, red columns, roofs with turned-up corners, moon gates. */
		CHINA;

		boolean flat() {
			return this == COURTYARD || this == PUEBLO;
		}

		boolean round() {
			return this == ROUND || this == ICE;
		}

		boolean eastern() {
			return this == JAPAN || this == CHINA;
		}
	}

	/** The one thing that only this village has. */
	enum Touch {
		WINDMILL, BEEHIVES, GREENHOUSE, HOT_SPRING, SAWMILL, TORII, MOON_GATE, VINEYARD, KILN, BAZAAR, FISH_RACKS, LOOKOUT, STANDING_STONES, ICE_CARVING, QUARRY,
		MUSHROOM_BED, LAVA_FORGE, CRYSTAL_GARDEN, BONFIRE, ORCHARD
	}

	/** Blocks from dark to light with their shares, so that a wall runs from one into the next. */
	static final class Mix {
		private final Block[] blocks;
		private final double[] upTo;

		private Mix(List<Block> blocks, List<Integer> shares) {
			this.blocks = blocks.toArray(Block[]::new);
			upTo = new double[this.blocks.length];
			double sum = 0;
			for (int i = 0; i < upTo.length; i++) {
				upTo[i] = sum += shares.get(i);
			}
			for (int i = 0; i < upTo.length; i++) {
				upTo[i] /= sum;
			}
		}

		/** For example "cobblestone 60 tuff 40". */
		static Mix of(String text) {
			String[] parts = text.trim().split("\\s+");
			List<Block> blocks = new ArrayList<>();
			List<Integer> shares = new ArrayList<>();
			for (int i = 0; i < parts.length; i += 2) {
				blocks.add(block(parts[i]));
				shares.add(i + 1 < parts.length ? Integer.parseInt(parts[i + 1]) : 1);
			}
			return new Mix(blocks, shares);
		}

		static Mix wood(Block planks) {
			return new Mix(List.of(planks), List.of(1));
		}

		BlockState at(double roll) {
			for (int i = 0; i < blocks.length; i++) {
				if (roll < upTo[i]) {
					return blocks[i].defaultBlockState();
				}
			}
			return blocks[blocks.length - 1].defaultBlockState();
		}
	}

	record Wood(Block planks, Block log, Block stripped, Block stairs, Block slab, Block fence, Block gate, Block trapdoor, Block door) {
		/** Several names mean the first one there is: "maple/cherry" is cherry unless Biomes O' Plenty is installed. */
		static Wood of(String names) {
			String[] all = names.split("/");
			for (String name : all) {
				if (exists(name + "_planks")) {
					String log = name.equals("bamboo") ? "bamboo_block" : exists(name + "_stem") ? name + "_stem" : name + "_log";
					return new Wood(block(name + "_planks"), block(log), block("stripped_" + log), block(name + "_stairs"), block(name + "_slab"), block(name + "_fence"),
						block(name + "_fence_gate"), block(name + "_trapdoor"), block(name + "_door"));
				}
			}
			throw new IllegalArgumentException("no wood " + names);
		}
	}

	/** What a roof is covered with. Without stairs it is made of whole blocks, like turf. */
	record Tiles(Mix full, Block[] stairs, Block[] slabs, Block verge, Block vergeStairs, Block vergeSlab) {
		/** For example "deepslate_tile deepslate_brick": kinds that have stairs and slabs. */
		static Tiles of(String text, Wood trim, boolean edged) {
			String[] kinds = text.trim().split("\\s+");
			if (kinds[0].equals("turf")) {
				return new Tiles(Mix.of("grass_block 80 podzol 8 coarse_dirt 5 moss_block 7"), new Block[0], new Block[0], trim.log, trim.stairs, trim.slab);
			}
			Block[] stairs = new Block[kinds.length], slabs = new Block[kinds.length];
			StringBuilder full = new StringBuilder();
			for (int i = 0; i < kinds.length; i++) {
				stairs[i] = block(kinds[i] + "_stairs");
				slabs[i] = block(kinds[i] + "_slab");
				full.append(full(kinds[i])).append(" 1 ");
			}
			return edged ? new Tiles(Mix.of(full.toString()), stairs, slabs, block(full(kinds[0])), stairs[0], slabs[0]) : new Tiles(Mix.of(full.toString()), stairs, slabs, trim.planks, trim.stairs, trim.slab);
		}

		boolean turf() {
			return stairs.length == 0;
		}

		private static String full(String kind) {
			// Planks first: bamboo is also the name of a plant.
			return exists(kind + "_planks") ? kind + "_planks" : exists(kind) ? kind : exists(kind + "s") ? kind + "s" : kind + "_block";
		}
	}

	// ---------------------------------------------------------------- finding blocks

	private static final String PLENTY = "biomesoplenty";

	private static Identifier id(String name) {
		Identifier own = Identifier.withDefaultNamespace(name);
		return BuiltInRegistries.BLOCK.containsKey(own) || !VillageStyles.plenty() ? own : Identifier.fromNamespaceAndPath(PLENTY, name);
	}

	static boolean exists(String name) {
		return BuiltInRegistries.BLOCK.containsKey(id(name));
	}

	static Block block(String name) {
		return BuiltInRegistries.BLOCK.getOptional(id(name)).orElseThrow(() -> new IllegalArgumentException("no block " + name));
	}

	// ---------------------------------------------------------------- names that the older code of the architect uses

	Mix roof() {
		return tiles.full;
	}

	Block[] roofStairs() {
		return tiles.stairs;
	}

	Block[] roofSlabs() {
		return tiles.slabs;
	}

	Block verge() {
		return tiles.verge;
	}

	Block vergeStairs() {
		return tiles.vergeStairs;
	}

	Block vergeSlab() {
		return tiles.vergeSlab;
	}

	Block planks() {
		return wood.planks;
	}

	Block plankStairs() {
		return wood.stairs;
	}

	Block plankSlab() {
		return wood.slab;
	}

	Block fence() {
		return trim.fence;
	}

	Block trapdoor() {
		return trim.trapdoor;
	}

	Block door() {
		return trim.door;
	}

	Block bed() {
		return Blocks.BED.pick(color);
	}

	Block carpet() {
		return Blocks.CARPET.pick(color);
	}

	Block wool() {
		return Blocks.WOOL.pick(color);
	}

	/** Neighbours do not build the same house twice: walls and roofs of a village differ, but all from its own few materials. */
	HouseStyle variant(double roll) {
		int all = lowers.size() * uppers.size() * roofs.size();
		int pick = (int) (roll * all);
		return new HouseStyle(name, form, pitch, over, foot, lowers.get(pick % lowers.size()), uppers.get(pick / lowers.size() % uppers.size()), post, beam,
			roofs.get(pick / lowers.size() / uppers.size()), wood, trim, chimney, chimneyWall, lintel, lintelSlab, glass, color, color2, pots, timbered, paving, touch, lowers, uppers, roofs);
	}

	// ---------------------------------------------------------------- walls and floors by name

	/** Stone for footings and chimneys, with the kind whose stairs, slabs and walls go with it. */
	record Rock(Mix foot, Mix chimney, String cut) {
	}

	static final Map<String, Rock> ROCKS = Map.ofEntries(
		rock("grey", "tuff 15 cobblestone 45 stone_bricks 25 andesite 15", "cobblestone 30 stone_bricks 45 andesite 25", "stone_brick"),
		rock("dark", "cobbled_deepslate 45 tuff 30 cobblestone 25", "cobbled_deepslate 30 tuff_bricks 40 cobblestone 30", "tuff_brick"),
		rock("mossy", "mossy_cobblestone 45 cobblestone 25 mossy_stone_bricks 30", "mossy_cobblestone 25 cobblestone 35 stone_bricks 40", "mossy_stone_brick"),
		rock("pale", "tuff 20 andesite 40 diorite 40", "calcite 1", "diorite"),
		rock("chalk", "andesite 20 diorite 40 calcite 40", "polished_calcite_bricks 60 calcite 40", "polished_calcite_brick"),
		rock("granite", "tuff 15 granite 60 polished_granite 25", "granite 60 bricks 40", "granite"),
		rock("mud", "mud_bricks 70 tuff_bricks 10 bricks 20", "packed_mud 50 mud_bricks 50", "mud_brick"),
		rock("black", "blackstone 50 smooth_basalt 30 polished_blackstone_bricks 20", "blackstone 40 polished_blackstone_bricks 60", "polished_blackstone_brick"),
		rock("ice", "cobblestone 40 stone 30 andesite 30", "stone_bricks 50 cobblestone 50", "stone_brick"),
		rock("cut", "stone_bricks 70 andesite 30", "stone_bricks 1", "stone_brick"));

	private static Map.Entry<String, Rock> rock(String name, String foot, String chimney, String cut) {
		return Map.entry(name, new Rock(Mix.of(foot), Mix.of(chimney), cut));
	}

	private static final Map<String, String> WALLS = Map.ofEntries(
		Map.entry("greystone", "cobbled_deepslate 8 tuff 14 cobblestone 20 stone_bricks 24 andesite 22 stone 12"),
		Map.entry("lightstone", "tuff 10 stone_bricks 30 andesite 30 stone 20 polished_andesite 10"),
		Map.entry("cobble", "tuff 10 cobblestone 55 stone 15 andesite 20"),
		Map.entry("mossystone", "mossy_cobblestone 30 cobblestone 25 mossy_stone_bricks 30 stone_bricks 15"),
		Map.entry("brick", "granite 12 bricks 72 terracotta 8 polished_granite 8"),
		Map.entry("granite", "granite 60 polished_granite 25 bricks 15"),
		Map.entry("chalk", "diorite 15 calcite 60 polished_calcite 25"),
		Map.entry("plaster", "white_terracotta 8 calcite 92"),
		Map.entry("white", "white_concrete 85 calcite 15"),
		Map.entry("ochre", "yellow_terracotta 65 sulfur_bricks 5 white_terracotta 30"),
		Map.entry("rose", "white_terracotta 70 pink_terracotta 30"),
		Map.entry("rust", "red_terracotta 30 terracotta 40 orange_terracotta 30"),
		Map.entry("mud", "mud_bricks 30 packed_mud 70"),
		Map.entry("mudbrick", "mud_bricks 80 packed_mud 20"),
		Map.entry("clay", "packed_mud 45 terracotta 40 orange_terracotta 15"),
		Map.entry("sand", "white_terracotta 60 packed_mud 15 smooth_sandstone 25"),
		Map.entry("turf", "coarse_dirt 15 cobblestone 40 tuff 25 mossy_cobblestone 20"),
		Map.entry("snow", "snow_bricks 85 packed_ice 15"),
		Map.entry("ice", "packed_ice_bricks 55 snow_bricks 45"),
		Map.entry("felt", "white_wool 80 light_gray_wool 20"),
		Map.entry("black", "blackstone 35 polished_blackstone_bricks 30 smooth_basalt 35"),
		Map.entry("brimstone", "cinnabar_bricks 40 polished_blackstone_bricks 30 blackstone 30"),
		Map.entry("sulfur", "sulfur_bricks 60 polished_sulfur 40"),
		Map.entry("tuff", "tuff 30 tuff_bricks 50 polished_tuff 20"),
		Map.entry("violet", "purple_terracotta 50 purpur_block 50"),
		Map.entry("moon", "light_blue_terracotta 45 cyan_terracotta 20 prismarine_bricks 35"));

	/** A wall by name, or "wood", "trim" or "logs" of the style's own wood. */
	static Mix wall(String name, Wood wood, Wood trim) {
		return switch (name) {
			case "wood" -> new Mix(List.of(wood.planks), List.of(1));
			case "trim" -> new Mix(List.of(trim.planks), List.of(1));
			case "logs" -> new Mix(List.of(wood.stripped), List.of(1));
			case "bark" -> new Mix(List.of(wood.log), List.of(1));
			case "mat" -> Mix.of("bamboo_mosaic 60 bamboo_planks 40");
			default -> Mix.of(WALLS.get(name));
		};
	}
}
