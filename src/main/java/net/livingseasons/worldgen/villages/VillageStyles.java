package net.livingseasons.worldgen.villages;

import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.worldgen.villages.HouseStyle.Form;
import net.livingseasons.worldgen.villages.HouseStyle.Mix;
import net.livingseasons.worldgen.villages.HouseStyle.Pitch;
import net.livingseasons.worldgen.villages.HouseStyle.Rock;
import net.livingseasons.worldgen.villages.HouseStyle.Tiles;
import net.livingseasons.worldgen.villages.HouseStyle.Touch;
import net.livingseasons.worldgen.villages.HouseStyle.Wood;
import net.minecraft.core.Holder;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Which biome builds how: one line for each kind of land, by the names of biomes, Minecraft's, ours and those of Biomes O' Plenty. */
final class VillageStyles {
	private record Row(String name, Pattern biomes, Form form, String wood, String trim, String rock, String lowers, String uppers, String roofs, DyeColor color, DyeColor color2,
			String pots, Touch touch) {
	}

	private static Row row(String name, String biomes, Form form, String wood, String trim, String rock, String lowers, String uppers, String roofs, DyeColor color, DyeColor color2,
			String pots, Touch touch) {
		return new Row(name, Pattern.compile("^(" + biomes + ")$"), form, wood, trim, rock, lowers, uppers, roofs, color, color2, pots, touch);
	}

	private static final String COLD = "potted_fern potted_spruce_sapling potted_blue_orchid", MILD = "potted_poppy potted_oxeye_daisy potted_cornflower potted_fern",
		WARM = "potted_allium potted_azalea_bush potted_pink_tulip", DRY = "potted_cactus potted_dead_bush potted_acacia_sapling",
		WET = "potted_fern potted_blue_orchid potted_bamboo", EAST = "potted_bamboo potted_azalea_bush potted_cherry_sapling", ODD = "potted_brown_mushroom potted_red_mushroom potted_fern";

