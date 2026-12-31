package net.livingseasons.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A recipe as it is written on a scroll.
 *
 * @param grid   nine places of a crafting table, row by row, or a single thing for the furnace
 * @param smelt  whether it is for a furnace
 * @param result what comes out
 * @param count  how many of it
 */
public record Pattern(List<ItemVariant> grid, boolean smelt, ItemVariant result, int count) {
	public static final Codec<Pattern> CODEC = RecordCodecBuilder.create(i -> i.group(
		ItemVariant.CODEC.listOf(1, 9).fieldOf("grid").forGetter(Pattern::grid), Codec.BOOL.optionalFieldOf("smelt", false).forGetter(Pattern::smelt),
		ItemVariant.CODEC.fieldOf("result").forGetter(Pattern::result), Codec.intRange(1, 99).fieldOf("count").forGetter(Pattern::count)).apply(i, Pattern::new));
	public static final StreamCodec<RegistryFriendlyByteBuf, Pattern> STREAM_CODEC = StreamCodec.composite(
		ItemVariant.PACKET_CODEC.apply(ByteBufCodecs.list(9)), Pattern::grid, ByteBufCodecs.BOOL, Pattern::smelt,
		ItemVariant.PACKET_CODEC, Pattern::result, ByteBufCodecs.VAR_INT, Pattern::count, Pattern::new);

	/** What one round takes, each thing once. */
	public Map<ItemVariant, Long> needs() {
		Map<ItemVariant, Long> out = new LinkedHashMap<>();
		for (ItemVariant v : grid) {
			if (!v.isBlank()) {
				out.merge(v, 1L, Long::sum);
			}
		}
		return out;
	}

	/** Reads what lies in a crafting grid. Null if nothing comes of it. */
	static @Nullable Pattern read(ServerLevel level, List<ItemStack> grid, boolean smelt) {
		if (smelt) {
			List<ItemStack> in = grid.stream().filter(s -> !s.isEmpty()).toList();
			if (in.size() != 1) {
				return null;
			}
			ItemStack out = smelted(level, in.getFirst(), RecipeType.SMELTING);
			return out.isEmpty() ? null : new Pattern(List.of(ItemVariant.of(in.getFirst())), true, ItemVariant.of(out), out.getCount());
		}
		ItemStack out = craft(level, CraftingInput.of(3, 3, grid.stream().map(s -> s.copyWithCount(Math.min(1, s.getCount()))).toList()), new ArrayList<>());
		return out.isEmpty() ? null : new Pattern(grid.stream().map(ItemVariant::of).toList(), false, ItemVariant.of(out), out.getCount());
	}

	static <T extends net.minecraft.world.item.crafting.AbstractCookingRecipe> ItemStack smelted(ServerLevel level, ItemStack in, RecipeType<T> how) {
		SingleRecipeInput input = new SingleRecipeInput(in.copyWithCount(1));
		return level.recipeAccess().getRecipeFor(how, input, level).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	/** What the game itself makes of this, so a scroll can never promise more than its recipe. What stays over goes into the list. */
	static ItemStack craft(ServerLevel level, CraftingInput input, List<ItemStack> over) {
		RecipeHolder<CraftingRecipe> recipe = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level).orElse(null);
		if (recipe == null) {
			return ItemStack.EMPTY;
		}
		ItemStack out = recipe.value().assemble(input);
		if (!out.isItemEnabled(level.enabledFeatures())) {
			return ItemStack.EMPTY;
		}
		for (ItemStack left : recipe.value().getRemainingItems(input)) {
			if (!left.isEmpty()) {
				over.add(left);
			}
		}
		return out;
	}

	ItemStack craft(ServerLevel level, List<ItemStack> over) {
		return craft(level, CraftingInput.of(3, 3, grid.stream().map(ItemVariant::toStack).toList()), over);
	}
}
