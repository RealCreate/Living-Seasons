package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.end.CrystalColossus;
import net.livingseasons.end.EndItems;
import net.livingseasons.end.Endling;
import net.livingseasons.end.Shardling;
import net.livingseasons.end.Skyray;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The creatures of our End: how they look, what they sell, and whether the ray, the hunter, the boss and the End's items do what they should. */
public class EndLifeTest implements FabricClientGameTest {
	/** High above the land, on a platform of its own. */
	private static final int X = 1600, Y = 200, Z = 0;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamemode creative @a");
			server.runCommand("execute in the_end run tp @a " + X + " " + (Y + 20) + " " + Z);
			context.waitTicks(60);
			in(server, "fill 1576 199 -24 1624 199 24 livingseasons:starlit_turf");
			in(server, "tp @a 1600 200 -9 0 6");
			context.runOnClient(client -> {
				client.options.vignette().set(false);
				client.gui.hud.toggle();
			});
			farm(context, server);
			if ("farm".equals(System.getenv("LS_LIFE"))) {
				return;
			}
			String[] row = {"skyray", "void_stalker", "shardling", "crystal_colossus"};
			for (int i = 0; i < row.length; i++) {
				in(server, "summon livingseasons:" + row[i] + " " + (1606 - 4 * i) + (i == 0 ? " 201.5" : " 200") + " 0 {NoAI:1b,Rotation:[180f,0f]}");
			}
			context.waitTicks(40);
			shoot(context, "creatures");
			in(server, "kill @e[type=!player]");
			context.waitTicks(30);
			in(server, "kill @e[type=item]");

			server.runOnServer(EndLifeTest::people);
			context.waitTicks(30);
			in(server, "tp @a 1600 200 -5 0 8");
			context.waitTicks(30);
			shoot(context, "people");
			// Seeing one die once threw the player out of the world.
			server.runOnServer(s -> end(s).getEntitiesOfClass(Endling.class, around()).forEach(one -> one.kill(end(s))));
			context.waitTicks(30);
			check(context.computeOnClient(client -> client.level != null && client.getConnection() != null), "the death of an endling throws the player out");

