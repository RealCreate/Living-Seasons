package net.livingseasons.client.people;

import net.livingseasons.chat.Voices;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.client.villagers.VillageJobs;
import net.livingseasons.people.Mayors;
import net.livingseasons.people.People;
import net.livingseasons.people.PeoplePayloads.Belongs;
import net.livingseasons.people.PeoplePayloads.Choice;
import net.livingseasons.people.PeoplePayloads.HomeAsk;
import net.livingseasons.people.PeoplePayloads.Page;
import net.livingseasons.people.Person;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Someone from a village: who they are on the left page, and what you can say to them on the right. */
public final class PersonScreen extends BookScreen {
	private static final int PORTRAIT_W = 62, PORTRAIT_H = 88, ROW = 17;
	private Page page;
	/** Parting two people takes a second click. */
	private boolean parting;

	PersonScreen(Page page) {
		super(Component.translatable("livingseasons.talk"));
		this.page = page;
	}

	void update(Page fresh) {
		page = fresh;
		parting = false;
		rebuildWidgets();
	}

	private @Nullable Villager villager() {
		return minecraft != null && minecraft.level != null && minecraft.level.getEntity(page.villager()) instanceof Villager v && People.of(v) != null ? v : null;
	}

	private static String job(Villager villager) {
		return villager.isBaby() ? "child" : villager.getVillagerData().profession().unwrapKey().map(k -> k.identifier().getPath()).orElse("none");
	}

	@Override
	void build() {
		Villager villager = villager();
		if (villager == null) {
			return;
		}
		Person person = People.of(villager);
		int y = 101;
		y = say(y, Choice.CHAT);
		y = say(y, Choice.JOKE);
		y = say(y, Choice.NEWS);
		if (!page.wish().isEmpty()) {
			boolean have = minecraft.player.getInventory().contains(s -> s.is(page.wish().getItem()) && s.getComponentsPatch().isEmpty());
			Component name = page.wish().getHoverName();
			addRenderableWidget(new Line(y, Component.translatable("livingseasons.talk.say.give" + (have ? "" : ".not"), name), page.wish(), Choice.GIVE,
				List.of(gold(name), plain(Component.translatable("livingseasons.talk.wishes", person.name())))));
			y += ROW;
		}
		if (page.belongs() != Belongs.NO_MATTER) {
			y = say(y, page.belongs() == Belongs.YES ? Choice.LEAVE : Choice.JOIN);
		} else if (Mayors.isMayor(villager)) {
			addRenderableWidget(new Line(y, Component.translatable("livingseasons.talk.say.live.mayor"), ItemStack.EMPTY, Choice.LIVE, List.of()));
		} else if (!page.town().isEmpty() && !villager.isBaby()) {
			addRenderableWidget(new Line(y, Component.translatable("livingseasons.talk.say.live"), ItemStack.EMPTY, null, List.of()));
		}
		int x = RIGHT, buttons = (page.trade() ? 1 : 0) + (page.quests() ? 1 : 0) + (page.belongs() == Belongs.YES && !villager.isBaby() ? 1 : 0), wide = buttons == 3 ? 51 : 78;
		if (page.belongs() == Belongs.YES && !villager.isBaby()) {
			addRenderableWidget(new WordButton(x, 192, wide, Component.translatable("livingseasons.work"), Seals.GREEN, () -> WorkPages.ask(new net.livingseasons.work.WorkPayloads.WorkerAsk(page.villager(), net.livingseasons.work.WorkPayloads.WorkerAsk.Wish.OPEN, 0)),
				plain(Component.translatable("livingseasons.work.about"))));
			x += wide + 5;
		}
		if (page.trade()) {
			addRenderableWidget(new WordButton(x, 192, wide, Component.translatable("livingseasons.village.trade"), BLUE, () -> {
				onClose();
				PeopleClient.say(page.villager(), Choice.TRADE);
			}));
			x += wide + 5;
		}
		if (page.quests()) {
			addRenderableWidget(new WordButton(x, 192, wide, Component.translatable("livingseasons.village.quests"), Seals.RED, () -> {
				onClose();
				PeopleClient.say(page.villager(), Choice.QUESTS);
			}));
		}
		if (page.belongs() == Belongs.YES && !villager.isBaby()) {
			addRenderableWidget(new Heart(person.partner().isPresent()));
		}
		hint(LEFT + PORTRAIT_W + 8, 74, 90, 22, gold(Component.translatable(person.feelingKey())), plain(Component.translatable("livingseasons.talk.mood.about")));
		hint(LEFT + PORTRAIT_W + 8, 58, 90, 12, gold(Component.translatable(person.trait().key())), plain(Component.translatable(person.trait().key() + ".about")));
	}

