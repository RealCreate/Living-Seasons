package net.livingseasons.storage;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.loader.api.FabricLoader;
import net.livingseasons.LivingSeasons;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.ships.ShipLook;
import net.livingseasons.ships.ShipTier;
import net.livingseasons.ships.Ships;
import net.livingseasons.skills.Adventuring;
import net.livingseasons.test.SmokeTest;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import static net.livingseasons.storage.StorageTest.at;
import static net.livingseasons.storage.StorageTest.check;
import static net.livingseasons.storage.StorageTest.ground;
import static net.livingseasons.storage.StorageTest.set;
import static net.livingseasons.test.DragonTest.on;

/**
 * Other people's mods that move items around, with ours: LS_ONLY=OtherModsTest and -Dfabric.addMods=FOLDER with their jars. Only what is
 * there is tested. LS_PART picks parts: screens (Inventory Profiles Next, Mouse Tweaks), carry (Carry On), loot (Lootr), and
 * looks only by its name: pictures with WTHIT and AppleSkin.
 */
public class OtherModsTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", "screens|carry|loot");
	private static final String SCREENS = System.getenv().getOrDefault("LS_SCENES", ".*");
	private static final Item[] THINGS = {Items.DIAMOND, Items.EMERALD, Items.DIRT, Items.STONE, Items.APPLE, Items.ENDER_PEARL, Items.WHEAT, Items.STICK, Items.IRON_SWORD};
	private static final List<String> WRONG = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!getClass().getSimpleName().equals(System.getenv("LS_ONLY"))) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 3000", "weather clear", "season set summer",
				"forceload add -48 -48 48 48", "effect give @p resistance infinite 5 true"}) {
				server.runCommand(c);
			}
			ground(server);
			context.waitTicks(40);
			if (PART.contains("screens")) {
				screens(context, server);
			}
			if (PART.contains("carry") && has("carryon")) {
				ground(server);
				carry(context, server);
			}
			if (PART.contains("looks")) {
				looks(context, server);
			}
			if (PART.contains("loot") && has("lootr")) {
				ground(server);
				loot(context, server);
			}
		}
		check(WRONG.isEmpty(), String.join("; ", WRONG));
	}

	private static boolean has(String mod) {
		return FabricLoader.getInstance().isModLoaded(mod);
	}

	private static void log(String s) {
		System.out.println("[OtherModsTest] " + s);
	}

	private static void tell(boolean ok, String what) {
		log((ok ? "right: " : "WRONG: ") + what);
		if (!ok) {
			WRONG.add(what);
		}
	}

	// --- Screens ---

	private static ItemStack thing(Random random) {
		ItemStack stack = new ItemStack(THINGS[random.nextInt(THINGS.length)]);
		stack.setCount(1 + random.nextInt(stack.getMaxStackSize()));
		if (stack.isDamageableItem()) {
			stack.set(DataComponents.DAMAGE, random.nextInt(9));
		}
		return stack;
	}

	private static void screens(ClientGameTestContext context, TestServerContext server) {
		Map<String, Consumer<ServerPlayer>> screens = new java.util.LinkedHashMap<>();
		Random random = new Random(7);
		for (PackTier tier : new PackTier[]{PackTier.TRAVELER, PackTier.ELDER}) {
			screens.put("pack_" + tier.name().toLowerCase(), p -> {
				ItemStack pack = new ItemStack(Backpacks.ITEMS.get(tier));
				for (int i = 0; i < tier.slots / 2; i++) {
					Backpacks.insert(pack, thing(random));
				}
				Backpacks.wear(p, pack);
				Backpacks.open(p);
			});
		}
		screens.put("cart", p -> {
			var cart = Carts.spawn(p.level(), new Vec3(4, 191, -6), 0, CartLook.DEFAULT.withTier(CartTier.GRAND_WAGON));
			for (int i = 0; i < cart.getContainerSize(); i += 2) {
				cart.setItem(i, thing(random));
			}
			cart.openCustomInventoryScreen(p);
		});
		screens.put("ship", p -> {
			var ship = Ships.spawn(p.level(), new Vec3(4, 191, -6), 0, new ShipLook(ShipTier.RIVER_BARGE, ShipLook.DEFAULT.wood(), ShipLook.DEFAULT.pattern(), ShipLook.DEFAULT.sail(), ShipLook.DEFAULT.stripes(),
				ShipLook.DEFAULT.lamp(), ShipLook.DEFAULT.metal()));
			for (int i = 0; i < ship.getContainerSize(); i += 2) {
				ship.setItem(i, thing(random));
			}
			p.openMenu(ship);
		});
		screens.put("vault", p -> {
			VaultEntity vault = StorageTest.vault(p, at(0, 0, 0), CofferTier.OAK, CofferTier.ELDER, CofferTier.OAK, CofferTier.ROYAL);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			StorageTest.net(p, at(1, 0, 0)).put(ItemVariant.of(Items.COBBLESTONE), 3000);
			for (int i = 0; i < 3; i++) {
				p.getInventory().setItem(20 + i, new ItemStack(Vaults.COFFERS.get(CofferTier.IRONBOUND)));
			}
			p.openMenu(vault);
		});
		screens.put("ledger", p -> {
			StorageTest.vault(p, at(0, 0, 0), CofferTier.ELDER);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			Net net = StorageTest.net(p, at(1, 0, 0));
			for (int i = 0; i < 60; i++) {
				ItemStack stack = thing(random);
				net.put(ItemVariant.of(stack), stack.getCount());
			}
			LedgerMenu.open(p, p.level(), at(1, 0, 0), null, false);
			p.containerMenu.getSlot(1).set(new ItemStack(Items.STICK, 5));
			p.containerMenu.getSlot(2).set(new ItemStack(Items.DIAMOND, 9));
		});
		for (PipeKind kind : new PipeKind[]{PipeKind.STOCK, PipeKind.CRAFT, filtered(), sorted()}) {
			screens.put("pipe_" + kind.name().toLowerCase(), p -> {
				PipeEntity pipe = StorageTest.pipe(p, at(0, 0, 0), kind);
				if (kind == PipeKind.STOCK) {
					pipe.wants(List.of(new PipeEntity.Want(ItemVariant.of(Items.STICK), 40), new PipeEntity.Want(ItemVariant.of(Items.APPLE), 7)));
				} else if (kind == PipeKind.CRAFT) {
					for (int i = 0; i < 3; i++) {
						p.getInventory().setItem(20 + i, StorageTest.scroll(p, false, Items.DIAMOND_BLOCK));
					}
				} else if (kind.sorts()) {
					pipe.side(Direction.UP, new Filter(List.of(ItemVariant.of(Items.STICK), ItemVariant.of(Items.APPLE)), false));
				} else {
					pipe.filter(new Filter(List.of(ItemVariant.of(Items.STICK), ItemVariant.of(Items.DIAMOND)), false));
				}
				PipeMenu.open(p, pipe);
			});
		}
		screens.put("coffer", p -> {
			ItemStack coffer = new ItemStack(Vaults.COFFERS.get(CofferTier.OAK));
			coffer.set(Vaults.FILTER, new Filter(List.of(ItemVariant.of(Items.STICK), ItemVariant.of(Items.APPLE)), false));
			p.getInventory().setSelectedSlot(0);
			p.setItemInHand(InteractionHand.MAIN_HAND, coffer);
			PipeMenu.open(p, InteractionHand.MAIN_HAND);
		});

		screens.forEach((name, open) -> {
			if (!name.matches(SCREENS)) {
				return;
			}
			ground(server);
			on(server, p -> {
				p.level().getEntities(p, p.getBoundingBox().inflate(30)).forEach(Entity::discard);
				p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(40)).forEach(ItemEntity::discard);
				for (int i = 0; i < 36; i++) {
					p.getInventory().setItem(i, i % 3 == 0 ? ItemStack.EMPTY : thing(random));
				}
				open.accept(p);
				return 0;
			});
			context.waitTicks(15);
			context.takeScreenshot("other_" + name);
			Map<String, Long> had = total(server);
			String set = settings(server);
			int own = context.computeOnClient(mc -> (int) mc.player.containerMenu.slots.stream().filter(s -> !(s.container instanceof net.minecraft.world.entity.player.Inventory)).count());
			log(name + ": " + own + " slots of its own, " + context.computeOnClient(mc -> types(mc.player.containerMenu)));
			// A slot that shows something, of ours and of the inventory
			for (int side = 0; side < 2; side++) {
				int slot = side == 0 ? 0 : own + 12;
				String where = side == 0 ? "" : " (inventory)";
				hover(context, slot);
				ipn(context, "doSort", "sort");
				same(context, server, name + " sort" + where, had, set);
				ipn(context, "in", "in");
				same(context, server, name + " move in" + where, had, set);
				hover(context, slot);
				ipn(context, "out", "out");
				same(context, server, name + " move out" + where, had, set);
				// Everything that the mouse goes over, with shift
				boolean written = side == 0 && (name.startsWith("pipe") || name.equals("coffer"));
				if (written) {
					// From an empty place, because the first click counts.
					hover(context, own == 9 ? 8 : 16);
				}
				context.getInput().holdShift();
				context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
				for (int i = 1; i < (written ? 9 : 7); i++) {
					hover(context, written ? (own == 9 ? 8 : 16) - i : slot + i);
				}
				context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
				context.getInput().releaseShift();
				same(context, server, name + " shift and drag" + where, had, set);
				set = settings(server);
				// Something in the hand, one to each slot, twice over some
				hover(context, own + 13);
				context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
				context.waitTicks(3);
				hover(context, slot);
				context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
				for (int i : new int[]{1, 2, 3, 2, 1, 2}) {
					hover(context, slot + i);
				}
				context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
				if (name.startsWith("pipe") || name.equals("coffer")) {
					// Written down on purpose.
					set = settings(server);
				}
				same(context, server, name + " right drag" + where, had, null);
				hover(context, slot + 1);
				context.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
				for (int i : new int[]{2, 3, 4}) {
					hover(context, slot + i);
				}
				context.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
				same(context, server, name + " left drag" + where, had, null);
				ipn(context, "clean", "clean");
				context.waitTicks(4);
				set = settings(server);
				for (int i = 0; i < 6; i++) {
					hover(context, slot + i);
					context.getInput().scroll(i % 2 == 0 ? 1 : -1);
					context.waitTicks(1);
					context.getInput().scroll(i % 2 == 0 ? 1 : -1);
				}
				same(context, server, name + " wheel" + where, had, set);
				set = settings(server);
			}
			context.takeScreenshot("other_" + name + "_after");
			context.runOnClient(mc -> mc.player.closeContainer());
			context.waitTicks(5);
			tell(on(server, p -> p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20)).isEmpty()), name + " drops nothing");
		});
	}

	private static PipeKind filtered() {
		return java.util.Arrays.stream(PipeKind.values()).filter(k -> k != PipeKind.STOCK && k != PipeKind.CRAFT && !k.sorts() && k.name().contains("PULL")).findFirst().orElse(PipeKind.values()[1]);
	}

	private static PipeKind sorted() {
		return java.util.Arrays.stream(PipeKind.values()).filter(PipeKind::sorts).findFirst().orElseThrow();
	}

	/** Everything of a player and of the page that is open. */
	private static Map<String, Long> total(TestServerContext server) {
		return on(server, p -> {
			Map<String, Long> out = new TreeMap<>();
			AbstractContainerMenu menu = p.containerMenu;
			List<ItemStack> all = new ArrayList<>(List.of(menu.getCarried()));
			for (Slot slot : menu.slots) {
				if (!slot.isFake() && !(slot instanceof ResultSlot)) {
					all.add(slot.getItem());
				}
			}
			// A deed may be done meanwhile and give soup.
			all.stream().filter(s -> !s.isEmpty() && !s.is(Items.MUSHROOM_STEW)).forEach(s -> {
				ItemStack plain = s.copy();
				plain.remove(Vaults.SEAL);
				out.merge(ItemVariant.of(plain.getItem()) + "/" + plain.getDamageValue(), (long) s.getCount(), Long::sum);
			});
			if (menu instanceof LedgerMenu || menu instanceof VaultMenu) {
				Net net = StorageTest.net(p, at(1, 0, 0));
				if (menu instanceof LedgerMenu) {
					net.all().object2LongEntrySet().forEach(e -> out.merge(ItemVariant.of(e.getKey().getItem()) + "/" + e.getKey().toStack().getDamageValue(), e.getLongValue(), Long::sum));
				}
			}
			out.values().removeIf(n -> n == 0);
			return out;
		});
	}

	/** What a pipe or a coffer has written down. */
	private static String settings(TestServerContext server) {
		return on(server, p -> {
			if (!(p.containerMenu instanceof PipeMenu menu) || menu.isCraft()) {
				return "";
			}
			StringBuilder out = new StringBuilder();
			for (int i = 0; i < menu.places; i++) {
				if (!menu.getSlot(i).getItem().isEmpty()) {
					out.append(i).append('=').append(menu.getSlot(i).getItem().getItem()).append(menu.isStock() ? "x" + menu.count(i) : "").append(' ');
				}
			}
			return out.toString();
		});
	}

	private static void same(ClientGameTestContext context, TestServerContext server, String what, Map<String, Long> had, String set) {
		context.waitTicks(5);
		if (context.computeOnClient(mc -> !(mc.gui.screen() instanceof AbstractContainerScreen))) {
			tell(false, what + ": the page is closed");
			return;
		}
		Map<String, Long> now = total(server);
		StringBuilder off = new StringBuilder();
		java.util.Set<String> keys = new java.util.TreeSet<>(had.keySet());
		keys.addAll(now.keySet());
		for (String key : keys) {
			long a = had.getOrDefault(key, 0L), b = now.getOrDefault(key, 0L);
			if (a != b) {
				off.append(key).append(' ').append(a).append(" to ").append(b).append(", ");
			}
		}
		tell(off.isEmpty(), what + (off.isEmpty() ? " keeps everything" : ": " + off));
		if (set != null && !settings(server).equals(set)) {
			tell(false, what + " changed the settings from " + set + "to " + settings(server));
		}
		List<String> seen = context.computeOnClient(mc -> mc.player.containerMenu.slots.stream().map(s -> s.getItem().getCount() + " " + s.getItem().getItem()).toList());
		List<String> is = on(server, p -> p.containerMenu.slots.stream().map(s -> s.getItem().getCount() + " " + s.getItem().getItem()).toList());
		if (!seen.equals(is)) {
			tell(false, what + ": the client sees something else");
		}
	}

	private static void hover(ClientGameTestContext context, int index) {
		double[] at = context.computeOnClient(mc -> {
			var screen = (AbstractContainerScreen<?>) mc.gui.screen();
			var slots = mc.player.containerMenu.slots;
			Slot slot = slots.get(Math.min(index, slots.size() - 1));
			try {
				Field left = AbstractContainerScreen.class.getDeclaredField("leftPos"), top = AbstractContainerScreen.class.getDeclaredField("topPos");
				left.setAccessible(true);
				top.setAccessible(true);
				double scale = mc.getWindow().getGuiScale();
				return new double[]{(left.getInt(screen) + slot.x + 8) * scale, (top.getInt(screen) + slot.y + 8) * scale};
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(1);
	}

	private static Object ipn() throws ReflectiveOperationException {
		return Class.forName("org.anti_ad.mc.ipnext.inventory.GeneralInventoryActions").getField("INSTANCE").get(null);
	}

	private static String types(AbstractContainerMenu menu) {
		if (!has("inventoryprofilesnext")) {
			return "without Inventory Profiles Next";
		}
		try {
			Class<?> types = Class.forName("org.anti_ad.mc.ipnext.inventory.ContainerTypes");
			for (Method m : types.getMethods()) {
				if (m.getName().equals("getTypes$default")) {
					return String.valueOf(m.invoke(null, types.getField("INSTANCE").get(null), menu, null, 2, null));
				}
			}
			return "?";
		} catch (ReflectiveOperationException e) {
			return e.toString();
		}
	}

	private static void ipn(ClientGameTestContext context, String what, String name) {
		if (!has("inventoryprofilesnext")) {
			return;
		}
		context.runOnClient(mc -> {
			try {
				Object ipn = ipn();
				switch (what) {
					case "doSort" -> ipn.getClass().getMethod("doSort", AbstractContainerMenu.class, boolean.class, boolean.class).invoke(ipn, mc.player.containerMenu, false, false);
					case "in" -> ipn.getClass().getMethod("doMoveMatch", boolean.class, boolean.class).invoke(ipn, false, false);
					case "out" -> ipn.getClass().getMethod("doMoveMatch", boolean.class, boolean.class).invoke(ipn, true, false);
					default -> ipn.getClass().getMethod("cleanCursor").invoke(ipn);
				}
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(name, e);
			}
		});
		context.waitTicks(3);
	}

	// --- What WTHIT and AppleSkin show ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		List<Item> foods = BuiltInRegistries.ITEM.stream().filter(i -> BuiltInRegistries.ITEM.getKey(i).getNamespace().equals(LivingSeasons.MOD_ID) && i.components().has(DataComponents.FOOD)).toList();
		log("foods: " + foods);
		on(server, p -> {
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			p.teleportTo(0.5, 191, -1.5);
			set(p, at(0, 0, 1), Vaults.VAULT.defaultBlockState());
			p.getFoodData().setFoodLevel(8);
			p.getInventory().setSelectedSlot(0);
			p.getInventory().setItem(0, foods.isEmpty() ? new ItemStack(Items.BREAD) : new ItemStack(foods.getFirst()));
			return 0;
		});
		context.waitTicks(10);
		context.getInput().lookAt(at(0, 0, 1));
		net.livingseasons.test.TestCompat.clearToasts(context);
		context.waitTicks(30);
		context.takeScreenshot("other_looks_block");
		context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		context.waitTicks(5);
		hover(context, 36);
		context.waitTicks(5);
		context.takeScreenshot("other_looks_food");
		context.runOnClient(mc -> mc.player.closeContainer());
	}

	// --- Carry On ---

	private static Object carried(ServerPlayer p) throws ReflectiveOperationException {
		return call("CarryOnDataManager", "getCarryData", p);
	}

	private static Object call(String type, String method, Object... with) throws ReflectiveOperationException {
		for (Method m : Class.forName("tschipp.carryon.common.carry." + type).getMethods()) {
			if (m.getName().equals(method) && m.getParameterCount() == with.length) {
				return m.invoke(null, with);
			}
		}
		throw new NoSuchMethodException(method);
	}

	private static boolean carries(ServerPlayer p) throws ReflectiveOperationException {
		Object data = carried(p);
		return (boolean) data.getClass().getMethod("isCarrying").invoke(data);
	}

	/** Empty hands, and the key held. Carry On wants a tick between two things. */
	private static void hands(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			try {
				p.getInventory().clearContent();
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				p.teleportTo(0.5, 191, -1.2);
				Object data = carried(p);
				data.getClass().getMethod("clear").invoke(data);
				data.getClass().getMethod("setKeyPressed", boolean.class).invoke(data, true);
				call("CarryOnDataManager", "setCarryData", p, data);
				return 0;
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
		context.waitTicks(3);
	}

	private static void carry(ClientGameTestContext context, TestServerContext server) {
		// The key that Carry On asks for. The first ticks of it are not there yet.
		context.getInput().holdKey(o -> o.keyShift);
		List<Block> blocks = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof EntityBlock && BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals(LivingSeasons.MOD_ID)).toList();
		for (Block block : blocks) {
			String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
			ground(server);
			hands(context, server);
			boolean up = on(server, p -> {
				try {
					p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
					p.teleportTo(0.5, 191, -1.5);
					set(p, at(0, 0, 0), block);
					if (p.level().getBlockEntity(at(0, 0, 0)) instanceof CaskEntity cask) {
						cask.tank.variant = net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant.of(net.minecraft.world.level.material.Fluids.LAVA);
						cask.tank.amount = 12345;
					}
					if (p.level().getBlockEntity(at(0, 0, 0)) instanceof VaultEntity vault) {
						vault.setItem(0, new ItemStack(Vaults.COFFERS.get(CofferTier.OAK)));
					}
					BiFunction<BlockState, BlockPos, Boolean> may = (s, pos) -> PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(p.level(), p, pos, s, p.level().getBlockEntity(pos));
					call("PickupHandler", "tryPickUpBlock", p, at(0, 0, 0), p.level(), may);
					return carries(p);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			});
			context.waitTicks(4);
			String then = "";
			if (up) {
				then = on(server, p -> {
					try {
						String left = p.level().getBlockState(at(0, 0, 0)) + " and " + p.level().getBlockState(at(0, 1, 0));
						call("PlacementHandler", "tryPlaceBlock", p, at(2, -1, 0), Direction.UP, null);
						return ", left " + left + ", put down " + p.level().getBlockState(at(2, 0, 0)) + " " + p.level().getBlockEntity(at(2, 0, 0)) + (p.level().getBlockEntity(at(2, 0, 0)) instanceof CaskEntity cask ? " with " + cask.tank.amount : "");
					} catch (ReflectiveOperationException e) {
						throw new AssertionError(e);
					}
				});
				context.waitTicks(4);
				then += on(server, p -> ", later " + p.level().getBlockState(at(2, 0, 0)) + ", items " + p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20)).stream().map(i -> i.getItem().toString()).toList());
			}
			boolean may = block == Vaults.CASK || name.equals("waking_dragon_egg");
			tell(up == may, "block " + name + ": " + (up ? "CARRIED" : "stays") + then);
		}
		ground(server);
		BuiltInRegistries.ENTITY_TYPE.stream().filter(t -> BuiltInRegistries.ENTITY_TYPE.getKey(t).getNamespace().equals(LivingSeasons.MOD_ID)).forEach(type -> {
			String name = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
			hands(context, server);
			String out = on(server, p -> {
				try {
					p.level().getEntities(p, p.getBoundingBox().inflate(30)).forEach(Entity::discard);
					Entity entity = switch (name) {
						case "ship" -> Ships.spawn(p.level(), new Vec3(0.5, 191, 0.5), 0, ShipLook.DEFAULT);
						case "cart" -> Carts.spawn(p.level(), new Vec3(0.5, 191, 0.5), 0, CartLook.DEFAULT);
						default -> type.create(p.level(), EntitySpawnReason.COMMAND);
					};
					if (entity == null) {
						return "none";
					}
					entity.snapTo(0.5, 191, 0.5, 0, 0);
					if (p.level().getEntity(entity.getUUID()) == null) {
						p.level().addFreshEntity(entity);
					}
					call("PickupHandler", "tryPickupEntity", p, entity, null);
					if (!carries(p)) {
						return "stays";
					}
					p.tickCount++;
					call("PlacementHandler", "tryPlaceEntity", p, at(2, -1, 0), Direction.UP, null);
					return "CARRIED, put down " + p.level().getEntities(p, p.getBoundingBox().inflate(20)) + " still carried " + carries(p);
				} catch (Throwable e) {
					return "stops with " + (e.getCause() == null ? e : e.getCause());
				}
			});
			tell(out.equals("stays") || out.equals("none") || List.of("dragon", "endling", "skyray").contains(name), "entity " + name + ": " + out);
			context.waitTicks(3);
		});
		context.getInput().releaseKey(o -> o.keyShift);
	}

	// --- Lootr ---

	private static int lootr(ServerPlayer p, BlockPos center, int r) {
		int n = 0;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -8, -r), center.offset(r, 12, r))) {
			n += BuiltInRegistries.BLOCK.getKey(p.level().getBlockState(pos).getBlock()).getNamespace().equals("lootr") ? 1 : 0;
		}
		return n;
	}

	private static void loot(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			p.teleportTo(0.5, 191, -1.5);
			p.level().setBlock(at(0, 0, 0), Blocks.CHEST.defaultBlockState(), 3);
			RandomizableContainer.setBlockEntityLootTable(p.level(), p.getRandom(), at(0, 0, 0), ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/simple_dungeon")));
			return 0;
		});
		context.waitTicks(60);
		log("chest is now " + on(server, p -> p.level().getBlockState(at(0, 0, 0)).toString()));
		tell(on(server, p -> at(0, 0, 0).equals(Adventuring.nearestTreasure(p))), "The sense finds a chest that nobody opened");
		context.getInput().lookAt(at(0, 0, 0));
		context.waitTicks(3);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(10);
		tell(on(server, p -> p.containerMenu != p.inventoryMenu && p.containerMenu.slots.getFirst().container instanceof Container c && !c.isEmpty()), "It opens and has something in it");
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);
		tell(on(server, p -> Adventuring.nearestTreasure(p) == null), "The sense leaves out a chest that this player opened");

		ground(server);
		on(server, p -> {
			p.teleportTo(0.5, 191, 0.5);
			return 0;
		});
		server.runCommand("execute as @p at @s run robbers here");
		context.waitTicks(80);
		BlockPos c = on(server, p -> net.livingseasons.robbers.OtherModsCamp.center(p.level()));
		log("camp has " + on(server, p -> lootr(p, c, 20)) + " chests of Lootr");
		server.runCommand("execute as @p at @s run robbers leave");
		context.waitTicks(20);
		tell(on(server, p -> lootr(p, c, 20)) == 0, "Nothing of a camp stays when the robbers leave");
		tell(on(server, p -> net.livingseasons.robbers.OtherModsCamp.gone(p.level(), c)), "The camp is gone");
	}
}
