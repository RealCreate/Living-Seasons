package net.livingseasons.client.villagers;

import net.livingseasons.LivingSeasons;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.compat.DrawnButton;
import net.livingseasons.client.compat.DrawnScreen;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.people.PeopleClient;
import net.livingseasons.client.skills.SkillIcons;
import net.livingseasons.people.PeoplePayloads.HomeAsk;
import net.livingseasons.skills.Skill;
import net.livingseasons.villagers.QuestBook;
import net.livingseasons.villagers.QuestBook.Quest;
import net.livingseasons.villagers.Quests;
import net.livingseasons.villagers.Quests.State;
import net.livingseasons.villagers.Renown;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.VillagePayloads;
import net.livingseasons.villagers.VillagePayloads.Wish;
import net.livingseasons.villagers.Villages;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The quest book. At a master it shows the village on the left page and the master's quests on the right. Opened with the key it
 * lists every village you know with your bar there, and the quests you have. Same book and colors as the skills: gold is done,
 * blue is your choice, green is progress, red is harm, faded is still locked.
 */
public class VillageScreen extends DrawnScreen {
	private static final Identifier BOOK = LivingSeasons.id("textures/gui/skills/book.png");
	private static final Identifier PARTS = LivingSeasons.id("textures/gui/skills/parts.png");
	private static final Identifier TOOLTIP = LivingSeasons.id("skills");
	private static final int BLUE = 0xFF2C4E8E;
	private static final int TROUGH = 0xFFB89C6C;
	private static final int TROUGH_EDGE = 0xFF80643C;
	private static final int VEIL = 0xA8D4BC90;

	private static final int BOOK_W = 400;
	private static final int BOOK_H = 228;
	private static final int LEFT = 20;
	private static final int RIGHT = 217;
	private static final int PAGE_W = 162;
	private static final int QUESTS_Y = 40;
	private static final int QUEST_H = 33;
	private static final int QUESTS_SHOWN = 5;
	private static final int VILLAGES_Y = 42;
	private static final int VILLAGE_H = 26;
	private static final int VILLAGES_SHOWN = 5;

	private VillagePayloads.@Nullable Offers master;
	private final List<Hint> hints = new ArrayList<>();
	/** First quest and first village shown. */
	private int quests;
	private int villages;
	/** The quest to give up at a second click. */
	private String leaving = "";
	private int seen;
	private float scale = 1f;
	private int originX;
	private int originY;

	private record Hint(int x, int y, int w, int h, List<Component> lines) {
	}

	/** @param master whose quests to show, or null for your own journal */
	public VillageScreen(VillagePayloads.@Nullable Offers master) {
		super(Component.translatable("livingseasons.village.quests"));
		this.master = master;
	}

	boolean isMaster() {
		return master != null;
	}

	void update(VillagePayloads.Offers fresh) {
		master = fresh;
		rebuildWidgets();
	}

	static void seal(GuiGraphicsExtractor g, int x, int y) {
		ClientCompat.blit(g, PARTS, x, y, 62, 54, 11, 11, 256, 256);
	}

	// --- Building ---

	/** Changes with everything the book shows. */
	private int state() {
		int state = Quests.log(minecraft.player).active().hashCode() * 31 + Villages.renown(minecraft.player).hashCode();
		for (Quests.Active a : Quests.log(minecraft.player).active()) {
			Quest quest = a.what();
			state = state * 31 + (quest == null || quest.kind() != QuestBook.Kind.BRING ? 0 : carried(quest));
		}
		return state;
	}

	private List<Quests.Offer> entries() {
		if (master != null) {
			return master.offers();
		}
		List<Quests.Offer> out = new ArrayList<>();
		for (Quests.Active a : Quests.log(minecraft.player).active()) {
			Quest quest = a.what();
			if (quest != null) {
				int have = quest.kind() == QuestBook.Kind.BRING ? Math.min(quest.amount(), carried(quest)) : a.progress();
				boolean ready = have >= quest.amount();
				out.add(new Quests.Offer(a.key(), a.quest(), ready ? State.READY : State.TAKEN, have, 0, 0, 0, ItemStack.EMPTY));
			}
		}
		return out;
	}

