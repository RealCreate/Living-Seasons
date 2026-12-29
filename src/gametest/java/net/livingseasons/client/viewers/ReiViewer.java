package net.livingseasons.client.viewers;

import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.view.ViewSearchBuilder;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.plugins.PluginManager;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.livingseasons.LivingSeasons;
import net.minecraft.world.item.ItemStack;

import org.jspecify.annotations.Nullable;

import java.util.List;

/** REI for ViewersTest. Only loaded with REI. */
final class ReiViewer implements ViewersTest.Viewer {
	static ViewersTest.Viewer get() {
		return new ReiViewer();
	}

	@Override
	public boolean ready() {
		return !PluginManager.areAnyReloading() && DisplayRegistry.getInstance().getAll().values().stream().mapToInt(List::size).sum() > 500;
	}

	private static ViewSearchBuilder search(ItemStack stack, boolean uses) {
		ViewSearchBuilder search = ViewSearchBuilder.builder();
		return uses ? search.addUsagesFor(EntryStacks.of(stack)) : search.addRecipesFor(EntryStacks.of(stack));
	}

	@Override
	public int making(ItemStack stack) {
		return search(stack, false).buildMapInternal().values().stream().mapToInt(List::size).sum();
	}

	@Override
	public int using(ItemStack stack) {
		return search(stack, true).buildMapInternal().values().stream().mapToInt(List::size).sum();
	}

	@Override
	public int ours(ItemStack stack) {
		return search(stack, false).buildMapInternal().entrySet().stream().filter(e -> e.getKey().getIdentifier().getNamespace().equals(LivingSeasons.MOD_ID)).mapToInt(e -> e.getValue().size()).sum();
	}

	@Override
	public int pages(Pages.Kind kind) {
		return DisplayRegistry.getInstance().get(CategoryIdentifier.of(kind.id())).size();
	}

	@Override
	public void show(ItemStack stack, boolean uses, Pages.@Nullable Kind kind) {
		ViewSearchBuilder search = search(stack, uses);
		(kind == null ? search : search.setPreferredOpenedCategory(CategoryIdentifier.of(kind.id()))).open();
	}
}
