package net.livingseasons.people;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.festive.Festive;
import net.livingseasons.festive.LightString;
import net.livingseasons.festive.Wreath;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Function;

/** Wreaths and Christmas lights. LS_PART=acts hangs them, LS_PART=village lets a home village do it, and takes the pictures. */
public class FestiveTest implements FabricClientGameTest {
	private static final int Y = 200;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String part = System.getenv("LS_PART");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 6000", "weather clear", "season set winter", "difficulty normal"}) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			context.getInput().resizeWindow(1280, 720);
			if (!"village".equals(part)) {
				acts(context, server);
			}
			if (!"acts".equals(part)) {
				village(context, server);
			}
		}
		log("All done");
	}

	private void acts(ClientGameTestContext context, TestServerContext server) {
		for (String c : new String[]{"tp @p 0.5 200 0.5 0 0", "fill -12 199 -12 12 199 12 smooth_stone", "fill -5 200 5 5 204 5 spruce_planks", "setblock 0 200 5 oak_door[half=lower,facing=south,hinge=left]",
			"setblock 0 201 5 oak_door[half=upper,facing=south,hinge=left]", "gamemode survival @p", "clear @p", "give @p livingseasons:wreath 4"}) {
			server.runCommand(c);
		}
		context.waitTicks(60);
		// A plain click opens the door, a sneaking one hangs the wreath.
		server.runCommand("tp @p 0.5 200 3 0 10");
		context.waitTicks(5);
		context.getInput().holdKey(InputConstants.KEY_LSHIFT);
		context.waitTicks(4);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(6);
		context.getInput().releaseKey(InputConstants.KEY_LSHIFT);
		context.waitTicks(4);
		on(server, p -> {
			Wreath w = wreaths(p).getFirst();
			check(w.getPos().equals(new BlockPos(0, Y + 1, 5)) && w.facing() == Direction.NORTH, "The wreath hangs outside on the upper half, not " + w.getPos() + " " + w.facing());
			check(p.getMainHandItem().getCount() == 3, "It takes one wreath");
			return 0;
		});
		check(context.computeOnClient(mc -> mc.level.getEntitiesOfClass(Wreath.class, mc.player.getBoundingBox().inflate(8)).size()) == 1, "The player sees it");
		context.takeScreenshot("festive_door_shut");
		// The click goes through the wreath to the door, and the wreath goes along.
		server.runCommand("tp @p 0.5 200 3 0 2");
		context.waitTicks(5);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
		context.waitTicks(6);
		on(server, p -> {
			check(p.level().getBlockState(new BlockPos(0, Y, 5)).getValue(DoorBlock.OPEN), "The door opens through its wreath");
			Wreath w = wreaths(p).getFirst();
			check(w.facing().getAxis() == Direction.Axis.X, "The wreath turned with the door: " + w.facing());
			log("open door: facing " + w.facing() + " box " + w.getBoundingBox());
			return 0;
		});
		AABB there = on(server, p -> wreaths(p).getFirst().getBoundingBox());
		check(context.computeOnClient(mc -> mc.level.getEntitiesOfClass(Wreath.class, mc.player.getBoundingBox().inflate(8)).getFirst().getBoundingBox()).equals(there), "Client and server agree on its place");
		context.takeScreenshot("festive_door_open");
		// An iron door stays shut. A second wreath on the same side does not fit. Hitting takes it down.
		int left = on(server, p -> {
			use(p, Festive.WREATH_ITEM, new BlockPos(2, Y + 1, 5), Direction.NORTH);
			use(p, Festive.WREATH_ITEM, new BlockPos(2, Y + 1, 5), Direction.NORTH);
			check(wreaths(p).size() == 2, "One wreath for each side of a block");
			use(p, Festive.WREATH_ITEM, new BlockPos(2, Y - 1, 3), Direction.UP);
			check(wreaths(p).size() == 2, "None on the ground");
			Wreath wall = wreaths(p).stream().filter(w -> w.getPos().getX() == 2).findFirst().orElseThrow();
			wall.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			return drops(p, Festive.WREATH_ITEM);
		});
		check(left == 1, "A wreath that is hit drops, got " + left);
		server.runCommand("setblock 0 200 5 air");
		context.waitTicks(12);
		on(server, p -> {
			check(wreaths(p).isEmpty() && drops(p, Festive.WREATH_ITEM) == 2, "A wreath drops when its door is gone");
			return 0;
		});

		// Lights: two clicks, not too far, not on doors. Two more players hang theirs at the same time.
		server.runCommand("kill @e[type=item]");
		server.runCommand("fill 11 200 -12 11 206 -12 oak_log");
		on(server, p -> {
			Bot anna = Bot.join(p.level().getServer(), "Anna"), ben = Bot.join(p.level().getServer(), "Ben");
			anna.player().teleportTo(3, Y, 0);
			ben.player().teleportTo(-3, Y, 0);
			use(p, Festive.WARM_ITEM, new BlockPos(-5, Y + 4, 5), Direction.NORTH);
			use(anna.player(), Festive.COLORED_ITEM, new BlockPos(-5, Y + 3, 5), Direction.NORTH);
			use(ben.player(), Festive.WARM_ITEM, new BlockPos(-5, Y + 2, 5), Direction.NORTH);
			check(lights(p).isEmpty(), "One click is not enough");
			use(p, Festive.WARM_ITEM, new BlockPos(5, Y + 4, 5), Direction.NORTH);
			use(anna.player(), Festive.COLORED_ITEM, new BlockPos(5, Y + 3, 5), Direction.NORTH);
			check(lights(p).size() == 4, "Two strings have four ends, not " + lights(p).size());
			// Someone else takes the string of the first player down.
			LightString end = lights(p).stream().filter(l -> !l.isColored() && !l.isFirst()).findFirst().orElseThrow();
			end.hurtServer(p.level(), p.damageSources().playerAttack(ben.player()), 1);
			check(lights(p).size() == 2 && drops(p, Festive.WARM_ITEM) == 1, "Both ends go and one string drops");
			ben.player().teleportTo(0, Y, -9);
			use(ben.player(), Festive.WARM_ITEM, new BlockPos(5, Y + 2, 5), Direction.NORTH);
			use(p, Festive.WARM_ITEM, new BlockPos(11, Y + 5, -12), Direction.SOUTH);
			use(p, Festive.WARM_ITEM, new BlockPos(-11, Y - 1, 12), Direction.UP);
			check(lights(p).size() == 4, "A string of more than 24 blocks does not reach");
			anna.leave();
			ben.leave();
			return 0;
		});
		server.runCommand("tp @p 0.5 200 -1 0 -10");
		context.waitTicks(20);
		context.takeScreenshot("festive_lights_day");
		// Out of the world and back.
		server.runCommand("tp @p 1500 250 0");
		server.runCommand("gamemode spectator @p");
		context.waitTicks(300);
		check(on(server, p -> !p.level().isLoaded(new BlockPos(0, Y, 5))), "The land must be gone for this test");
		server.runCommand("tp @p 0.5 200 -1 0 -10");
		context.waitTicks(200);
		on(server, p -> {
			check(lights(p).size() == 4 && lights(p).stream().filter(LightString::isColored).count() == 2, "Lights are still there after a while away: " + lights(p).size());
			return 0;
		});
		server.runCommand("fill -5 200 5 -5 204 5 air");
		context.waitTicks(15);
		on(server, p -> {
			check(lights(p).isEmpty(), "Lights fall when one of their blocks is gone");
			return 0;
		});
		server.runCommand("kill @e[type=item]");
		log("acts: all passed");
	}

	private void village(ClientGameTestContext context, TestServerContext server) {
		BlockPos at = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 50, false));
		server.runCommand("gamemode spectator @p");
		server.runCommand("time set 2000");
		server.runCommand("tp @p " + at.getX() + " 140 " + at.getZ());
		context.waitTicks(200);
		Town town = on(server, p -> {
			int y = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
			Town found = Towns.at(p.level(), new BlockPos(at.getX(), y, at.getZ()));
			p.teleportTo(at.getX(), y + 25, at.getZ());
			check(HomeVillages.moveIn(p, found), "Moved in");
			return found;
		});
		int before = on(server, p -> usual(p, town));
		int count = 0, waited = 0;
		for (; waited < 3600 && count < 4; waited += 200) {
			context.waitTicks(200);
			count = on(server, p -> near(p, town).size());
		}
		log("Villagers hung " + count + " wreaths in " + waited + " ticks");
		check(count >= 3, "Villagers must hang wreaths");
		on(server, p -> {
			check(near(p, town).stream().allMatch(Wreath::isTheirs), "They are theirs");
			for (Wreath w : near(p, town)) {
				check(p.level().getBlockState(w.getPos()).getBlock() instanceof DoorBlock && Towns.inHouse(p.level(), w.getPos()), "Only on doors of houses");
				log("  wreath at " + w.getPos().toShortString() + " facing " + w.facing() + ", door " + p.level().getBlockState(w.getPos()));
			}
			// What the player takes down stays down and gives nothing.
			Wreath w = near(p, town).getFirst();
			BlockPos door = w.getPos();
			w.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
			check(p.level().getEntitiesOfClass(ItemEntity.class, new AABB(door).inflate(3), e -> e.getItem().is(Festive.WREATH_ITEM) || e.getItem().is(Festive.BOW_WREATH_ITEM)).isEmpty(), "Their wreaths give nothing");
			Villager v = HomeVillages.people(p.level().getServer(), town.id()).stream().filter(o -> !o.isBaby()).findFirst().orElseThrow();
			v.teleportTo(door.getX() + 0.5, door.getY() - 1, door.getZ() + 0.5);
			v.setNoAi(true);
			gone = door;
			return 0;
		});
		context.waitTicks(420);
		on(server, p -> {
			check(near(p, town).stream().noneMatch(w -> w.getPos().equals(gone)), "A door the player cleared stays bare");
			HomeVillages.people(p.level().getServer(), town.id()).forEach(v -> v.setNoAi(false));
			return 0;
		});
		int after = on(server, p -> usual(p, town));
		log("usual mood " + before + " before, " + after + " with wreaths");
		check(after > before, "Wreaths must please them");
		pictures(context, server, town);
		int lit = on(server, p -> usual(p, town));
		log("with lights " + lit);
		check(lit > after, "Lights must please them");
		// Spring.
		server.runCommand("season set spring");
		context.waitTicks(260);
		on(server, p -> {
			check(near(p, town).stream().noneMatch(Wreath::isTheirs), "In spring their wreaths are gone");
			check(near(p, town).size() == 1, "The player's own wreath stays");
			check(!lights(p).isEmpty(), "Lights stay");
			return 0;
		});
		check(on(server, p -> usual(p, town)) <= before, "The joy ends with winter");
		log("village: all passed");
	}

	private static BlockPos gone;

	/** Lights along the houses at the square, by day and at night. */
	private void pictures(ClientGameTestContext context, TestServerContext server, Town town) {
		// The door with a wreath whose surroundings have the most room, seen from outside.
		server.runCommand("gamemode creative @p"); // those who only watch can't hang anything
		int[] look = on(server, p -> {
			ServerLevel level = p.level();
			// Shut doors show their wreaths best.
			for (Wreath w : near(p, town)) {
				for (BlockPos half : new BlockPos[]{w.getPos(), w.getPos().below()}) {
					level.setBlock(half, level.getBlockState(half).setValue(DoorBlock.OPEN, false), 2);
				}
			}
			Wreath best = near(p, town).stream().max(java.util.Comparator.comparingInt(w -> free(level, w))).orElseThrow();
			BlockPos door = best.getPos();
			Direction out = best.facing(), side = out.getClockWise();
			// A player's own, on the wall next to the door or anywhere that fits.
			for (int i = 1; i < 6; i++) {
				if (use(p, Festive.BOW_WREATH_ITEM, door.relative(side, i), out) || use(p, Festive.BOW_WREATH_ITEM, door.relative(side, -i), out)) {
					break;
				}
			}
			// From the eaves on both sides of the door, and over to two posts before the house.
			BlockPos l = eave(level, door, out, side, 1), r = eave(level, door, out, side, -1);
			BlockPos a = post(level, door.relative(out, 6).relative(side, 5)), b = post(level, door.relative(out, 6).relative(side, -5));
			log("eaves " + l + " " + r);
			if (l != null && r != null) {
				string(p, Festive.COLORED_ITEM, l, r, out);
				string(p, Festive.WARM_ITEM, a, l, out.getOpposite());
				string(p, Festive.WARM_ITEM, b, r, out.getOpposite());
			}
			string(p, Festive.WARM_ITEM, a, b, Direction.UP);
			log("lights: " + lights(p).size());
			check(lights(p).stream().anyMatch(LightString::isColored), "Colored lights must hang too");
			return new int[]{door.getX(), door.getY(), door.getZ(), (int) out.getOpposite().toYRot(), out.getStepX(), out.getStepZ()};
		});
		server.runCommand("gamemode spectator @p");
		context.runOnClient(mc -> mc.options.renderDistance().set(10));
		server.runCommand("fill " + (look[0] - 12) + " " + look[1] + " " + (look[2] - 12) + " " + (look[0] + 12) + " " + (look[1] + 1) + " " + (look[2] + 12) + " air replace snow");
		for (String[] shot : new String[][]{{"near", "3.2", "0.2", "2"}, {"house", "9", "1", "-6"}, {"far", "17", "6", "14"}}) {
			double far = Double.parseDouble(shot[1]);
			for (String time : new String[]{"6000", "13300", "18000"}) {
				server.runCommand("time set " + time);
				server.runCommand("tp @p " + (look[0] + 0.5 + look[4] * far) + " " + (look[1] - 1 + Double.parseDouble(shot[2])) + " " + (look[2] + 0.5 + look[5] * far) + " " + look[3] + " " + shot[3]);
				context.waitTicks(60);
				context.getInput().pressKey(InputConstants.KEY_F1);
				context.waitTicks(3);
				context.takeScreenshot("festive_" + shot[0] + "_" + time);
				context.getInput().pressKey(InputConstants.KEY_F1);
				context.waitTicks(2);
			}
		}
		server.runCommand("time set 2000");
	}

	private static int free(ServerLevel level, Wreath w) {
		int n = 0;
		for (int i = 1; i < 12; i++) {
			for (int k = -4; k <= 4; k++) {
				BlockPos at = w.getPos().relative(w.facing(), i).relative(w.facing().getClockWise(), k);
				n += level.getBlockState(at).isAir() && level.canSeeSky(at) ? 1 : 0;
			}
		}
		return n;
	}

	/** A fence post up to a place high above the ground. */
	private static BlockPos post(ServerLevel level, BlockPos at) {
		BlockPos top = at.above(3);
		for (BlockPos p = top; level.getBlockState(p).getCollisionShape(level, p).isEmpty() && p.getY() > at.getY() - 8; p = p.below()) {
			level.setBlockAndUpdate(p, net.minecraft.world.level.block.Blocks.SPRUCE_FENCE.defaultBlockState());
		}
		return top;
	}

	/** The highest block of the front, a few steps to one side of the door, or null. */
	private static BlockPos eave(ServerLevel level, BlockPos door, Direction out, Direction side, int way) {
		for (int k = 4; k >= 2; k--) {
			for (int j = 2; j >= 0; j--) {
				for (int up = 5; up >= 1; up--) {
					BlockPos at = door.relative(side, k * way).relative(out, j).above(up);
					if (level.getBlockState(at).isFaceSturdy(level, at, out) && !(level.getBlockState(at).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock) && level.getBlockState(at.relative(out)).isAir() && level.canSeeSky(at.relative(out))) {
						return at;
					}
				}
			}
		}
		return null;
	}

	/** The first end on the side given, the other on the side that looks at the player. */
	private static void string(ServerPlayer p, Item kind, BlockPos from, BlockPos to, Direction side) {
		boolean front = side.getAxis().isHorizontal() && kind == Festive.WARM_ITEM;
		use(p, kind, from, front ? Direction.UP : side);
		use(p, kind, to, front ? side.getOpposite() : side);
	}

	/** Uses an item in the middle of one side of a block, as a click does. */
	private static boolean use(ServerPlayer p, Item item, BlockPos on, Direction side) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 2));
		boolean done = item.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on).relative(side, 0.5), side, on, false))).consumesAction();
		return done;
	}

	private static List<Wreath> wreaths(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Wreath.class, p.getBoundingBox().inflate(30), Entity::isAlive);
	}

	private static List<Wreath> near(ServerPlayer p, Town town) {
		return p.level().getEntitiesOfClass(Wreath.class, new AABB(town.center()).inflate(120, 80, 120), Entity::isAlive);
	}

	private static List<LightString> lights(ServerPlayer p) {
		return p.level().getEntitiesOfClass(LightString.class, p.getBoundingBox().inflate(150), Entity::isAlive);
	}

	private static int drops(ServerPlayer p, Item item) {
		return p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(20), e -> e.getItem().is(item)).stream().mapToInt(e -> e.getItem().getCount()).sum();
	}

	/** What the moods of everyone come back to, added up. */
	private static int usual(ServerPlayer p, Town town) {
		return HomeVillages.people(p.level().getServer(), town.id()).stream().mapToInt(v -> Families.usual(p.level(), v, People.of(v))).sum();
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[FestiveTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
