package net.livingseasons.client.carving;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.carving.MillPayloads;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.Runes;
import net.livingseasons.carving.Salvage;
import net.livingseasons.client.workshop.WorkshopScreen;
import net.livingseasons.dragonarmor.DragonGear;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The rune mill. The armor lies in the eye of the millstone, below it are the three grinds, and the parchment shows everything
 * that comes out before anything is ground. A finer grind takes something and gives more. What is worn is not on the rack.
 */
public class MillScreen extends WorkshopScreen {
	private static final int CENTER_X = MIDDLE - 1;
	private static final int CENTER_Y = 104;
	private static final int YIELD_Y = 66;
	private static final int COLUMNS = 6;
	private static final int CELL = 19;
	/** How wide the names of the three grinds are. */
	private static final int[] TABS = {43, 34, 52};

	private final MillPayloads.Open mill;
	private int grind;
	private boolean sure;
	private boolean sureOfAll;
	private int plain;
	private long flashed;
	private List<ItemStack> yield = List.of();

	public MillScreen(MillPayloads.Open mill) {
		super(Component.translatable("block.livingseasons.rune_mill"), "mill", true);
		this.mill = mill;
	}

	void flash() {
		flashed = Util.getMillis();
	}

	// --- State ---

	@Override
	protected BlockPos block() {
		return mill.mill();
	}

	@Override
	protected int rackRows() {
		return 5;
	}

