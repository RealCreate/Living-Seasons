package net.livingseasons.client.villagers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.villagers.SeasonGoods;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.VillagePayloads;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jspecify.annotations.Nullable;

/**
 * The look of the trading screen: a small book with the trades on its left page and the counter on its right. Every slot and
 * button stays where the game has it, so that shortcuts and other mods go on working. The art is in trading.png, which
 * tools/ui/build_ui.py draws.
 */
public final class TradingPage {
	private static final Identifier TEXTURE = LivingSeasons.id("textures/gui/villages/trading.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	public static final Identifier SCROLLER = LivingSeasons.id("trading/scroller");
	public static final Identifier SCROLLER_DISABLED = LivingSeasons.id("trading/scroller_disabled");

	/** How far the book reaches beyond the window of the game. */
	public static final int LEFT = 10;
	public static final int TOP = 34;
	public static final int WIDTH = 296;
	public static final int HEIGHT = 210;

	private TradingPage() {
	}

	public static boolean on() {
		return SeasonsConfig.INSTANCE.tradingStyle;
	}

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, TEXTURE, x, y, u, v, w, h, 512, 256);
	}

	/** @param x the corner of the game's own window */
	public static void background(GuiGraphicsExtractor g, int x, int y, @Nullable MerchantOffer chosen) {
		part(g, x - LEFT, y - TOP, 0, 0, WIDTH, HEIGHT);
		part(g, x + 185, y + 36, chosen != null && chosen.isOutOfStock() ? 330 : 300, 90, 28, 18);
	}

	/**
	 * The headings of both pages, in the coordinates of the game's window.
	 *
	 * @param buttons whether the row of {@link CounterButton} takes the place of the line below the name
	 */
	public static void headings(GuiGraphicsExtractor g, Font font, Component title, MerchantMenu menu, boolean buttons) {
		VillagePayloads.Counter village = VillagesClient.counter();
		if (village != null) {
			Standing standing = VillageArt.standing(village.points());
			VillageArt.smallArms(g, 3, -23, standing);
			g.text(font, Seals.heading(font, Component.literal(village.town()), 78), 20, -21, Seals.RED, false);
			VillageArt.bar(g, 3, -2, 94, 7, village.points());
		} else {
			Seals.centered(g, font, Seals.heading(font, Component.translatable("merchant.trades"), 90), 50, -12, Seals.RED);
		}
		divider(g, 3, 10, 94);

		ClientCompat.blit(g, PARTS, 112, -24, 0, 26, 26, 26, 256, 256);
		g.item(new ItemStack(icon(title)), 117, -19);
		int width = 272 - 143;
		int level = menu.getTraderLevel();
		boolean levels = menu.showProgressBar() && level > 0 && level <= 5;
		g.text(font, Seals.heading(font, title, width), 143, levels ? -24 : -15, Seals.INK, false);
		if (levels) {
			g.text(font, Seals.cut(font, Component.translatable("merchant.level." + level).getString(), width), 143, -11, Seals.FADED, false);
			experience(g, 143, -1, width, menu);
		}
		if (!buttons) {
			divider(g, 112, 10, 160);
		}
	}

	private static void divider(GuiGraphicsExtractor g, int x, int y, int width) {
		ClientCompat.blit(g, PARTS, x, y, (160 - width) / 2, 160, width, 7, 256, 256);
	}

	/** The way to the next level of the merchant: green for what they have, blue for what this trade adds. */
	private static void experience(GuiGraphicsExtractor g, int x, int y, int width, MerchantMenu menu) {
		int level = menu.getTraderLevel();
		int inside = width - 2;
		int has = inside;
		int adds = 0;
		if (VillagerData.canLevelUp(level)) {
			int from = VillagerData.getMinXpPerLevel(level);
			float each = inside / (float) (VillagerData.getMaxXpPerLevel(level) - from);
			has = Math.clamp((int) ((menu.getTraderXp() - from) * each), 0, inside);
			adds = Math.clamp((int) (menu.getFutureTraderXp() * each), 0, inside - has);
		}
		g.fill(x, y, x + width, y + 6, 0xFF80643C);
		g.fill(x + 1, y + 1, x + 1 + inside, y + 5, 0xFFB89C6C);
		g.fill(x + 1, y + 1, x + 1 + has, y + 5, level == 5 ? 0xFFCE982C : Seals.GREEN);
		g.fill(x + 1 + has, y + 1, x + 1 + has + adds, y + 5, 0xFF628ECC);
	}

	/** One trade in the list, 88x20. */
	public static void row(GuiGraphicsExtractor g, Font font, int x, int y, MerchantOffer offer, boolean lit, boolean chosen) {
		boolean sold = offer.isOutOfStock();
		part(g, x, y, 300, sold ? 66 : chosen ? 44 : lit ? 22 : 0, 88, 20);
		if (chosen || lit) {
			g.outline(x, y, 88, 20, chosen ? 0xFF80541C : 0xFFB08848);
		}
		ItemStack cost = offer.getCostA();
		ItemStack before = offer.getBaseCostA();
		g.fakeItem(cost, x + 4, y + 2);
		if (cost.getCount() == before.getCount()) {
			g.itemDecorations(font, cost, x + 4, y + 2);
		} else {
			// The new price on the item, and next to it whether that is better or worse.
			g.itemDecorations(font, cost, x + 4, y + 2, String.valueOf(cost.getCount()));
			String old = String.valueOf(before.getCount());
			int at = x + (offer.getCostB().isEmpty() ? 23 : 21);
			boolean better = cost.getCount() < before.getCount();
			if (offer.getCostB().isEmpty()) {
				g.text(font, old, at, y + 7, better ? Seals.GREEN : Seals.RED, false);
				g.fill(at - 1, y + 10, at + font.width(old), y + 11, better ? Seals.GREEN : Seals.RED);
			}
		}
		if (!offer.getCostB().isEmpty()) {
			g.fakeItem(offer.getCostB(), x + 28, y + 2);
			g.itemDecorations(font, offer.getCostB(), x + 28, y + 2);
		}
		part(g, x + 50, y + 5, sold ? 314 : 300, 112, 12, 10);
		g.fakeItem(offer.getResult(), x + 67, y + 2);
		g.itemDecorations(font, offer.getResult(), x + 67, y + 2);
		if (SeasonGoods.isSeasonal(offer)) {
			part(g, x + 39, y + 5, 300, 126, 10, 10); // these never cost a second thing
		}
	}

	private static Item icon(Component title) {
		if (title.getContents() instanceof TranslatableContents t) {
			String key = t.getKey();
			if (key.startsWith("entity.minecraft.villager.")) {
				return VillageJobs.icon(key.substring(key.lastIndexOf('.') + 1));
			}
		}
		return Items.EMERALD;
	}
}