			ray(context, server);
			hunter(context, server);
			items(context, server);
			// A fence that nobody sees, because the colossus throws players far.
			for (String side : List.of("1576 200 -24 1576 215 24", "1624 200 -24 1624 215 24", "1576 200 -24 1624 215 -24", "1576 200 24 1624 215 24")) {
				in(server, "fill " + side + " barrier");
			}
			boss(context, server, true);
			boss(context, server, false);
		}
		System.out.println("[EndLife] all passed");
	}

	/** The place where everyone builds an enderman farm: over the void beside the main island. Nothing but endermen may appear there. */
	private static void farm(ClientGameTestContext context, TestServerContext server) {
		in(server, "forceload add 224 0");
		context.waitTicks(40);
		in(server, "setblock 230 109 0 glass");
		in(server, "tp @a 230 110 0");
		context.waitTicks(80);
		in(server, "fill 218 64 -12 242 64 12 end_stone");
		server.runCommand("gamerule spawn_mobs true");
		server.runCommand("gamerule spawn_monsters true");
		context.waitTicks(1200);
		var kinds = server.computeOnServer(s -> {
			java.util.Map<String, Integer> found = new java.util.TreeMap<>();
			end(s).getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new AABB(210, 50, -20, 250, 90, 20)).forEach(mob -> found.merge(mob.getType().toShortString(), 1, Integer::sum));
			return found;
		});
		System.out.println("[EndLife] enderman farm after a minute: " + kinds);
		check(kinds.size() == 1 && kinds.getOrDefault("enderman", 0) >= 10, "the enderman farm does not work");
		server.runCommand("gamerule spawn_mobs false");
		in(server, "kill @e[type=!player]");
		in(server, "tp @a 1600 200 -9 0 6");
		context.waitTicks(60);
	}

	private static void people(MinecraftServer server) {
		ServerPlayer player = player(server);
		for (Endling.Trade trade : Endling.Trade.values()) {
			Endling one = Endling.settle(end(server), new BlockPos(1604 - 2 * trade.ordinal(), Y, 0), trade, 7);
			one.setNoAi(true);
			one.snapTo(one.getX(), one.getY(), one.getZ(), 180, 0);
			one.setYHeadRot(180);
			one.setYBodyRot(180);
			StringBuilder goods = new StringBuilder();
			for (MerchantOffer offer : one.getOffers()) {
				check(!offer.getResult().isEmpty() && !offer.getCostA().isEmpty(), trade + " has an empty offer");
				goods.append(offer.getCostA().getCount()).append(' ').append(name(offer.getCostA())).append(" for ").append(offer.getResult().getCount()).append(' ').append(name(offer.getResult())).append(", ");
			}
			System.out.println("[EndLife] " + trade + ": " + goods);
			check(one.getOffers().size() >= 4, trade + " sells too little");
			if (trade == Endling.Trade.DRAGON_KEEPER) {
				check(goods.indexOf("void_morsel") > 0, "no dragon food");
			}
			// Opening the shop adds what is only for this player.
			one.interact(player, InteractionHand.MAIN_HAND, new Vec3(0, 1, 0));
			check(one.getTradingPlayer() == player, trade + " does not trade");
			if (trade == Endling.Trade.DRAGONSMITH) {
				check(one.getOffers().stream().anyMatch(o -> name(o.getResult()).equals("dragon_scroll")), "the dragonsmith has no scroll for sale");
			}
			player.closeContainer();
		}
	}

	private static void ray(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode survival @a");
		in(server, "tp @a 1600 200 -5 0 0");
		in(server, "summon livingseasons:skyray 1600 200.3 -3 {NoAI:1b}");
		in(server, "give @a livingseasons:lumen_fruit 2");
		context.waitTicks(10);
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Skyray ray = end(s).getEntitiesOfClass(Skyray.class, around()).getFirst();
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(EndItems.LUMEN_FRUIT, 2));
			ray.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			check(ray.trust() > 1700, "the ray does not take fruit");
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			ray.setNoAi(false);
			ray.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			check(player.getVehicle() == ray, "the ray does not carry the player");
		});
		context.waitTicks(10);
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(60);
		context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(3);
		shoot(context, "ride");
		context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		double z = server.computeOnServer(s -> player(s).getZ());
		context.waitTicks(100);
		double speed = (server.computeOnServer(s -> player(s).getZ()) - z) / 5;
		System.out.printf("[EndLife] the ray flies %.1f blocks a second%n", speed);
		context.getInput().releaseKey(o -> o.keyUp);
		check(speed > 5 && speed < 25, "speed of the ray");
		server.runOnServer(s -> {
			player(s).stopRiding();
			end(s).getEntitiesOfClass(Skyray.class, player(s).getBoundingBox().inflate(20)).forEach(Entity::discard);
		});
	}

	private static void hunter(ClientGameTestContext context, TestServerContext server) {
		in(server, "tp @a 1600 200 -5 0 0");
		server.runCommand("effect give @a instant_health 1 5");
		context.waitTicks(10);
		in(server, "summon livingseasons:void_stalker 1600 200 12");
		float before = server.computeOnServer(s -> player(s).getHealth());
		TestCompat.waitFor(context, server, s -> player(s).getHealth() < before, 400);
		System.out.println("[EndLife] the stalker hits for " + (before - server.computeOnServer(s -> player(s).getHealth())));
		in(server, "kill @e[type=livingseasons:void_stalker]");
		server.runCommand("effect clear @a");
		context.waitTicks(20);
	}

	private static void items(ClientGameTestContext context, TestServerContext server) {
		in(server, "tp @a 1600 200 -5 0 0");
		server.runCommand("give @a livingseasons:void_charm");
		context.waitTicks(20);
		in(server, "tp @a 1660 -40 -5");
		TestCompat.waitFor(context, server, s -> player(s).getY() > 190, 200);
		context.waitTicks(20);
		server.runOnServer(s -> check(player(s).isAlive() && player(s).getInventory().countItem(EndItems.VOID_CHARM) == 1, "the charm or its owner is gone"));

		in(server, "setblock 1600 199 -5 livingseasons:gale_vent");
		in(server, "tp @a 1600 200 -5");
		TestCompat.waitFor(context, server, s -> player(s).getY() > 208, 100);
		in(server, "setblock 1600 199 -5 livingseasons:starlit_turf");
		TestCompat.waitFor(context, server, s -> player(s).onGround(), 600);

		server.runCommand("clear @a");
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			ItemStack compass = new ItemStack(EndItems.STAR_COMPASS);
			player.setItemInHand(InteractionHand.MAIN_HAND, compass);
			compass.use(end(s), player, InteractionHand.MAIN_HAND);
			var tracker = player.getMainHandItem().get(net.minecraft.core.component.DataComponents.LODESTONE_TRACKER);
			check(tracker != null && tracker.target().isPresent(), "the compass finds nothing");
			System.out.println("[EndLife] the compass points to " + tracker.target().get().pos().toShortString());
		});
	}

	private static void boss(ClientGameTestContext context, TestServerContext server, boolean first) {
		in(server, "tp @a 1600 200 -9 0 -5");
		server.runCommand("clear @a");
		server.runCommand("effect give @a resistance infinite 3");
		server.runCommand("effect give @a regeneration infinite 3");
		if (first) {
			in(server, "setblock 1600 200 0 livingseasons:star_altar");
		}
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(EndItems.STAR_SHARD, 4));
			BlockPos altar = new BlockPos(X, Y, 0);
			end(s).getBlockState(altar).useItemOn(player.getMainHandItem(), end(s), player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(altar), Direction.UP, altar, false));
			check(player.getMainHandItem().isEmpty() && colossus(s) != null, "the altar wakes nobody");
			check(end(s).getBlockState(altar).getValue(net.livingseasons.end.StarAltarBlock.USED), "the altar forgets");
		});
		if (first) {
			for (int act = CrystalColossus.SLAM; act <= CrystalColossus.RAIN; act++) {
				int now = act;
				in(server, "tp @a 1600 200 " + (act == CrystalColossus.SLAM ? "-6" : "-14") + " 0 0");
				TestCompat.waitFor(context, server, s -> colossus(s).act() == now, 20 * 90);
				context.waitTicks(act == CrystalColossus.SLAM ? 18 : 30);
				server.runCommand("execute as @a at @s run tp @s ~ ~ ~ facing entity @e[type=livingseasons:crystal_colossus,limit=1,sort=nearest]");
				context.waitTicks(3);
				shoot(context, "boss_" + act);
			}
			TestCompat.waitFor(context, server, s -> colossus(s).act() == CrystalColossus.IDLE, 200);
		}
		int shields = 0;
		for (int i = 0; i < 200 && server.computeOnServer(s -> colossus(s) != null); i++) {
			boolean shield = server.computeOnServer(s -> {
				CrystalColossus colossus = colossus(s);
				DamageSource blow = end(s).damageSources().playerAttack(player(s));
				if (colossus.act() == CrystalColossus.SHIELD) {
					float health = colossus.getHealth();
					colossus.hurtServer(end(s), blow, 30);
					check(colossus.getHealth() == health, "its shield does not hold");
					return true;
				}
				colossus.hurtServer(end(s), blow, 25);
				return false;
			});
			if (shield) {
				shields++;
				context.waitTicks(20);
				if (first && shields == 1) {
					shoot(context, "boss_4");
				}
				server.runOnServer(s -> {
					List<Shardling> called = end(s).getEntitiesOfClass(Shardling.class, around());
					System.out.println("[EndLife] the colossus called " + called.size() + " shardlings");
					check(!called.isEmpty(), "it called nobody");
					called.forEach(one -> one.kill(end(s)));
				});
				TestCompat.waitFor(context, server, s -> colossus(s).act() != CrystalColossus.SHIELD, 200);
			}
			context.waitTicks(21);
		}
		context.waitTicks(30);
		int amber = server.computeOnServer(s -> count(s, EndItems.ENDER_AMBER)), hearts = server.computeOnServer(s -> count(s, EndItems.GALE_HEART)), shards = server.computeOnServer(s -> count(s, EndItems.STAR_SHARD));
		System.out.println("[EndLife] boss " + (first ? "first" : "again") + ": " + shields + " shields, amber " + amber + ", hearts " + hearts + ", shards " + shards);
		check(shields == 2 && shards >= 10 && (first ? amber >= 2 && hearts == 1 : amber == 0), "what the colossus leaves");
		in(server, "kill @e[type=item]");
		server.runCommand("clear @a");
	}

	private static CrystalColossus colossus(MinecraftServer server) {
		return end(server).getEntitiesOfClass(CrystalColossus.class, around(), Entity::isAlive).stream().findFirst().orElse(null);
	}

	private static int count(MinecraftServer server, Item item) {
		return end(server).getEntitiesOfClass(ItemEntity.class, around()).stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum() + player(server).getInventory().countItem(item);
	}

	private static String name(ItemStack stack) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	private static AABB around() {
		return new AABB(X, Y, Z, X, Y, Z).inflate(60);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void in(TestServerContext server, String command) {
		server.runCommand("execute in the_end positioned 1600 200 0 run " + command);
	}

	private static void shoot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of("life_" + name).withSize(1280, 720));
	}

	private static ServerLevel end(MinecraftServer server) {
		return server.getLevel(Level.END);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError("[EndLife] " + message);
		}
	}
}
