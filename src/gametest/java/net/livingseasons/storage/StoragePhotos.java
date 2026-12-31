package net.livingseasons.storage;

import static net.livingseasons.storage.StorageTest.at;
import static net.livingseasons.storage.StorageTest.chest;
import static net.livingseasons.storage.StorageTest.net;
import static net.livingseasons.storage.StorageTest.pipe;
import static net.livingseasons.storage.StorageTest.row;
import static net.livingseasons.storage.StorageTest.set;
import static net.livingseasons.storage.StorageTest.v;
import static net.livingseasons.storage.StorageTest.vault;
import static net.livingseasons.storage.StorageTest.view;
import static net.livingseasons.test.DragonTest.on;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackPayloads;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.storage.LedgerScreen;
import net.livingseasons.test.TestCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** The pictures for the guide. */
final class StoragePhotos {
	private static final Item[] THINGS = {Items.COBBLESTONE, Items.OAK_LOG, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.EMERALD, Items.WHEAT, Items.BREAD, Items.ARROW, Items.BONE, Items.STRING, Items.COAL, Items.REDSTONE,
		Items.LAPIS_LAZULI, Items.QUARTZ, Items.ENDER_PEARL, Items.BLAZE_ROD, Items.LEATHER, Items.APPLE, Items.CARROT, Items.POTATO, Items.TORCH, Items.GLASS, Items.STONE, Items.DIRT, Items.SAND, Items.GRAVEL, Items.CLAY_BALL,
		Items.OAK_PLANKS, Items.STICK, Items.GUNPOWDER, Items.FEATHER, Items.EGG, Items.PUMPKIN, Items.MELON_SLICE, Items.SUGAR_CANE, Items.BRICK, Items.COPPER_INGOT, Items.AMETHYST_SHARD, Items.GLOWSTONE_DUST, Items.SLIME_BALL,
		Items.HONEYCOMB, Items.BOOK, Items.PAPER, Items.OBSIDIAN, Items.NETHERRACK, Items.COOKED_BEEF, Items.SWEET_BERRIES, Items.HAY_BLOCK, Items.SPRUCE_LOG, Items.BIRCH_LOG, Items.KELP, Items.FLINT, Items.INK_SAC};

	private StoragePhotos() {
	}

	static void take(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @p");
		on(server, p -> {
			p.getInventory().clearContent();
			hall(p);
			Net net = net(p, at(0, 0, 1));
			for (int i = 0; i < THINGS.length; i++) {
				net.put(v(THINGS[i]), 40 + (i * 7919L) % 3700);
			}
			return 0;
		});
		view(server, 0.5, 0.4, -4.0, 0, 2);
		context.waitTicks(60);
		clean(context, "storage");
		view(server, 0.5, 0.5, -1.3, 0, 32);
		context.waitTicks(5);
		clean(context, "ledger_stand");
		on(server, p -> {
			LedgerMenu.open(p, p.level(), at(0, 0, 1), null, false);
			return 0;
		});
		context.waitForScreen(LedgerScreen.class);
		context.waitTicks(20);
		page(context, "ledger_page");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());

		clear(context, server);
		on(server, p -> {
			wall(p, -3, 3);
			VaultEntity vault = vault(p, at(0, 0, 1), CofferTier.values());
			int i = 0;
			for (CofferTier tier : CofferTier.values()) {
				// Green, orange and red.
				Item[] own = {Items.COBBLESTONE, Items.WHEAT, Items.IRON_INGOT, Items.BONE, Items.STONE, Items.DIRT};
				ItemStack coffer = vault.getItem(i);
				CofferItem.contents(p.level().getServer(), coffer).put(tier, v(own[i]), (long) (tier.room * new double[]{1, 0.85, 0.3, 0.2, 0.8, 0.1}[i]));
				CofferItem.label(p.level().getServer(), coffer);
				vault.setItem(i, coffer);
				i++;
			}
			set(p, at(1, 0, 1), Vaults.LEDGER);
			set(p, at(-1, 0, 1), Blocks.BARREL);
			return 0;
		});
		view(server, 0.5, 0.0, -1.1, 0, 14);
		context.waitTicks(20);
		clean(context, "storage-vault");

