package net.livingseasons.client.skills;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.deeds.ToastStack;
import net.livingseasons.dragonfight.PortalGate;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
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
import java.util.Locale;
import java.util.function.Function;

/**
 * The parchment that slides in from the right edge when a proud mount or the End portal turns you away: what it asks for, what you have,
 * and what is missing.
 */
public final class MountCard {
	private static final long SHOWN_MS = 6000;
	private static final int SLIDE_MS = 300;
	private static final int ROW = 16;
	/** How much of the parchment stays behind the edge of the screen. */
	private static final int TUCKED = 11;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_EDGE = 0xFF80643C;

	/** One line: a level that is asked for. */
	private record Row(String name, Skill skill, int need, int have) {
	}

	/** What asks, and what for. The rows are worked out anew every frame, since a level can rise while the card shows. */
	private record Card(Component name, Function<SkillData, List<Row>> rows) {
	}

	private static @Nullable Card card;
	/** When it came in, and when it was last asked for: another click keeps it out instead of sliding it in again. */
	private static long opened;
	private static long since;
	private static float y;

	private MountCard() {
	}

	public static void show(MountDemand.Refused refused) {
		show(new Card(refused.name(), data -> {
			List<Row> rows = new ArrayList<>();
			for (MountDemand.Part part : MountDemand.Part.values()) {
				add(rows, part.name().toLowerCase(Locale.ROOT), part.skill(data), part.need(refused.demand()), data);
			}
			return rows;
		}));
	}

	/** The End portal asks in the same way. */
	public static void show(PortalGate.Demand demand) {
		show(new Card(Component.translatable("livingseasons.portal.name"), data -> {
			List<Row> rows = new ArrayList<>();
			add(rows, "strength", MountDemand.bestWeapon(data), demand.strength(), data);
			add(rows, "toughness", Skill.TOUGHNESS, demand.toughness(), data);
			add(rows, "exploration", Skill.EXPLORATION, demand.exploration(), data);
			add(rows, "enchanting", Skill.ENCHANTING, demand.enchanting(), data);
			return rows;
		}));
	}

	private static void add(List<Row> rows, String name, Skill skill, int need, SkillData data) {
		if (need > 0) {
			rows.add(new Row(Component.translatable("livingseasons.riding.part." + name).getString(), skill, need, data.bestLevel(skill)));
		}
	}

	private static void show(Card asked) {
		long now = Util.getMillis();
		if (card == null || now - since > SHOWN_MS - SLIDE_MS) {
			opened = now;
			y = -1;
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
		}
		card = asked;
		since = now;
	}

	public static void reset() {
		card = null;
	}

	/** Whether it hangs at the right edge now, where the leaderboard would be too. */
	public static boolean showing() {
		return card != null && Util.getMillis() - since <= SHOWN_MS;
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (card == null || mc.player == null) {
			return;
		}
		if (!showing()) {
			card = null;
			return;
		}
		SkillData data = Skills.data(mc.player);
		List<Row> rows = card.rows().apply(data);
		int h = 31 + rows.size() * ROW;
		int visible = Seals.BOARD_W - TUCKED;
		int x = g.guiWidth() - Math.round(visible * out());
		int top = place(g.guiHeight(), h);
		int right = x + visible - 5;
		Seals.board(g, x, top, h);
		Seals.centered(g, mc.font, Seals.heading(mc.font, card.name(), visible - 18), x + 3 + visible / 2, top + 9, Seals.INK);
		for (int i = 0; i < rows.size(); i++) {
			Row asked = rows.get(i);
			int need = asked.need();
			int have = Math.min(asked.have(), need);
			int color = have >= need ? Seals.GREEN : Seals.RED;
			int row = top + 23 + i * ROW;
			int left = x + 29;
			g.fakeItem(SkillIcons.of(asked.skill()), x + 11, row - 2);
			String number = have + "/" + need;
			int numberX = right - mc.font.width(number);
			g.text(mc.font, Seals.cut(mc.font, asked.name(), numberX - left - 2), left, row, Seals.INK, false);
			g.text(mc.font, number, numberX, row, color, false);
			g.fill(left, row + 9, right, row + 13, TROUGH_EDGE);
			g.fill(left + 1, row + 10, right - 1, row + 12, TROUGH);
			g.fill(left + 1, row + 10, left + 1 + Math.round((right - left - 2) * have / (float) need), row + 12, color);
		}
	}

	/** How far it has slid in, 0 to 1. */
	private static float out() {
		long now = Util.getMillis();
		float t = 1f - Math.clamp(Math.min(now - opened, SHOWN_MS - (now - since)) / (float) SLIDE_MS, 0f, 1f);
		return 1f - t * t * t;
	}

	/** Halfway down the screen, or below the pop-ups when they reach that far. Moves there gently. */
	private static int place(int screen, int height) {
		int target = Math.max((screen - height) / 2, Math.min(ToastStack.bottom() + 2, screen - height - 2));
		y = y < 0 || Math.abs(target - y) < 1 ? target : y + (target - y) * 0.2f;
		return Math.round(y);
	}
}
