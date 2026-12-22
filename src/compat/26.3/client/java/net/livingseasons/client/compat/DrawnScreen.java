package net.livingseasons.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws itself. The vanilla draw methods lost their mouse arguments in 26.4, so each version has its own copy. */
public abstract class DrawnScreen extends Screen {
	protected DrawnScreen(Component title) {
		super(title);
	}

	/** Behind the widgets, on top of the blurred world. */
	protected abstract void drawBehind(GuiGraphicsExtractor g);

	/** On top of the widgets. */
	protected abstract void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY);

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);
		drawBehind(g);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		drawFront(g, mouseX, mouseY);
	}
}
