package net.livingseasons.caravans;

import com.mojang.serialization.Codec;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.villagers.SeasonGoods;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The kinds of land that caravans come through: what each has to sell, what is scarce there, and how its carts look. */
public enum Land implements StringRepresentable {
	DESERT("cactus x 8 @ 1; orange_terracotta x 16 @ 2; cut_sandstone x 32 @ 2; rabbit_foot @ 5; brush @ 3; magma_cream x 4 @ 5",
		"melon_slice x 16 > 2; packed_ice x 6 > 2", Blocks.ACACIA_PLANKS, DyeColor.ORANGE, DyeColor.YELLOW),
	BADLANDS("red_sand x 16 @ 1; terracotta x 32 @ 2; gold_nugget x 24 @ 4; dead_bush x 4 @ 1; red_sandstone x 24 @ 2; powered_rail x 8 @ 5",
		"bread x 8 > 2; oak_log x 16 > 2", Blocks.MANGROVE_PLANKS, DyeColor.RED, DyeColor.ORANGE),
	SAVANNA("acacia_log x 16 @ 2; acacia_sapling x 3 @ 1; hay_block x 6 @ 3; saddle @ 5; leather x 12 @ 3; armadillo_scute x 2 @ 5",
		"sweet_berries x 12 > 1; iron_ingot x 4 > 1", Blocks.ACACIA_PLANKS, DyeColor.YELLOW, DyeColor.RED),
	JUNGLE("cocoa_beans x 12 @ 1; bamboo x 24 @ 1; melon_seeds x 6 @ 1; jungle_sapling x 4 @ 2; vine x 12 @ 1; slime_ball x 6 @ 4",
		"white_wool x 8 > 2; coal x 12 > 1", Blocks.JUNGLE_PLANKS, DyeColor.LIME, DyeColor.WHITE),
	SNOW("blue_ice x 6 @ 3; packed_ice x 24 @ 2; snow_block x 16 @ 1; rabbit_hide x 8 @ 2; snowball x 16 @ 1; leather_boots @ 2",
		"white_wool x 8 > 2; coal x 8 > 1", Blocks.SPRUCE_PLANKS, DyeColor.LIGHT_BLUE, DyeColor.WHITE),
	TAIGA("spruce_log x 16 @ 2; sweet_berries x 24 @ 1; podzol x 8 @ 2; fern x 8 @ 1; pumpkin x 8 @ 2; name_tag @ 6",
		"wheat x 16 > 1; glass x 12 > 1", Blocks.SPRUCE_PLANKS, DyeColor.BROWN, DyeColor.WHITE),
	SWAMP("lily_pad x 8 @ 1; clay_ball x 24 @ 2; mud x 16 @ 1; brown_mushroom x 8 @ 1; slime_ball x 8 @ 4; fermented_spider_eye x 3 @ 3",
		"torch x 32 > 1; bread x 8 > 2", Blocks.DARK_OAK_PLANKS, DyeColor.GREEN, DyeColor.BROWN),
	MOUNTAINS("calcite x 24 @ 2; coal x 16 @ 2; copper_ingot x 12 @ 3; amethyst_shard x 6 @ 3; pointed_dripstone x 8 @ 2; ender_pearl @ 5",
		"bread x 8 > 2; oak_log x 16 > 2", Blocks.SPRUCE_PLANKS, DyeColor.GRAY, DyeColor.WHITE),
	COAST("kelp x 16 @ 1; sand x 32 @ 2; cooked_salmon x 10 @ 3; brain_coral_block x 4 @ 3; sea_pickle x 6 @ 2; prismarine_shard x 8 @ 4; nautilus_shell @ 6",
		"string x 12 > 2; oak_log x 16 > 2", Blocks.BIRCH_PLANKS, DyeColor.CYAN, DyeColor.WHITE),
	BLOSSOM("cherry_log x 16 @ 2; cherry_sapling x 3 @ 2; pink_petals x 16 @ 1; candle x 8 @ 2; honey_bottle x 4 @ 3; honeycomb x 8 @ 3",
		"paper x 16 > 1; salmon x 6 > 1", Blocks.CHERRY_PLANKS, DyeColor.PINK, DyeColor.WHITE),
	FOREST("oak_log x 16 @ 2; birch_log x 16 @ 2; dark_oak_sapling x 4 @ 2; moss_block x 16 @ 2; apple x 12 @ 2; honeycomb x 6 @ 3; golden_apple @ 9",
		"iron_ingot x 4 > 1; salmon x 6 > 1", Blocks.OAK_PLANKS, DyeColor.GREEN, DyeColor.WHITE),
	PLAINS("bread x 12 @ 2; hay_block x 6 @ 2; white_wool x 16 @ 3; sunflower x 4 @ 1; egg x 12 @ 1; golden_carrot x 8 @ 4; bell @ 12",
		"coal x 12 > 1; oak_log x 16 > 2", Blocks.OAK_PLANKS, DyeColor.WHITE, DyeColor.RED);

