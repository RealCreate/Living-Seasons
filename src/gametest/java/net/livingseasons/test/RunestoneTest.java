package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.runes.TravelMapScreen;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.runes.Dress;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.RuneRock;
import net.livingseasons.runes.RunestoneBlock;
import net.livingseasons.runes.RunestoneBlockEntity;
import net.livingseasons.runes.RunePayloads;
import net.livingseasons.runes.Runestones;
import net.livingseasons.runes.StoneBook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Runestones: building and breaking them, waking, names, travel and its price, and how all of it looks. */
public class RunestoneTest implements FabricClientGameTest {
	/** Low above the flat world, because higher up it is colder. */
	private static final int Y = -45;
	private static final BlockPos HOME = new BlockPos(0, Y, 0);
	private static final BlockPos AWAY = new BlockPos(1500, Y, 0);
	private static final BlockPos SHRINE = new BlockPos(6, Y, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.getInput().resizeWindow(1280, 720);
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 3000",
				"weather clear", "season set summer 3", "gamerule show_advancement_messages false", "forceload add -48 -48 48 48", "forceload add 1472 -32 1528 32",
				"fill -40 " + (Y - 1) + " -40 40 " + (Y - 1) + " 40 grass_block", "fill 1476 " + (Y - 1) + " -24 1524 " + (Y - 1) + " 24 grass_block",
				"tp @p 0.5 " + Y + " 3.5 180 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(20);
			recipes(server);
			breaking(context, server);
			travel(context, sp);
			mounts(context, sp);
			gallery(context, sp);
		}
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			check(on(server, p -> stoneAt(p.level(), HOME)) != null, "The runestone is gone after opening the world again");
			check(on(server, p -> Runestones.woken(p).size()) == 3, "Woken stones must be remembered");
			check(on(server, p -> name(p, HOME)).equals("Home & Hearth"), "The name must be remembered");
			log("world opened again");
		}
	}

	private static void recipes(TestServerContext server) {
		int found = on(server, p -> {
			int n = 0;
			for (var row : Runestones.BLOCKS.values()) {
				for (RunestoneBlock block : row.values()) {
					var key = ResourceKey.create(Registries.RECIPE, BuiltInRegistries.BLOCK.getKey(block));
					n += p.level().getServer().getRecipeManager().byKey(key).isPresent() ? 1 : 0;
				}
			}
			return n;
		});
		check(found == RuneKind.values().length * RuneRock.values().length, "Only " + found + " recipes loaded");
	}

	/** Each kind drops itself exactly once, whichever of its blocks is broken, and leaves nothing standing. */
	private static void breaking(ClientGameTestContext context, TestServerContext server) {
		for (RuneKind kind : RuneKind.values()) {
			for (int part = 0; part < kind.height; part++) {
				int broken = part;
				BlockPos pos = new BlockPos(3, Y, 1);
				on(server, p -> {
					use(p, new ItemStack(Runestones.BLOCKS.get(kind).get(RuneRock.STONE)), pos.below(), Direction.UP);
					for (int i = 0; i < kind.height; i++) {
						check(p.level().getBlockState(pos.above(i)).getBlock() instanceof RunestoneBlock, kind + " has no part " + i);
					}
					check(stoneAt(p.level(), pos) != null, kind + " got no name");
					p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
					p.gameMode.destroyBlock(pos.above(broken));
					return 0;
				});
				context.waitTicks(3);
				int[] left = on(server, p -> {
					int items = 0;
					for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4))) {
						items += item.getItem().getCount();
						item.discard();
					}
					items += p.getInventory().clearOrCountMatchingItems(s -> s.is(Runestones.BLOCKS.get(kind).get(RuneRock.STONE).asItem()), false, -1, p.inventoryMenu.getCraftSlots());
					int blocks = 0;
					for (int i = 0; i < 3; i++) {
						blocks += p.level().getBlockState(pos.above(i)).isAir() ? 0 : 1;
					}
					return new int[]{items, blocks, Runestones.book(p.level().getServer()).all().size()};
				});
				check(left[0] == 1 && left[1] == 0 && left[2] == 0, kind + " broken at part " + part + ": " + left[0] + " drops, " + left[1] + " blocks left, " + left[2] + " still in the book");
			}
		}
		log("breaking: every kind drops once");
	}

	private static void travel(ClientGameTestContext context, TestSingleplayerContext sp) {
		TestServerContext server = sp.getServer();
		on(server, p -> {
			place(p, HOME, RuneKind.RUNESTONE, RuneRock.STONE);
			place(p, SHRINE, RuneKind.WAYSHRINE, RuneRock.MOSSY);
			place(p, AWAY, RuneKind.GREAT, RuneRock.DEEPSLATE);
			check(Runestones.woken(p).isEmpty(), "Placing must not wake");
			return 0;
		});
		context.waitTicks(10);
		context.takeScreenshot("runes_asleep");
		on(server, p -> use(p, ItemStack.EMPTY, HOME, Direction.SOUTH));
		context.waitTicks(9);
		context.takeScreenshot("runes_waking");
		context.waitTicks(60);
		check(on(server, p -> Runestones.woken(p).size()) == 1, "Touching must wake the stone");
		context.takeScreenshot("runes_awake");
		on(server, p -> {
			Set<UUID> all = new HashSet<>();
			Runestones.book(p.level().getServer()).all().forEach(s -> all.add(s.id()));
			p.setAttached(Runestones.WOKEN, all);
			return use(p, ItemStack.EMPTY, HOME, Direction.SOUTH);
		});
		waitForMap(context);
		context.waitTicks(20);

		// A name of your own.
		send(context, new RunePayloads.Rename(id(sp, HOME), "  Home & Hearth "));
		context.waitTicks(5);
		check(on(server, p -> name(p, HOME)).equals("Home & Hearth"), "Renaming failed: " + on(server, p -> name(p, HOME)));

		// A deed may give a little XP, too little for a level at 40.
		// Too poor, then rich enough. 1500 blocks at 600 a level are 3 levels.
		int price = on(server, p -> Runestones.cost(p, RuneKind.RUNESTONE, at(p, AWAY)));
		check(price == 3, "1500 blocks cost " + price);
		check(on(server, p -> Runestones.cost(p, RuneKind.WAYSHRINE, at(p, AWAY))) >= -1, "price");
		go(sp, context, HOME, AWAY);
		context.waitTicks(60);
		check(on(server, p -> p.getX()) < 100, "Travel without levels must not work");
		server.runCommand("xp set @p 40 levels");
		// Walking away stops it.
		go(sp, context, HOME, AWAY);
		context.waitTicks(10);
		server.runCommand("tp @p 0.5 " + Y + " 6.5 180 0");
		context.waitTicks(50);
		check(on(server, p -> p.getX()) < 100 && on(server, p -> p.experienceLevel) == 40, "Moving must stop the trip for free");
		server.runCommand("tp @p 0.5 " + Y + " 3.5 180 0");
		context.waitTicks(5);
		server.runCommand("summon cow 2 " + Y + " 4");
		on(server, p -> {
			p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, p.getBoundingBox().inflate(8)).forEach(c -> c.setLeashedTo(p, true));
			return 0;
		});
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
		go(sp, context, HOME, AWAY);
		context.waitTicks(30);
		context.takeScreenshot("runes_leaving");
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		context.waitTicks(25);
		TestCompat.waitForChunksRender(sp);
		context.takeScreenshot("runes_arriving");
		double[] there = on(server, p -> new double[]{p.getX(), p.getY(), p.getZ(), p.experienceLevel,
			p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, p.getBoundingBox().inflate(6)).size()});
		check(Math.abs(there[0] - AWAY.getX()) < 5 && there[1] == Y, "Did not arrive: " + there[0] + " " + there[1] + " " + there[2]);
		// Advancements on the way may give a level back.
		check(there[3] == 37 || there[3] == 38, "Must have paid 3 of 40 levels, has " + there[3]);
		check(there[4] == 1, "The cow on the lead must come along");
		log("travel: 1500 blocks for 3 levels, with a cow");

		// Walled in: no trip and no price.
		server.runCommand("xp set @p 40 levels");
		server.runCommand("fill -5 " + (Y - 3) + " -5 5 " + (Y + 4) + " 5 stone keep");
		go(sp, context, AWAY, HOME);
		context.waitTicks(60);
		check(on(server, p -> p.getX()) > 1000 && on(server, p -> p.experienceLevel) == 40, "A walled in stone must not take anyone");
		server.runCommand("fill -5 " + Y + " -5 5 " + (Y + 4) + " 5 air replace stone");
		// The tablet from anywhere, then it rests.
		on(server, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Runestones.TABLET));
			return 0;
		});
		server.runCommand("tp @p 1505 " + Y + " 5");
		context.waitTicks(5);
		go(sp, context, null, HOME);
		context.waitTicks(60);
		check(on(server, p -> p.getX()) < 10, "The tablet must work");
		check(on(server, p -> p.getCooldowns().isOnCooldown(p.getMainHandItem())), "The tablet must rest");
		on(server, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			return 0;
		});
		log("tablet works and rests");
	}

	/** Mounts come along, land where all of them fits, and nobody goes where they do not fit. */
	private static void mounts(ClientGameTestContext context, TestSingleplayerContext sp) {
		TestServerContext server = sp.getServer();
		server.runCommand("xp set @p 40 levels");
		server.runCommand("effect give @p resistance infinite 4 true");
		// Pillars around the stone leave room for a player, but not for anything wide.
		on(server, p -> {
			for (int x = -6; x <= 6; x += 2) {
				for (int z = -6; z <= 6; z += 2) {
					if (x != 0 || z != 0) {
						p.level().setBlockAndUpdate(AWAY.offset(x, 0, z), Blocks.OAK_LOG.defaultBlockState());
						p.level().setBlockAndUpdate(AWAY.offset(x, 1, z), Blocks.OAK_LOG.defaultBlockState());
					}
				}
			}
			return 0;
		});
		for (EntityType<? extends Mob> type : List.of(EntityTypes.HORSE, EntityTypes.HAPPY_GHAST, EntityTypes.RAVAGER)) {
			ride(context, sp, type, HOME, AWAY, true);
			context.takeScreenshot("runes_mount_" + BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
			dismiss(server);
		}
		// A roof over the whole place: the ghast finds room above it, the ravager has to stay.
		server.runCommand("fill 1476 " + (Y + 2) + " -24 1524 " + (Y + 6) + " 24 stone keep");
		ride(context, sp, EntityTypes.HAPPY_GHAST, HOME, AWAY, true);
		check(on(server, p -> p.getY()) > Y + 7, "The ghast must arrive in the air");
		dismiss(server);
		ride(context, sp, EntityTypes.RAVAGER, HOME, AWAY, false);
		dismiss(server);
		server.runCommand("effect clear @p");
		server.runCommand("clear @p");
		log("mounts land where they fit");
	}

	private static void ride(ClientGameTestContext context, TestSingleplayerContext sp, EntityType<? extends Mob> type, BlockPos from, BlockPos to, boolean fits) {
		TestServerContext server = sp.getServer();
		String name = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
		server.runCommand("tp @p 0.5 " + Y + " 5.5 180 0");
		server.runCommand("xp set @p 40 levels");
		context.waitTicks(5);
		on(server, p -> {
			Mob mount = type.create(p.level(), EntitySpawnReason.COMMAND);
			mount.setNoAi(true);
			mount.setPos(0.5, Y, 5.5);
			p.level().addFreshEntity(mount);
			check(p.startRiding(mount, true, false), "Cannot ride a " + name);
			return 0;
		});
		context.waitTicks(5);
		go(sp, context, from, to);
		context.waitTicks(80);
		TestCompat.waitForChunksRender(sp);
		on(server, p -> {
			check(p.getVehicle() != null && p.getVehicle().getType() == type, "Fell off the " + name);
			check(p.getX() > 1000 == fits, "The " + name + (fits ? " did not arrive" : " must not go where it does not fit") + ", x " + p.getX());
			// Exploration grows on the way, so later trips are cheaper.
			check(p.experienceLevel < 40 == fits, "The price of a trip on a " + name + " was " + (40 - p.experienceLevel));
			check(p.level().noCollision(p.getVehicle(), p.getVehicle().getBoundingBox()) && p.level().noCollision(p), "The " + name + " is stuck in a wall at " + p.getVehicle().position());
			log(name + " at " + p.getVehicle().position());
			return 0;
		});
	}

	private static void dismiss(TestServerContext server) {
		on(server, p -> {
			Entity mount = p.getVehicle();
			p.stopRiding();
			mount.discard();
			return 0;
		});
	}

	private static void go(TestSingleplayerContext sp, ClientGameTestContext context, BlockPos from, BlockPos to) {
		UUID start = from == null ? RunePayloads.TABLET : id(sp, from);
		send(context, new RunePayloads.Travel(start, id(sp, to)));
	}

	private static void send(ClientGameTestContext context, CustomPacketPayload payload) {
		context.runOnClient(mc -> ClientPlayNetworking.send(payload));
	}

	private static UUID id(TestSingleplayerContext sp, BlockPos pos) {
		return sp.getServer().computeOnServer(s -> stoneAt(s.overworld(), pos));
	}

	/** Every stone in every season, by day and by night. */
	private static void gallery(ClientGameTestContext context, TestSingleplayerContext sp) {
		TestServerContext server = sp.getServer();
		server.runCommand("gamemode spectator @p");
		SeasonsConfig.INSTANCE.seasonDial = false;
		server.runCommand("clear @p");
		on(server, p -> {
			ServerLevel level = p.level();
			int x = -22;
			for (RuneRock rock : RuneRock.values()) {
				// As if the world had them from the start, so that a creeper has had time to grow.
				raise(level, new BlockPos(x, Y, 20), RuneKind.GREAT, rock);
				raise(level, new BlockPos(x + 1, Y, 23), RuneKind.RUNESTONE, rock);
				raise(level, new BlockPos(x - 1, Y, 24), RuneKind.WAYSHRINE, rock);
				x += 4;
			}
			return 0;
		});
		context.waitTicks(30);
		check(on(server, p -> stoneAt(p.level(), new BlockPos(-22, Y, 20))) != null, "A stone that nobody placed must name itself");
		on(server, p -> {
			Set<UUID> all = new HashSet<>();
			Runestones.book(p.level().getServer()).all().forEach(s -> all.add(s.id()));
			p.setAttached(Runestones.WOKEN, all);
			return 0;
		});
		context.waitTicks(30);
		for (int i = 0; i < 4; i++) {
			look(context, sp, "runes_rocks_" + (i + 1), -18 + i * 12, Y + 1.6, 29.5, -18 + i * 12, Y + 1.3, 22);
		}
		String[] seasons = {"spring", "summer", "fall", "winter"};
		Dress[] dresses = {Dress.BLOOM, Dress.GREEN, Dress.LEAVES, Dress.SNOW};
		for (int i = 0; i < 4; i++) {
			server.runCommand("season set " + seasons[i] + " 5");
			server.runCommand("time set " + (i % 2 == 0 ? "3000" : "18000"));
			Dress dress = dresses[i];
			TestCompat.waitFor(context, server, s -> s.overworld().getBlockState(new BlockPos(-22, Y + 1, 20)).getValue(RunestoneBlock.DRESS) == dress, 1200);
			look(context, sp, "runes_" + seasons[i], -20.2, Y + 1.0, 27.2, -20.4, Y + 1.2, 22);
		}
		SeasonsConfig.INSTANCE.seasonDial = true;
		// In the hand and in the inventory.
		server.runCommand("time set 3000");
		server.runCommand("gamemode creative @p");
		on(server, p -> {
			int slot = 0;
			for (RuneKind kind : RuneKind.values()) {
				for (RuneRock rock : RuneRock.values()) {
					p.getInventory().setItem(slot++, new ItemStack(Runestones.BLOCKS.get(kind).get(rock)));
				}
			}
			p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Runestones.TABLET));
			return 0;
		});
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p 0.5 " + Y + " 10.5 180 0");
		context.waitTicks(10);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		context.waitTicks(5);
		TestCompat.clearToasts(context);
		context.waitTicks(1);
		context.takeScreenshot("runes_items");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		server.runCommand("clear @p");
		on(server, p -> {
			Set<UUID> three = new HashSet<>();
			for (BlockPos pos : new BlockPos[]{HOME, SHRINE, AWAY}) {
				three.add(stoneAt(p.level(), pos));
			}
			p.setAttached(Runestones.WOKEN, three);
			return 0;
		});
	}

	static void waitForMap(ClientGameTestContext context) {
		context.waitFor(mc -> ClientCompat.screen(mc) instanceof TravelMapScreen, 100);
	}

	private static void look(ClientGameTestContext context, TestSingleplayerContext sp, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y + 1.62 - atY, Math.hypot(atX - x, atZ - z)));
		sp.getServer().runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.2f %.2f", x, y, z, yaw, pitch));
		context.waitTicks(25);
		TestCompat.waitForChunksRender(sp);
		context.takeScreenshot(name);
	}

	// --- Stones ---

	public static void place(ServerPlayer p, BlockPos pos, RuneKind kind, RuneRock rock) {
		RunestoneBlock block = Runestones.BLOCKS.get(kind).get(rock);
		p.level().setBlockAndUpdate(pos, block.defaultBlockState());
		block.setPlacedBy(p.level(), pos, block.defaultBlockState(), p, new ItemStack(block));
	}

	private static void raise(ServerLevel level, BlockPos pos, RuneKind kind, RuneRock rock) {
		RunestoneBlock block = Runestones.BLOCKS.get(kind).get(rock);
		level.setBlockAndUpdate(pos, block.defaultBlockState());
		block.setPlacedBy(level, pos, block.defaultBlockState(), null, new ItemStack(block));
	}

	static UUID stoneAt(ServerLevel level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof RunestoneBlockEntity stone ? stone.stone() : null;
	}

	private static StoneBook.Stone at(ServerPlayer p, BlockPos pos) {
		return Runestones.book(p.level().getServer()).get(stoneAt(p.level(), pos));
	}

	private static String name(ServerPlayer p, BlockPos pos) {
		return at(p, pos).name();
	}

	static int use(ServerPlayer p, ItemStack stack, BlockPos pos, Direction side) {
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		p.gameMode.useItemOn(p, p.level(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).relative(side, 0.5), side, pos, false));
		return 0;
	}

	static <T> T on(TestServerContext server, Function<ServerPlayer, T> action) {
		return server.computeOnServer(s -> action.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	static void log(String s) {
		System.out.println("[LivingSeasonsTest] " + s);
	}
}