	private int say(int y, Choice choice) {
		String key = "livingseasons.talk.say." + choice.name().toLowerCase(java.util.Locale.ROOT);
		List<Component> about = choice == Choice.JOIN || choice == Choice.LEAVE ? List.of(plain(Component.translatable(key + ".about"))) : List.of();
		addRenderableWidget(new Line(y, Component.translatable(key), ItemStack.EMPTY, choice, about));
		return y + ROW;
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		Villager villager = villager();
		if (villager == null) {
			return;
		}
		Person person = People.of(villager);
		title(g, Component.literal(person.fullName()), LEFT);
		// The portrait.
		g.fill(LEFT + 2, 42, LEFT + 2 + PORTRAIT_W, 42 + PORTRAIT_H, TROUGH_EDGE);
		g.fillGradient(LEFT + 3, 43, LEFT + 1 + PORTRAIT_W, 41 + PORTRAIT_H, 0xFFC8D8D4, 0xFFA8B488);
		portrait(g, villager);
		int x = LEFT + PORTRAIT_W + 8;
		String job = job(villager);
		int office = villager.getAttachedOrElse(Mayors.OFFICE, 0);
		g.item(new ItemStack(VillageJobs.icon(job)), x, 41);
		text(g, office == 0 ? PeopleClient.job(job) : Component.translatable("livingseasons.mayor." + (office == 1 ? "mayor" : person.woman() ? "is_wife" : "is_husband")), x + 19, 45, 74, office == 0 ? Seals.INK : Seals.GOLD_INK, 1);
		text(g, Component.translatable(person.trait().key()), x, 60, 92, Seals.FADED, 1);
		mood(g, x, 74, Person.feeling(person.mood()));
		text(g, Component.translatable(person.feelingKey()), x + 12, 75, 82, Seals.INK, 1);
		bar(g, x, 87, 88, person.mood());
		if (page.belongs() == Belongs.YES) {
			text(g, Component.translatable("livingseasons.talk.of_yours"), x, 100, 92, Seals.GREEN, 3);
		} else if (!page.town().isEmpty()) {
			text(g, Component.translatable("livingseasons.talk.from", page.town()), x, 100, 92, Seals.FADED, 3);
		}
		part(g, LEFT + 1, 134, 0, 160, 160, 7);
		int y = 146;
		for (Component line : family(person, villager)) {
			// Beside the first line is the heart.
			y = text(g, line, LEFT + 4, y, PAGE_W - (y == 146 ? 24 : 8), Seals.INK, 2) + 2;
		}
		// What they say.
		Seals.centered(g, font, Seals.heading(font, Component.translatable("livingseasons.talk.says", person.name()), 130), RIGHT + PAGE_W / 2, 20, Seals.RED);
		part(g, RIGHT + 1, 31, 0, 160, 160, 7);
		text(g, Component.literal("\u201c").append(page.line()).append("\u201d"), RIGHT + 4, 42, PAGE_W - 8, ink(Voices.color(villager)), 5);
		part(g, RIGHT + 1, 92, 0, 160, 160, 7);
	}

	/** The color someone has in the chat, dark enough for paper. */
	private static int ink(int color) {
		float[] hsb = java.awt.Color.RGBtoHSB(color >> 16 & 255, color >> 8 & 255, color & 255, null);
		return 0xFF000000 | java.awt.Color.HSBtoRGB(hsb[0], Math.min(1, hsb[1] * 1.6f), 0.42f);
	}

	private List<Component> family(Person person, Villager villager) {
		List<Component> out = new ArrayList<>();
		if (person.partner().isPresent()) {
			out.add(Component.translatable(person.woman() ? "livingseasons.family.husband" : "livingseasons.family.wife", person.partnerName()));
		} else if (!person.partnerName().isEmpty()) {
			out.add(Component.translatable(person.woman() ? "livingseasons.family.widow" : "livingseasons.family.widower", person.partnerName()));
		}
		if (!page.children().isEmpty()) {
			out.add(Component.translatable("livingseasons.family.children", String.join(", ", page.children())));
		}
		if (!person.mother().isEmpty()) {
			out.add(Component.translatable("livingseasons.family.parents", person.mother(), person.father()));
		}
		if (out.isEmpty()) {
			out.add(Component.translatable("livingseasons.family.alone"));
		}
		return out;
	}