	private int carried(Quest quest) {
		int n = 0;
		var inventory = minecraft.player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack s = inventory.getItem(i);
			n += s.is(quest.item()) && s.getComponentsPatch().isEmpty() ? s.getCount() : 0;
		}
		return n;
	}

	private List<Map.Entry<String, Renown.Entry>> known() {
		return Villages.renown(minecraft.player).towns().entrySet().stream()
			.sorted(Comparator.<Map.Entry<String, Renown.Entry>>comparingInt(e -> -e.getValue().points()).thenComparing(e -> e.getValue().name())).toList();
	}

	@Override
	protected void init() {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		seen = state();
		scale = Math.min(1f, Math.min((width - 4) / (float) BOOK_W, (height - 4) / (float) BOOK_H));
		originX = Math.round((width - BOOK_W * scale) / 2f);
		originY = Math.round((height - BOOK_H * scale) / 2f);
		hints.clear();
		List<Quests.Offer> entries = entries();
		quests = Math.clamp(quests, 0, Math.max(0, entries.size() - QUESTS_SHOWN));
		villages = Math.clamp(villages, 0, Math.max(0, known().size() - VILLAGES_SHOWN));
		for (int i = 0; i < Math.min(QUESTS_SHOWN, entries.size() - quests); i++) {
			Quests.Offer offer = entries.get(quests + i);
			if (QuestBook.get(offer.quest()) == null) {
				continue;
			}
			int y = QUESTS_Y + i * QUEST_H;
			boolean taken = offer.state() == State.TAKEN || master == null;
			addRenderableWidget(new QuestButton(offer, y, taken ? PAGE_W - 13 : PAGE_W));
			if (taken) {
				addRenderableWidget(new LeaveButton(offer.key(), RIGHT + PAGE_W - 11, y + 9));
			}
		}
		if (master != null) {
			for (Standing s : Standing.values()) {
				hints.add(new Hint(LEFT + 6 + s.ordinal() * 31, 72, VillageArt.ARMS_W, VillageArt.ARMS_H,
					List.of(gold(Component.translatable(s.key()).getString()), text(Component.translatable(s.key() + ".about").getString()))));
			}
			hints.add(new Hint(LEFT, 44, PAGE_W, 20, List.of(gold(master.points() + " / " + Standing.MOST),
				text(Component.translatable("livingseasons.village.up").getString()), plain(Component.translatable("livingseasons.village.down").getString()))));
			List<Skill> taught = taught();
			for (int i = 0; i < taught.size(); i++) {
				hints.add(new Hint(LEFT + 34 + i * 20, 152, 18, 18, List.of(gold(taught.get(i).displayName), plain("Quests of this master give XP in it"))));
			}
			if (VillageArt.standing(master.points()) != Standing.OUTLAW) {
				addRenderableWidget(new TradeButton());
			}
		}
		if (master == null) {
			addRenderableWidget(new HomeButton());
		}
		addRenderableWidget(new CloseRibbon());
	}

	private List<Skill> taught() {
		List<Skill> out = new ArrayList<>();
		for (Quest q : QuestBook.all()) {
			if (master != null && q.job().equals(master.job()) && q.skill() != null && !out.contains(q.skill())) {
				out.add(q.skill());
			}
		}
		return out;
	}

	// --- Drawing ---

	private void push(GuiGraphicsExtractor g) {
		g.pose().pushMatrix();
		g.pose().translate(originX, originY);
		g.pose().scale(scale, scale);
	}

	@Override
	protected void drawBehind(GuiGraphicsExtractor g) {
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		push(g);
		ClientCompat.blit(g, BOOK, 0, 0, 0, 0, BOOK_W, BOOK_H, 512, 256);
		if (master != null) {
			drawVillage(g, master);
		} else {
			drawVillages(g);
		}
		Seals.centered(g, font, Seals.heading(font, Component.translatable(master == null ? "livingseasons.village.your_quests" : "livingseasons.village.quests"), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		if (entries().isEmpty()) {
			empty(g, "livingseasons.village.no_quests", RIGHT);
		}
		g.pose().popMatrix();
	}

	private void drawVillage(GuiGraphicsExtractor g, VillagePayloads.Offers m) {
		Seals.centered(g, font, Seals.heading(font, Component.literal(m.townName()), PAGE_W), LEFT + PAGE_W / 2, 20, Seals.RED);
		part(g, LEFT + 1, 31, 0, 160, 160, 7);
		Standing now = VillageArt.standing(m.points());
		VillageArt.bar(g, LEFT + 2, 48, PAGE_W - 4, 10, m.points());
		for (Standing s : Standing.values()) {
			VillageArt.arms(g, LEFT + 6 + s.ordinal() * 31, 72, s, s == now);
		}
		Seals.centered(g, font, Component.translatable(now.key()), LEFT + PAGE_W / 2, 108, VillageArt.ink(now));
		part(g, LEFT + 1, 122, 0, 160, 160, 7);
		g.text(font, Seals.heading(font, Component.translatable("livingseasons.master." + m.job()), PAGE_W - 34), LEFT + 34, 137, Seals.INK, false);
		part(g, LEFT + 2, 140, 0, 26, 26, 26);
		g.item(new ItemStack(VillageJobs.icon(m.job())), LEFT + 7, 145);
		List<Skill> taught = taught();
		for (int i = 0; i < taught.size(); i++) {
			g.item(SkillIcons.of(taught.get(i)), LEFT + 34 + i * 20, 152);
		}
	}

	private void drawVillages(GuiGraphicsExtractor g) {
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.village.villages"), PAGE_W), LEFT + PAGE_W / 2, 20, Seals.RED);
		part(g, LEFT + 1, 31, 0, 160, 160, 7);
		List<Map.Entry<String, Renown.Entry>> known = known();
		if (known.isEmpty()) {
			empty(g, "livingseasons.village.no_villages", LEFT);
		}
		for (int i = 0; i < Math.min(VILLAGES_SHOWN, known.size() - villages); i++) {
			Renown.Entry e = known.get(villages + i).getValue();
			Standing standing = VillageArt.standing(e.points());
			int y = VILLAGES_Y + i * VILLAGE_H;
			VillageArt.smallArms(g, LEFT + 2, y + 3, standing);
			g.text(font, Seals.cut(font, e.name(), 84), LEFT + 20, y + 1, Seals.INK, false);
			Component level = Component.translatable(standing.key());
			g.text(font, level, LEFT + PAGE_W - 2 - font.width(level), y + 1, VillageArt.ink(standing), false);
			VillageArt.bar(g, LEFT + 20, y + 13, PAGE_W - 22, 6, e.points());
		}
	}

	private void empty(GuiGraphicsExtractor g, String key, int x) {
		int y = 92;
		for (FormattedCharSequence line : font.split(Component.translatable(key), PAGE_W - 24)) {
			g.text(font, line, x + (PAGE_W - font.width(line)) / 2, y, Seals.FADED, false);
			y += 11;
		}
	}

	private static void part(GuiGraphicsExtractor g, int x, int y, int u, int v, int w, int h) {
		ClientCompat.blit(g, PARTS, x, y, u, v, w, h, 256, 256);
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		float x = (mouseX - originX) / scale;
		float y = (mouseY - originY) / scale;
		for (Hint h : hints) {
			if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
				tooltip(g, h.lines, mouseX, mouseY);
				return;
			}
		}
		for (var child : children()) {
			if (child instanceof BookButton b && (b.isHovered() || b.isFocused())) {
				List<Component> lines = b.lines();
				if (!lines.isEmpty()) {
					tooltip(g, lines, b.isHovered() ? mouseX : b.getX(), b.isHovered() ? mouseY : b.getY());
				}
				return;
			}
		}
	}

	private void tooltip(GuiGraphicsExtractor g, List<Component> lines, int x, int y) {
		List<FormattedCharSequence> wrapped = new ArrayList<>();
		for (Component line : lines) {
			wrapped.addAll(font.split(line, 180));
		}
		g.setTooltipForNextFrame(font, wrapped, x, y, TOOLTIP);
	}

	private static MutableComponent gold(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GOLD);
	}

	private static MutableComponent text(String s) {
		return Component.literal(s).withStyle(ChatFormatting.WHITE);
	}

	private static MutableComponent plain(String s) {
		return Component.literal(s).withStyle(ChatFormatting.GRAY);
	}

	// --- Buttons ---

	/** A button placed and drawn in book coordinates. */
	private abstract class BookButton extends DrawnButton {
		final int bookX;
		final int bookY;
		final int bookW;

		BookButton(int x, int y, int w, int h, Component message) {
			super(originX + Math.round(x * scale), originY + Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), message);
			bookX = x;
			bookY = y;
			bookW = w;
		}

		abstract void drawInBook(GuiGraphicsExtractor g);

		List<Component> lines() {
			return List.of();
		}

		boolean lit() {
			return isHovered() || isFocused();
		}

		@Override
		protected void draw(GuiGraphicsExtractor g) {
			push(g);
			drawInBook(g);
			g.pose().popMatrix();
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	private final class QuestButton extends BookButton {
		private final Quests.Offer offer;
		private final Quest quest;

		QuestButton(Quests.Offer offer, int y, int w) {
			super(RIGHT, y, w, QUEST_H - 2, Component.literal(QuestBook.get(offer.quest()).text()));
			this.offer = offer;
			this.quest = QuestBook.get(offer.quest());
		}

		private boolean clickable() {
			return master != null && (offer.state() == State.NEW || offer.state() == State.READY);
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (clickable()) {
				VillagesClient.ask(offer.state() == State.NEW ? Wish.ACCEPT : Wish.HAND_IN, master.villager(), offer.key());
				active = false; // until the server answers
			}
		}

		@Override
		List<Component> lines() {
			List<Component> lines = new ArrayList<>();
			lines.add(gold(quest.text()));
			if (master == null) {
				Quests.Active a = Quests.log(minecraft.player).get(offer.key());
				lines.add(plain(Component.translatable(quest.kind() == QuestBook.Kind.LETTER ? "livingseasons.village.take_from" : "livingseasons.village.take_to", a == null ? "" : a.townName(),
					Component.translatable(quest.isAmends() ? "livingseasons.master.anyone" : "livingseasons.master." + quest.job())).getString()));
				return lines;
			}
			if (offer.emeralds() > 0) {
				lines.add(text(offer.emeralds() + " emeralds"));
			}
			if (offer.xp() > 0 && quest.skill() != null) {
				lines.add(text(offer.xp() + " " + quest.skill().displayName + " XP"));
			}
			if (!offer.extra().isEmpty()) {
				lines.add(text((offer.extra().getCount() > 1 ? offer.extra().getCount() + " " : "") + offer.extra().getHoverName().getString()));
			}
			lines.add(text("+" + offer.points() + " reputation"));
			lines.add(switch (offer.state()) {
				case NEW -> Component.literal("Click to take it on").withStyle(s -> s.withColor(0x8FB4F0));
				case READY -> Component.literal(quest.kind() == QuestBook.Kind.BRING ? "Click to hand it over" : "Click to finish it").withStyle(ChatFormatting.GREEN);
				case TAKEN -> plain(offer.progress() + " of " + quest.amount());
				case DONE -> plain("Done. New quests come every few days.");
				case LOCKED -> Component.literal(quest.tier() == 1 ? "For friends of the village" : "For heroes of the village").withStyle(ChatFormatting.RED);
			});
			return lines;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			State state = offer.state();
			if (state == State.READY) {
				g.fill(bookX, bookY, bookX + bookW, bookY + QUEST_H - 2, 0x50F6D676);
			}
			if (clickable() && lit()) {
				g.fill(bookX, bookY, bookX + bookW, bookY + QUEST_H - 2, 0x60F6D676);
				g.outline(bookX, bookY, bookW, QUEST_H - 2, state == State.READY ? Seals.GREEN : BLUE);
			}
			part(g, bookX + 1, bookY + 2, switch (state) {
				case READY, DONE -> 0;
				case NEW, TAKEN -> 28;
				case LOCKED -> 56;
			}, 26, 26, 26);
			g.item(new ItemStack(quest.item()), bookX + 6, bookY + 7);
			boolean faded = state == State.LOCKED || state == State.DONE;
			if (faded) {
				g.fill(bookX + 4, bookY + 5, bookX + 24, bookY + 25, VEIL);
			}
			if (state == State.LOCKED) {
				part(g, bookX + 18, bookY + 18, 74, 54, 9, 10);
			} else if (state == State.DONE) {
				part(g, bookX + 18, bookY + 18, 84, 54, 9, 9);
			}
			int x = bookX + 31;
			int y = bookY + 2;
			List<FormattedCharSequence> text = font.split(Component.literal(quest.text()), bookW - 33);
			for (int i = 0; i < Math.min(2, text.size()); i++) {
				g.text(font, text.get(i), x, y, faded ? Seals.FADED : Seals.INK, false);
				y += 9;
			}
			y = bookY + 21;
			if (state == State.TAKEN || master == null) {
				int right = bookX + bookW - 34;
				g.fill(x, y + 1, right, y + 7, TROUGH_EDGE);
				g.fill(x + 1, y + 2, right - 1, y + 6, TROUGH);
				g.fill(x + 1, y + 2, x + 1 + (right - x - 2) * Math.min(offer.progress(), quest.amount()) / quest.amount(), y + 6, Seals.GREEN);
				String n = offer.progress() >= 1000 ? offer.progress() / 1000 + "k" : String.valueOf(offer.progress());
				String of = quest.amount() >= 1000 ? quest.amount() / 1000 + "k" : String.valueOf(quest.amount());
				g.text(font, n + "/" + of, right + 3, y, Seals.INK, false);
				return;
			}
			if (state == State.DONE) {
				return;
			}
			if (offer.emeralds() > 0) {
				x = reward(g, new ItemStack(Items.EMERALD), String.valueOf(offer.emeralds()), x, y, faded);
			}
			if (offer.xp() > 0 && quest.skill() != null) {
				x = reward(g, SkillIcons.of(quest.skill()), "XP", x, y, faded);
			}
			if (!offer.extra().isEmpty()) {
				x = reward(g, offer.extra(), String.valueOf(offer.extra().getCount()), x, y, faded);
			}
			g.pose().pushMatrix();
			g.pose().translate(x, y - 1);
			g.pose().scale(0.35f, 0.35f);
			VillageArt.arms(g, 0, 0, Standing.FRIEND, !faded);
			g.pose().popMatrix();
			g.text(font, "+" + offer.points(), x + 11, y, faded ? Seals.FADED : Seals.GREEN, false);
		}

		private int reward(GuiGraphicsExtractor g, ItemStack icon, String text, int x, int y, boolean faded) {
			g.pose().pushMatrix();
			g.pose().translate(x, y - 1);
			g.pose().scale(0.6f, 0.6f);
			g.item(icon, 0, 0);
			g.pose().popMatrix();
			g.text(font, text, x + 11, y, faded ? Seals.FADED : Seals.INK, false);
			return x + 11 + font.width(text) + 5;
		}
	}

	/** Takes a second click. */
	private final class LeaveButton extends BookButton {
		private final String key;

		LeaveButton(String key, int x, int y) {
			super(x, y, 11, 11, Component.translatable("livingseasons.village.give_up"));
			this.key = key;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!leaving.equals(key)) {
				leaving = key;
				return;
			}
			leaving = "";
			VillagesClient.ask(Wish.GIVE_UP, -1, key);
			if (master != null) {
				VillagesClient.ask(Wish.OPEN, master.villager(), "");
			}
		}

		@Override
		List<Component> lines() {
			return List.of(leaving.equals(key) ? Component.translatable("livingseasons.village.give_up_sure").withStyle(ChatFormatting.RED) : getMessage());
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int color = leaving.equals(key) || lit() ? Seals.RED : TROUGH;
			for (int i = 0; i < 7; i++) {
				g.fill(bookX + 2 + i, bookY + 2 + i, bookX + 4 + i, bookY + 3 + i, color);
				g.fill(bookX + 8 - i, bookY + 2 + i, bookX + 10 - i, bookY + 3 + i, color);
			}
		}
	}

	/** To the village where you live, or could live. */
	private final class HomeButton extends BookButton {
		HomeButton() {
			super(LEFT + 21, 184, 120, 18, Component.translatable("livingseasons.home"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			PeopleClient.ask(HomeAsk.Wish.OPEN);
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 18, lit() ? 0xB0F6D676 : 0x305C8434);
			g.outline(bookX, bookY, bookW, 18, Seals.GREEN);
			Seals.centered(g, font, getMessage(), bookX + bookW / 2, bookY + 5, Seals.GREEN);
		}
	}

	private final class TradeButton extends BookButton {
		TradeButton() {
			super(LEFT + 41, 184, 80, 18, Component.translatable("livingseasons.village.trade"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (master != null) {
				int villager = master.villager();
				onClose();
				VillagesClient.ask(Wish.TRADE, villager, "");
			}
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + bookW, bookY + 18, lit() ? 0xB0F6D676 : 0x302C4E8E);
			g.outline(bookX, bookY, bookW, 18, BLUE);
			Seals.centered(g, font, getMessage(), bookX + bookW / 2, bookY + 5, BLUE);
		}
	}

	private final class CloseRibbon extends BookButton {
		CloseRibbon() {
			super(RIGHT + 150, 5, 15, 24, Component.translatable("gui.close"));
		}

		@Override
		public void onPress(InputWithModifiers input) {
			onClose();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			part(g, bookX, bookY, lit() ? 17 : 0, 134, 15, 24);
		}
	}

	// --- Screen ---

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (x < width / 2.0 && master == null) {
			villages += dy < 0 ? 1 : -1;
		} else {
			quests += dy < 0 ? 1 : -1;
		}
		rebuildWidgets();
		return true;
	}

	@Override
	public void tick() {
		super.tick();
		if (minecraft == null || minecraft.player == null) {
			return;
		}
		if (master != null) {
			Entity villager = minecraft.level.getEntity(master.villager());
			if (villager == null || !villager.isAlive() || villager.distanceTo(minecraft.player) > 8) {
				onClose();
			} else if (state() != seen) {
				seen = state();
				VillagesClient.ask(Wish.OPEN, master.villager(), "");
			}
		} else if (state() != seen) {
			rebuildWidgets();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
