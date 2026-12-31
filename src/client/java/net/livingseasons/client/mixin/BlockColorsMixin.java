package net.livingseasons.client.mixin;

import net.livingseasons.block.ModBlocks;
import net.livingseasons.client.LeafTint;
import net.livingseasons.client.SeasonalColors;
import net.livingseasons.client.distant.FarTints;
import net.livingseasons.client.SeasonalLeaves;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Set;

/** Wrap the vanilla leaf tints with seasonal colors, and color the leaf piles. */
@Mixin(BlockColors.class)
public abstract class BlockColorsMixin {
	@Inject(method = "createDefault", at = @At("RETURN"))
	private static void livingseasons$seasonalTints(CallbackInfoReturnable<BlockColors> cir) {
		BlockColors colors = cir.getReturnValue();
		for (Block leaves : SeasonalLeaves.blocks()) {
			livingseasons$wrap(colors, leaves, SeasonalColors::leaves);
		}
		livingseasons$wrap(colors, Blocks.SPRUCE_LEAVES, (state, level, pos, base) -> SeasonalColors.spruce(level, pos, base));
		livingseasons$wrap(colors, Blocks.JUNGLE_LEAVES, (state, level, pos, base) -> SeasonalColors.jungle(pos, base));
		livingseasons$wrap(colors, Blocks.ACACIA_LEAVES, (state, level, pos, base) -> SeasonalColors.acacia(pos, base));
		livingseasons$wrap(colors, Blocks.MANGROVE_LEAVES, (state, level, pos, base) -> SeasonalColors.mangrove(pos, base));
		// Biomes O' Plenty's evergreens, when it is installed.
		for (String conifer : List.of("fir", "pine", "redwood")) {
			BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("biomesoplenty", conifer + "_leaves"))
					.ifPresent(block -> livingseasons$wrap(colors, block, (state, level, pos, base) -> SeasonalColors.spruce(level, pos, base)));
		}
		for (String tropical : List.of("mahogany", "palm")) {
			BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("biomesoplenty", tropical + "_leaves"))
					.ifPresent(block -> livingseasons$wrap(colors, block, (state, level, pos, base) -> SeasonalColors.jungle(pos, base)));
		}
		colors.register(List.of(new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return 0xFFDB6A1C;
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return SeasonalColors.leafPile(pos);
			}
		}), ModBlocks.LEAF_PILE);
	}

	@Unique
	private static void livingseasons$wrap(BlockColors colors, Block block, LeafTint tint) {
		// Cherry, azalea, pale oak and poplar have no tint of their own: treat it as white.
		BlockTintSource original = colors.getTintSource(block.defaultBlockState(), 0);
		SeasonalColors.TINTS.put(block, tint);
		colors.register(List.of(new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return original == null ? -1 : original.color(state);
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				int base = original == null ? -1 : original.colorInWorld(state, level, pos);
				return FarTints.ask(level) ? base : tint.color(state, level, pos, base);
			}

			@Override
			public Set<Property<?>> relevantProperties() {
				return original == null ? Set.of() : original.relevantProperties();
			}
		}), block);
	}
}