	/** The first line that fits counts. A slash means: the first of these woods that is installed. */
	private static final List<Row> ROWS = List.of(
		// ---- the magical ones
		row("moonglow", "moonglow_grove|mystic_grove|auroral_garden", Form.TIMBER, "magic/warped", "dark_oak", "dark", "tuff|moon", "plaster|moon", "dark_prismarine|warped waxed_oxidized_cut_copper",
			DyeColor.LIGHT_BLUE, DyeColor.PURPLE, "potted_blue_orchid potted_warped_fungus potted_warped_roots", Touch.CRYSTAL_GARDEN),
		row("amethyst", "amethyst_vale", Form.STONE, "jacaranda/cherry", "dark_oak", "pale", "lightstone|chalk", "plaster|violet", "purpur|purpur purple_concrete",
			DyeColor.PURPLE, DyeColor.WHITE, "potted_allium potted_blue_orchid", Touch.CRYSTAL_GARDEN),
		row("cloudwood", "cloudwood", Form.TIMBER, "pale_oak", "birch", "chalk", "chalk|white", "white|wood", "light_blue_concrete waxed_oxidized_cut_copper|pale_oak",
			DyeColor.LIGHT_BLUE, DyeColor.WHITE, "potted_azure_bluet potted_lily_of_the_valley", Touch.CRYSTAL_GARDEN),
		row("ominous", "ominous_woods|pale_garden", Form.STONE, "umbran/pale_oak", "umbran/dark_oak", "dark", "tuff|greystone", "tuff|trim", "deepslate_tile deepslate_brick|dark_oak",
			DyeColor.GRAY, DyeColor.PURPLE, "potted_closed_eyeblossom potted_pale_oak_sapling", Touch.STANDING_STONES),
		row("origin", "(wintry_)?origin_valley", Form.TIMBER, "origin_oak/oak", "origin_oak/oak", "grey", "cobble|brick", "wood|white", "cobblestone|brick",
			DyeColor.RED, DyeColor.YELLOW, "potted_poppy potted_dandelion", Touch.ORCHARD),
		row("mushroom", "mushroom_woods|mushroom_fields|fungal_jungle", Form.ROUND, "mangrove", "dark_oak", "mossy", "plaster|cobble", "plaster", "red_nether_brick crimson|dark_oak spruce",
			DyeColor.RED, DyeColor.WHITE, ODD, Touch.MUSHROOM_BED),

		// ---- the east
		row("sakura", "cherry_grove|sakura_valley|blossom_heights|snowblossom_grove", Form.JAPAN, "dark_oak", "dark_oak", "cut", "white|trim", "white", "deepslate_tile|deepslate_tile deepslate_brick",
			DyeColor.RED, DyeColor.WHITE, EAST, Touch.TORII),
		row("hinoki", "cloud_forest|jade_cliffs", Form.JAPAN, "fir/spruce", "spruce", "mossy", "wood|white", "white|wood", "bamboo_mosaic|spruce dark_oak",
			DyeColor.GREEN, DyeColor.WHITE, EAST, Touch.HOT_SPRING),
		row("bamboo", "bamboo_.*|karst_jungle|overgrown_greens", Form.CHINA, "mangrove", "crimson", "cut", "white|white|lightstone", "white|wood", "deepslate_tile|dark_prismarine|deepslate_tile tuff_brick",
			DyeColor.RED, DyeColor.YELLOW, EAST, Touch.MOON_GATE),

		// ---- frozen
		row("ice", "ice_spikes|frozen_spires|glacier|frozen_peaks|jagged_peaks", Form.ICE, "spruce", "spruce", "ice", "snow|ice", "snow", "snow_brick",
			DyeColor.LIGHT_BLUE, DyeColor.WHITE, COLD, Touch.ICE_CARVING),
		row("tundra", "snowy_plains|snowy_beach|red_tundra|tundra|cold_desert|muskeg", Form.TURF, "spruce", "spruce", "dark", "turf|logs", "wood|logs", "turf",
			DyeColor.LIGHT_BLUE, DyeColor.RED, COLD, Touch.HOT_SPRING),
		row("chalet", "snowy_slopes|grove|meadow|alpine_meadow|highland|stony_peaks", Form.CHALET, "spruce", "spruce", "grey", "plaster|greystone|cobble", "wood|logs", "spruce dark_oak|deepslate_tile",
			DyeColor.RED, DyeColor.WHITE, "potted_red_tulip potted_poppy potted_oxeye_daisy", Touch.BEEHIVES),

		// ---- northern forests
		row("redwood", "redwood_forest|old_growth_pine_taiga", Form.LOG, "redwood/mangrove", "spruce", "mossy", "logs|wood", "wood|logs", "redwood/mangrove dark_oak|mossy_cobblestone cobblestone",
			DyeColor.GREEN, DyeColor.ORANGE, COLD, Touch.SAWMILL),
		row("birchlog", "birch_taiga|larch_forest", Form.LOG, "birch", "spruce", "grey", "bark|logs", "wood|logs", "spruce|cobbled_deepslate tuff_brick",
			DyeColor.ORANGE, DyeColor.WHITE, COLD, Touch.SAWMILL),
		row("izba", ".*taiga|frost_fir_forest|.*coniferous_forest|.*fir_clearing|crag", Form.LOG, "fir/spruce", "dark_oak", "dark", "logs|bark", "logs|wood", "spruce dark_oak|deepslate_tile deepslate_brick",
			DyeColor.LIGHT_BLUE, DyeColor.WHITE, COLD, Touch.GREENHOUSE),

		// ---- windy stone country
		row("granite", "granite_shield|windswept_gravelly_hills|rocky_shrubland", Form.STONE, "pine/spruce", "dark_oak", "granite", "granite|granite|brick", "granite|plaster", "deepslate_tile|dark_oak spruce",
			DyeColor.ORANGE, DyeColor.WHITE, COLD, Touch.QUARRY),
		row("moor", "heather_moor|windswept_hills|windswept_forest|moor|stony_shore|gravel_beach", Form.STONE, "spruce", "spruce", "dark", "greystone|cobble|lightstone", "lightstone|plaster|wood",
			"deepslate_tile deepslate_brick|deepslate_tile", DyeColor.LIGHT_BLUE, DyeColor.PURPLE, COLD, Touch.STANDING_STONES),
		row("volcanic", "volcan.*|wasteland.*|dead_forest|old_growth_dead_forest|spider_nest", Form.STONE, "dead/acacia", "hellbark/dark_oak", "black", "black|black|brimstone", "black|sulfur",
			"polished_blackstone_brick blackstone|cinnabar_brick cinnabar", DyeColor.ORANGE, DyeColor.BLACK, DRY, Touch.LAVA_FORGE),

		// ---- mild
		row("maple", "maple_woods|snowy_maple_woods|seasonal_forest|dappled_forest", Form.TIMBER, "maple/cherry", "dark_oak", "granite", "brick|granite", "plaster|ochre", "brick granite|dark_oak",
			DyeColor.ORANGE, DyeColor.RED, MILD, Touch.ORCHARD),
		row("darkwood", "dark_forest|elder_grove|old_growth_woodland|woodland", Form.TIMBER, "dark_oak", "dark_oak", "mossy", "mossystone|greystone", "plaster|ochre|trim", "mossy_cobblestone cobblestone|dark_oak spruce",
			DyeColor.GREEN, DyeColor.BROWN, ODD, Touch.STANDING_STONES),
		row("birch", "birch_forest|old_growth_birch_forest|bluebell_wood|aspen_glade", Form.TIMBER, "birch", "poplar", "chalk", "chalk|brick", "plaster|ochre|wood", "deepslate_tile|poplar spruce",
			DyeColor.BLUE, DyeColor.YELLOW, "potted_cornflower potted_dandelion potted_azure_bluet", Touch.BEEHIVES),
		row("chalk", "chalk_downs|poppy_meadows|pasture|field|forested_field|pumpkin_patch|orchard", Form.TIMBER, "oak", "oak", "pale", "chalk|cobble|brick", "plaster|rose|chalk", "bamboo_mosaic|bamboo_mosaic|brick granite",
			DyeColor.RED, DyeColor.WHITE, MILD, Touch.WINDMILL),
		row("flowers", "flower_forest|sunflower_plains", Form.TIMBER, "oak", "dark_oak", "grey", "brick|plaster", "ochre|rose|plaster", "brick granite|bamboo_mosaic",
			DyeColor.YELLOW, DyeColor.PINK, MILD, Touch.BEEHIVES),

		// ---- warm and dry
		row("lavender", "lavender_fields?", Form.PLASTER, "oak", "oak", "pale", "sand|plaster", "plaster|rose", "brick granite|granite",
			DyeColor.PURPLE, DyeColor.WHITE, "potted_allium potted_blue_orchid potted_lily_of_the_valley", Touch.BEEHIVES),
		row("coast", "olive_grove|cypress_hills|stone_pine_hills|mediterranean_forest|scrubland|shrubland|beach|dune_beach", Form.PLASTER, "oak", "warped", "pale", "white|chalk|plaster", "plaster|white|ochre", "brick granite|brick",
			DyeColor.CYAN, DyeColor.WHITE, WARM, Touch.VINEYARD),
		row("steppe", "golden_steppe|prairie|dryland", Form.ROUND, "acacia", "acacia", "mud", "felt", "felt", "white_wool light_gray_wool|white_concrete white_wool",
			DyeColor.ORANGE, DyeColor.BLUE, DRY, Touch.BONFIRE),
		row("savanna", ".*savanna.*", Form.ROUND, "acacia", "dark_oak", "mud", "clay|mud|rust", "clay", "bamboo_mosaic|bamboo_mosaic bamboo",
			DyeColor.ORANGE, DyeColor.YELLOW, DRY, Touch.BONFIRE),
		row("canyon", ".*badlands|red_canyons", Form.PUEBLO, "acacia", "spruce", "mud", "rust|clay|mudbrick", "clay|rust", "mud_brick",
			DyeColor.ORANGE, DyeColor.WHITE, DRY, Touch.KILN),
		row("desert", "desert|painted_dunes|salt_flats|lush_desert", Form.COURTYARD, "palm/jungle", "palm/warped", "mud", "mud|sand|mudbrick", "mud|sand", "mud_brick",
			DyeColor.ORANGE, DyeColor.CYAN, DRY, Touch.BAZAAR),

		// ---- wet and hot
		row("marsh", ".*swamp|.*marsh|.*bog|bayou|wetland|floodplain|river", Form.STILT, "willow/mangrove", "mangrove/dark_oak", "mossy", "wood|trim", "wood|trim", "spruce dark_oak|bamboo_mosaic",
			DyeColor.GREEN, DyeColor.BROWN, WET, Touch.FISH_RACKS),
		row("beach", "palm_beach|palm_grove|tropics|subtropics|hot_springs", Form.STILT, "palm/birch", "palm/oak", "chalk", "wood|mat", "wood|mat", "bamboo_mosaic|bamboo_mosaic bamboo",
			DyeColor.CYAN, DyeColor.WHITE, WARM, Touch.FISH_RACKS),
		row("jungle", ".*jungle|.*rainforest", Form.STILT, "mahogany/jungle", "mahogany/jungle", "mossy", "mat|wood", "mat|wood", "bamboo_mosaic|jungle",
			DyeColor.LIME, DyeColor.ORANGE, WET, Touch.LOOKOUT),

		row("plains", ".*", Form.TIMBER, "oak", "dark_oak", "grey", "brick|greystone|cobble", "plaster|plaster|ochre", "brick granite|deepslate_tile deepslate_brick|bamboo_mosaic",
			DyeColor.RED, DyeColor.YELLOW, MILD, Touch.WINDMILL));

