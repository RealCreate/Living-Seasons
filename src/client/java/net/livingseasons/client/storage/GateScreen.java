package net.livingseasons.client.storage;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.storage.StoragePayloads;
import net.livingseasons.storage.StoragePayloads.End;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** The page of a rune gate: which other gate it leads to. */
public final class GateScreen extends DrawnScreen {
	private static final int W = StorageScreen.W, H = StorageScreen.H, X = StorageScreen.X, PAGE_W = StorageScreen.PAGE_W, TOP = 76, ROW = 24, ROWS = 6;

	private StoragePayloads.Gates gates;
	private int left, top, first;

	GateScreen(StoragePayloads.Gates gates) {
		super(Component.translatable("block.livingseasons.rune_gate"));
		this.gates = gates;
	}

	void update(StoragePayloads.Gates fresh) {
		gates = fresh;
		rebuildWidgets();
	}

	private void tie(@Nullable GlobalPos to) {
		ClientPlayNetworking.send(new StoragePayloads.Tie(gates.at(), Optional.ofNullable(to)));
	}

	@Override
	protected void init() {
		left = (width - W) / 2;
		top = (height - H) / 2;
		first = Math.clamp(first, 0, Math.max(0, gates.ends().size() - ROWS));
		if (gates.other().isPresent()) {
			addRenderableWidget(new Word(X + PAGE_W - 46, 48, 46, StorageScreen.t("gate.untie"), Seals.RED, () -> tie(null)));
		}
		List<End> ends = gates.ends();
		for (int i = 0; i < Math.min(ROWS, ends.size() - first); i++) {
			End end = ends.get(first + i);
			if (end.fits() && !gates.other().map(end.at()::equals).orElse(false)) {
				addRenderableWidget(new Word(X + PAGE_W - 42, TOP + i * ROW + 3, 40, StorageScreen.t("gate.tie"), Seals.GREEN, () -> tie(end.at())));
			}
		}
	}

	private static Component where(End end, GlobalPos here) {
		if (end.at().dimension() == here.dimension()) {
			return StorageScreen.t("gate.blocks", Math.round(Math.sqrt(end.at().pos().distSqr(here.pos()))));
		}
		return StorageScreen.t("gate.world", Component.translatableWithFallback(end.at().dimension().identifier().toLanguageKey("dimension"), end.at().dimension().identifier().getPath()));
	}

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(left, top);
		ClientCompat.blit(g, StorageScreen.BOOK, 0, 0, 0, 0, W, H, 256, 256);
		Seals.centered(g, font, Seals.heading(font, Component.literal(gates.name()), PAGE_W), W / 2, 12, Seals.RED);
		Seals.centered(g, font, title, W / 2, 25, Seals.FADED);
		String to = gates.other().flatMap(o -> gates.ends().stream().filter(e -> e.at().equals(o)).findFirst()).map(End::name).orElse(null);
		g.text(font, StorageScreen.t(to == null ? "gate.nowhere" : "gate.to"), X, 41, Seals.FADED, false);
		if (to != null) {
			g.text(font, font.plainSubstrByWidth(to, PAGE_W - 50), X, 52, Seals.INK, false);
		}
		g.fill(X, 68, X + PAGE_W, 69, StorageScreen.TROUGH_EDGE);
		if (gates.ends().isEmpty()) {
			int y = TOP;
			for (var line : font.split(StorageScreen.t("gate.none"), PAGE_W)) {
				g.text(font, line, X, y, Seals.FADED, false);
				y += 10;
			}
		}
		for (int i = 0; i < Math.min(ROWS, gates.ends().size() - first); i++) {
			End end = gates.ends().get(first + i);
			int y = TOP + i * ROW;
			boolean here = gates.other().map(end.at()::equals).orElse(false);
			g.fill(X - 1, y, X + PAGE_W + 1, y + ROW - 2, here ? 0x505C8434 : 0x24785020);
			g.text(font, font.plainSubstrByWidth(end.name(), PAGE_W - 48), X + 3, y + 2, end.great() ? Seals.GOLD_INK : Seals.INK, false);
			g.text(font, end.fits() ? where(end, gates.at()) : StorageScreen.t("gate.needs_great"), X + 3, y + 12, end.fits() ? Seals.FADED : Seals.RED, false);
		}
		g.pose().popMatrix();
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		first -= (int) Math.signum(dy);
		rebuildWidgets();
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private final class Word extends DrawnButton {
		private final int x, y, w, color;
		private final Runnable press;

		Word(int x, int y, int w, Component word, int color, Runnable press) {
			super(left + x, top + y, w, 15, word);
			this.x = left + x;
			this.y = top + y;
			this.w = w;
			this.color = color;
			this.press = press;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.run();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			g.fill(x, y, x + w, y + 15, isHovered() || isFocused() ? 0xB0F6D676 : 0x30000000 | color & 0xFFFFFF);
			g.outline(x, y, w, 15, color);
			Seals.centered(g, font, getMessage(), x + w / 2, y + 4, color);
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}
}
