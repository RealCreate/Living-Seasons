package net.livingseasons.storage;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;

/** Recipes on parchment, as the guide shows them. Up to two at once, 113 by 68 each, below each other. */
final class RecipePictures extends Screen {
	/** What goes in, three in a row, and what comes out. */
	record Page(String name, List<ItemStack> in, ItemStack out) {
		int width() {
			return 113;
		}

		int height() {
			return in.size() > 3 ? 68 : 30;
		}
	}

	private final List<Page> pages;

	RecipePictures(List<Page> pages) {
		super(Component.empty());
		this.pages = pages;
	}

	static Page of(ServerPlayer p, RecipeHolder<?> recipe) {
		ContextMap context = SlotDisplayContext.fromLevel(p.level());
		RecipeDisplay display = recipe.value().display().getFirst();
		List<ItemStack> in = new ArrayList<>();
		if (display instanceof ShapedCraftingRecipeDisplay shaped) {
			for (int i = 0; i < 9; i++) {
				int x = i % 3, y = i / 3;
				in.add(x < shaped.width() && y < shaped.height() ? shaped.ingredients().get(y * shaped.width() + x).resolveForFirstStack(context) : ItemStack.EMPTY);
			}
		} else if (display instanceof ShapelessCraftingRecipeDisplay shapeless) {
			for (SlotDisplay one : shapeless.ingredients()) {
				in.add(one.resolveForFirstStack(context));
			}
			while (in.size() % 3 != 0) {
				in.add(ItemStack.EMPTY);
			}
		} else if (display instanceof SmithingRecipeDisplay smithing) {
			for (SlotDisplay one : List.of(smithing.template(), smithing.base(), smithing.addition())) {
				in.add(one.resolveForFirstStack(context));
			}
		}
		return new Page(recipe.id().identifier().getPath(), in, display.result().resolveForFirstStack(context));
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		for (int i = 0; i < pages.size(); i++) {
			page(g, pages.get(i), 0, i * 68);
		}
	}

	private void page(GuiGraphicsExtractor g, Page page, int x, int y) {
		int w = page.width(), h = page.height();
		g.fill(x, y, x + w, y + h, 0xFF5E341A);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFDEB054);
		g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xFF5E341A);
		g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFFE7D3A5);
		int rows = page.in().size() / 3, top = (h - rows * 19 + 1) / 2;
		for (int i = 0; i < page.in().size(); i++) {
			slot(g, page.in().get(i), x + 5 + i % 3 * 19, y + top + i / 3 * 19, 18);
		}
		int middle = y + h / 2;
		g.fill(x + 65, middle - 1, x + 74, middle + 2, 0xFF8C221A);
		for (int i = 0; i < 5; i++) {
			g.fill(x + 73 + i, middle - 4 + i, x + 74 + i, middle + 5 - i, 0xFF8C221A);
		}
		slot(g, page.out(), x + 84, middle - 11, 22);
	}

	private void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size) {
		g.fill(x, y, x + size, y + size, 0xFFF6E8C4);
		g.fill(x, y, x + size - 1, y + size - 1, 0xFF96764A);
		g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xFFCBB07C);
		int in = (size - 16) / 2;
		g.item(stack, x + in, y + in);
		g.itemDecorations(font, stack, x + in, y + in);
	}
}
