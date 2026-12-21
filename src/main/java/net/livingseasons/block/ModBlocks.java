package net.livingseasons.block;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Function;

public final class ModBlocks {
	private ModBlocks() {
	}

	public static final Block LEAF_PILE = register("leaf_pile", LeafPileBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_ORANGE)
		.replaceable()
		.forceSolidOff()
		.randomTicks()
		.strength(0.1F)
		.sound(BlockSoundSets.LEAF_LITTER)
		.ignitedByLava()
		.pushReaction(PushReaction.POPPED), true);

	public static final Block THIN_ICE = register("thin_ice", ThinIceBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.ICE)
		.friction(0.98F)
		.strength(0.3F)
		.randomTicks()
		.sound(BlockSoundSets.BRITTLE_ICE)
		.noOcclusion()
		.isRedstoneConductor((s, l, p) -> false), false);

	public static final Block SCORCHED_EARTH = register("scorched_earth", ScorchedEarthBlock::new, BlockBehaviour.Properties.of()
		.mapColor(MapColor.COLOR_BLACK)
		.strength(0.5F)
		.sound(BlockSoundSets.ROOTED_DIRT), true);

	/** Only used for its model: what deciduous leaves look like in winter. Never placed in the world. */
	public static final Block BARE_BRANCHES = register("bare_branches", Block::new, BlockBehaviour.Properties.of()
		.noCollision()
		.noOcclusion()
		.noLootTable(), false);

	private static Block register(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties, boolean withItem) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
		if (withItem) {
			ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
			Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
		}
		return block;
	}

	public static void init() {
	}
}
