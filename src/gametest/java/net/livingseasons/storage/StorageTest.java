package net.livingseasons.storage;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackPayloads;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.storage.Laying;
import net.livingseasons.client.storage.LedgerScreen;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToIntBiFunction;

import static net.livingseasons.test.DragonTest.on;

/**
 * Far away storage: LS_ONLY=StorageTest. LS_PART picks parts by name: pipes, vault, ledger, craft, fluids, gates, pack, players, speed;
 * looks, photos and recipes take pictures, only by their names.
 */
public class StorageTest implements FabricClientGameTest {
	private static final int Y = 191;
	private static final String PART = System.getenv().getOrDefault("LS_PART", "pipes|vault|ledger|craft|fluids|gates|pack|players|speed|reload");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 3000", "weather clear", "season set summer",
				"forceload add -32 -32 32 32", "effect give @p resistance infinite 5 true"}) {
				server.runCommand(c);
			}
			List<String> wrong = new ArrayList<>();
			for (String part : PART.split("\\|")) {
				if (part.equals("reload")) {
					continue;
				}
				ground(server);
				context.waitTicks(20);
				log("--- " + part);
				try {
					switch (part) {
						case "looks" -> looks(context, server);
						case "photos" -> StoragePhotos.take(context, server);
						case "recipes" -> StoragePhotos.recipes(context, server);
						case "pipes" -> pipes(context, server);
						case "vault" -> vault(context, server);
						case "ledger" -> ledger(context, server);
						case "craft" -> craft(context, server);
						case "fluids" -> fluids(context, server);
						case "gates" -> gates(context, server);
						case "pack" -> pack(context, server);
						case "players" -> players(context, server);
						case "speed" -> speed(context, server);
						default -> throw new AssertionError("No such part: " + part);
					}
					log(part + " is right");
				} catch (AssertionError e) {
					// The others may still tell something.
					log("WRONG in " + part + ": " + e.getMessage());
					wrong.add(part + ": " + e.getMessage());
				}
			}
			check(wrong.isEmpty(), String.join("; ", wrong));
		}
		if (PART.contains("reload")) {
			reload(context);
		}
	}

	/** Everything is still there after the world was closed: in coffers, on its way, written down in pipes, and between gates. */
	private static void reload(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			server.runCommand("forceload add -32 -32 32 32");
			ground(server);
			on(server, p -> {
				vault(p, at(0, 0, 0), CofferTier.ROYAL);
				set(p, at(1, 0, 0), Vaults.LEDGER);
				Net net = net(p, at(1, 0, 0));
				net.put(v(Items.COBBLESTONE), 5000);
				// Much slower than the world closes.
				chest(p, at(-8, 0, 4), new ItemStack(Items.DIAMOND, 40));
				pipe(p, at(-7, 0, 4), PipeKind.COPPER).filter(new Filter(List.of(v(Items.DIAMOND)), false));
				row(p, PipeKind.WOODEN, -6, 6, 0, 4);
				chest(p, at(7, 0, 4));
				set(p, at(2, 0, 0), Vaults.GATE);
				set(p, at(12, 0, 12), Vaults.GATE);
				check(GateBook.of(p.level().getServer()).tie(GlobalPos.of(Level.OVERWORLD, at(2, 0, 0)), GlobalPos.of(Level.OVERWORLD, at(12, 0, 12))), "Two gates belong together");
				chest(p, at(13, 0, 11), new ItemStack(Items.EMERALD, 9));
				pipe(p, at(13, 0, 12), PipeKind.STORAGE);
				return 0;
			});
			context.waitTicks(60);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(20);
			on(server, p -> {
				int there = count(p, at(-8, 0, 4), Items.DIAMOND) + count(p, at(7, 0, 4), Items.DIAMOND);
				check(there < 40, "Some are still on their way: " + there);
				Net net = net(p, at(1, 0, 0));
				check(net != null && net.count(v(Items.COBBLESTONE)) == 5000, "The coffer kept everything");
				check(net.count(v(Items.EMERALD)) == 9, "The gates still belong together: " + net.count(v(Items.EMERALD)));
				check(((PipeEntity) p.level().getBlockEntity(at(-7, 0, 4))).owner() != null, "The pipe knows its owner");
				return 0;
			});
			until(context, server, 2000, "Nothing got lost on its way", p -> count(p, at(7, 0, 4), Items.DIAMOND) == 40);
		}
		log("reload is right");
	}

	/** A storage pipe on the desk of a storehouse, for the test about workers. */
	public static void house(TestServerContext server, BlockPos desk, ToIntBiFunction<ServerPlayer, Item> stock) {
		on(server, p -> {
			BlockPos up = desk.above();
			pipe(p, up, PipeKind.STORAGE);
			vault(p, up.above(), CofferTier.OAK);
			set(p, up.above(3), Vaults.LEDGER);
			Net net = net(p, up);
			int cobble = stock.applyAsInt(p, Items.COBBLESTONE);
			check(net != null && cobble > 0 && net.count(v(Items.COBBLESTONE)) == cobble, "The ledger shows the storehouse: " + (net == null ? "nothing" : net.count(v(Items.COBBLESTONE))) + " of " + cobble);
			check(net.take(v(Items.COBBLESTONE), 100) == 100 && stock.applyAsInt(p, Items.COBBLESTONE) == cobble - 100, "And takes things out of it: " + stock.applyAsInt(p, Items.COBBLESTONE));
			check(net.put(v(Items.COBBLESTONE), 100) == 100 && net.count(v(Items.COBBLESTONE)) == cobble, "And puts them back somewhere");
			net.take(v(Items.COBBLESTONE), cobble);
			for (int i = 0; i < 4; i++) {
				p.level().setBlock(up.above(i), Blocks.AIR.defaultBlockState(), 3);
			}
			log("A storehouse belongs to the ledger");
			return 0;
		});
	}

	static void ground(TestServerContext server) {
		on(server, p -> {
			p.closeContainer();
			for (BlockPos b : BlockPos.betweenClosed(-28, Y - 4, -28, 28, Y + 10, 28)) {
				p.level().setBlock(b, (b.getY() < Y ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
			}
			p.level().getEntitiesOfClass(ItemEntity.class, new AABB(-40, 0, -40, 40, 300, 40)).forEach(ItemEntity::discard);
			p.teleportTo(0.5, Y, -6.5);
			p.getInventory().clearContent();
			return 0;
		});
	}

	// --- Building ---

	static BlockPos at(int x, int y, int z) {
		return new BlockPos(x, Y + y, z);
	}

	static void set(ServerPlayer p, BlockPos pos, BlockState state) {
		p.level().setBlock(pos, state, 3);
		state.getBlock().setPlacedBy(p.level(), pos, p.level().getBlockState(pos), p, ItemStack.EMPTY);
		// What stood there first has to notice.
		p.level().updateNeighborsAt(pos, state.getBlock());
	}

	static void set(ServerPlayer p, BlockPos pos, Block block) {
		set(p, pos, block.defaultBlockState());
	}

	static PipeEntity pipe(ServerPlayer p, BlockPos pos, PipeKind kind) {
		PipeBlock block = Vaults.PIPES.get(kind);
		set(p, pos, block.shaped(block.defaultBlockState(), p.level(), pos));
		return (PipeEntity) p.level().getBlockEntity(pos);
	}

	/** Pipes from west to east. */
	static void row(ServerPlayer p, PipeKind kind, int x0, int x1, int y, int z) {
		for (int x = x0; x <= x1; x++) {
			pipe(p, at(x, y, z), kind);
		}
	}

	static Container chest(ServerPlayer p, BlockPos pos, ItemStack... in) {
		set(p, pos, Blocks.CHEST);
		Container chest = (Container) p.level().getBlockEntity(pos);
		for (int i = 0; i < in.length; i++) {
			chest.setItem(i, in[i]);
		}
		return chest;
	}

	static VaultEntity vault(ServerPlayer p, BlockPos pos, CofferTier... tiers) {
		set(p, pos, Vaults.VAULT.defaultBlockState());
		VaultEntity vault = (VaultEntity) p.level().getBlockEntity(pos);
		for (int i = 0; i < tiers.length; i++) {
			vault.setItem(i, new ItemStack(Vaults.COFFERS.get(tiers[i])));
		}
		return vault;
	}

	static int count(ServerPlayer p, BlockPos pos, Item item) {
		return p.level().getBlockEntity(pos) instanceof Container c ? c.countItem(item) : 0;
	}

	static ItemVariant v(Item item) {
		return ItemVariant.of(item);
	}

	static Net net(ServerPlayer p, BlockPos pos) {
		return Nets.at(p.level(), pos, p.getUUID());
	}

	static void until(ClientGameTestContext context, TestServerContext server, int most, String what, Predicate<ServerPlayer> done) {
		int t = 0;
		while (!on(server, done::test)) {
			if (t >= most) {
				context.takeScreenshot("storage_failed");
				throw new AssertionError(what);
			}
			context.waitTicks(5);
			t += 5;
		}
		log(what + " (" + t + " ticks)");
	}

	// --- Pipes ---

	private static void pipes(ClientGameTestContext context, TestServerContext server) {
		// A line each, side by side: pull, carry, put in.
		on(server, p -> {
			chest(p, at(-8, 0, 0), new ItemStack(Items.COBBLESTONE, 16), new ItemStack(Items.DIRT, 8));
			pipe(p, at(-7, 0, 0), PipeKind.COPPER);
			row(p, PipeKind.WOODEN, -6, -3, 0, 0);
			chest(p, at(-2, 0, 0));

			// Only diamonds come out of this one, whole stacks.
			chest(p, at(-8, 0, 2), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.DIAMOND, 64), new ItemStack(Items.DIAMOND, 64));
			pipe(p, at(-7, 0, 2), PipeKind.DRAGON).filter(new Filter(List.of(v(Items.DIAMOND)), false));
			row(p, PipeKind.GOLDEN, -6, -3, 0, 2);
			chest(p, at(-2, 0, 2));

			// Sorted: gold up, iron down the line, the rest anywhere open.
			chest(p, at(-8, 0, 5), new ItemStack(Items.GOLD_INGOT, 8), new ItemStack(Items.IRON_INGOT, 8), new ItemStack(Items.STICK, 8));
			pipe(p, at(-7, 0, 5), PipeKind.COPPER);
			PipeEntity sort = pipe(p, at(-6, 0, 5), PipeKind.AMETHYST);
			sort.side(Direction.UP, new Filter(List.of(v(Items.GOLD_INGOT)), false));
			sort.side(Direction.EAST, new Filter(List.of(v(Items.IRON_INGOT)), false));
			chest(p, at(-6, 1, 5));
			chest(p, at(-5, 0, 5));
			chest(p, at(-6, 0, 6));

			// First what it touches, then on.
			chest(p, at(0, 0, 0), new ItemStack(Items.APPLE, 64), new ItemStack(Items.APPLE, 64));
			pipe(p, at(1, 0, 0), PipeKind.DRAGON);
			Container tight = chest(p, at(2, 1, 0));
			for (int i = 1; i < 27; i++) {
				tight.setItem(i, new ItemStack(Items.GRANITE, 64));
			}
			pipe(p, at(2, 0, 0), PipeKind.LAPIS);
			row(p, PipeKind.WOODEN, 3, 4, 0, 0);
			chest(p, at(5, 0, 0));

			// One way only.
			chest(p, at(0, 0, 3), new ItemStack(Items.BRICK, 32));
			pipe(p, at(1, 0, 3), PipeKind.DRAGON);
			set(p, at(2, 0, 3), Vaults.PIPES.get(PipeKind.IRON).defaultBlockState().setValue(PipeBlock.FACING, Direction.SOUTH));
			chest(p, at(3, 0, 3));
			chest(p, at(2, 0, 4));

			// Burned, and thrown out.
			chest(p, at(0, 0, 7), new ItemStack(Items.ROTTEN_FLESH, 16));
			pipe(p, at(1, 0, 7), PipeKind.COPPER);
			pipe(p, at(2, 0, 7), PipeKind.EMBER);
			chest(p, at(5, 0, 7), new ItemStack(Items.FEATHER, 16));
			pipe(p, at(6, 0, 7), PipeKind.DRAGON);
			pipe(p, at(7, 0, 7), PipeKind.SPOUT);

			// Full at the end: nothing is lost.
			chest(p, at(8, 0, 0), new ItemStack(Items.CLAY_BALL, 64), new ItemStack(Items.CLAY_BALL, 64));
			pipe(p, at(9, 0, 0), PipeKind.DRAGON);
			row(p, PipeKind.WOODEN, 10, 12, 0, 0);
			Container full = chest(p, at(13, 0, 0));
			for (int i = 1; i < 27; i++) {
				full.setItem(i, new ItemStack(Items.GRANITE, 64));
			}
			return 0;
		});
		context.waitTicks(40);
		server.runCommand("tp @p 0 %d -6 0 45".formatted(Y + 7));
		context.waitTicks(20);
		context.takeScreenshot("storage_pipes");
		until(context, server, 1600, "Copper pipes pull everything over", p -> count(p, at(-2, 0, 0), Items.COBBLESTONE) == 16 && count(p, at(-2, 0, 0), Items.DIRT) == 8);
		until(context, server, 200, "Dragon pipes pull only what they should", p -> count(p, at(-2, 0, 2), Items.DIAMOND) == 128 && count(p, at(-8, 0, 2), Items.COBBLESTONE) == 64);
		until(context, server, 800, "Sorted", p -> count(p, at(-6, 1, 5), Items.GOLD_INGOT) == 8 && count(p, at(-5, 0, 5), Items.IRON_INGOT) == 8 && count(p, at(-6, 0, 6), Items.STICK) == 8);
		until(context, server, 400, "What it touches is filled first", p -> count(p, at(2, 1, 0), Items.APPLE) == 64 && count(p, at(5, 0, 0), Items.APPLE) == 64);
		until(context, server, 400, "One way", p -> count(p, at(2, 0, 4), Items.BRICK) == 32);
		until(context, server, 800, "Burned", p -> count(p, at(0, 0, 7), Items.ROTTEN_FLESH) == 0);
		until(context, server, 400, "Thrown out", p -> p.level().getEntitiesOfClass(ItemEntity.class, new AABB(at(7, 0, 7)).inflate(6)).stream().filter(i -> i.getItem().is(Items.FEATHER)).mapToInt(i -> i.getItem().getCount()).sum() == 16);
		context.waitTicks(100);
		on(server, p -> {
			int in = count(p, at(13, 0, 0), Items.CLAY_BALL);
			check(in == 64, "Only one place is free: " + in);
			for (int x = 9; x <= 12; x++) {
				in += (int) ((PipeEntity) p.level().getBlockEntity(at(x, 0, 0))).parcels().stream().mapToLong(q -> q.amount).sum();
			}
			check(in + count(p, at(8, 0, 0), Items.CLAY_BALL) == 128, "What finds no room waits: " + in);
			// Taken down, they give back what is in them.
			for (int x = 9; x <= 12; x++) {
				p.level().destroyBlock(at(x, 0, 0), true, p);
			}
			int lying = p.level().getEntitiesOfClass(ItemEntity.class, new AABB(at(11, 0, 0)).inflate(5)).stream().filter(i -> i.getItem().is(Items.CLAY_BALL)).mapToInt(i -> i.getItem().getCount()).sum();
			check(lying + count(p, at(13, 0, 0), Items.CLAY_BALL) + count(p, at(8, 0, 0), Items.CLAY_BALL) == 128, "Nothing is lost: " + lying);
			return 0;
		});
	}

	// --- Vault and coffers ---

	private static void vault(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			VaultEntity vault = vault(p, at(0, 0, 0), CofferTier.OAK, CofferTier.IRONBOUND);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			Net net = net(p, at(1, 0, 0));
			check(net != null && net.sources.size() == 2, "The ledger beside it knows both coffers");
			check(net.put(v(Items.COBBLESTONE), 3000) == 3000, "3000 stones fit into them");
			check(net.put(v(Items.COBBLESTONE), 5000) == 2120, "And 2120 more, then they are full");
			check(net.take(v(Items.COBBLESTONE), 120) == 120 && net.count(v(Items.COBBLESTONE)) == 5000, "Out again");
			ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
			sword.set(DataComponents.DAMAGE, 7);
			check(net.put(ItemVariant.of(sword), 1) == 1 && net.count(v(Items.DIAMOND_SWORD)) == 0 && net.count(ItemVariant.of(sword)) == 1, "A used sword stays the same sword");
			// Carried to another vault, a coffer still has everything.
			ItemStack coffer = vault.removeItem(0, 1);
			Vaults.Seal seal = coffer.get(Vaults.SEAL);
			check(seal != null && seal.count() > 0, "It says how much is in it: " + seal);
			long left = net(p, at(1, 0, 0)).count(v(Items.COBBLESTONE));
			VaultEntity other = vault(p, at(8, 0, 0));
			other.setItem(3, coffer);
			set(p, at(9, 0, 0), Vaults.LEDGER);
			check(net(p, at(9, 0, 0)).count(v(Items.COBBLESTONE)) + left == 5000, "It keeps its things on the way");
			// Only what is written on it goes in.
			ItemStack picky = new ItemStack(Vaults.COFFERS.get(CofferTier.ROYAL));
			picky.set(Vaults.FILTER, new Filter(List.of(v(Items.WHEAT)), false));
			other.setItem(3, picky);
			Net far = net(p, at(9, 0, 0));
			check(far.put(v(Items.WHEAT), 100) == 100 && far.put(v(Items.CARROT), 100) == 0, "A coffer for wheat");
			// As many kinds as it can keep apart, and no more.
			other.setItem(3, new ItemStack(Vaults.COFFERS.get(CofferTier.OAK)));
			Net small = net(p, at(9, 0, 0));
			int kinds = 0;
			for (Item item : BuiltInRegistries.ITEM) {
				kinds += item != Items.AIR && small.put(v(item), 1) == 1 ? 1 : 0;
			}
			check(kinds == CofferTier.OAK.kinds, "Kinds: " + kinds);
			// A hopper above fills it.
			set(p, at(8, 2, 0), Blocks.HOPPER);
			((Container) p.level().getBlockEntity(at(8, 2, 0))).setItem(0, new ItemStack(BuiltInRegistries.ITEM.byId(5), 10));
			return 0;
		});
		until(context, server, 200, "A hopper puts things into a vault", p -> ((Container) p.level().getBlockEntity(at(8, 2, 0))).isEmpty());
		// Broken, it drops its coffers with everything in them.
		on(server, p -> {
			p.level().destroyBlock(at(0, 1, 0), true, p);
			check(p.level().getBlockState(at(0, 0, 0)).isAir(), "Both halves are gone");
			List<ItemStack> lie = p.level().getEntitiesOfClass(ItemEntity.class, new AABB(at(0, 0, 0)).inflate(4)).stream().map(ItemEntity::getItem).toList();
			check(lie.stream().filter(s -> CofferItem.tier(s) == CofferTier.IRONBOUND).count() == 1 && lie.stream().filter(s -> s.is(Vaults.VAULT.asItem())).count() == 1 && lie.size() == 2, "One vault and one coffer: " + lie);
			return 0;
		});
	}

	// --- Ledger ---

	private static void ledger(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			vault(p, at(0, 0, 0), CofferTier.ROYAL, CofferTier.ROYAL);
			set(p, at(2, 0, 0), Vaults.LEDGER);
			pipe(p, at(1, 0, 0), PipeKind.RUNE);
			// A chest that belongs to it, and one that only gives.
			chest(p, at(3, 0, 1), new ItemStack(Items.EMERALD, 20));
			pipe(p, at(3, 0, 0), PipeKind.STORAGE);
			Net net = net(p, at(2, 0, 0));
			net.put(v(Items.OAK_PLANKS), 1000);
			net.put(v(Items.STICK), 5);
			net.put(v(Items.IRON_INGOT), 300);
			p.getInventory().setItem(9, new ItemStack(Items.DIAMOND, 12));
			LedgerMenu.open(p, p.level(), at(2, 0, 0), null, false);
			return 0;
		});
		context.waitForScreen(LedgerScreen.class);
		context.waitTicks(15);
		int planks = entry(context, Items.OAK_PLANKS), emeralds = entry(context, Items.EMERALD);
		check(count(context, planks) == 1000 && count(context, emeralds) == 20, "The page shows coffers and chests");
		// What the "+" of JEI and REI does.
		List<ItemStack> plank = List.of(new ItemStack(Items.BIRCH_PLANKS), new ItemStack(Items.OAK_PLANKS)), none = List.of();
		check(context.computeOnClient(mc -> Laying.lay((LedgerMenu) mc.player.containerMenu, mc.player.getInventory(), List.of(plank, plank, none, plank, plank, List.of(new ItemStack(Items.BEDROCK))), false, false)).equals(List.of(5)), "Bedrock is missing");
		check(context.computeOnClient(mc -> Laying.lay((LedgerMenu) mc.player.containerMenu, mc.player.getInventory(), List.of(plank, plank, none, plank, plank), false, true)).isEmpty(), "Nothing is missing");
		context.waitTicks(10);
		on(server, p -> {
			check(p.containerMenu.getSlot(0).getItem().is(Items.CRAFTING_TABLE), "The recipe lies in the grid: " + p.containerMenu.getSlot(0).getItem());
			return 0;
		});
		act(context, StoragePayloads.Ask.CLEAR, 0, 0);
		check(count(context, planks) == 1000, "And everything goes back");
		act(context, StoragePayloads.Ask.STACK, planks, 1);
		on(server, p -> {
			check(p.containerMenu.getCarried().is(Items.OAK_PLANKS) && p.containerMenu.getCarried().getCount() == 64, "A stack in the hand");
			return 0;
		});
		check(count(context, planks) == 936, "And 64 less on the page");
		act(context, StoragePayloads.Ask.PUT, 0, 0);
		act(context, StoragePayloads.Ask.QUICK, emeralds, 20);
		on(server, p -> {
			check(p.getInventory().countItem(Items.EMERALD) == 20 && count(p, at(3, 0, 1), Items.EMERALD) == 0, "Out of the chest into the inventory");
			// Shift-click puts away.
			p.containerMenu.clicked(10, 0, ContainerInput.QUICK_MOVE, p);
			check(p.getInventory().countItem(Items.DIAMOND) == 0 && net(p, at(2, 0, 0)).count(v(Items.DIAMOND)) == 12, "Put away");
			// Someone else changes the chest meanwhile.
			((Container) p.level().getBlockEntity(at(3, 0, 1))).setItem(4, new ItemStack(Items.EMERALD, 7));
			return 0;
		});
		context.waitTicks(20);
		check(count(context, emeralds) == 7, "The page follows the chest: " + count(context, emeralds));
		// Crafting: the grid fills itself up.
		ItemVariant w = v(Items.OAK_PLANKS), no = ItemVariant.blank();
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new StoragePayloads.Lay(mc.player.containerMenu.containerId, List.of(w, no, no, w, no, no, no, no, no), false)));
		context.waitTicks(5);
		on(server, p -> {
			check(p.containerMenu.getSlot(0).getItem().is(Items.STICK), "Two planks make sticks");
			p.containerMenu.clicked(0, 0, ContainerInput.PICKUP, p);
			check(p.containerMenu.getCarried().getCount() == 4 && p.containerMenu.getSlot(1).getItem().getCount() == 1 && p.containerMenu.getSlot(0).getItem().is(Items.STICK), "Crafted, and laid out again");
			p.containerMenu.clicked(0, 0, ContainerInput.QUICK_MOVE, p);
			check(p.getInventory().countItem(Items.STICK) == 64, "A whole stack: " + p.getInventory().countItem(Items.STICK));
			return 0;
		});
		context.waitTicks(5);
		context.takeScreenshot("storage_ledger");
		on(server, p -> {
			long planksLeft = net(p, at(2, 0, 0)).count(w);
			check(planksLeft == 1000 - 2 - 34 , "Planks used: " + planksLeft);
			p.closeContainer();
			check(net(p, at(2, 0, 0)).count(w) == planksLeft + 2, "What lay in the grid goes back");
			// A hopper into the ledger stores things.
			set(p, at(2, 1, 0), Blocks.HOPPER);
			((Container) p.level().getBlockEntity(at(2, 1, 0))).setItem(0, new ItemStack(Items.WHEAT, 16));
			return 0;
		});
		until(context, server, 200, "A hopper puts things into a ledger", p -> net(p, at(2, 0, 0)).count(v(Items.WHEAT)) == 16);
	}

	private static int entry(ClientGameTestContext context, Item item) {
		return context.computeOnClient(mc -> ((LedgerMenu) mc.player.containerMenu).entries.values().stream().filter(e -> e.stack.is(item)).mapToInt(e -> e.id).findFirst().orElse(-1));
	}

	private static long count(ClientGameTestContext context, int id) {
		return context.computeOnClient(mc -> ((LedgerMenu) mc.player.containerMenu).entries.get(id).count);
	}

	private static void act(ClientGameTestContext context, StoragePayloads.Ask ask, int id, long n) {
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new StoragePayloads.Do(mc.player.containerMenu.containerId, ask, id, n)));
		context.waitTicks(6);
	}

	// --- Orders ---

	static ItemStack scroll(ServerPlayer p, boolean smelt, Item... grid) {
		List<ItemStack> in = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			in.add(i < grid.length && grid[i] != null ? new ItemStack(grid[i]) : ItemStack.EMPTY);
		}
		Pattern pattern = Pattern.read(p.level(), in, smelt);
		check(pattern != null, "A recipe");
		ItemStack scroll = new ItemStack(Vaults.SCROLL);
		scroll.set(Vaults.PATTERN, pattern);
		return scroll;
	}

	private static void craft(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			vault(p, at(0, 0, 0), CofferTier.ROYAL);
			row(p, PipeKind.RUNE, 1, 6, 0, 0);
			set(p, at(1, 0, 1), Vaults.LEDGER);
			set(p, at(3, 0, 1), Blocks.CRAFTING_TABLE);
			PipeEntity table = pipe(p, at(3, 0, 0), PipeKind.CRAFT);
			set(p, at(5, 0, 1), Blocks.FURNACE);
			PipeEntity oven = pipe(p, at(5, 0, 0), PipeKind.CRAFT);
			Item w = Items.OAK_PLANKS, s = Items.STICK, i = Items.IRON_INGOT;
			table.craft.scrolls.setItem(0, scroll(p, false, Items.OAK_LOG));
			table.craft.scrolls.setItem(1, scroll(p, false, w, null, null, w));
			table.craft.scrolls.setItem(2, scroll(p, false, i, i, i, null, s, null, null, s));
			oven.craft.scrolls.setItem(0, scroll(p, true, Items.RAW_IRON));
			// Keeps four pickaxes in a chest.
			chest(p, at(6, 0, 1));
			PipeEntity stock = pipe(p, at(6, 0, 0), PipeKind.STOCK);
			stock.wants(List.of(new PipeEntity.Want(v(Items.TORCH), 10)));
			Net net = net(p, at(1, 0, 1));
			check(net.skills.size() == 4, "It can make four things: " + net.skills.keySet());
			net.put(v(Items.OAK_LOG), 20);
			net.put(v(Items.RAW_IRON), 20);
			net.put(v(Items.COAL), 20);
			net.put(v(Items.TORCH), 64);
			Crafts.Plan plan = Crafts.plan(net, v(Items.IRON_PICKAXE), 5);
			check(plan.works(), "Everything for five pickaxes is there: " + plan.lacks());
			check(!Crafts.plan(net, v(Items.IRON_PICKAXE), 50).works(), "But not for fifty");
			check(Crafts.order(net, v(Items.IRON_PICKAXE), 5, false) != null, "Ordered");
			return 0;
		});
		until(context, server, 100 + 15 * 200 + 1500, "Five pickaxes out of logs and raw iron", p -> net(p, at(1, 0, 1)).count(v(Items.IRON_PICKAXE)) == 5);
		on(server, p -> {
			Net net = net(p, at(1, 0, 1));
			check(net.count(v(Items.RAW_IRON)) == 5 && Crafts.jobs(net).isEmpty(), "15 raw iron used, and the order is done: " + net.count(v(Items.RAW_IRON)) + " " + Crafts.jobs(net).size());
			log("Logs left: " + net.count(v(Items.OAK_LOG)) + ", planks " + net.count(v(Items.OAK_PLANKS)) + ", sticks " + net.count(v(Items.STICK)) + ", coal " + net.count(v(Items.COAL)));
			check(count(p, at(6, 0, 1), Items.TORCH) == 10, "Ten torches in stock: " + count(p, at(6, 0, 1), Items.TORCH));
			// Stock that is missing gets made.
			PipeEntity stock = (PipeEntity) p.level().getBlockEntity(at(6, 0, 0));
			stock.wants(List.of(new PipeEntity.Want(v(Items.TORCH), 10), new PipeEntity.Want(v(Items.STICK), 12)));
			stock.makes(true);
			return 0;
		});
		until(context, server, 1500, "Missing stock is made", p -> count(p, at(6, 0, 1), Items.STICK) >= 12);
		on(server, p -> {
			Net net = net(p, at(1, 0, 1));
			long logs = net.count(v(Items.OAK_LOG));
			Crafts.Job job = Crafts.order(net, v(Items.OAK_PLANKS), 40, false);
			check(job != null && Crafts.cancel(net, job.id) && net.count(v(Items.OAK_LOG)) == logs, "Called off, everything is back: " + net.count(v(Items.OAK_LOG)) + " of " + logs);
			return 0;
		});
	}

	// --- Fluids ---

	private static void fluids(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			set(p, at(0, 0, 0), Vaults.CASK);
			CaskEntity cask = (CaskEntity) p.level().getBlockEntity(at(0, 0, 0));
			cask.tank.variant = FluidVariant.of(Fluids.WATER);
			cask.tank.amount = 8 * FluidConstants.BUCKET;
			cask.setChanged();
			pipe(p, at(1, 0, 0), PipeKind.FLUID_PULL);
			row(p, PipeKind.FLUID, 2, 4, 0, 0);
			set(p, at(5, 0, 0), Vaults.CASK);
			// Lava into a cauldron, and out of a spout.
			set(p, at(0, 0, 3), Vaults.CASK);
			CaskEntity hot = (CaskEntity) p.level().getBlockEntity(at(0, 0, 3));
			hot.tank.variant = FluidVariant.of(Fluids.LAVA);
			hot.tank.amount = 2 * FluidConstants.BUCKET;
			pipe(p, at(1, 0, 3), PipeKind.FLUID_PULL);
			pipe(p, at(2, 0, 3), PipeKind.FLUID);
			set(p, at(3, 0, 3), Blocks.CAULDRON);
			return 0;
		});
		context.waitTicks(30);
		server.runCommand("tp @p 2.5 %d -3 0 35".formatted(Y + 3));
		context.waitTicks(20);
		context.takeScreenshot("storage_fluids");
		until(context, server, 1500, "All the water flows over", p -> ((CaskEntity) p.level().getBlockEntity(at(5, 0, 0))).tank.amount == 8 * FluidConstants.BUCKET);
		until(context, server, 800, "Lava fills a cauldron", p -> p.level().getBlockState(at(3, 0, 3)).is(Blocks.LAVA_CAULDRON));
		on(server, p -> {
			// A cask keeps it when it is taken along.
			p.level().destroyBlock(at(5, 0, 0), true, p);
			ItemStack drop = p.level().getEntitiesOfClass(ItemEntity.class, new AABB(at(5, 0, 0)).inflate(3)).getFirst().getItem();
			check(drop.get(Vaults.FILL) != null && drop.get(Vaults.FILL).amount() == 8 * FluidConstants.BUCKET, "A cask keeps its water: " + drop.getComponentsPatch());
			return 0;
		});
	}

	// --- Rune gates ---

	private static void gates(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("execute in minecraft:the_nether run forceload add 0 0");
		context.waitTicks(40);
		on(server, p -> {
			vault(p, at(0, 0, 0), CofferTier.ROYAL);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			set(p, at(2, 0, 0), Vaults.GREAT_GATE);
			ServerLevel nether = p.level().getServer().getLevel(Level.NETHER);
			for (BlockPos b : BlockPos.betweenClosed(0, 90, 0, 6, 94, 6)) {
				nether.setBlock(b, (b.getY() == 90 ? Blocks.NETHERRACK : Blocks.AIR).defaultBlockState(), 2);
			}
			BlockPos far = new BlockPos(1, 91, 1);
			nether.setBlock(far, Vaults.GREAT_GATE.defaultBlockState(), 3);
			((RuneGateEntity) nether.getBlockEntity(far)).placedBy(p, true);
			// The gate book writes down where the player is, so say where it really stands.
			BlockPos chest = far.east(2);
			nether.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
			((Container) nether.getBlockEntity(chest)).setItem(0, new ItemStack(Items.QUARTZ, 48));
			PipeBlock offer = Vaults.PIPES.get(PipeKind.OFFER);
			nether.setBlock(far.east(), offer.shaped(offer.defaultBlockState(), nether, far.east()), 3);
			((PipeEntity) nether.getBlockEntity(far.east())).belongsTo(p);
			GateBook book = GateBook.of(p.level().getServer());
			check(book.tie(GlobalPos.of(Level.OVERWORLD, at(2, 0, 0)), GlobalPos.of(Level.NETHER, far)), "Two great gates lead to another world");
			Net net = net(p, at(1, 0, 0));
			check(net.count(v(Items.QUARTZ)) == 48, "What lies in the Nether is in the ledger: " + net.count(v(Items.QUARTZ)));
			check(net.take(v(Items.QUARTZ), 8) == 8, "And can be taken here");
			// And sent through the gate with pipes.
			chest(p, at(4, 0, 0));
			pipe(p, at(3, 0, 0), PipeKind.REQUEST);
			long sent = net(p, at(1, 0, 0)).send(v(Items.QUARTZ), 20, GlobalPos.of(Level.OVERWORLD, at(3, 0, 0)));
			check(sent == 20, "On its way: " + sent);
			return 0;
		});
		until(context, server, 400, "Things come through the gate", p -> count(p, at(4, 0, 0), Items.QUARTZ) == 20);
		on(server, p -> {
			((RuneGateEntity) p.level().getBlockEntity(at(2, 0, 0))).show(p);
			return 0;
		});
		context.waitTicks(10);
		context.takeScreenshot("storage_gate");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
	}

	// --- Backpack ---

	private static void pack(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			vault(p, at(0, 0, 0), CofferTier.ROYAL);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			LedgerMenu.open(p, p.level(), at(1, 0, 0), null, false);
			p.closeContainer();
			ItemStack pack = new ItemStack(Backpacks.ITEMS.get(PackTier.ROYAL));
			Backpacks.insert(pack, new ItemStack(Items.COBBLESTONE, 64));
			Backpacks.insert(pack, new ItemStack(Items.APPLE, 3));
			Backpacks.wear(p, pack);
			p.teleportTo(20.5, Y, 0.5);
			return 0;
		});
		context.waitTicks(5);
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(PackPayloads.Do.of(PackPayloads.Ask.OPEN)));
		context.waitTicks(10);
		context.takeScreenshot("storage_backpack");
		packs(context, PackPayloads.Ask.UNLOAD);
		on(server, p -> {
			Net net = net(p, at(1, 0, 0));
			check(net.count(v(Items.COBBLESTONE)) == 64 && net.count(v(Items.APPLE)) == 3 && inside(p, Items.APPLE) == 0, "The backpack is empty, the vault has it");
			net.put(v(Items.APPLE), 100);
			p.containerMenu.getSlot(0).set(new ItemStack(Items.APPLE, 2));
			return 0;
		});
		packs(context, PackPayloads.Ask.REFILL);
		on(server, p -> {
			check(inside(p, Items.APPLE) == 64 && net(p, at(1, 0, 0)).count(v(Items.APPLE)) == 41, "Filled up: " + inside(p, Items.APPLE));
			return 0;
		});
		packs(context, PackPayloads.Ask.LEDGER);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof LedgerScreen), "The ledger opens from the backpack");
		on(server, p -> {
			p.closeContainer();
			p.teleportTo(3000.5, Y, 0.5);
			return 0;
		});
		context.waitTicks(20);
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(PackPayloads.Do.of(PackPayloads.Ask.OPEN)));
		context.waitTicks(10);
		packs(context, PackPayloads.Ask.LEDGER);
		check(!context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof LedgerScreen), "But not from so far away");
		on(server, p -> {
			p.closeContainer();
			Backpacks.wear(p, new ItemStack(Backpacks.ITEMS.get(PackTier.ELDER)));
			p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack(), "forceload remove all");
			return 0;
		});
		context.waitTicks(100);
		log("Asleep: " + on(server, p -> !p.level().isLoaded(at(1, 0, 0))));
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(PackPayloads.Do.of(PackPayloads.Ask.OPEN)));
		context.waitTicks(10);
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(PackPayloads.Do.of(PackPayloads.Ask.LEDGER)));
		context.waitForScreen(LedgerScreen.class);
		context.waitTicks(60);
		check(count(context, entry(context, Items.COBBLESTONE)) == 64, "The elder backpack reaches it from everywhere");
		on(server, p -> {
			p.closeContainer();
			Backpacks.wear(p, ItemStack.EMPTY);
			return 0;
		});
		server.runCommand("forceload add -32 -32 32 32");
	}

	private static int inside(ServerPlayer p, Item item) {
		return Backpacks.worn(p).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static void packs(ClientGameTestContext context, PackPayloads.Ask ask) {
		context.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(PackPayloads.Do.of(ask)));
		context.waitTicks(15);
	}

	// --- More than one player ---

	private static void players(ClientGameTestContext context, TestServerContext server) {
		Bot[] guest = new Bot[1];
		on(server, p -> {
			vault(p, at(0, 0, 0), CofferTier.ROYAL);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			net(p, at(1, 0, 0)).put(v(Items.DIAMOND), 10);
			guest[0] = Bot.join(p.level().getServer(), "Guest");
			ServerPlayer g = guest[0].player();
			g.teleportTo(p.level(), 1.5, Y, -2.5, java.util.Set.of(), 0, 0, true);
			check(!Vaults.may(g, p.getUUID()), "A stranger has no key");
			check(!g.gameMode.destroyBlock(at(0, 0, 0)) && p.level().getBlockState(at(0, 0, 0)).is(Vaults.VAULT), "And can't take the vault down");
			// Their own pipe finds nothing of it.
			pipe(g, at(2, 0, 0), PipeKind.RUNE);
			Net theirs = Nets.at(p.level(), at(2, 0, 0), g.getUUID());
			check(theirs == null || theirs.count(v(Items.DIAMOND)) == 0, "Nor reach it with their own pipes");
			p.level().removeBlock(at(2, 0, 0), false);
			LedgerMenu.open(p, p.level(), at(1, 0, 0), null, false);
			return 0;
		});
		context.waitForScreen(LedgerScreen.class);
		context.waitTicks(20);
		context.runOnClient(mc -> {
			StoragePayloads.State state = ((LedgerMenu) mc.player.containerMenu).state;
			StoragePayloads.Friend f = state.friends().getFirst();
			net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new StoragePayloads.About(mc.player.containerMenu.containerId, f.id(), false, true));
		});
		context.waitTicks(20);
		int diamonds = entry(context, Items.DIAMOND);
		on(server, p -> {
			ServerPlayer g = guest[0].player();
			check(Vaults.may(g, p.getUUID()), "Now they have a key");
			// Both at the same page, both want all of it.
			LedgerMenu.open(g, p.level(), at(1, 0, 0), null, false);
			LedgerMenu mine = (LedgerMenu) p.containerMenu, theirs = (LedgerMenu) g.containerMenu;
			for (int i = 0; i < 5; i++) {
				theirs.broadcastChanges();
			}
			mine.act(new StoragePayloads.Do(mine.containerId, StoragePayloads.Ask.STACK, diamonds, 1));
			theirs.act(new StoragePayloads.Do(theirs.containerId, StoragePayloads.Ask.STACK, 0, 1));
			check(mine.getCarried().getCount() == 10 && theirs.getCarried().isEmpty(), "Nothing is there twice");
			mine.act(new StoragePayloads.Do(mine.containerId, StoragePayloads.Ask.PUT_ONE, 0, 0));
			theirs.act(new StoragePayloads.Do(theirs.containerId, StoragePayloads.Ask.STACK, 0, 1));
			check(mine.getCarried().getCount() == 9 && theirs.getCarried().getCount() == 1, "One for them");
			Keys.of(p.level().getServer()).set(p.getUUID(), g.getUUID(), null);
			check(!theirs.stillValid(g), "Without the key the page closes");
			g.closeContainer();
			guest[0].leave();
			p.closeContainer();
			return 0;
		});
	}

	// --- Speed ---

	private static void speed(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(100);
		double before = tick(context, server, 100);
		on(server, p -> {
			// 30 lines that never stop: out of a chest, along 12 pipes, into another and back again.
			for (int z = -26; z <= 26; z += 2) {
				if (Math.abs(z) < 2) {
					continue;
				}
				Container a = chest(p, at(-8, 0, z));
				for (int i = 0; i < 27; i++) {
					a.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
				}
				pipe(p, at(-7, 0, z), PipeKind.DRAGON);
				row(p, PipeKind.WOODEN, -6, 4, 0, z);
				chest(p, at(5, 0, z));
				pipe(p, at(5, 1, z), PipeKind.DRAGON);
				row(p, PipeKind.WOODEN, -7, 4, 1, z);
				pipe(p, at(-8, 1, z), PipeKind.WOODEN);
			}
			return 0;
		});
		context.waitTicks(200);
		double pipes = tick(context, server, 200);
		int moving = on(server, p -> {
			int n = 0;
			for (BlockPos b : BlockPos.betweenClosed(-8, Y, -26, 5, Y + 1, 26)) {
				n += p.level().getBlockEntity(b) instanceof PipeEntity e ? e.parcels().size() : 0;
			}
			return n;
		});
		on(server, p -> {
			// A storage with thousands of different things and a page that shows all of them.
			vault(p, at(0, 0, 0), CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER, CofferTier.ELDER);
			set(p, at(1, 0, 0), Vaults.LEDGER);
			Net net = net(p, at(1, 0, 0));
			int kinds = 0;
			for (Item item : BuiltInRegistries.ITEM) {
				kinds += item != Items.AIR && net.put(v(item), 5000) == 5000 ? 1 : 0;
			}
			for (int i = 0; i < 1500; i++) {
				ItemStack stack = new ItemStack(Items.DIAMOND_PICKAXE);
				stack.set(DataComponents.DAMAGE, i);
				kinds += net.put(ItemVariant.of(stack), 1);
			}
			log("Different things: " + kinds);
			long start = System.nanoTime();
			for (int i = 0; i < 1000; i++) {
				net.put(v(Items.DIRT), 64);
				net.take(v(Items.DIRT), 64);
			}
			log("In and out 1000 times: %.2f ms".formatted((System.nanoTime() - start) / 1e6));
			LedgerMenu.open(p, p.level(), at(1, 0, 0), null, false);
			return 0;
		});
		context.waitForScreen(LedgerScreen.class);
		context.waitTicks(60);
		double page = tick(context, server, 200);
		log("On the page: " + context.computeOnClient(mc -> ((LedgerMenu) mc.player.containerMenu).entries.size()));
		context.takeScreenshot("storage_speed");
		log("A tick takes %.2f ms without, %.2f ms with %d things moving through 650 pipes, %.2f ms with a full ledger open".formatted(before, pipes, moving, page));
		check(moving > 200, "Many things move: " + moving);
		check(pipes - before < 8 && page - before < 10, "It must stay smooth");
		on(server, p -> {
			p.closeContainer();
			return 0;
		});
	}

	/** How long a tick of the server takes, in milliseconds. */
	private static double tick(ClientGameTestContext context, TestServerContext server, int n) {
		context.waitTicks(n);
		return on(server, p -> p.level().getServer().getAverageTickTimeNanos() / 1e6);
	}

	// --- Pictures ---

	static void shot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1280, 720));
	}

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode creative @p");
		on(server, p -> {
			VaultEntity vault = vault(p, at(0, 0, 0), CofferTier.values());
			vault.setItem(6, new ItemStack(Vaults.COFFERS.get(CofferTier.OAK)));
			vault.setItem(9, new ItemStack(Vaults.COFFERS.get(CofferTier.ROYAL)));
			set(p, at(2, 0, 0), Vaults.LEDGER);
			set(p, at(-2, 0, 0), Vaults.GATE);
			set(p, at(-4, 0, 0), Vaults.GREAT_GATE);
			set(p, at(4, 0, 0), Vaults.CASK);
			CaskEntity cask = (CaskEntity) p.level().getBlockEntity(at(4, 0, 0));
			cask.tank.variant = FluidVariant.of(Fluids.LAVA);
			cask.tank.amount = 11 * FluidConstants.BUCKET;
			Net net = net(p, at(0, 0, 0));
			if (net == null) {
				pipe(p, at(1, 0, 0), PipeKind.RUNE);
				net = net(p, at(2, 0, 0));
			}
			int i = 0;
			for (Item item : new Item[]{Items.COBBLESTONE, Items.OAK_LOG, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.EMERALD, Items.WHEAT, Items.BREAD, Items.ARROW, Items.BONE, Items.STRING, Items.COAL, Items.REDSTONE,
				Items.LAPIS_LAZULI, Items.QUARTZ, Items.ENDER_PEARL, Items.BLAZE_ROD, Items.LEATHER, Items.APPLE, Items.CARROT, Items.POTATO, Items.TORCH, Items.GLASS, Items.STONE, Items.DIRT, Items.SAND, Items.GRAVEL, Items.CLAY_BALL}) {
				net.put(v(item), 17 + 90L * i * i);
				i++;
			}
			int x = -11;
			for (PipeKind kind : PipeKind.values()) {
				pipe(p, at(x, 0, 6), kind);
				x++;
			}
			return 0;
		});
		view(server, 0.5, 0.2, -3.6, 0, 8);
		context.waitTicks(60);
		shot(context, "looks_blocks");
		view(server, 0.9, 0, -1.6, 0, 5);
		context.waitTicks(10);
		shot(context, "looks_vault");
		view(server, 2.5, 0.4, -1.3, 0, 32);
		context.waitTicks(10);
		shot(context, "looks_ledger");
		view(server, -6.5, 0.6, 3.2, 0, 26);
		context.waitTicks(10);
		shot(context, "looks_pipes_left");
		view(server, 4.5, 0.6, 3.2, 0, 26);
		context.waitTicks(10);
		shot(context, "looks_pipes_right");
	}

	static void view(TestServerContext server, double x, double y, double z, float yaw, float pitch) {
		on(server, p -> {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			return 0;
		});
		server.runCommand("tp @p %.2f %.2f %.2f %.1f %.1f".formatted(x, Y + y, z, yaw, pitch));
	}

	static void log(String s) {
		System.out.println("[StorageTest] " + s);
	}

	static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
