package net.livingseasons.client.deeds;

import net.livingseasons.compat.Compat;
import net.livingseasons.deeds.DeedBook;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** The pop-up for an advancement: a scroll that rolls open, with its seal, its name and what you got for it. */
public final class DeedToast implements Toast {
	private static final int OPEN_MS = 450;

	private final AdvancementType type;
	private final Component title;
	private final ItemStack icon;
	private final List<ItemStack> rewards;
	private Visibility visibility = Visibility.SHOW;

	private DeedToast(AdvancementHolder holder, DisplayInfo display) {
		type = Compat.frame(display);
		title = Compat.title(display);
		icon = Compat.icon(display);
		DeedBook.Deed deed = DeedBook.byId(holder.id());
		rewards = deed == null ? List.of() : deed.reward().stream().map(r -> r.skill() != null ? r.icon() : r.icon().copyWithCount(r.amount())).toList();
	}

	/** The scroll for this advancement, or the game's own pop-up if it has nothing to show. */
	public static Toast of(AdvancementHolder holder, Toast original) {
		return holder.value().display().<Toast>map(d -> new DeedToast(holder, d)).orElse(original);
	}

	@Override
	public Visibility getWantedVisibility() {
		return visibility;
	}

	@Override
	public void update(ToastManager manager, long visibleFor) {
		long time = type == AdvancementType.CHALLENGE ? 8000 : 5500;
		visibility = visibleFor >= time * manager.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, Font font, long visibleFor) {
		float t = Math.clamp(visibleFor / (float) OPEN_MS, 0f, 1f);
		t = 1f - (1f - t) * (1f - t) * (1f - t);
		int width = Math.round(40 + (Seals.SCROLL_W - 40) * t);
		Seals.scroll(g, width);
		int middle = Seals.SCROLL_W / 2;
		g.enableScissor(middle - width / 2 + 7, 0, middle + width / 2 - 7, Seals.SCROLL_H);
		contents(g, font);
		g.disableScissor();
	}

	private void contents(GuiGraphicsExtractor g, Font font) {
		Seals.seal(g, 14, 10, type, Seals.State.EARNED);
		g.fakeItem(icon, 19, 15);

		int right = Seals.SCROLL_W - 13;
		for (int i = Math.min(2, rewards.size()) - 1; i >= 0; i--) {
			right -= 18;
			g.fakeItem(rewards.get(i), right, 18);
			g.itemDecorations(font, rewards.get(i), right, 18);
		}
		int left = 45;
		String kind = type == AdvancementType.CHALLENGE ? "A legend is born" : type == AdvancementType.GOAL ? "Feat achieved" : "Deed done";
		g.text(font, kind, left, 11, type == AdvancementType.CHALLENGE ? Seals.GOLD_INK : Seals.RED, false);
		int space = right - left - 3;
		List<FormattedCharSequence> lines = font.split(title, space);
		if (lines.size() == 1) {
			g.text(font, lines.getFirst(), left, 24, Seals.INK, false);
			return;
		}
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			g.text(font, lines.get(i), left, 20 + i * 9, Seals.INK, false);
		}
	}

	@Override
	public int width() {
		return Seals.SCROLL_W;
	}

	@Override
	public int height() {
		return Seals.SCROLL_H;
	}
}
