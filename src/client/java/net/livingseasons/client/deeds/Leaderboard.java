package net.livingseasons.client.deeds;

import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.skills.MountCard;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.deeds.Standings;
import net.livingseasons.deeds.StandingsPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Who has the most renown: a parchment that hangs at the side of the screen while you hold Tab, or always when pinned. */
public final class Leaderboard {
	private static final int ROWS = 8;
	private static final int ROW_H = 15;

	private static List<Standings.Entry> entries = List.of();

	private Leaderboard() {
	}

	public static void onSync(StandingsPayload payload) {
		entries = payload.entries();
	}

	public static void reset() {
		entries = List.of();
	}

	static List<Standings.Entry> entries() {
		return entries;
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (entries.isEmpty() || mc.player == null || !(SeasonsConfig.INSTANCE.leaderboardPinned || mc.options.keyPlayerList.isDown())
			|| ClientCompat.screen(mc) instanceof DeedsScreen || MountCard.showing()) {
			return;
		}
		Font font = mc.font;
		String me = mc.player.getScoreboardName();
		int shown = Math.min(ROWS, entries.size());
		int mine = place(me);
		boolean below = mine >= shown;
		int height = 34 + (shown + (below ? 1 : 0)) * ROW_H;
		int x = g.guiWidth() - Seals.BOARD_W - 4;
		int y = (g.guiHeight() - height) / 2;
		Seals.board(g, x, y, height);
		Seals.centered(g, font, Seals.heading(font, Component.literal("Renown"), 110), x + Seals.BOARD_W / 2, y + 11, Seals.RED);
		for (int i = 0; i < shown; i++) {
			row(g, font, entries.get(i), i + 1, x + 12, y + 25 + i * ROW_H, 108, entries.get(i).name().equals(me));
		}
		if (below) {
			row(g, font, entries.get(mine), mine + 1, x + 12, y + 25 + shown * ROW_H, 108, true);
		}
	}

	private static int place(String name) {
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i).name().equals(name)) {
				return i;
			}
		}
		return -1;
	}

	/** One line: a medal or a number, the name, the renown. Your own line is marked. */
	private static void row(GuiGraphicsExtractor g, Font font, Standings.Entry entry, int place, int x, int y, int width, boolean me) {
		row(g, font, entry, place, x, y, width, me, me ? Seals.RED : Seals.INK, Seals.GOLD_INK);
	}

	static void row(GuiGraphicsExtractor g, Font font, Standings.Entry entry, int place, int x, int y, int width, boolean me, int ink, int number) {
		if (me) {
			g.fill(x - 1, y, x + width + 1, y + ROW_H - 1, 0x38CE982C);
		}
		if (place <= 3) {
			Seals.medal(g, x + 1, y, place);
		} else {
			String at = String.valueOf(place);
			g.text(font, at, x + 7 - font.width(at) / 2, y + 3, ink, false);
		}
		String renown = String.valueOf(entry.renown());
		int right = x + width - font.width(renown) - 2;
		g.text(font, renown, right, y + 3, number, false);
		g.text(font, Seals.cut(font, entry.name(), right - x - 21), x + 17, y + 3, ink, false);
	}
}
