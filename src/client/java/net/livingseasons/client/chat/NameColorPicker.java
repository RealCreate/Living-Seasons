package net.livingseasons.client.chat;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.livingseasons.chat.NameColors;
import net.livingseasons.chat.NameColors.Shade;
import net.livingseasons.client.compat.DrawnButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** While you write in the chat: a button at the right edge that opens a small palette for the color of your name. */
public final class NameColorPicker {
	private static final int EDGE = 0xFF2A180C, GOLD = 0xFFF6D676, BACK = 0xE0201812;
	private static final int COLUMNS = 8, CELL = 16, W = COLUMNS * CELL + 8, H = 2 * CELL + 22;

	private NameColorPicker() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof ChatScreen && client.player != null && ClientPlayNetworking.canSend(NameColors.Choose.TYPE)) {
				add(client, screen);
			}
		});
	}

	private static void add(Minecraft client, Screen screen) {
		int right = screen.width - 4, bottom = screen.height - 32;
		List<Plain> palette = new ArrayList<>();
		Plain board = new Board(right - W, bottom - H);
		palette.add(board);
		for (Shade shade : Shade.values()) {
			palette.add(new Swatch(shade, board.getX() + 4 + shade.ordinal() % COLUMNS * CELL, board.getY() + 18 + shade.ordinal() / COLUMNS * CELL));
		}
		palette.forEach(b -> b.show(false));
		// Clicks go to the first that is hit, and what is drawn last lies on top. So the board comes first, but takes no clicks.
		Screens.getWidgets(screen).add(new Opener(right - 16, bottom + 2, palette));
		Screens.getWidgets(screen).addAll(palette);
		// Whatever was clicked, the next letter belongs into the chat.
		ScreenMouseEvents.afterMouseClick(screen).register((s, event, consumed) -> {
			s.children().stream().filter(EditBox.class::isInstance).findFirst().ifPresent(s::setFocused);
			return consumed;
		});
	}

	private abstract static class Plain extends DrawnButton {
		Plain(int x, int y, int w, int h, Component message) {
			super(x, y, w, h, message);
		}

		void show(boolean shown) {
			visible = shown;
		}

		boolean isShown() {
			return visible;
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** A drop of paint in the color you have now. */
	private static final class Opener extends Plain {
		private static final String[] DROP = {"....#....", "...#o#...", "...#o#...", "..#ooo#..", ".#looooo#", ".#loooo##", ".#looooo#", "..#ooo#..", "...###..."};
		private final List<Plain> palette;

		Opener(int x, int y, List<Plain> palette) {
			super(x, y, 16, 15, Component.translatable("livingseasons.name_color"));
			this.palette = palette;
			setTooltip(Tooltip.create(getMessage()));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			palette.forEach(b -> b.show(!b.isShown()));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			int x = getX(), y = getY(), color = 0xFF000000 | NameColors.of(Minecraft.getInstance().player).color;
			g.fill(x, y, x + width, y + height, BACK);
			g.outline(x, y, width, height, isHovered() || palette.getFirst().isShown() ? GOLD : 0xFF80541C);
			for (int row = 0; row < DROP.length; row++) {
				for (int i = 0; i < 9; i++) {
					char key = DROP[row].charAt(i);
					if (key != '.') {
						g.fill(x + 3 + i, y + 3 + row, x + 4 + i, y + 4 + row, key == '#' ? EDGE : key == 'l' ? 0xFFFFFFFF : color);
					}
				}
			}
		}
	}

	/** What lies behind the colors, with a line that shows how you will look. */
	private static final class Board extends Plain {
		Board(int x, int y) {
			super(x, y, W, H, Component.translatable("livingseasons.name_color"));
			active = false;
		}

		@Override
		public void onPress(InputWithModifiers input) {
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			Minecraft mc = Minecraft.getInstance();
			Font font = mc.font;
			int x = getX(), y = getY();
			g.fill(x, y, x + W, y + H, BACK);
			g.outline(x, y, W, H, 0xFF80541C);
			Component name = Component.literal(mc.player.getPlainTextName() + ":").withStyle(s -> s.withBold(true).withColor(NameColors.of(mc.player).color));
			g.text(font, Component.empty().append(name).append(" ").append(Component.translatable("livingseasons.name_color.hello")), x + 5, y + 6, 0xFFFFFFFF, true);
		}
	}

	private static final class Swatch extends Plain {
		private final Shade shade;

		Swatch(Shade shade, int x, int y) {
			super(x, y, CELL, CELL, shade.title());
			this.shade = shade;
			setTooltip(Tooltip.create(getMessage()));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			ClientPlayNetworking.send(new NameColors.Choose(shade));
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			boolean mine = NameColors.of(Minecraft.getInstance().player) == shade;
			int x = getX(), y = getY(), color = 0xFF000000 | shade.color;
			g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, mine || isHovered() ? GOLD : EDGE);
			g.fill(x + 2, y + 2, x + CELL - 2, y + CELL - 2, mine ? EDGE : color);
			g.fill(x + 3, y + 3, x + CELL - 3, y + CELL - 3, color);
			g.fill(x + 3, y + 3, x + CELL - 3, y + 4, 0x60FFFFFF);
			g.fill(x + 3, y + CELL - 4, x + CELL - 3, y + CELL - 3, 0x40000000);
		}
	}
}
