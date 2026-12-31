package net.livingseasons.client.viewers;

import me.shedaniel.math.Point;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.Renderer;
import me.shedaniel.rei.api.client.gui.widgets.Slot;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.gui.widgets.Widgets;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.DisplayCategory;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandler;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandlerRegistry;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.DisplaySerializer;
import me.shedaniel.rei.api.common.display.basic.BasicDisplay;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import me.shedaniel.rei.api.common.util.EntryStacks;
import me.shedaniel.rei.plugin.client.BuiltinClientPlugin;
import me.shedaniel.rei.plugin.common.displays.DefaultSmithingDisplay;
import me.shedaniel.rei.plugin.common.displays.crafting.CraftingDisplay;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.bosses.BossKind;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.client.backpack.PackScreen;
import net.livingseasons.client.carts.CartScreen;
import net.livingseasons.client.storage.Laying;
import net.livingseasons.client.storage.LedgerScreen;
import net.livingseasons.storage.LedgerMenu;
import net.livingseasons.client.ships.ShipScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Our pages in REI. Only REI itself loads this class, through the entrypoint in fabric.mod.json, so the mod runs without it. */
public final class ReiPlugin implements REIClientPlugin {
	private static final int INK = 0xFF404040, INK_ON_DARK = 0xFFBBBBBB;

	private static CategoryIdentifier<PageDisplay> category(Pages.Kind kind) {
		return CategoryIdentifier.of(kind.id());
	}

	@Override
	public void registerCategories(CategoryRegistry registry) {
		for (Pages.Kind kind : Pages.Kind.values()) {
			registry.add(new Category(kind));
			if (kind.station != null) {
				registry.addWorkstations(category(kind), EntryStacks.of(kind.station));
			}
		}
	}

	@Override
	public void registerDisplays(DisplayRegistry registry) {
		RegistryAccess registries = Minecraft.getInstance().level.registryAccess();
		for (Pages.Page page : Pages.all(registries)) {
			registry.add(new PageDisplay(page));
		}
		if (RuneConfig.INSTANCE.runes) {
			List<ItemStack> gear = BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(s -> s.is(ItemTags.DURABILITY_ENCHANTABLE)).toList();
			registry.add(new DefaultSmithingDisplay(List.of(EntryIngredient.empty(), EntryIngredients.ofItemStacks(gear), EntryIngredients.of(FireOpal.OPAL)),
				List.of(EntryIngredients.ofItemStacks(gear.stream().map(FireOpal::set).toList())), Optional.of(LivingSeasons.id("set_fire_opal"))));
		}
		for (BossKind kind : BossKind.values()) {
			// A weapon and what its heart makes of it.
			ItemStack weapon = new ItemStack(BossItems.weapon(kind));
			registry.add(new DefaultSmithingDisplay(List.of(EntryIngredient.empty(), EntryIngredients.of(weapon), EntryIngredients.of(BossItems.heart(kind))),
				List.of(EntryIngredients.of(BossItems.temper(weapon))), Optional.of(LivingSeasons.id("temper_" + kind.id))));
		}
		for (Sources.Source source : Sources.all(registries)) {
			BuiltinClientPlugin.getInstance().registerInformation(EntryIngredients.ofItemStacks(source.items()), source.items().getFirst().getHoverName(), lines -> {
				lines.add(source.text());
				return lines;
			});
		}
	}

	@Override
	public void registerExclusionZones(ExclusionZones zones) {
		zones.register(MerchantScreen.class, ReiPlugin::around);
		zones.register(CartScreen.class, ReiPlugin::around);
		zones.register(ShipScreen.class, ReiPlugin::around);
		zones.register(PackScreen.class, ReiPlugin::around);
		zones.register(LedgerScreen.class, ReiPlugin::around);
	}