	private static final Map<String, HouseStyle> MADE = new ConcurrentHashMap<>();
	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("biomesoplenty");

	private VillageStyles() {
	}

	/** Whether houses may use the blocks of Biomes O' Plenty. */
	static boolean plenty() {
		return INSTALLED;
	}

	/** Names of all styles, for the pictures in tests. */
	static List<String> names() {
		return ROWS.stream().map(Row::name).toList();
	}

	/** The name of the style that a biome builds in, which is what a village remembers. */
	static String nameFor(Holder<Biome> biome) {
		String path = biome.unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		Row row = ROWS.stream().filter(r -> r.biomes.matcher(path).matches()).findFirst().orElseThrow();
		if (!row.name.equals("plains") || path.equals("plains") || path.contains("forest")) {
			return row.name;
		}
		// A biome that nobody told us about.
		float temperature = biome.value().getBaseTemperature();
		return temperature < 0.1f ? "tundra" : temperature < 0.35f ? "izba" : temperature < 0.95f ? "plains" : biome.value().hasPrecipitation() ? "savanna" : "desert";
	}

	static HouseStyle get(String name) {
		return MADE.computeIfAbsent(name + plenty(), key -> make(ROWS.stream().filter(r -> r.name.equals(name)).findFirst().orElse(ROWS.getLast())));
	}