	public static final Codec<Land> CODEC = StringRepresentable.fromEnum(Land::values);
	/** Tells these goods from all others. It is saved with the offer. */
	private static final float MARK = 0.0523f;

	private static final TagKey<Biome> IS_DESERT = common("is_desert");
	private static final TagKey<Biome> IS_SANDY = common("is_sandy");
	private static final TagKey<Biome> IS_SNOWY = common("is_snowy");
	private static final TagKey<Biome> IS_ICY = common("is_icy");
	private static final TagKey<Biome> IS_SWAMP = common("is_swamp");
	private static final TagKey<Biome> IS_PLAINS = common("is_plains");

	private final String sells;
	private final String buys;
	private final Block wood;
	private final DyeColor cloth;
	private final DyeColor stripes;

	Land(String sells, String buys, Block wood, DyeColor cloth, DyeColor stripes) {
		this.sells = sells;
		this.buys = buys;
		this.wood = wood;
		this.cloth = cloth;
		this.stripes = stripes;
	}

	private static TagKey<Biome> common(String name) {
		return TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("c", name));
	}

	public static Land of(Holder<Biome> biome) {
		String name = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		float warmth = biome.value().getBaseTemperature();
		if (biome.is(BiomeTags.IS_BADLANDS)) {
			return BADLANDS;
		}
		if (biome.is(BiomeTags.IS_SAVANNA)) {
			return SAVANNA;
		}
		if (biome.is(BiomeTags.IS_BEACH) || biome.is(BiomeTags.IS_OCEAN)) {
			return COAST;
		}
		if (biome.is(IS_DESERT) || biome.is(IS_SANDY)) {
			return DESERT;
		}
		if (biome.is(IS_SNOWY) || biome.is(IS_ICY) || warmth < 0.15f) {
			return SNOW;
		}
		if (biome.is(BiomeTags.IS_JUNGLE)) {
			return JUNGLE;
		}
		if (biome.is(IS_SWAMP)) {
			return SWAMP;
		}
		if (name.contains("cherry") || name.contains("blossom") || name.contains("sakura")) {
			return BLOSSOM;
		}
		if (biome.is(BiomeTags.IS_TAIGA)) {
			return TAIGA;
		}
		if (biome.is(IS_PLAINS)) {
			return PLAINS;
		}
		if (biome.is(BiomeTags.IS_FOREST)) {
			return FOREST;
		}
		return biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL) ? MOUNTAINS : warmth >= 1.5f ? DESERT : PLAINS;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	public Component title() {
		return Component.translatable("livingseasons.land." + getSerializedName());
	}

	CartLook cart() {
		return new CartLook(CartTier.MERCHANT_WAGON, wood, CartLook.Roof.CLOTH, CartLook.Pattern.STRIPES, cloth, stripes, CartLook.Lamp.LANTERN, CartLook.Metal.COPPER);
	}

	private static List<MerchantOffer> offers(String list, int uses) {
		List<MerchantOffer> out = new ArrayList<>();
		for (String line : list.split("; ")) {
			MerchantOffer offer = SeasonGoods.offer(line, uses, MARK);
			if (offer != null) {
				out.add(offer);
			}
		}
		return out;
	}

	/** A way to the halls of the old houses, which any caravan may have heard of. */
	static MerchantOffer hallChart() {
		return new MerchantOffer(new ItemCost(Items.EMERALD, 14), new ItemStack(net.livingseasons.halls.HallItems.CHART), 1, 8, MARK);
	}

	/** What it sells. */
	List<MerchantOffer> goods() {
		return offers(sells, 5);
	}

	/** What a trader pays for on the way there. */
	List<MerchantOffer> wanted() {
		return offers(buys, 6);
	}

	public static boolean isCaravan(MerchantOffer offer) {
		return offer.getPriceMultiplier() == MARK;
	}

	/** Things to fill the cart with, that nobody robs a caravan for. */
	List<ItemStack> cargo() {
		return goods().stream().filter(o -> o.getBaseCostA().getCount() <= 3 && !o.getResult().is(Items.SADDLE)).map(o -> o.getResult().copyWithCount(1)).toList();
	}
}
