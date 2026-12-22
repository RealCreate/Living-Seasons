package net.livingseasons.client.compat;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.network.chat.Component;

/** A button that draws itself. See {@link DrawnScreen} for why each version has its own copy. */
public abstract class DrawnButton extends AbstractButton {
	protected DrawnButton(int x, int y, int width, int height, Component message) {
		super(x, y, width, height, message);
	}

	protected abstract void draw(GuiGraphicsExtractor g);

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		draw(g);
	}
}
