package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Riding;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Upgrade;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Function;

/**
 * Riding in a real world: XP and speed on a horse, the perks, the whistle, and animals that turn a beginner away. The
 * demands of the camel and the wolf are in this test's own data.
 */
public class RidingTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			// The rider's path adds to speed and protection, PathsTest checks that.
			SkillsConfig.INSTANCE.paths = false;
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"time set noon", "weather clear", "season set summer", "difficulty normal", "forceload add -16 -16 16 200",
				"fill -10 " + (Y - 1) + " -10 10 " + (Y - 1) + " 200 grass_block", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(120);
			demands(context, server);
			taming(server);
			horse(context, server);
			whistle(context, server);
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
			SkillsConfig.INSTANCE.paths = true;
		}
	}

	private static void demands(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> set(p, SkillData.EMPTY.withXp(Skill.RIDING, Leveling.totalXpFor(12)).withPassed(Skill.AXES, 1).withXp(Skill.AXES, Leveling.totalXpFor(23))
			.withXp(Skill.TOUGHNESS, Leveling.totalXpFor(7))));
		server.runCommand("summon camel 0.5 " + Y + " 3 {NoAI:1b,Tame:1b,equipment:{saddle:{id:saddle}}}");
		// Long enough for the biome title to fade
		context.waitTicks(120);
		check(!on(server, p -> click(p, "camel")), "A beginner must not ride the camel");
		context.waitTicks(15);
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot("riding_card");
		// The smallest screen, with the leaderboard pinned to the same edge.
		context.getInput().resizeWindow(640, 480);
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.leaderboardPinned = true);
		check(!on(server, p -> click(p, "camel")), "A second click must be refused too");
		context.waitTicks(10);
		context.takeScreenshot("riding_card_small_window");
		context.runOnClient(mc -> SeasonsConfig.INSTANCE.leaderboardPinned = false);
		context.getInput().resizeWindow(854, 480);
		// A portal or a mount that catches its falling rider forces the ride.
		check(on(server, p -> p.startRiding(find(p, "camel"), true, true)), "A forced ride must pass");
		on(server, p -> {
			p.stopRiding();
			p.snapTo(0.5, Y, 0.5);
			return 0;
		});
		on(server, p -> set(p, levels(30, 20, 25, 9)));
		check(!on(server, p -> click(p, "camel")), "One missing level of Luck must be enough to refuse");
		on(server, p -> set(p, levels(30, 20, 25, 10)));
		check(on(server, p -> click(p, "camel")), "Whoever has the levels must ride");
		on(server, p -> {
			p.stopRiding();
			return set(p, levels(30, 20, 25, 10).withPrestige(Skill.RIDING, 1).withXp(Skill.RIDING, 0));
		});
		context.waitTicks(65);
		check(on(server, p -> click(p, "camel")), "A prestige must not take the camel away");
		SkillsConfig.INSTANCE.mountDemands = false;
		on(server, p -> {
			p.stopRiding();
			return set(p, SkillData.EMPTY);
		});
		context.waitTicks(65);
		check(on(server, p -> click(p, "camel")), "Without demands everyone may ride");
		SkillsConfig.INSTANCE.mountDemands = true;
		on(server, p -> {
			p.stopRiding();
			return 0;
		});
		server.runCommand("kill @e[type=camel]");
	}

	private static void taming(TestServerContext server) {
		server.runCommand("summon wolf 0.5 " + Y + " 3 {NoAI:1b}");
		on(server, p -> set(p, SkillData.EMPTY));
		on(server, p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 64));
			click(p, "wolf");
			return 0;
		});
		check(on(server, p -> p.getMainHandItem().getCount()) == 64, "A wild animal that turns you away must not eat your food");
		// 300 tries on wild wolves, with and without Luck.
		int plain = on(server, p -> bones(p, levels(10, 1, 1, 1)));
		int lucky = on(server, p -> bones(p, levels(10, 1, 1, 100)));
		log("300 bones for wolves: " + plain + " eaten without Luck, " + lucky + " with Luck 100");
		check(plain == 300 && lucky > 110 && lucky < 190, "Luck 100 must save about half of the food");
		server.runCommand("kill @e[type=wolf]");
		server.runCommand("clear @p");
	}

	private static int bones(ServerPlayer p, SkillData data) {
		set(p, data);
		TamableAnimal wolf = (TamableAnimal) find(p, "wolf");
		int eaten = 0;
		for (int i = 0; i < 300; i++) {
			wolf.setTame(false, true);
			wolf.setOwnerReference(null);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 64));
			click(p, "wolf");
			eaten += 64 - p.getMainHandItem().getCount();
		}
		wolf.setTame(false, true);
		return eaten;
	}

	private static void horse(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> set(p, SkillData.EMPTY));
		server.runCommand("summon horse 0.5 " + Y + " 3 {Tame:1b,equipment:{saddle:{id:saddle}}}");
		context.waitTicks(5);
		server.runCommand("attribute @e[type=horse,limit=1] movement_speed base set 0.225");
		double slow = ride(context, server);
		int xp = on(server, p -> Skills.data(p).xp(Skill.RIDING));
		int trial = on(server, p -> Skills.data(p).trialCount(Skill.RIDING.trials.get(0)));
		on(server, p -> set(p, levels(100, 1, 1, 1).withPrestige(Skill.RIDING, 5).withRank(Upgrade.HIGH_LEAP, 2).withRank(Upgrade.BARDING, 3)));
		context.waitTicks(10);
		double armor = on(server, p -> ((LivingEntity) p.getVehicle()).getAttributeValue(Attributes.ARMOR));
		double fast = ride(context, server);
		log("Horse in 5 s: " + slow + " blocks at level 1, " + fast + " at level 100. XP " + xp + ", trial " + trial + ", armor " + armor);
		check(slow > 30 && xp >= (int) slow / 8 - 5 && xp <= slow / 8 + 3 && trial > slow - 45, "Riding must earn 1 XP for 8 blocks");
		check(fast / slow > 1.2 && fast / slow < 1.4, "Level 100 must ride 30% faster");
		check(armor == 6, "Barding III must add 6 armor");

		on(server, p -> set(p, levels(100, 1, 1, 1).withPerk(Skill.RIDING, 0, Perk.WAR_MOUNT).withPerk(Skill.RIDING, 1, Perk.GOOD_CARE)));
		float[] health = on(server, p -> {
			LivingEntity h = (LivingEntity) p.getVehicle();
			h.setHealth(h.getMaxHealth());
			return new float[]{Skills.modifyIncomingDamage(h, p.damageSources().generic(), 10), h.getMaxHealth()};
		});
		check(Math.abs(health[0] - 6) < 0.01, "War Mount must take 40% off, got " + health[0]);
		on(server, p -> {
			((LivingEntity) p.getVehicle()).setHealth(5);
			return 0;
		});
		context.waitTicks(125);
		float healed = on(server, p -> ((LivingEntity) p.getVehicle()).getHealth());
		check(healed >= 8, "Good Care must heal the horse, it has " + healed);

		Entity mount = on(server, Entity::getVehicle);
		on(server, p -> {
			p.stopRiding();
			return 0;
		});
		context.waitTicks(10);
		check(server.computeOnServer(s -> ((LivingEntity) mount).getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty()), "The horse must be itself again without a rider");

		// A wild horse and a whisperer.
		server.runCommand("summon donkey 3.5 " + Y + " 0.5 {NoAI:1b}");
		on(server, p -> set(p, levels(100, 1, 1, 1).withPerk(Skill.RIDING, 0, Perk.HORSE_WHISPERER)));
		server.runCommand("tp @p 0.5 " + Y + " 0.5");
		context.waitTicks(65);
		server.runCommand("clear @p");
		check(on(server, p -> click(p, "donkey") && ((AbstractHorse) find(p, "donkey")).isTamed()), "Horse Whisperer must tame at once");
		on(server, p -> {
			p.stopRiding();
			return 0;
		});
		server.runCommand("kill @e[type=donkey]");
	}

	/** Rides forward for 5 seconds with the real keys. */
	private static double ride(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.stopRiding();
			return 0;
		});
		context.waitTicks(65);
		server.runCommand("tp @e[type=horse] 0.5 " + Y + " 0.5 0 0");
		server.runCommand("tp @p 0.5 " + Y + " 2.5 0 0");
		context.waitTicks(3);
		check(on(server, p -> click(p, "horse")), "Must ride the horse");
		context.waitTicks(10);
		context.runOnClient(mc -> mc.player.setYRot(0));
		double from = on(server, Entity::getZ);
		context.getInput().holdKeyFor(o -> o.keyUp, 100);
		double way = on(server, Entity::getZ) - from;
		context.waitTicks(15);
		return way;
	}

	private static void whistle(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			set(p, levels(100, 1, 1, 1).withPerk(Skill.RIDING, 1, Perk.WHISTLE));
			((AbstractHorse) find(p, "horse")).setOwner(p);
			return 0;
		});
		server.runCommand("tp @p 0.5 " + Y + " 0.5");
		server.runCommand("ride @p mount @e[type=horse,limit=1]");
		context.waitTicks(10);
		server.runCommand("ride @p dismount");
		context.waitTicks(10);
		server.runCommand("forceload remove all");
		// So far away that the horse is not even loaded any more.
		server.runCommand("forceload add 2990 2990 3010 3010");
		server.runCommand("fill 2990 " + (Y - 1) + " 2990 3010 " + (Y - 1) + " 3010 grass_block");
		server.runCommand("tp @p 3000.5 " + Y + " 3000.5 0 0");
		for (int i = 0; i < 60 && server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(AbstractHorse.class, new net.minecraft.world.phys.AABB(-50, 0, -50, 50, 300, 250)).isEmpty()); i++) {
			context.waitTicks(10);
		}
		check(server.computeOnServer(s -> s.overworld().getEntitiesOfClass(AbstractHorse.class, new net.minecraft.world.phys.AABB(-50, 0, -50, 50, 300, 250)).isEmpty()), "The horse must be unloaded for this test");
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_H);
		int waited = 0;
		while (waited < 300 && on(server, p -> find(p, "horse") == null)) {
			context.waitTicks(5);
			waited += 5;
		}
		log("The horse came from 4000 blocks away in " + waited + " ticks");
		check(on(server, p -> find(p, "horse") != null && find(p, "horse").distanceTo(p) < 8), "The whistle must bring the horse");
		context.waitTicks(10);
		context.takeScreenshot("riding_whistle");
		check(!on(server, Riding::call), "The whistle must rest for a minute");
	}

	private static SkillData levels(int riding, int strength, int toughness, int luck) {
		SkillData data = SkillData.EMPTY;
		Skill[] skills = {Skill.RIDING, Skill.SPEARS, Skill.TOUGHNESS, Skill.LUCK};
		int[] levels = {riding, strength, toughness, luck};
		for (int i = 0; i < 4; i++) {
			data = data.withPassed(skills[i], 4).withXp(skills[i], Leveling.totalXpFor(levels[i]));
		}
		return data;
	}

	/** Clicks an animal, and says whether the player sits on it now. */
	private static boolean click(ServerPlayer p, String type) {
		Mob mob = find(p, type);
		mob.interact(p, InteractionHand.MAIN_HAND, mob.position());
		return p.getVehicle() == mob;
	}

	private static Mob find(ServerPlayer p, String type) {
		return p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(150), e -> e.isAlive()
			&& net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(type)).stream().findFirst().orElse(null);
	}

	private static int set(ServerPlayer p, SkillData data) {
		Skills.set(p, data);
		return 0;
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[RidingTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
