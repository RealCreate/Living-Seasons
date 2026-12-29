package net.livingseasons.client.people;

import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.deeds.Seals;
import net.livingseasons.work.BuildPayloads.PlansPage;
import net.livingseasons.work.Rank;
import net.livingseasons.worldgen.villages.Blueprint;
import net.livingseasons.worldgen.villages.Blueprint.Drawing;
import net.livingseasons.worldgen.villages.Blueprint.Group;
import net.livingseasons.worldgen.villages.Blueprint.Model;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The builder's book: every building there is on the left page, with its style, wood and colors, and how it will look on the right. */
public final class PlansScreen extends BookScreen {
	private static final int PICTURE = 36, PICTURE_H = 101;
	private PlansPage page;
	/** What was chosen last, for as long as the game runs. */
	private static Model model = Model.SMALL_HOME;
	private static String style = "", wood = "", color = "", trade = "none";
	private static int variant;

	PlansScreen(PlansPage page) {
		super(Component.translatable("item.livingseasons.builders_book"));
		this.page = page;
	}

	void update(PlansPage fresh) {
		page = fresh;
		rebuildWidgets();
	}

	private List<String> styles() {
		List<String> all = new ArrayList<>(List.of(page.own()));
		(page.all() ? Blueprint.styles() : page.styles()).stream().filter(s -> !s.equals(Blueprint.plain(page.own()))).forEach(all::add);
		return all;
	}

	private Blueprint print() {
		return new Blueprint(model, model.isHome() ? trade : "none", style, wood, color, variant);
	}

	/** Why the village can't have it yet, or null. */
	private @Nullable Component locked(Model model) {
		return page.all() ? null : page.step().compareTo(model.from) < 0 ? Component.translatable("livingseasons.work.from", Component.translatable(model.from.key()))
			: page.rank() < 0 ? Component.translatable("livingseasons.build.refuse.no_builder")
			: page.rank() < model.rank ? Component.translatable("livingseasons.build.needs_rank", Component.translatable(Rank.values()[model.rank].key())) : null;
	}

	@Override
	void build() {
		List<String> styles = styles();
		if (!styles.contains(style)) {
			style = page.own();
		}
		for (Group group : Group.values()) {
			List<Model> models = Arrays.stream(Model.values()).filter(m -> m.group == group).toList();
			for (int i = 0; i < models.size(); i++) {
				addRenderableWidget(new ModelButton(LEFT + 4 + i * 22, 38 + group.ordinal() * 21, models.get(i)));
			}
		}
		choice(0, styles, style, s -> style = s);
		List<String> woods = new ArrayList<>(List.of(""));
		woods.addAll(Blueprint.WOODS);
		choice(1, woods, wood, s -> wood = s);
		List<String> colors = new ArrayList<>(List.of(""));
		Arrays.stream(DyeColor.values()).map(DyeColor::getSerializedName).forEach(colors::add);
		choice(2, colors, color, s -> color = s);
		if (model.isHome()) {
			choice(3, Blueprint.TRADES, trade, s -> trade = s);
		}
		addRenderableWidget(new Arrow(RIGHT + 6, PICTURE + PICTURE_H + 1, "<", () -> turn(-1)));
		addRenderableWidget(new Arrow(RIGHT + PAGE_W - 18, PICTURE + PICTURE_H + 1, ">", () -> turn(1)));
		WordButton go = new WordButton(RIGHT + 21, 190, 120, Component.translatable("livingseasons.build.place"), Seals.GREEN, () -> {
			BuildPages.choose(print());
			onClose();
		}, plain(Component.translatable("livingseasons.build.place.about")));
		go.active = locked(model) == null;
		addRenderableWidget(go);
		Drawing drawing = print().drawing();
		int x = RIGHT + 4;
		for (Stuff stuff : Stuff.values()) {
			int n = drawing.cost(stuff, page.cost());
			if (n > 0) {
				hint(x, 151, 30, 18, gold(Component.translatable(stuff.key())), plain(Component.translatable(stuff.key() + ".about")));
				x += 32;
			}
		}
	}

	private void turn(int by) {
		variant = Math.floorMod(variant + by, Blueprint.VARIANTS);
		rebuildWidgets();
	}

	private void choice(int row, List<String> all, String now, java.util.function.Consumer<String> to) {
		int y = 152 + row * 13, at = Math.max(0, all.indexOf(now));
		addRenderableWidget(new Arrow(LEFT + 48, y, "<", () -> {
			to.accept(all.get(Math.floorMod(at - 1, all.size())));
			rebuildWidgets();
		}));
		addRenderableWidget(new Arrow(LEFT + PAGE_W - 14, y, ">", () -> {
			to.accept(all.get((at + 1) % all.size()));
			rebuildWidgets();
		}));
		if (row == 0 && !page.all()) {
			hint(LEFT, y, 48, 12, Component.translatable("livingseasons.build.styles", all.size(), Blueprint.styles().size()), plain(Component.translatable("livingseasons.build.styles.about")));
		}
	}

