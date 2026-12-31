package net.livingseasons.client.storage;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.storage.PipeMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import yalter.mousetweaks.api.MouseTweaksIgnore;

import java.util.Locale;

/** What a pipe takes, where it sorts it to, what it keeps in stock or which scrolls it works from. Also what a coffer may hold. */
@MouseTweaksIgnore
public final class PipeScreen extends StorageScreen<PipeMenu> {
	public PipeScreen(PipeMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, false);
	}

	private String name() {
		return menu.kind == null ? "coffer" : menu.kind.name().toLowerCase(Locale.ROOT);
	}

	private void press(int button) {
		minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
	}

	@Override
	protected void init() {
		super.init();
		if (menu.isStock()) {
			addRenderableWidget(new Tick(X, 62, PAGE_W, t("pipe.makes"), menu::on, () -> press(PipeMenu.MAKES), plain(t("pipe.makes.about"))));
		} else if (!menu.isSort() && !menu.isCraft()) {
			addRenderableWidget(new Tick(X, 62, PAGE_W, t("pipe.except"), menu::on, () -> press(PipeMenu.EXCEPT), plain(t("pipe.except.about"))));
		}
	}

	@Override
	void page(GuiGraphicsExtractor g) {
		heading(g, title, W / 2, PAGE_W);
		if (menu.isSort()) {
			for (Direction side : Direction.values()) {
				int y = 28 + side.ordinal() * 18;
				boolean open = (menu.open >> side.ordinal() & 1) != 0;
				Seals.centered(g, font, t("side." + side.getSerializedName()), X + 7, y + 4, open ? Seals.RED : Seals.FADED);
			}
			return;
		}
		text(g, t("pipe.about." + name()), X, menu.isCraft() ? 64 : 80, PAGE_W, Seals.FADED, 6);
		Seals.centered(g, font, t(menu.isStock() ? "pipe.stock" : menu.isCraft() ? "pipe.scrolls" : menu.on() ? "pipe.not" : "pipe.only"), W / 2, 27, Seals.INK);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		if (menu.isSort()) {
			// Sides where nothing is connected.
			for (int i = 0; i < 6; i++) {
				if ((menu.open >> i & 1) == 0) {
					g.fill(leftPos + X + 17, topPos + 27 + i * 18, leftPos + X + 17 + PipeMenu.SORT_COLUMNS * 18, topPos + 45 + i * 18, 0x80D8C294);
				}
			}
		} else if (menu.isStock()) {
			for (int i = 0; i < 9; i++) {
				if (menu.count(i) > 0) {
					amount(g, brief(menu.count(i)), leftPos + PipeMenu.LEFT + i * 18, topPos + PipeMenu.TOP, 0xFFFFFFFF);
				}
			}
		}
	}

	@Override
	void hints(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = mouseX - leftPos - X, y = mouseY - topPos - 28;
		if (menu.isSort() && x >= -2 && x < 16 && y >= 0 && y < 108) {
			Direction side = Direction.values()[y / 18];
			tooltip(g, java.util.List.of(gold(t("side.name." + side.getSerializedName())), plain(t((menu.open >> side.ordinal() & 1) != 0 ? "side.open" : "side.closed"))), mouseX, mouseY);
		}
	}
}
