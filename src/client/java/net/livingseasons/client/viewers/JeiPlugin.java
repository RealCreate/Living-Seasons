package net.livingseasons.client.viewers;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IIngredientAcceptor;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.category.extensions.vanilla.smithing.ISmithingCategoryExtension;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import net.livingseasons.LivingSeasons;
import net.livingseasons.carts.CartItem;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.carts.Carts;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.client.backpack.PackScreen;
import net.livingseasons.client.carts.CartScreen;
import net.livingseasons.client.storage.Laying;
import net.livingseasons.client.storage.LedgerScreen;
import net.livingseasons.storage.LedgerMenu;
import net.livingseasons.storage.Vaults;
import net.livingseasons.client.ships.ShipScreen;
import net.livingseasons.ships.ShipItem;
import net.livingseasons.ships.Ships;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Our pages in JEI. Only JEI itself loads this class, through the entrypoint in fabric.mod.json, so the mod runs without it. */
public final class JeiPlugin implements IModPlugin {
	private static final Map<Pages.Kind, IRecipeType<Pages.Page>> TYPES = new EnumMap<>(Pages.Kind.class);

	static {
		for (Pages.Kind kind : Pages.Kind.values()) {
			TYPES.put(kind, IRecipeType.create(kind.id(), Pages.Page.class));
		}
	}

	@Override
	public Identifier getPluginUid() {
		return LivingSeasons.id("pages");
	}

	/** Every rune is a thing of its own, and so is every level of a cart or a ship, whatever its colors. */
	@Override
	public void registerItemSubtypes(ISubtypeRegistration registration) {
		registration.registerFromDataComponentTypes(Carving.SIMPLE, Carving.RUNE);
		registration.registerFromDataComponentTypes(Carving.GREATER, Carving.RUNE);
		registration.registerSubtypeInterpreter(Carts.ITEM, (stack, context) -> CartItem.look(stack).tier());
		registration.registerSubtypeInterpreter(Ships.ITEM, (stack, context) -> ShipItem.look(stack).tier());
	}

	@Override
	public void registerCategories(IRecipeCategoryRegistration registration) {
		IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
		for (Pages.Kind kind : Pages.Kind.values()) {
			registration.addRecipeCategories(new Category(kind, gui.createDrawableItemLike(kind.icon)));
		}
	}