	private Component name(int row) {
		return switch (row) {
			case 0 -> Component.translatable("livingseasons.style." + Blueprint.plain(style));
			case 1 -> wood.isEmpty() ? Component.translatable("livingseasons.build.as_style") : Component.translatable("livingseasons.wood." + wood);
			case 2 -> color.isEmpty() ? Component.translatable("livingseasons.build.as_style") : Component.translatable("color.minecraft." + color);
			default -> Component.translatable("livingseasons.trade." + trade);
		};
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("item.livingseasons.builders_book"), LEFT);
		Component locked = locked(model);
		g.text(font, Component.translatable(model.key()), LEFT + 4, 103, Seals.INK, false);
		text(g, locked != null ? locked : Component.translatable(model.key() + ".about"), LEFT + 4, 114, PAGE_W - 8, locked != null ? Seals.RED : Seals.FADED, 3);
		String[] rows = {"style", "wood", "color", "trade"};
		for (int i = 0; i < (model.isHome() ? 4 : 3); i++) {
			g.text(font, Component.translatable("livingseasons.build." + rows[i]), LEFT + 4, 154 + i * 13, Seals.FADED, false);
			Seals.centered(g, font, Component.literal(Seals.cut(font, name(i).getString(), 82)), LEFT + 104, 154 + i * 13, Seals.INK);
		}
		title(g, Component.translatable(model.key()), RIGHT);
		Blueprint print = print();
		var picture = BuildPages.picture(print);
		// The page keeps the proportions of the picture.
		int w = PICTURE_H * BuildPages.PICTURE_W / BuildPages.PICTURE_H;
		picture(g, picture.id, RIGHT + (PAGE_W - w) / 2, PICTURE, w, PICTURE_H);
		Seals.centered(g, font, Component.translatable("livingseasons.build.variant", variant + 1, Blueprint.VARIANTS), RIGHT + PAGE_W / 2, PICTURE + PICTURE_H + 3, Seals.INK);
		Drawing drawing = print.drawing();
		int x = RIGHT + 4;
		for (Stuff stuff : Stuff.values()) {
			int n = drawing.cost(stuff, page.cost());
			if (n > 0) {
				n = stuff == Stuff.WOOD ? (n + 3) / 4 : n;
				g.pose().pushMatrix();
				g.pose().translate(x, 153);
				g.pose().scale(0.75f, 0.75f);
				g.item(new ItemStack(stuff.icon), 0, 0);
				g.pose().popMatrix();
				g.text(font, n < 1000 ? String.valueOf(n) : brief(n), x + 13, 155, Seals.INK, false);
				x += 32;
			}
		}
		int[] b = drawing.bounds();
		Seals.centered(g, font, Component.translatable("livingseasons.build.size", b[3] - b[0] + 1, b[5] - b[2] + 1, b[4] - Math.max(0, b[1]) + 1), RIGHT + PAGE_W / 2, 174, Seals.FADED);
	}

	/** Draws a building in book coordinates. */
	static void picture(GuiGraphicsExtractor g, net.minecraft.resources.Identifier id, int x, int y, int w, int h) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w / (float) BuildPages.PICTURE_W, h / (float) BuildPages.PICTURE_H);
		ClientCompat.blit(g, id, 0, 0, 0, 0, BuildPages.PICTURE_W, BuildPages.PICTURE_H, BuildPages.PICTURE_W, BuildPages.PICTURE_H);
		g.pose().popMatrix();
	}

	@Override
	public void removed() {
		super.removed();
		BuildPages.closed();
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		turn(dy < 0 ? 1 : -1);
		return true;
	}

	private final class ModelButton extends ItemButton {
		private final Model what;

		ModelButton(int x, int y, Model what) {
			super(x, y, new ItemStack(what.icon), null, (right, shift) -> {
				model = what;
				rebuildWidgets();
			});
			this.what = what;
		}

		@Override
		List<Component> lines() {
			Component locked = locked(what);
			return locked == null ? List.of(gold(Component.translatable(what.key())), plain(Component.translatable(what.key() + ".about")))
				: List.of(gold(Component.translatable(what.key())), plain(Component.translatable(what.key() + ".about")), locked);
		}

		@Override
		int edge() {
			return what == model ? Seals.RED : TROUGH_EDGE;
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			super.drawInBook(g);
			if (what == model) {
				g.outline(bookX - 1, bookY - 1, 20, 20, Seals.RED);
			}
			if (locked(what) != null) {
				g.fill(bookX + 1, bookY + 1, bookX + 17, bookY + 17, 0x90D8C49A);
			}
		}
	}

	/** A small arrow beside something to choose. */
	private final class Arrow extends BookButton {
		private final String sign;
		private final Runnable press;

		Arrow(int x, int y, String sign, Runnable press) {
			super(x, y, 12, 12, Component.literal(sign));
			this.sign = sign;
			this.press = press;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			press.run();
		}

		@Override
		void drawInBook(GuiGraphicsExtractor g) {
			g.fill(bookX, bookY, bookX + 12, bookY + 12, lit() ? 0xB0F6D676 : 0x30805A2C);
			Seals.centered(g, font, Component.literal(sign), bookX + 6, bookY + 2, BLUE);
		}
	}
}