		clear(context, server);
		on(server, p -> {
			wall(p, -6, 6);
			chest(p, at(-5, 0, 1), many(Items.GOLD_INGOT, Items.APPLE, Items.LAPIS_LAZULI, Items.EMERALD, Items.WHEAT, Items.REDSTONE, Items.DIAMOND, Items.CARROT));
			pipe(p, at(-5, 1, 1), PipeKind.COPPER);
			row(p, PipeKind.WOODEN, -4, -2, 1, 1);
			PipeEntity sort = pipe(p, at(-1, 1, 1), PipeKind.AMETHYST);
			chest(p, at(-1, 0, 1));
			row(p, PipeKind.GOLDEN, 0, 1, 1, 1);
			PipeEntity second = pipe(p, at(2, 1, 1), PipeKind.AMETHYST);
			chest(p, at(2, 0, 1));
			row(p, PipeKind.WOODEN, 3, 5, 1, 1);
			chest(p, at(5, 0, 1));
			sort.side(Direction.DOWN, new Filter(List.of(v(Items.APPLE), v(Items.WHEAT), v(Items.CARROT)), false));
			second.side(Direction.DOWN, new Filter(List.of(v(Items.LAPIS_LAZULI), v(Items.REDSTONE)), false));
			return 0;
		});
		view(server, 0.5, 0.1, -1.6, 0, 4);
		context.waitTicks(80);
		context.getInput().pressKey(InputConstants.KEY_F1);
		TestCompat.clearToasts(context);
		for (int i = 0; i < 30; i++) {
			context.waitTicks(1);
			context.takeScreenshot(TestScreenshotOptions.of("gif_%02d".formatted(i)).withSize(1280, 720));
		}
		context.getInput().pressKey(InputConstants.KEY_F1);

		clear(context, server);
		on(server, p -> {
			wall(p, -6, 6);
			cask(p, at(-5, 1, 1), Fluids.WATER, 14);
			set(p, at(-5, 0, 1), Blocks.SPRUCE_PLANKS);
			pipe(p, at(-4, 1, 1), PipeKind.FLUID_PULL);
			row(p, PipeKind.FLUID, -3, -2, 1, 1);
			set(p, at(-1, 0, 1), Blocks.SPRUCE_PLANKS);
			cask(p, at(-1, 1, 1), Fluids.WATER, 5);
			set(p, at(1, 0, 1), Blocks.SPRUCE_PLANKS);
			cask(p, at(1, 1, 1), Fluids.LAVA, 12);
			pipe(p, at(2, 1, 1), PipeKind.FLUID_PULL);
			row(p, PipeKind.FLUID, 3, 4, 1, 1);
			set(p, at(5, 0, 1), Blocks.SPRUCE_PLANKS);
			cask(p, at(5, 1, 1), Fluids.LAVA, 3);
			return 0;
		});
		view(server, 0.5, 0.3, -3.2, 0, 8);
		context.waitTicks(60);
		clean(context, "storage-fluids");

