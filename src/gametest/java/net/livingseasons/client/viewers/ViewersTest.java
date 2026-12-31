package net.livingseasons.client.viewers;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.carts.Cart;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.FireOpal;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Whether the item viewers JEI and REI know everything of ours: each item says how to make it or where to find it, and the
 * texts fit on their pages. Without a viewer it checks only the pages. Add one with -Dfabric.addMods=FOLDER for the rest.
 */
public class ViewersTest implements FabricClientGameTest {
	/** What the test asks of a viewer. */
	interface Viewer {
		boolean ready();

		/** How many recipes and pages of text come up for an item, as a player would see it by looking up what makes it. */
		int making(ItemStack stack);

		int using(ItemStack stack);

		/** How many of our own pages are among what makes it. */
		int ours(ItemStack stack);

		int pages(Pages.Kind kind);

		/** Opens what the item is for or comes from, at one kind of our pages if there is one. */
		void show(ItemStack stack, boolean uses, Pages.@Nullable Kind kind);
	}

	private final List<String> failures = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		boolean jei = FabricLoader.getInstance().isModLoaded("jei"), rei = FabricLoader.getInstance().isModLoaded("roughlyenoughitems");
		context.getInput().resizeWindow(1600, 1000);
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("time set noon");
			context.runOnClient(mc -> pages(mc));
			if (jei) {
				look(context, sp, "jei", JeiViewer.get());
			}
			if (rei) {
				look(context, sp, "rei", ReiViewer.get());
			}
		}
		if (!failures.isEmpty()) {
			throw new AssertionError(failures.size() + " problems: " + String.join("\n", failures));
		}
	}

	private void pages(Minecraft mc) {
		List<Pages.Page> all = Pages.all(mc.level.registryAccess());
		for (Pages.Page page : all) {
			Pages.Content content = page.content();
			int lines = 0;
			for (Component line : content.lines()) {
				lines += mc.font.split(line, Pages.WIDTH).size();
				known(line);
			}
			check(lines <= Pages.LINES, page.id() + " has " + lines + " lines");
			check(content.in().size() * 18 + 23 + content.out().size() * 18 <= Pages.WIDTH, page.id() + " is too wide");
			content.in().forEach(p -> check(!p.any().isEmpty() && p.any().stream().noneMatch(ItemStack::isEmpty), page.id() + " needs nothing"));
			content.out().forEach(p -> check(!p.any().isEmpty() && p.any().stream().noneMatch(ItemStack::isEmpty), page.id() + " makes nothing"));
			for (int i = 0; i < content.in().getFirst().any().size() && page.kind() != Pages.Kind.ENCHANTED_BOOK; i++) {
				check(!ItemStack.isSameItemSameComponents(content.in().getFirst().any().get(i), content.out().getFirst().any().get(Math.min(i, content.out().getFirst().any().size() - 1))),
					page.id() + " changes nothing about " + content.in().getFirst().any().get(i));
			}
		}
		for (Sources.Source source : Sources.all(mc.level.registryAccess())) {
			known(source.text());
			check(source.items().stream().noneMatch(ItemStack::isEmpty), "an item is gone: " + source.text().getString());
		}
		System.out.println("[viewers] " + all.size() + " pages");
	}

	private void known(Component text) {
		check(!text.getString().contains("livingseasons."), "no text for " + text.getString());
	}

	private void look(ClientGameTestContext context, TestSingleplayerContext sp, String name, Viewer viewer) {
		context.waitFor(mc -> viewer.ready(), 1200);
		context.waitTicks(40);
		context.runOnClient(mc -> {
			List<ItemStack> ours = ours(mc);
			System.out.println("[viewers] " + name + ": " + ours.size() + " of our items in the creative tabs");
			for (ItemStack stack : ours) {
				check(viewer.making(stack) > 0, name + ": no word on how to get " + stack.getHoverName().getString() + " (" + stack + ")");
			}
			for (Item item : BuiltInRegistries.ITEM) {
				if (of(item) && !(item instanceof SpawnEggItem) && ours.stream().noneMatch(s -> s.is(item))) {
					System.out.println("[viewers] in no creative tab: " + item + ", " + viewer.making(new ItemStack(item)) + " ways to get it");
				}
			}
			List<Pages.Page> all = Pages.all(mc.level.registryAccess());
			for (Pages.Kind kind : Pages.Kind.values()) {
				long pages = all.stream().filter(p -> p.kind() == kind).count();
				check(viewer.pages(kind) == pages, name + ": " + viewer.pages(kind) + " of " + pages + " pages of " + kind);
			}
			check(viewer.using(new ItemStack(FireOpal.OPAL)) > 0, name + ": a fire opal is good for nothing");
			check(viewer.using(new ItemStack(DragonArmor.SCALE)) >= 4, name + ": too little to do with a dragon scale");
			// One rune is not another: its own steps, its dust, its book.
			ItemStack rune = Carving.stack(Pages.runes(mc.level.registryAccess()).getFirst(), false, 1);
			int uses = viewer.using(rune);
			System.out.println("[viewers] " + name + ": " + uses + " uses of " + rune.getHoverName().getString());
			check(uses > 0 && uses < 25, name + ": " + uses + " uses of one rune");
			System.out.println("[viewers] " + name + ": " + viewer.making(new ItemStack(Items.IRON_HELMET)) + " ways to make an iron helmet, " + viewer.ours(new ItemStack(Items.IRON_HELMET)) + " of them ours");
			check(viewer.ours(new ItemStack(Items.IRON_HELMET)) == 0, name + ": our pages bury how to make an iron helmet");
			check(viewer.making(Pages.cart(CartTier.values()[2])) == 1, name + ": " + viewer.making(Pages.cart(CartTier.values()[2])) + " ways to make a " + CartTier.values()[2]);
		});
		show(context, viewer, name + "_scale_uses", mc -> new ItemStack(DragonArmor.SCALE), true, Pages.Kind.DRAGON_FORGE);
		show(context, viewer, name + "_ember_scale", mc -> new ItemStack(DragonArmor.SCALES.values().stream().skip(1).findFirst().orElseThrow()), false, null);
		show(context, viewer, name + "_ember_scale_uses", mc -> new ItemStack(DragonArmor.SCALES.values().stream().skip(1).findFirst().orElseThrow()), true, Pages.Kind.DRAGON_FORGE);
		show(context, viewer, name + "_elder_scale_uses", mc -> new ItemStack(DragonArmor.part(net.livingseasons.dragonarmor.Work.ELDER, null)), true, Pages.Kind.DRAGON_FORGE);
		show(context, viewer, name + "_rune", mc -> Carving.stack(Pages.runes(mc.level.registryAccess()).getFirst(), false, 1), false, Pages.Kind.ENCHANTED_BOOK);
		show(context, viewer, name + "_rune_uses", mc -> Carving.stack(Pages.runes(mc.level.registryAccess()).getFirst(), false, 1), true, Pages.Kind.RUNE_TABLE);
		show(context, viewer, name + "_table", mc -> new ItemStack(Items.ENCHANTING_TABLE), true, Pages.Kind.RUNE_TABLE);
		show(context, viewer, name + "_legendary_uses", mc -> Carving.stack(Pages.runes(mc.level.registryAccess()).stream().filter(net.livingseasons.carving.Runes::isLegendary).findFirst().orElseThrow(), true, 1), true, Pages.Kind.RUNE_TABLE);
		show(context, viewer, name + "_heart_uses", mc -> new ItemStack(net.livingseasons.bosses.BossItems.heart(net.livingseasons.bosses.BossKind.THORN_STAG)), true, null);
		show(context, viewer, name + "_mill", mc -> new ItemStack(Items.DIAMOND_CHESTPLATE), true, Pages.Kind.RUNE_MILL);
		show(context, viewer, name + "_opal_uses", mc -> new ItemStack(FireOpal.OPAL), true, null);
		show(context, viewer, name + "_cart", mc -> Pages.cart(CartTier.values()[3]), false, null);
		show(context, viewer, name + "_ship", mc -> Pages.ship(net.livingseasons.ships.ShipTier.values()[5]), false, null);
		show(context, viewer, name + "_backpack", mc -> new ItemStack(Backpacks.ITEMS.get(PackTier.ROYAL)), false, Pages.Kind.BACKPACK);
		show(context, viewer, name + "_backpack_scales", mc -> new ItemStack(Backpacks.ITEMS.get(PackTier.DRAGONSCALE)), true, Pages.Kind.BACKPACK);
		show(context, viewer, name + "_amber", mc -> new ItemStack(BuiltInRegistries.ITEM.getValue(LivingSeasons.id("ender_amber"))), false, null);
		show(context, viewer, name + "_runestone", mc -> new ItemStack(BuiltInRegistries.ITEM.getValue(LivingSeasons.id("runestone"))), false, null);
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
		beside(context, name + "_inventory");
		// Our pages reach further than the window that the game knows of, so the item list has to keep clear of them.
		sp.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			Villager villager = EntityTypes.VILLAGER.create(player.level(), EntitySpawnReason.COMMAND);
			villager.snapTo(player.getX() + 2, player.getY(), player.getZ());
			player.level().addFreshEntity(villager);
			villager.setVillagerData(villager.getVillagerData().withProfession(s.registryAccess(), VillagerProfession.FARMER));
			villager.setVillagerXp(10);
			villager.setNoAi(true);
			villager.setTradingPlayer(player);
			villager.openTradingScreen(player, villager.getDisplayName(), 1);
		});
		beside(context, name + "_trading");
		sp.getServer().runOnServer(s -> {
			ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
			player.closeContainer();
			Cart cart = Carts.CART.create(player.level(), EntitySpawnReason.COMMAND);
			cart.snapTo(player.getX() + 3, player.getY(), player.getZ());
			player.level().addFreshEntity(cart);
			player.openMenu(cart);
		});
		beside(context, name + "_cart_screen");
		sp.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().closeContainer());
		context.waitTicks(10);
	}

	private void beside(ClientGameTestContext context, String name) {
		context.waitTicks(30);
		context.takeScreenshot("viewers_" + name);
		if (!name.endsWith("inventory")) {
			check(context.computeOnClient(mc -> ClientCompat.screen(mc) != null && !Beside.areas(ClientCompat.screen(mc)).isEmpty()), name + ": nothing is kept clear");
		}
	}

	private static void show(ClientGameTestContext context, Viewer viewer, String name, java.util.function.Function<Minecraft, ItemStack> stack, boolean uses, Pages.@Nullable Kind kind) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> {
			mc.gui.setScreen(new InventoryScreen(mc.player));
			viewer.show(stack.apply(mc), uses, kind);
		});
		context.waitTicks(10);
		context.takeScreenshot("viewers_" + name);
	}

	/** Everything of ours that the viewers list, which is what is in the creative inventory. */
	private static List<ItemStack> ours(Minecraft mc) {
		CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
		List<ItemStack> out = new ArrayList<>();
		for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
			if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
				for (ItemStack stack : tab.getDisplayItems()) {
					if (of(stack.getItem()) && !(stack.getItem() instanceof SpawnEggItem) && out.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, stack))) {
						out.add(stack);
					}
				}
			}
		}
		return out;
	}

	private static boolean of(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(LivingSeasons.MOD_ID);
	}

	private void check(boolean good, String problem) {
		if (!good) {
			failures.add(problem);
			System.out.println("[viewers] FAILED " + problem);
		}
	}
}