	private void portrait(GuiGraphicsExtractor g, Villager villager) {
		EntityRenderer<? super Villager, ?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(villager);
		if (!(renderer.createRenderState(villager, 1f) instanceof VillagerRenderState state)) {
			return;
		}
		state.shadowPieces.clear();
		state.leashStates = null;
		state.nameTag = null;
		state.scoreText = null;
		state.outlineColor = 0;
		state.lightCoords = 0xF000F0;
		state.isUnhappy = false;
		state.bodyRot = 160;
		state.yRot = 0;
		state.xRot = 0;
		state.pose = Pose.STANDING;
		state.walkAnimationSpeed = 0;
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-4));
		boolean hat = Mayors.isMayor(villager);
		float size = (villager.isBaby() ? 58 : hat ? 29 : 35) * scale;
		// This one is placed on the screen and not in the book.
		int x0 = originX + Math.round((LEFT + 3) * scale), y0 = originY + Math.round(43 * scale);
		g.entity(state, size, new Vector3f(0, villager.getBbHeight() / 2 + (hat ? 0.28f : 0.04f), 0), rotation, null, x0, y0, x0 + Math.round((PORTRAIT_W - 2) * scale), y0 + Math.round((PORTRAIT_H - 2) * scale));
	}

	/** Beside the family: a way to find someone a partner, or to part two who live together. */
	private final class Heart extends BookButton {
		private final boolean couple;

		Heart(boolean couple) {
			super(LEFT + PAGE_W - 16, 143, 14, 13, Component.translatable("livingseasons.families." + (couple ? "split" : "introduce")));
			this.couple = couple;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!couple) {
				WorkPages.ask(new net.livingseasons.people.FamilyPayloads.FamilyAsk(net.livingseasons.people.FamilyPayloads.FamilyAsk.Wish.PICK, page.villager(), 0));
			} else if (parting) {
				PeopleClient.say(page.villager(), Choice.SPLIT);
			} else {
				parting = true;
			}
		}

		@Override
		List<Component> lines() {
			return List.of(gold(parting ? Component.translatable("livingseasons.families.split.sure") : getMessage()), plain(Component.translatable("livingseasons.families." + (couple ? "split" : "introduce") + ".about")));
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			int ink = parting ? Seals.RED : couple ? Seals.FADED : Seals.GREEN;
			g.fill(bookX, bookY, bookX + bookW, bookY + bookH, lit() ? 0xB0F6D676 : ink & 0xFFFFFF | 0x28000000);
			g.outline(bookX, bookY, bookW, bookH, ink);
			g.text(font, couple ? "\u2716" : "\u2764", bookX + 4, bookY + 3, ink, false);
		}
	}

	/** Something to say. */
	private final class Line extends BookButton {
		private final ItemStack icon;
		private final @Nullable Choice choice;
		private final List<Component> about;

		/** @param choice null to ask about living here */
		Line(int y, Component text, ItemStack icon, @Nullable Choice choice, List<Component> about) {
			super(RIGHT + 2, y, PAGE_W - 4, ROW - 1, text);
			this.icon = icon;
			this.choice = choice;
			this.about = about;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (choice == null) {
				PeopleClient.ask(HomeAsk.Wish.OPEN);
			} else {
				PeopleClient.say(page.villager(), choice);
			}
		}

		@Override
		List<Component> lines() {
			return about;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			if (lit()) {
				g.fill(bookX, bookY, bookX + bookW, bookY + bookH, 0x60F6D676);
			}
			int color = lit() ? BLUE : Seals.INK, x = bookX + 12;
			g.fill(bookX + 4, bookY + 6, bookX + 7, bookY + 9, lit() ? Seals.RED : TROUGH_EDGE);
			if (!icon.isEmpty()) {
				g.item(icon, x - 1, bookY);
				x += 18;
			}
			g.text(font, Seals.cut(font, getMessage().getString(), bookX + bookW - x), x, bookY + 4, color, false);
		}
	}

	@Override
	public void tick() {
		super.tick();
		Villager villager = villager();
		if (villager == null || !villager.isAlive() || villager.distanceTo(minecraft.player) > 8) {
			onClose();
		}
	}
}
