package net.livingseasons.client.deeds;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** The look of the pop-up for new recipes: a small scroll with what you can make now. */
public final class RecipeNote {
	public static final int WIDTH = Seals.NOTE_W;
	public static final int HEIGHT = Seals.NOTE_H;

	private RecipeNote() {
	}

	/** Several recipes at once share one scroll, which shows them in turn. */
	public static void extract(GuiGraphicsExtractor g, Font font, ItemStack result, int count, long visibleFor) {
		Seals.unroll(g, true, visibleFor);
		g.fakeItem(result, 14, 10);
		g.text(font, count == 1 ? "New recipe" : count + " new recipes", 36, 9, Seals.RED, false);
		g.text(font, Seals.cut(font, result.getHoverName().getString(), WIDTH - 36 - 12), 36, 19, Seals.INK, false);
		g.disableScissor();
	}
}