	@Override
	public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
		registration.getSmithingCategory().addExtension(FireOpal.Setting.class, new Opal());
		registration.getSmithingCategory().addExtension(BossItems.Tempering.class, new Temper());
	}

	@Override
	public void registerRecipes(IRecipeRegistration registration) {
		RegistryAccess registries = Minecraft.getInstance().level.registryAccess();
		List<Pages.Page> all = Pages.all(registries);
		for (Pages.Kind kind : Pages.Kind.values()) {
			registration.addRecipes(TYPES.get(kind), all.stream().filter(p -> p.kind() == kind).toList());
		}
		for (Sources.Source source : Sources.all(registries)) {
			registration.addItemStackInfo(source.items(), source.text());
		}
	}

	@Override
	public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
		for (Pages.Kind kind : Pages.Kind.values()) {
			if (kind.station != null) {
				registration.addCraftingStation(TYPES.get(kind), kind.station);
			}
		}
	}

	@Override
	public void registerGuiHandlers(IGuiHandlerRegistration registration) {
		registration.addGuiContainerHandler(MerchantScreen.class, new Around<>());
		registration.addGuiContainerHandler(CartScreen.class, new Around<>());
		registration.addGuiContainerHandler(ShipScreen.class, new Around<>());
		registration.addGuiContainerHandler(PackScreen.class, new Around<>());
		registration.addGuiContainerHandler(LedgerScreen.class, new Around<>());
	}

	@Override
	public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
		registration.addRecipeTransferHandler(new ToLedger(registration.getTransferHelper()), RecipeTypes.CRAFTING);
	}

	/** The plus beside a recipe lays it into the grid of the ledger. */
	private record ToLedger(IRecipeTransferHandlerHelper helper) implements IRecipeTransferHandler<LedgerMenu, RecipeHolder<CraftingRecipe>> {
		@Override
		public Class<LedgerMenu> getContainerClass() {
			return LedgerMenu.class;
		}

		@Override
		public Optional<MenuType<LedgerMenu>> getMenuType() {
			return Optional.of(Vaults.LEDGER_MENU);
		}

		@Override
		public IRecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() {
			return RecipeTypes.CRAFTING;
		}

		@Override
		public @Nullable IRecipeTransferError transferRecipe(LedgerMenu menu, RecipeHolder<CraftingRecipe> recipe, IRecipeSlotsView slots, Player player, boolean most, boolean act) {
			List<IRecipeSlotView> in = slots.getSlotViews(RecipeIngredientRole.INPUT);
			List<Integer> missing = Laying.lay(menu, player.getInventory(), in.stream().map(s -> s.getItemStacks().toList()).toList(), most, act);
			return missing.isEmpty() ? null : helper.createUserErrorForMissingSlots(Component.translatable("livingseasons.storage.plan.lacks"), missing.stream().map(in::get).toList());
		}
	}

	private static final class Around<T extends AbstractContainerScreen<?>> implements IGuiContainerHandler<T> {
		@Override
		public List<Rect2i> getGuiExtraAreas(T screen) {
			return Beside.areas(screen);
		}
	}

	private static final class Category extends AbstractRecipeCategory<Pages.Page> {
		private Category(Pages.Kind kind, IDrawable icon) {
			super(TYPES.get(kind), kind.title(), icon, Pages.WIDTH, Pages.HEIGHT);
		}

		@Override
		public Identifier getIdentifier(Pages.Page page) {
			return page.id();
		}

		@Override
		public void setRecipe(IRecipeLayoutBuilder builder, Pages.Page page, IFocusGroup focuses) {
			Pages.Content content = page.content();
			List<IRecipeSlotBuilder> linked = new ArrayList<>();
			int many = content.in().getFirst().any().size();
			int x = 1;
			for (Pages.Place place : content.in()) {
				IRecipeSlotBuilder slot = builder.addSlot(place.listed() ? RecipeIngredientRole.INPUT : RecipeIngredientRole.RENDER_ONLY, x, 3).setStandardSlotBackground().addItemStacks(place.any());
				if (many > 1 && place.any().size() == many) {
					linked.add(slot);
				}
				x += 18;
			}
			x = Pages.WIDTH - 17 - 18 * (content.out().size() - 1);
			for (Pages.Place place : content.out()) {
				IRecipeSlotBuilder slot = builder.addSlot(place.listed() ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.RENDER_ONLY, x, 3).setStandardSlotBackground().addItemStacks(place.any());
				if (many > 1 && place.any().size() == many) {
					linked.add(slot);
				}
				x += 18;
			}
			if (linked.size() > 1) {
				builder.createFocusLink(linked.toArray(IIngredientAcceptor<?>[]::new));
			}
		}

		@Override
		public void createRecipeExtras(IRecipeExtrasBuilder builder, Pages.Page page, IFocusGroup focuses) {
			Pages.Content content = page.content();
			builder.addRecipeArrowWidget().setPosition(Pages.arrow(content), 3);
			builder.addText(List.<FormattedText>copyOf(content.lines()), Pages.WIDTH, Pages.LINES * Pages.LINE).setLineSpacing(Pages.LINE - Minecraft.getInstance().font.lineHeight).setPosition(0, 24);
		}
	}

	/** A fire opal at the smithing table. JEI has the recipe from the game, and learns here what lies where. */
	private static final class Opal implements ISmithingCategoryExtension<FireOpal.Setting> {
		@Override
		public <T extends IIngredientAcceptor<T>> void setTemplate(FireOpal.Setting recipe, T slot) {
		}

		@Override
		public <T extends IIngredientAcceptor<T>> void setBase(FireOpal.Setting recipe, T slot) {
			slot.add(recipe.baseIngredient());
		}

		@Override
		public <T extends IIngredientAcceptor<T>> void setAddition(FireOpal.Setting recipe, T slot) {
			slot.add(recipe.additionIngredient().orElseThrow());
		}

		@Override
		public <T extends IIngredientAcceptor<T>> void setOutput(FireOpal.Setting recipe, T slot) {
			slot.addItemStacks(recipe.baseIngredient().items().map(ItemStack::new).map(FireOpal::set).toList());
		}
	}

	/** A season weapon that its heart makes stronger, in the same way. */
	private static final class Temper implements ISmithingCategoryExtension<BossItems.Tempering> {
		@Override
		public <T extends IIngredientAcceptor<T>> void setTemplate(BossItems.Tempering recipe, T slot) {
		}

		@Override
		public <T extends IIngredientAcceptor<T>> void setBase(BossItems.Tempering recipe, T slot) {
			slot.add(recipe.baseIngredient());
		}

		@Override
		public <T extends IIngredientAcceptor<T>> void setAddition(BossItems.Tempering recipe, T slot) {
			slot.add(recipe.additionIngredient().orElseThrow());
		}

		@Override
		public <T extends IIngredientAcceptor<T>> void setOutput(BossItems.Tempering recipe, T slot) {
			slot.addItemStacks(recipe.baseIngredient().items().map(ItemStack::new).map(BossItems::temper).toList());
		}
	}
}