		clear(context, server);
		on(server, p -> {
			wall(p, -4, 4);
			vault(p, at(-3, 0, 1), CofferTier.ROYAL, CofferTier.IRONBOUND, CofferTier.OAK);
			row(p, PipeKind.RUNE, -2, 3, 1, 1);
			set(p, at(-1, 0, 1), Vaults.LEDGER);
			set(p, at(1, 0, 1), Blocks.CRAFTING_TABLE);
			pipe(p, at(1, 1, 1), PipeKind.CRAFT).craft.scrolls.setItem(0, StorageTest.scroll(p, false, Items.OAK_LOG));
			set(p, at(3, 0, 1), Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
			pipe(p, at(3, 1, 1), PipeKind.CRAFT).craft.scrolls.setItem(0, StorageTest.scroll(p, true, Items.RAW_IRON));
			Net net = net(p, at(-1, 0, 1));
			net.put(v(Items.OAK_LOG), 600);
			net.put(v(Items.RAW_IRON), 300);
			net.put(v(Items.COAL), 200);
			Crafts.order(net, v(Items.OAK_PLANKS), 400, false);
			Crafts.order(net, v(Items.IRON_INGOT), 100, false);
			return 0;
		});
		view(server, 0.5, 0.2, -2.6, 0, 10);
		context.waitTicks(90);
		clean(context, "storage-craft");
		on(server, p -> {
			LedgerMenu.open(p, p.level(), at(-1, 0, 1), null, false);
			return 0;
		});
		context.waitForScreen(LedgerScreen.class);
		context.waitTicks(20);
		page(context, "craft_page");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());