	/** The plus beside a recipe lays it into the grid of the ledger. */
	@Override
	public void registerTransferHandlers(TransferHandlerRegistry registry) {
		registry.register(context -> {
			if (!(context.getMenu() instanceof LedgerMenu menu) || !(context.getDisplay() instanceof CraftingDisplay recipe) || recipe.getWidth() > 3 || recipe.getHeight() > 3) {
				return TransferHandler.Result.createNotApplicable();
			}
			List<EntryIngredient> in = recipe.getOrganisedInputEntries(3, 3);
			List<List<ItemStack>> grid = in.stream().map(any -> any.stream().filter(e -> e.getValue() instanceof ItemStack).map(e -> (ItemStack) e.getValue()).toList()).toList();
			List<Integer> missing = Laying.lay(menu, context.getMinecraft().player.getInventory(), grid, context.isStackedCrafting(), context.isActuallyCrafting());
			if (missing.isEmpty() || context.isActuallyCrafting()) {
				return TransferHandler.Result.createSuccessful().blocksFurtherHandling();
			}
			// It still lays out what is there.
			return TransferHandler.Result.createSuccessful().color(0x67FF9A00).tooltip(Component.translatable("livingseasons.storage.plan.lacks")).tooltipMissing(missing.stream().map(in::get).toList()).blocksFurtherHandling();
		});
	}

	private static Collection<Rectangle> around(Screen screen) {
		return Beside.areas(screen).stream().map(r -> new Rectangle(r.getX(), r.getY(), r.getWidth(), r.getHeight())).toList();
	}

	/** What REI needs to find a page. What is on it is asked again when it is shown. */
	private static final class PageDisplay extends BasicDisplay {
		private final Pages.Page page;

		PageDisplay(Pages.Page page) {
			this(page, page.content());
		}

		private PageDisplay(Pages.Page page, Pages.Content content) {
			super(listed(content.in()), listed(content.out()), Optional.of(page.id()));
			this.page = page;
		}

		private static List<EntryIngredient> listed(List<Pages.Place> places) {
			return places.stream().filter(Pages.Place::listed).map(p -> EntryIngredients.ofItemStacks(p.any())).toList();
		}

		@Override
		public CategoryIdentifier<?> getCategoryIdentifier() {
			return category(page.kind());
		}

		@Override
		public @Nullable DisplaySerializer<? extends PageDisplay> getSerializer() {
			return null; // it is made on this side and never sent
		}
	}

	private record Category(Pages.Kind kind) implements DisplayCategory<PageDisplay> {
		private static final int MARGIN = 6;

		@Override
		public CategoryIdentifier<? extends PageDisplay> getCategoryIdentifier() {
			return category(kind);
		}

		@Override
		public Component getTitle() {
			return kind.title();
		}

		@Override
		public Renderer getIcon() {
			return EntryStacks.of(kind.icon);
		}

		@Override
		public int getDisplayWidth(PageDisplay display) {
			return Pages.WIDTH + 2 * MARGIN;
		}

		@Override
		public int getDisplayHeight() {
			return Pages.HEIGHT + 2 * MARGIN;
		}

		@Override
		public List<Widget> setupDisplay(PageDisplay display, Rectangle bounds) {
			Pages.Content content = display.page.content();
			int left = bounds.getCenterX() - Pages.WIDTH / 2;
			int top = bounds.y + MARGIN;
			List<Widget> out = new ArrayList<>();
			out.add(Widgets.createRecipeBase(bounds));
			int x = left + 1;
			for (Pages.Place place : content.in()) {
				out.add(slot(x, top + 3, place).markInput());
				x += 18;
			}
			out.add(Widgets.createArrow(new Point(left + Pages.arrow(content), top + 3)));
			x = left + Pages.WIDTH - 17 - 18 * (content.out().size() - 1);
			for (Pages.Place place : content.out()) {
				out.add(slot(x, top + 3, place).markOutput());
				x += 18;
			}
			Font font = Minecraft.getInstance().font;
			int y = top + 24;
			for (Component line : content.lines()) {
				for (FormattedText part : font.getSplitter().splitLines(line, Pages.WIDTH, Style.EMPTY)) {
					out.add(Widgets.createLabel(new Point(left, y), Component.empty()).message(part).leftAligned().noShadow().color(INK, INK_ON_DARK));
					y += Pages.LINE;
				}
			}
			return out;
		}

		private static Slot slot(int x, int y, Pages.Place place) {
			return Widgets.createSlot(new Point(x, y)).entries(EntryIngredients.ofItemStacks(place.any()));
		}
	}
}
