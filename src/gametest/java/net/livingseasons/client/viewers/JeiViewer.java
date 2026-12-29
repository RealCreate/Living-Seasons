package net.livingseasons.client.viewers;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.livingseasons.LivingSeasons;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** JEI for ViewersTest. Only loaded with JEI. */
public final class JeiViewer implements IModPlugin, ViewersTest.Viewer {
	private static IJeiRuntime runtime;

	static ViewersTest.Viewer get() {
		return new JeiViewer();
	}

	@Override
	public Identifier getPluginUid() {
		return LivingSeasons.id("test");
	}

	@Override
	public void onRuntimeAvailable(IJeiRuntime now) {
		runtime = now;
	}

	@Override
	public boolean ready() {
		return runtime != null;
	}

	private static IFocus<ItemStack> focus(ItemStack stack, boolean uses) {
		return runtime.getJeiHelpers().getFocusFactory().createFocus(uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack);
	}

	private static int count(IFocus<ItemStack> focus) {
		IRecipeManager recipes = runtime.getRecipeManager();
		return recipes.createRecipeCategoryLookup().limitFocus(List.of(focus)).get().mapToInt(c -> count(recipes, c, focus)).sum();
	}

	private static <T> int count(IRecipeManager recipes, IRecipeCategory<T> category, IFocus<ItemStack> focus) {
		return (int) recipes.createRecipeLookup(category.getRecipeType()).limitFocus(List.of(focus)).get().count();
	}

	@Override
	public int making(ItemStack stack) {
		return count(focus(stack, false));
	}

	@Override
	public int using(ItemStack stack) {
		return count(focus(stack, true));
	}

	@Override
	public int ours(ItemStack stack) {
		IRecipeManager recipes = runtime.getRecipeManager();
		return recipes.createRecipeCategoryLookup().limitFocus(List.of(focus(stack, false))).get().filter(c -> c.getRecipeType().getUid().getNamespace().equals(LivingSeasons.MOD_ID))
			.mapToInt(c -> count(recipes, c, focus(stack, false))).sum();
	}

	@Override
	public int pages(Pages.Kind kind) {
		return (int) runtime.getRecipeManager().getRecipeType(kind.id()).map(t -> runtime.getRecipeManager().createRecipeLookup(t).get().count()).orElse(0L).longValue();
	}

	@Override
	public void show(ItemStack stack, boolean uses, Pages.@Nullable Kind kind) {
		IFocus<?> station = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.CRAFTING_STATION, VanillaTypes.ITEM_STACK, stack);
		runtime.getRecipesGui().show(uses ? List.of(focus(stack, true), station) : List.of(focus(stack, false)));
		if (kind != null) {
			runtime.getRecipeManager().getRecipeType(kind.id()).ifPresent(runtime.getRecipesGui()::setRecipeCategory);
		}
	}
}