		clear(context, server);
		on(server, p -> {
			wall(p, -4, 4);
			vault(p, at(-2, 0, 1), CofferTier.ROYAL, CofferTier.ROYAL, CofferTier.OAK);
			set(p, at(-1, 0, 1), Vaults.LEDGER);
			row(p, PipeKind.RUNE, 0, 1, 0, 1);
			set(p, at(2, 0, 1), Vaults.GREAT_GATE);
			set(p, at(12, 0, 12), Vaults.GREAT_GATE);
			GateBook.of(p.level().getServer()).tie(GlobalPos.of(p.level().dimension(), at(2, 0, 1)), GlobalPos.of(p.level().dimension(), at(12, 0, 12)));
			return 0;
		});
		view(server, 0.9, 0.0, -1.9, 0, 10);
		context.waitTicks(40);
		clean(context, "storage-gate");
		on(server, p -> {
			((RuneGateEntity) p.level().getBlockEntity(at(2, 0, 1))).show(p);
			return 0;
		});
		context.waitTicks(15);
		page(context, "gate_page");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());

		on(server, p -> {
			LedgerMenu.open(p, p.level(), at(-1, 0, 1), null, false);
			p.closeContainer();
			ItemStack pack = new ItemStack(Backpacks.ITEMS.get(PackTier.ROYAL));
			for (int i = 0; i < 20; i++) {
				Backpacks.insert(pack, new ItemStack(THINGS[i], 3 + i * 2));
			}
			Backpacks.wear(p, pack);
			return 0;
		});
		context.waitTicks(10);
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(PackPayloads.Do.of(PackPayloads.Ask.OPEN)));
		context.waitTicks(20);
		page(context, "backpack_page");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
	}

	/** A storage room: what comes in on the left, and what belongs to it on the right. */
	private static void hall(ServerPlayer p) {
		wall(p, -7, 7);
		vault(p, at(-1, 0, 1), CofferTier.ROYAL, CofferTier.OAK, CofferTier.IRONBOUND, CofferTier.BLACKFORGED, CofferTier.DRAGONSCALE, CofferTier.ELDER);
		set(p, at(0, 0, 1), Vaults.LEDGER);
		vault(p, at(1, 0, 1), CofferTier.OAK, CofferTier.OAK, CofferTier.ROYAL, CofferTier.IRONBOUND);
		chest(p, at(-5, 0, 1), many(Items.GOLD_INGOT, Items.APPLE, Items.LAPIS_LAZULI, Items.EMERALD));
		pipe(p, at(-5, 1, 1), PipeKind.COPPER);
		pipe(p, at(-5, 2, 1), PipeKind.RUNE);
		chest(p, at(-3, 0, 1), many(Items.DIAMOND, Items.CARROT, Items.REDSTONE, Items.WHEAT));
		pipe(p, at(-3, 1, 1), PipeKind.COPPER);
		row(p, PipeKind.RUNE, -4, 5, 2, 1);
		chest(p, at(3, 0, 1), many(Items.BRICK));
		pipe(p, at(3, 1, 1), PipeKind.STORAGE);
		set(p, at(5, 0, 1), Blocks.CRAFTING_TABLE);
		pipe(p, at(5, 1, 1), PipeKind.CRAFT);
	}

	private static ItemStack[] many(Item... items) {
		ItemStack[] out = new ItemStack[24];
		for (int i = 0; i < out.length; i++) {
			out[i] = new ItemStack(items[i % items.length], 3);
		}
		return out;
	}

	private static void cask(ServerPlayer p, BlockPos pos, Fluid fluid, int buckets) {
		set(p, pos, Vaults.CASK);
		CaskEntity cask = (CaskEntity) p.level().getBlockEntity(pos);
		cask.tank.variant = FluidVariant.of(fluid);
		cask.tank.amount = buckets * FluidConstants.BUCKET;
		cask.setChanged();
	}

	/** A floor, and a timbered wall behind z = 1. */
	private static void wall(ServerPlayer p, int x0, int x1) {
		for (int x = x0 - 6; x <= x1 + 6; x++) {
			for (int z = -9; z <= 1; z++) {
				put(p, at(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
			}
			for (int y = 0; y < 6; y++) {
				boolean post = Math.floorMod(x - x0, 4) == 0;
				put(p, at(x, y, 2), y == 0 ? Blocks.STONE_BRICKS.defaultBlockState() : post || y == 4 ? Blocks.DARK_OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, post && y != 4 ? Direction.Axis.Y : Direction.Axis.X)
					: Blocks.CALCITE.defaultBlockState());
			}
			if (Math.floorMod(x - x0, 4) == 2) {
				put(p, at(x, 4, 1), Blocks.SPRUCE_PLANKS.defaultBlockState());
				put(p, at(x, 3, 1), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			}
		}
	}

	private static void put(ServerPlayer p, BlockPos pos, BlockState state) {
		p.level().setBlock(pos, state, 3);
	}

	private static void clear(ClientGameTestContext context, TestServerContext server) {
		StorageTest.ground(server);
		context.waitTicks(10);
	}

	/** Without the hand and the bars. */
	private static void clean(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.getInput().pressKey(InputConstants.KEY_F1);
		context.waitTicks(2);
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1920, 1080));
		context.getInput().pressKey(InputConstants.KEY_F1);
		context.waitTicks(1);
	}

	/** A page is laid out for the size of the window, so that has to change too. */
	private static void page(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.getInput().resizeWindow(1280, 720);
		context.waitTicks(5);
		context.takeScreenshot(name);
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(2);
	}

	static void recipes(ClientGameTestContext context, TestServerContext server) {
		List<RecipePictures.Page> all = on(server, p -> p.level().getServer().getRecipeManager().getRecipes().stream().filter(r -> of(r) != null).map(r -> RecipePictures.of(p, r)).toList());
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(4);
			mc.resizeGui();
		});
		for (int i = 0; i < all.size(); i += 2) {
			List<RecipePictures.Page> some = all.subList(i, Math.min(all.size(), i + 2));
			context.setScreen(() -> new RecipePictures(some));
			context.waitTicks(3);
			context.takeScreenshot("recipe-" + String.join("-", some.stream().map(p -> p.name() + "." + p.height()).toList()));
		}
		context.setScreen(() -> null);
	}

	private static String of(RecipeHolder<?> recipe) {
		String name = recipe.id().identifier().getPath();
		return recipe.id().identifier().getNamespace().equals("livingseasons")
			&& (name.endsWith("_pipe") || name.endsWith("_coffer") || name.endsWith("rune_gate") || List.of("vault", "ledger", "recipe_scroll", "pipe_key", "cask").contains(name)) ? name : null;
	}
}