	private static HouseStyle make(Row row) {
		Wood wood = Wood.of(row.wood), trim = Wood.of(row.trim);
		Rock rock = HouseStyle.ROCKS.get(row.rock);
		List<Mix> lowers = walls(row.lowers, wood, trim), uppers = walls(row.uppers, wood, trim);
		List<Tiles> roofs = Arrays.stream(row.roofs.split("\\|")).map(r -> Tiles.of(firstThatExists(r), trim)).toList();
		Pitch pitch = switch (row.form) {
			case TURF -> Pitch.TURF;
			case STONE, TIMBER, LOG -> Pitch.STEEP;
			case PLASTER -> Pitch.SHALLOW;
			case JAPAN, CHINA -> Pitch.SWEPT;
			default -> Pitch.NORMAL;
		};
		Mix paving = Mix.of(switch (row.form) {
			case COURTYARD, PUEBLO -> "mud_bricks 40 packed_mud 40 coarse_dirt 20";
			case ROUND, STILT -> "dirt_path 80 coarse_dirt 20";
			case JAPAN -> "gravel 55 stone_bricks 25 andesite 20";
			case CHINA -> "stone_bricks 50 andesite 30 polished_andesite 20";
			case PLASTER -> "andesite 25 polished_diorite 20 gravel 30 dirt_path 25";
			case ICE, TURF -> "gravel 60 coarse_dirt 25 cobblestone 15";
			case STONE, CHALET -> "gravel 35 cobblestone 25 stone_bricks 15 dirt_path 25";
			default -> "gravel 25 stone_bricks 15 dirt_path 60";
		});
		Block post = row.form == Form.PLASTER ? HouseStyle.block("polished_diorite") : row.form.flat() ? HouseStyle.block("mud_bricks")
			: row.form == Form.CHINA || row.form == Form.TIMBER ? trim.log() : trim.stripped();
		return new HouseStyle(row.name, row.form, pitch, row.form == Form.CHALET || row.form.eastern() || row.form == Form.STILT ? 2 : 1, rock.foot(), lowers.getFirst(), uppers.getFirst(),
			post, row.form == Form.TIMBER || row.form == Form.PLASTER ? trim.stripped() : trim.log(), roofs.getFirst(), wood, trim, rock.chimney(), HouseStyle.block(rock.cut() + "_wall"),
			HouseStyle.block(rock.cut() + "_stairs"), HouseStyle.block(rock.cut() + "_slab"), HouseStyle.block("glass_pane"), row.color, row.color2,
			Arrays.stream(row.pots.split(" ")).map(HouseStyle::block).toArray(Block[]::new), row.form == Form.TIMBER || row.form.eastern(), paving, row.touch, lowers, uppers, roofs);
	}

	private static List<Mix> walls(String names, Wood wood, Wood trim) {
		return Arrays.stream(names.split("\\|")).map(name -> HouseStyle.wall(name, wood, trim)).toList();
	}

	/** Every kind in a list of roof tiles may name a wood of another mod before one that is always there. */
	private static String firstThatExists(String kinds) {
		StringBuilder found = new StringBuilder();
		for (String kind : kinds.split(" ")) {
			found.append(Arrays.stream(kind.split("/")).filter(k -> k.equals("turf") || HouseStyle.exists(k + "_stairs")).findFirst().orElseThrow()).append(' ');
		}
		return found.toString();
	}
}
