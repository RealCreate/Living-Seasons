package net.livingseasons.client.people;

import net.livingseasons.client.deeds.Seals;
import net.livingseasons.people.Step;
import net.livingseasons.work.WallPayloads.WallAsk;
import net.livingseasons.work.WallPayloads.WallPage;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** The wall of a village: which one to build and what it still takes on the left page, and the map with its gates on the right. */
public final class WallScreen extends MapScreen {
	private static final Item[] ICONS = {Items.OAK_FENCE, Items.OAK_LOG, Items.STONE_BRICKS, Items.IRON_BARS};
	private static final int TOP = 56;
	private WallPage wall;
	private int age;
	/** The old wall stays as an inner one when the border has moved. */
	private boolean keep;
	/** To take everything down takes a second click. */
	private boolean leaving;

	WallScreen(WallPage wall) {
		super(Component.translatable("livingseasons.wall"), wall.grow());
		this.wall = wall;
	}

	void update(WallPage fresh) {
		wall = fresh;
		page = fresh.grow();
		paint();
		rebuildWidgets();
	}

	private boolean isStanding() {
		return wall.kind() >= 0;
	}

	@Override
	void build() {
		paint();
		for (int i = 0; i < wall.choices().size(); i++) {
			WallPage.Choice c = wall.choices().get(i);
			int kind = i;
			Component name = Component.translatable("livingseasons.wall." + c.name()), about = Component.translatable("livingseasons.wall." + c.name() + ".about"),
				takes = Component.translatable(c.stone() > 0 ? "livingseasons.wall.takes" : "livingseasons.wall.takes_wood", c.wood(), c.stone());
			WordButton button = new WordButton(LEFT + 24, TOP + i * 18, PAGE_W - 26, isStanding() && kind == wall.kind() && wall.stale() ? Component.translatable("livingseasons.wall.move") : name, Seals.GREEN,
				() -> WorkPages.ask(new WallAsk(keep ? WallAsk.Wish.KEEP : WallAsk.Wish.BUILD, kind)), gold(name), plain(about), takes);
			button.active = c.refused().isEmpty();
			addRenderableWidget(button);
			if (!button.active) {
				hint(LEFT, TOP + i * 18, PAGE_W, 17, gold(name), plain(about), takes, plain(Component.translatable("livingseasons.wall.refuse." + c.refused(), Component.translatable(Step.values()[c.step()].key()),
					Component.translatable(net.livingseasons.work.Rank.values()[c.rank()].key()))));
			}
		}
		WordButton give = new WordButton(LEFT, 176, 78, Component.translatable("livingseasons.wall.give"), Seals.GREEN, () -> WorkPages.ask(new WallAsk(WallAsk.Wish.GIVE)), plain(Component.translatable("livingseasons.wall.give.about")));
		give.active = !wall.waits().isEmpty();
		addRenderableWidget(give);
		WordButton soldiers = new WordButton(LEFT + 84, 176, 78, Component.translatable("livingseasons.wall.soldiers"), BLUE, () -> WorkPages.ask(new WallAsk(WallAsk.Wish.SOLDIERS)), plain(Component.translatable("livingseasons.wall.soldiers.about")));
		soldiers.active = isStanding() && wall.soldiers() > 0;
		addRenderableWidget(soldiers);
		if (isStanding() && wall.stale()) {
			addRenderableWidget(new WordButton(LEFT, 194, 78, Component.translatable("livingseasons.wall.keep." + keep), keep ? Seals.GOLD_INK : Seals.FADED, () -> {
				keep = !keep;
				rebuildWidgets();
			}, plain(Component.translatable("livingseasons.wall.keep.about"))));
		}
		if (isStanding()) {
			addRenderableWidget(new WordButton(LEFT + 84, 194, 78, Component.translatable("livingseasons." + (leaving ? "work.sure" : "wall.down")), leaving ? Seals.RED : Seals.FADED, () -> {
				if (leaving) {
					WorkPages.ask(new WallAsk(WallAsk.Wish.DOWN));
				}
				leaving = !leaving;
				rebuildWidgets();
			}, plain(Component.translatable("livingseasons.wall.down.about"))));
		}
		for (WallPage.GateInfo gate : wall.gates()) {
			hint(Math.round(mapX(gate.x())) - 4, Math.round(mapZ(gate.z())) - 4, 8, 8, gate.health() < 0 ? Component.translatable("livingseasons.wall.gate.planned") : gate.health() == 0 ? Component.translatable("livingseasons.wall.gate.is_broken")
				: Component.translatable("livingseasons.wall.gate.strength", gate.health()), plain(Component.translatable("livingseasons.wall.gate.click")));
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (++age % 40 == 0) {
			WorkPages.ask(new WallAsk(WallAsk.Wish.OPEN));
		}
	}

	@Override
	void drawPages(GuiGraphicsExtractor g) {
		title(g, Component.translatable("livingseasons.wall"), LEFT);
		Component state = !isStanding() ? Component.translatable("livingseasons.wall.none") : wall.done() < 100 ? Component.translatable("livingseasons.wall.building", wall.done())
			: wall.stale() ? Component.translatable("livingseasons.wall.stale") : Component.translatable("livingseasons.wall.whole");
		Seals.centered(g, font, state, LEFT + PAGE_W / 2, 42, Seals.GOLD_INK);
		for (int i = 0; i < wall.choices().size(); i++) {
			g.item(new ItemStack(ICONS[i % ICONS.length]), LEFT + 4, TOP + i * 18);
			if (i == wall.kind()) {
				g.outline(LEFT + 3, TOP - 1 + i * 18, 18, 18, Seals.RED);
			}
		}
		part(g, LEFT + 1, 130, 0, 160, 160, 7);
		if (wall.waits().isEmpty()) {
			text(g, Component.translatable(isStanding() ? "livingseasons.wall.enough" : "livingseasons.wall.choose"), LEFT + 6, 141, PAGE_W - 12, Seals.FADED, 2);
		} else {
			int x = LEFT + 4;
			for (WallPage.Need n : wall.waits()) {
				g.item(new ItemStack(Stuff.values()[n.stuff()].icon), x, 138);
				String much = Integer.toString(n.much());
				g.text(font, much, x + 18, 143, Seals.INK, false);
				x += 26 + font.width(much);
			}
		}
		g.item(new ItemStack(Items.BOW), LEFT + 4, 157);
		g.text(font, Component.translatable("livingseasons.wall.archers", wall.bows()), LEFT + 22, 162, Seals.INK, false);
		g.item(new ItemStack(Items.IRON_SWORD), LEFT + 84, 157);
		g.text(font, Component.translatable("livingseasons.wall.swords", wall.swords()), LEFT + 102, 162, Seals.INK, false);
		title(g, Component.translatable("livingseasons.wall.gates"), RIGHT);
		if (drawMap(g)) {
			if (wall.stale() || !isStanding()) {
				frame(g, page.border(), 0x90B3261E, 1);
			}
			if (isStanding()) {
				frame(g, wall.ring(), wall.kind() < 2 ? 0xFF5A3A1C : 0xFF4A4A52, 3);
				frame(g, wall.ring(), wall.kind() < 2 ? 0xFFB98850 : 0xFFB8B8C0, 1);
				for (WallPage.GateInfo gate : wall.gates()) {
					int x = Math.round(mapX(gate.x())), z = Math.round(mapZ(gate.z()));
					g.fill(x - 4, z - 4, x + 4, z + 4, 0xFF2A1C0E);
					g.fill(x - 3, z - 3, x + 3, z + 3, gate.health() < 0 ? 0xFF9C8C70 : gate.health() == 0 ? 0xFFD03A2C : gate.health() < 60 ? 0xFFE89A3C : 0xFFFFD75A);
				}
			}
			drawYou(g);
		}
		text(g, Component.translatable(isStanding() ? "livingseasons.wall.gates.about" : "livingseasons.wall.gates.none"), RIGHT + 6, 184, PAGE_W - 12, Seals.FADED, 3);
	}

	private void frame(GuiGraphicsExtractor g, BoundingBox b, int color, int wide) {
		int x0 = Math.round(mapX(b.minX())), x1 = Math.round(mapX(b.maxX() + 1)), z0 = Math.round(mapZ(b.minZ())), z1 = Math.round(mapZ(b.maxZ() + 1)), k = wide / 2;
		for (int i = -k; i <= k; i++) {
			g.outline(x0 - i, z0 - i, x1 - x0 + 2 * i, z1 - z0 + 2 * i, color);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		double bx = (event.x() - originX) / scale, by = (event.y() - originY) / scale;
		if (event.isLeftMouse() && isStanding() && bx >= MAP_X && bx <= MAP_X + MAP && by >= MAP_Y && by <= MAP_Y + MAP) {
			double x = landX(event.x()), z = landZ(event.y()), near = landX(8 * scale) - landX(0);
			BoundingBox b = wall.ring();
			double toX = Math.min(Math.abs(x - b.minX()), Math.abs(x - b.maxX())), toZ = Math.min(Math.abs(z - b.minZ()), Math.abs(z - b.maxZ()));
			if (Math.min(toX, toZ) < near && x > b.minX() - near && x < b.maxX() + near && z > b.minZ() - near && z < b.maxZ() + near) {
				WorkPages.ask(new WallAsk(WallAsk.Wish.GATE, 0, (int) Math.round(x), (int) Math.round(z)));
				return true;
			}
		}
		return super.mouseClicked(event, twice);
	}
}