	@Override
	protected List<Integer> gearSlots() {
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (Salvage.fits(inventory().getItem(i))) {
				slots.add(i);
			}
		}
		return slots;
	}

	@Override
	protected void chosen() {
		sure = false;
		sureOfAll = false;
	}

	@Override
	protected List<Component> about(ItemStack s) {
		List<Component> lines = new ArrayList<>();
		lines.add(text(left(s) + "% of its durability left"));
		int runes = Runes.used(s);
		if (runes > 0) {
			lines.add(plain(runes + (runes == 1 ? " rune" : " runes")));
		}
		if (DragonGear.tier(s) > 0) {
			lines.add(plain("Has dragon scales"));
		}
		if (s.has(Salvage.FARMED)) {
			lines.add(plain("From a mob farm or a trader: the runes it came with give nothing"));
		}
		if (Salvage.legendary(s)) {
			lines.add(plain("Its legendary rune gives nothing back"));
		}
		return lines;
	}

	private static int left(ItemStack s) {
		return (int) Math.ceil(Salvage.condition(s) * 100);
	}

	private RuneConfig.Grind chosenGrind() {
		return mill.rules().grinds().get(grind);
	}

	private boolean affordable(RuneConfig.Grind g) {
		return creative() || !g.asks() || Runes.count(inventory(), Runes.material(g.item())) >= g.amount();
	}

	private static Component name(int grind) {
		return Component.translatable("livingseasons.mill.grind." + grind);
	}

	// --- Building ---

	@Override
	protected void build() {
		help(82, 18, gold("How the rune mill works"), text("It takes armor apart: into its material, its runes and its dragon scales."),
			text("The less worn the armor, the more comes back. Repair it first to get more."),
			text("A finer grind takes something, and gives more."),
			plain("Wings and fire opals always come back whole."));
		plain = (int) gearSlots().stream().filter(i -> Salvage.plain(inventory().getItem(i))).count();
		addRenderableWidget(new AllButton());
		yield = List.of();
		if (slot < 0) {
			return;
		}
		int x = CENTER_X - 66;
		for (int i = 0; i < mill.rules().grinds().size(); i++) {
			addRenderableWidget(new GrindTab(i, x));
			x += TABS[i] + 2;
		}
		yield = Salvage.of(gear(), mill.rules(), chosenGrind());
		for (int i = 0; i < yield.size(); i++) {
			ItemStack s = yield.get(i);
			hint(cellX(i), cellY(i), CELL - 1, CELL - 1, gold(s.getHoverName().getString()), text("You get " + s.getCount()));
		}
		RuneConfig.Grind g = chosenGrind();
		if (g.asks()) {
			int have = Runes.count(inventory(), Runes.material(g.item()));
			hint(SHEET + SHEET_W / 2 - 30, 167, 60, 18, gold(new ItemStack(g.item()).getHoverName().getString()), text("Takes " + g.amount() + ", you have " + have + "."));
		}
		addRenderableWidget(new MillButton());
	}

	private int cellX(int i) {
		int row = i / COLUMNS * COLUMNS;
		int inRow = Math.min(COLUMNS, yield.size() - row);
		return SHEET + (SHEET_W - inRow * CELL) / 2 + (i - row) * CELL;
	}

	private static int cellY(int i) {
		return YIELD_Y + i / COLUMNS * CELL;
	}

	// --- Drawing ---

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		centered(g, Component.literal("Rune Mill").withStyle(HEADING), CENTER_X, 20, 0xFFE8C468);
		if (slot < 0) {
			wrapped(g, Component.literal("Bring armor you don't need."), CENTER_X, 88, 52, PALE);
			return;
		}
		large(g, gear(), CENTER_X, CENTER_Y);
		title(g, gear().getHoverName().getString());
		int left = left(gear());
		g.fill(SHEET + 8, 45, SHEET + SHEET_W - 8, 50, TROUGH_EDGE);
		g.fill(SHEET + 9, 46, SHEET + SHEET_W - 9, 49, TROUGH);
		g.fill(SHEET + 9, 46, SHEET + 9 + (SHEET_W - 18) * left / 100, 49, left > 60 ? 0xFF7CA83C : left > 25 ? GOLD : 0xFFC8503A);
		centered(g, Component.literal(left + "% whole. You get"), SHEET + SHEET_W / 2, 54, INK);
		for (int i = 0; i < yield.size(); i++) {
			int x = cellX(i);
			int y = cellY(i);
			g.fill(x, y, x + CELL - 1, y + CELL - 1, 0x24785020);
			g.item(yield.get(i), x + 1, y + 1);
			g.itemDecorations(font, yield.get(i), x + 1, y + 1);
		}
		if (yield.isEmpty()) {
			wrapped(g, Component.literal("Nothing. It is too worn."), SHEET + SHEET_W / 2, 90, SHEET_W, RED);
		} else if (Salvage.legendary(gear()) && yield.size() <= COLUMNS * 2) {
			wrapped(g, Component.literal("Its legendary rune is lost!"), SHEET + SHEET_W / 2, 124, SHEET_W, RED);
		} else if (gear().has(Salvage.FARMED) && yield.size() <= COLUMNS * 2) {
			wrapped(g, Component.literal("Runes from a mob farm or a trader give nothing."), SHEET + SHEET_W / 2, 124, SHEET_W, FADED);
		}
		RuneConfig.Grind grind = chosenGrind();
		if (grind.asks()) {
			int have = Runes.count(inventory(), Runes.material(grind.item()));
			Component takes = Component.literal("Takes " + grind.amount());
			int x = SHEET + (SHEET_W - font.width(takes) - 20) / 2;
			g.text(font, takes, x, 172, have >= grind.amount() || creative() ? GREEN : RED, false);
			g.item(new ItemStack(grind.item()), x + font.width(takes) + 3, 167);
		}
	}

	@Override
	protected void drawFront(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		long since = Util.getMillis() - flashed;
		if (since < 700) {
			// Sparks fly off the stone along its furrows.
			push(g);
			float left = 1 - since / 700f;
			for (int i = 0; i < 40; i++) {
				float a = i / 40f * Mth.TWO_PI + since / 500f;
				float far = 28 + (30 + i % 5 * 4) * since / 700f;
				int x = CENTER_X + Math.round(Mth.cos(a) * far);
				int y = CENTER_Y + Math.round(Mth.sin(a) * far);
				g.fill(x - 1, y - 1, x + 1, y + 1, ARGB.color((int) (255 * left), i % 3 == 0 ? 0xFFA8DCFF : GOLD_LIGHT));
			}
			g.pose().popMatrix();
		}
		super.drawFront(g, mouseX, mouseY);
	}

	// --- Buttons ---

	private final class GrindTab extends WorkButton {
		private final int which;

		GrindTab(int which, int x) {
			super(x, 186, TABS[which], 18, name(which));
			this.which = which;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			grind = which;
			sure = false;
			rebuildWidgets();
		}

		@Override
		protected List<Component> lines() {
			RuneConfig.Grind g = mill.rules().grinds().get(which);
			List<Component> lines = new ArrayList<>();
			lines.add(gold(getMessage().getString() + " grind"));
			lines.add(text(g.materials() + "% of the material, " + g.runes() + "% of the runes and dragon scales"));
			lines.add(g.asks() ? Component.literal("Takes " + g.amount() + " " + new ItemStack(g.item()).getHoverName().getString()).withStyle(affordable(g) ? ChatFormatting.GREEN : ChatFormatting.RED)
				: plain("Takes nothing"));
			return lines;
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			plate(g, grind == which);
		}
	}

	/** Takes a second click, because the armor is gone then. */
	private final class MillButton extends WorkButton {
		MillButton() {
			super(SHEET, BUTTON_Y, SHEET_W, 18, Component.literal(sure ? "Sure?" : "Take apart"));
			this.active = !yield.isEmpty() && affordable(chosenGrind());
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!sure) {
				sure = true;
				rebuildWidgets();
				return;
			}
			sure = false;
			ClientPlayNetworking.send(new MillPayloads.Mill(mill.mill(), slot, grind, Item.getId(gear().getItem())));
			active = false; // until the server answers
		}

		@Override
		protected List<Component> lines() {
			return sure ? List.of(Component.literal("Click again. The armor is gone then.").withStyle(ChatFormatting.RED)) : List.of();
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			if (sure) {
				danger(g, true);
			} else {
				flat(g);
			}
		}
	}

	/** For what a mob farm leaves behind: everything without runes in one go. */
	private final class AllButton extends WorkButton {
		AllButton() {
			super(15, 184, 80, 18, Component.literal(sureOfAll ? "Sure?" : "All plain: " + plain));
			this.active = plain > 0;
		}

		@Override
		public void onPress(InputWithModifiers input) {
			if (!sureOfAll) {
				sureOfAll = true;
				rebuildWidgets();
				return;
			}
			sureOfAll = false;
			ClientPlayNetworking.send(new MillPayloads.Mill(mill.mill(), MillPayloads.ALL_PLAIN, 0, 0));
			active = false;
		}

		@Override
		protected List<Component> lines() {
			return List.of(gold("All plain armor"), text("Takes " + plain + " apart with the coarse grind: all without runes, name, dye, trim or dragon scales."),
				sureOfAll ? Component.literal("Click again. They are gone then.").withStyle(ChatFormatting.RED) : plain("Not what you wear."));
		}

		@Override
		protected void paint(GuiGraphicsExtractor g) {
			plate(g, sureOfAll);
		}
	}
}
