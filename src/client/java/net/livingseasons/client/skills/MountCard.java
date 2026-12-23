package net.livingseasons.client.skills;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** The parchment beside the crosshair when a proud mount turns you away: what it asks for, what you have, and what is missing. */
public final class MountCard {
	private static final long SHOWN_MS = 6000;
	private static final int ROW = 20;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_EDGE = 0xFF80643C;

	private static MountDemand.@Nullable Refused card;
	private static long since;

	private MountCard() {
	}

	public static void show(MountDemand.Refused refused) {
		long now = Util.getMillis();
		if (card == null || now - since > 500) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
		}
		card = refused;
		since = now;
	}

	public static void reset() {
		card = null;
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (card == null || mc.player == null) {
			return;
		}
		if (Util.getMillis() - since > SHOWN_MS) {
			card = null;
			return;
		}
		SkillData data = Skills.data(mc.player);
		List<MountDemand.Part> parts = new ArrayList<>();
		for (MountDemand.Part part : MountDemand.Part.values()) {
			if (part.need(card.demand()) > 0) {
				parts.add(part);
			}
		}
		int w = Seals.BOARD_W;
		int h = 40 + parts.size() * ROW;
		int x = Math.min(g.guiWidth() / 2 + 16, g.guiWidth() - w - 4);
		int y = Math.max(2, (g.guiHeight() - h) / 2);
		Seals.board(g, x, y, h);
		Seals.centered(g, mc.font, Seals.heading(mc.font, card.name(), w - 24), x + w / 2, y + 9, Seals.INK);
		Seals.centered(g, mc.font, Component.translatable("livingseasons.riding.not_yet"), x + w / 2, y + 22, Seals.RED);
		for (int i = 0; i < parts.size(); i++) {
			MountDemand.Part part = parts.get(i);
			int need = part.need(card.demand());
			int have = part.level(data);
			boolean met = have >= need;
			int top = y + 34 + i * ROW;
			g.fakeItem(SkillIcons.of(part.skill(data)), x + 11, top);
			g.text(mc.font, Component.translatable("livingseasons.riding.part." + part.name().toLowerCase(java.util.Locale.ROOT)), x + 30, top + 1, Seals.INK, false);
			String number = have + "/" + need;
			g.text(mc.font, number, x + w - 13 - mc.font.width(number), top + 1, met ? Seals.GREEN : Seals.RED, false);
			int barW = w - 13 - 30;
			g.fill(x + 30, top + 11, x + 30 + barW, top + 16, TROUGH_EDGE);
			g.fill(x + 31, top + 12, x + 29 + barW, top + 15, TROUGH);
			g.fill(x + 31, top + 12, x + 31 + Math.round((barW - 2) * Math.min(1f, have / (float) need)), top + 15, met ? Seals.GREEN : Seals.RED);
		}
	}
}
