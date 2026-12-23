package net.livingseasons.worldgen;

import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** What our trees and rocks may stand on and grow through. */
public final class WorldgenBlocks {
	/** Ground that trees grow in. */
	public static final TagKey<Block> TREE_SOIL = tag("tree_soil");
	/** Sand and rock, for trees that can stand dry ground. */
	public static final TagKey<Block> DRY_TREE_SOIL = tag("dry_tree_soil");
	/** Ground made by world generation. Anything else that is solid was built by a structure and is left alone. */
	public static final TagKey<Block> NATURAL_GROUND = tag("natural_ground");
	private static final Map<String, BlockState> BY_NAME = new ConcurrentHashMap<>(), PLENTY = new ConcurrentHashMap<>();
	private static final boolean PLENTY_INSTALLED = FabricLoader.getInstance().isModLoaded("biomesoplenty");

	private WorldgenBlocks() {
	}

	private static TagKey<Block> tag(String name) {
		return TagKey.create(Registries.BLOCK, LivingSeasons.id(name));
	}

	/** The default state of a vanilla block. */
	public static BlockState block(String name) {
		return BY_NAME.computeIfAbsent(name, n -> BuiltInRegistries.BLOCK.getOptional(Identifier.withDefaultNamespace(n))
				.orElseThrow(() -> new IllegalStateException("No block " + n)).defaultBlockState());
	}

	/** Whether this world builds with the blocks of Biomes O' Plenty in our own biomes. */
	public static boolean usePlenty() {
		return WorldSettings.active().biomesOPlenty == WorldSettings.PLENTY_BLOCKS && PLENTY_INSTALLED;
	}

	/** A block of Biomes O' Plenty if this world uses them and there is one with this name, otherwise the vanilla one. */
	public static BlockState block(@Nullable String plenty, String vanilla) {
		if (plenty != null && usePlenty()) {
			BlockState state = PLENTY.computeIfAbsent(plenty, n -> BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("biomesoplenty", n))
					.orElse(Blocks.AIR).defaultBlockState());
			if (!state.isAir()) {
				return state;
			}
		}
		return block(vanilla);
	}

	/** Air, plants, snow, water and leaves: wood and rock can take their place. */
	public static boolean isOpen(BlockState state) {
		return state.isAir() || state.is(BlockTags.REPLACEABLE_BY_TREES) || state.is(BlockTags.LEAVES) || state.is(Blocks.SNOW)
				|| state.is(Blocks.VINE) || state.is(Blocks.PINK_PETALS) && WorldSettings.active().fallenPetals;
	}

	public static boolean isNatural(BlockState state) {
		return state.is(NATURAL_GROUND) || state.is(TREE_SOIL) || state.is(DRY_TREE_SOIL);
	}
}
