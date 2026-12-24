package net.livingseasons.client.villagers;

import net.livingseasons.band.BandPayloads;
import net.livingseasons.caravans.CaravanNews;
import net.livingseasons.caravans.Land;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.VillagePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;

/**
 * The parchment that slides in from the left edge when you come to a village, and when it changes its mind about you: its name,
 * your coat of arms there and your bar, which moves to its new place.
 */
public final class VillageCard {
	private static final int SLIDE_MS = 300;
	private static final int WELCOME_MS = 4500;
	private static final int NEWS_MS = 4000;
	/** When the bar begins to move, and how long it does. */
	private static final int MOVE_AT = 600;
	private static final int MOVE_MS = 900;
	/** How much of the parchment stays behind the edge of the screen. */
	private static final int TUCKED = 11;
	private static final int HEIGHT = 52;

	private static final ArrayDeque<CustomPacketPayload> WAITING = new ArrayDeque<>();
	private static @Nullable CustomPacketPayload card;
	private static long opened;
	private static boolean chimed;

	private VillageCard() {
	}

	public static void show(VillagePayloads.News news) {
		VillageArt.levels = news.levels();
		WAITING.add(news);
	}

	/** A caravan comes by: where from, and where to. */
	public static void show(CaravanNews news) {
		WAITING.add(news);
	}

	/** Something of the quest line or of an army. */
	public static void show(BandPayloads.News news) {
		WAITING.add(news);
	}

	public static void reset() {
		WAITING.clear();
		card = null;
	}

	/** How long the card has been there, in milliseconds, or -1. */
	public static long age() {
		return card == null ? -1 : Util.getMillis() - opened;
	}

	private static long length(CustomPacketPayload card) {
		return !(card instanceof VillagePayloads.News news) || news.before() == news.after() ? WELCOME_MS : NEWS_MS;
	}

	public static void extract(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		long now = Util.getMillis();
		if (card != null && now - opened > length(card)) {
			card = null;
		}
		if (card == null) {
			card = WAITING.poll();
			if (card == null) {
				return;
			}
			opened = now;
			chimed = false;
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
		}
		long age = now - opened;
		float t = 1f - Math.clamp(Math.min(age, length(card) - age) / (float) SLIDE_MS, 0f, 1f);
		int visible = Seals.BOARD_W - TUCKED;
		int x = Math.round(visible * (1f - t * t * t)) - Seals.BOARD_W;
		int y = Math.max(4, g.guiHeight() / 4 - HEIGHT / 2);
		Seals.board(g, x, y, HEIGHT);
		if (card instanceof VillagePayloads.News news) {
			reputation(g, mc, news, age, x, y);
		} else if (card instanceof CaravanNews news) {
			caravan(g, mc, news, x, y);
		} else if (card instanceof BandPayloads.News news) {
			story(g, mc, news, x, y);
		}
	}

	private static void caravan(GuiGraphicsExtractor g, Minecraft mc, CaravanNews news, int x, int y) {
		int left = x + TUCKED + 5;
		int text = left + VillageArt.ARMS_W + 5;
		int right = x + Seals.BOARD_W - 9;
		VillageArt.wagon(g, left, y + 11);
		g.text(mc.font, Seals.heading(mc.font, Component.translatable("livingseasons.caravan"), right - text), text, y + 10, Seals.INK, false);
		g.text(mc.font, Seals.cut(mc.font, place(news.fromTown(), news.from(), "from"), right - text), text, y + 24, Seals.INK, false);
		g.text(mc.font, Seals.cut(mc.font, place(news.toTown(), news.to(), "to"), right - text), text, y + 35, Seals.GREEN, false);
	}

	private static void story(GuiGraphicsExtractor g, Minecraft mc, BandPayloads.News news, int x, int y) {
		int left = x + TUCKED + 5;
		int text = left + VillageArt.ARMS_W + 5;
		int right = x + Seals.BOARD_W - 9;
		VillageArt.sign(g, left, y + 11, news.sign());
		g.text(mc.font, Seals.heading(mc.font, Component.translatable(news.title(), news.name()), right - text), text, y + 10, Seals.INK, false);
		int color = switch (news.sign()) {
			case ARMY -> Seals.RED;
			case DONE -> Seals.GREEN;
			default -> Seals.INK;
		};
		var lines = mc.font.split(Component.translatable(news.text(), news.name()), right - text);
		for (int i = 0; i < Math.min(3, lines.size()); i++) {
			g.text(mc.font, lines.get(i), text, y + (lines.size() > 2 ? 20 : 23) + i * 9, color, false);
		}
	}

	private static String place(String town, Land land, String way) {
		return Component.translatable("livingseasons.caravan." + way, town.isEmpty() ? land.title() : Component.literal(town)).getString();
	}

	private static void reputation(GuiGraphicsExtractor g, Minecraft mc, VillagePayloads.News card, long age, int x, int y) {
		float moved = Math.clamp((age - MOVE_AT) / (float) MOVE_MS, 0f, 1f);
		float points = card.before() + (card.after() - card.before()) * moved * moved * (3 - 2 * moved);
		Standing standing = VillageArt.standing(Math.round(points));
		if (!chimed && moved >= 1f && VillageArt.standing(card.before()) != VillageArt.standing(card.after())) {
			chimed = true;
			mc.getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(
				card.after() > card.before() ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO), 1f, 0.6f));
		}

		int left = x + TUCKED + 5;
		int text = left + VillageArt.ARMS_W + 5;
		int right = x + Seals.BOARD_W - 9;
		VillageArt.arms(g, left, y + 11, standing, true);
		g.text(mc.font, Seals.heading(mc.font, Component.literal(card.town()), right - text), text, y + 10, Seals.INK, false);
		VillageArt.bar(g, text, y + 25, right - text, 7, points);
		int change = card.after() - card.before();
		if (change == 0) {
			g.text(mc.font, Component.translatable(standing.key()), text, y + 35, VillageArt.ink(standing), false);
		} else {
			String why = card.why().isEmpty() ? "" : Component.translatable("livingseasons.village.why." + card.why()).getString();
			g.text(mc.font, Seals.cut(mc.font, why, right - text), text, y + 35, change > 0 ? Seals.GREEN : Seals.RED, false);
		}
	}
}
