package net.livingseasons.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.skills.Exploring;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Prestige;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Upgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Prestige: starting again from level 100, the points it gives, and what the upgrades do. */
public class PrestigeTest implements FabricClientGameTest {
	private static final int Y = 150;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		TestWorldSave save;
		try {
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			try (TestSingleplayerContext sp = context.worldBuilder().create()) {
				save = sp.getWorldSave();
				TestServerContext server = sp.getServer();
				for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
					"gamerule natural_health_regeneration false", "time set noon", "weather clear", "season set summer", "difficulty normal",
					"fill -16 " + (Y - 1) + " -16 16 " + (Y - 1) + " 16 stone", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
					server.runCommand(c);
				}
				context.waitTicks(20);
				climbing(server);
				attributes(context, server);
				abilities(context, server);
				chances(server);
				toughness(context, server);

				// Hearty has to survive leaving and joining again, with the health it gives.
				rank(server, Upgrade.HEARTY, 3);
				on(server, p -> {
					p.clearFire();
					p.setHealth(26);
					return 0;
				});
				context.waitTicks(5);
			}
			try (TestSingleplayerContext sp = save.open()) {
				context.waitTicks(20);
				String joined = on(sp.getServer(), p -> p.getHealth() + " of " + p.getMaxHealth() + ", prestige "
					+ Skills.data(p).prestige(Skill.FARMING) + ", rank " + Skills.data(p).rank(Upgrade.HEARTY));
				check(joined.equals("26.0 of 26.0, prestige 5, rank 3"), "Joining again must change nothing: " + joined);
			}
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	private static void climbing(TestServerContext server) {
		// Worlds from before prestige have none of it.
		SkillData old = SkillData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"xp\":{\"mining\":100000},\"passed\":{\"mining\":4}}")).getOrThrow();
		check(old.level(Skill.MINING) == 100 && old.prestige(Skill.MINING) == 0 && old.points(Skill.MINING) == 0, "Old skills must load");

		on(server, p -> {
			Skills.set(p, SkillData.EMPTY.withPassed(Skill.MINING, 4).withXp(Skill.MINING, Leveling.totalXpFor(100) - 1));
			check(!Prestige.begin(p, Skill.MINING), "Level 99 is not enough");
			Skills.addXp(p, Skill.MINING, 10);
			float before = Skills.data(p).power(Skill.MINING);
			for (int i = 1; i <= 5; i++) {
				check(Prestige.begin(p, Skill.MINING), "Prestige " + i + " must start");
				SkillData d = Skills.data(p);
				check(d.level(Skill.MINING) == 1 && d.prestige(Skill.MINING) == i && d.points(Skill.MINING) == 2 * i, "Wrong start of prestige " + i + ": " + d);
				check(d.power(Skill.MINING) == before && d.passed(Skill.MINING) == 4, "Prestige must not take anything away");
				int need = Leveling.totalXpFor(100, i);
				check(Math.abs(need - Leveling.totalXpFor(100) * (1 + i * 0.5)) < 2, "Prestige " + i + " takes " + need + " XP");
				Skills.addXp(p, Skill.MINING, need - 1);
				check(Skills.data(p).level(Skill.MINING) == 99, "One XP short of 100");
				Skills.addXp(p, Skill.MINING, 50);
				check(Skills.data(p).level(Skill.MINING) == 100, "Must reach 100 without trials");
			}
			check(!Prestige.begin(p, Skill.MINING), "There is no sixth prestige");

			// 10 points: 4 + 4 + 2 of the 12 that everything costs.
			for (int i = 0; i < 3; i++) {
				check(Prestige.buy(p, Upgrade.mastery(Skill.MINING)) && Prestige.buy(p, Upgrade.RICH_SEAM), "Must buy rank " + (i + 1));
			}
			check(!Prestige.buy(p, Upgrade.RICH_SEAM), "There is no fourth rank");
			check(Prestige.buy(p, Upgrade.LONG_HAFT) && Prestige.buy(p, Upgrade.LONG_HAFT), "Must buy two ranks");
			check(Skills.data(p).points(Skill.MINING) == 0 && !Prestige.buy(p, Upgrade.LONG_HAFT), "Must be out of points");
			check(Math.abs(Skills.data(p).power(Skill.MINING) - 1.3f) < 0.001, "Mastery III is 30%");
			return 0;
		});
	}

	private static void attributes(ClientGameTestContext context, TestServerContext server) {
		record Case(Upgrade upgrade, Holder<Attribute> attribute, String item, double factor, double add) {
		}
		for (Case c : List.of(
			new Case(Upgrade.LONG_ARMS, Attributes.BLOCK_INTERACTION_RANGE, "iron_axe", 1, 1.5),
			new Case(Upgrade.LONG_HAFT, Attributes.BLOCK_INTERACTION_RANGE, "iron_pickaxe", 1, 1.5),
			new Case(Upgrade.SURE_STEP, Attributes.MOVEMENT_EFFICIENCY, null, 1, 1),
			new Case(Upgrade.HEARTY, Attributes.MAX_HEALTH, null, 1, 6),
			new Case(Upgrade.DEEP_BREATH, Attributes.OXYGEN_BONUS, null, 1, 3),
			new Case(Upgrade.QUICK_BLADE, Attributes.ATTACK_SPEED, "iron_sword", 1.15, 0),
			new Case(Upgrade.WIDE_SWEEP, Attributes.SWEEPING_DAMAGE_RATIO, "iron_sword", 1, 0.6),
			new Case(Upgrade.HEAVY_SWING, Attributes.ATTACK_SPEED, "iron_axe", 1.18, 0),
			new Case(Upgrade.CHARGE, Attributes.MOVEMENT_SPEED, "iron_spear", 1.15, 0),
			new Case(Upgrade.FIRM_GRIP, Attributes.KNOCKBACK_RESISTANCE, "iron_spear", 1, 0.75),
			new Case(Upgrade.SKYFALL, Attributes.SAFE_FALL_DISTANCE, "mace", 1, 9),
			new Case(Upgrade.SEA_LEGS, Attributes.WATER_MOVEMENT_EFFICIENCY, "trident", 1, 0.75),
			new Case(Upgrade.STALKER, Attributes.MOVEMENT_SPEED, "crossbow", 1.15, 0),
			new Case(Upgrade.SPRING_HEELS, Attributes.JUMP_STRENGTH, null, 1.24, 0),
			new Case(Upgrade.CATS_PAWS, Attributes.SNEAKING_SPEED, null, 2.5, 0),
			new Case(Upgrade.STONE_BLOOD, Attributes.MAX_ABSORPTION, null, 1, 12),
			new Case(Upgrade.BRACED, Attributes.KNOCKBACK_RESISTANCE, "shield", 1, 0.75),
			new Case(Upgrade.PLATED, Attributes.ARMOR, "shield", 1, 3))) {
			server.runCommand("item replace entity @p weapon.mainhand with " + (c.item == null ? "air" : c.item));
			rank(server, c.upgrade, 0);
			context.waitTicks(6);
			double before = on(server, p -> p.getAttributeValue(c.attribute));
			rank(server, c.upgrade, 3);
			context.waitTicks(6);
			double after = on(server, p -> p.getAttributeValue(c.attribute));
			check(Math.abs(after - (before * c.factor + c.add)) < 0.001, c.upgrade.key() + ": " + before + " became " + after);
			if (c.item != null) {
				server.runCommand("item replace entity @p weapon.mainhand with stick");
				context.waitTicks(6);
				check(on(server, p -> p.getAttribute(c.attribute).getModifiers().stream().noneMatch(m -> m.id().getPath().startsWith("upgrade/"))),
					c.upgrade.key() + " must end with an empty hand");
			}
		}
	}

	private static void abilities(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @p weapon.mainhand with iron_axe");
		rank(server, Upgrade.BLOODLUST, 3);
		mob(server, "husk");
		on(server, p -> {
			p.setHealth(10);
			mob(p, "husk").hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(p.getHealth() == 13, "Bloodlust III heals 1.5 hearts, health is " + p.getHealth());
			p.setHealth(20);
			return 0;
		});

		rank(server, Upgrade.QUIET_TRAVELER, 3);
		mob(server, "husk");
		context.waitTicks(2);
		double seen = visibility(server);
		rank(server, Upgrade.QUIET_TRAVELER, 0);
		double plain = visibility(server);
		check(Math.abs(seen / plain - 0.55) < 0.01, "Quiet Traveler: " + plain + " became " + seen);

		rank(server, Upgrade.HUNTERS_MARK, 1);
		mob(server, "husk");
		on(server, p -> {
			LivingEntity husk = mob(p, "husk");
			var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(p.level(), p, Items.ARROW.getDefaultInstance(), null);
			husk.hurtServer(p.level(), p.damageSources().arrow(arrow, p), 2);
			check(husk.hasEffect(MobEffects.GLOWING), "Hunter's Mark must make the target glow");
			return 0;
		});

		server.runCommand("item replace entity @p weapon.mainhand with trident");
		rank(server, Upgrade.SALT_WOUNDS, 3);
		server.runCommand("setblock 0 " + Y + " 3 water");
		mob(server, "husk");
		context.waitTicks(3);
		on(server, p -> {
			float d = Skills.modifyIncomingDamage(mob(p, "husk"), p.damageSources().playerAttack(p), 10);
			check(Math.abs(d - 10 * 1.4f * 1.3f) < 0.05, "Salt in the Wound: 10 became " + d);
			return 0;
		});
		server.runCommand("fill -4 " + Y + " -4 4 " + Y + " 8 air");

		rank(server, Upgrade.TALES, 2);
		on(server, p -> {
			p.setAttached(Exploring.SEEN, new Exploring.Seen(Set.of(), Set.of(), Set.of(), Set.of()));
			int before = p.totalExperience;
			Exploring.look(p);
			check(p.totalExperience - before == 50, "Tales to Tell II gives 50 points, not " + (p.totalExperience - before));
			return 0;
		});

		rank(server, Upgrade.COMPANION, 2);
		server.runCommand("summon wolf 2.5 " + Y + " 2.5 {NoAI:1b}");
		mob(server, "husk");
		on(server, p -> {
			var wolf = (net.minecraft.world.entity.TamableAnimal) mob(p, "wolf");
			wolf.tame(p);
			float dealt = Skills.modifyIncomingDamage(mob(p, "husk"), p.damageSources().mobAttack(wolf), 10);
			float taken = Skills.modifyIncomingDamage(wolf, p.damageSources().generic(), 10);
			check(Math.abs(dealt - 13) < 0.01 && Math.abs(taken - 7) < 0.01, "Companion II: deals " + dealt + ", takes " + taken);
			return 0;
		});
		server.runCommand("kill @e[type=wolf]");
	}

	/** Upgrades that work now and then, each tried many times. */
	private static void chances(TestServerContext server) {
		server.runCommand("item replace entity @p weapon.mainhand with stick");
		rank(server, Upgrade.GEM_EYE, 3);
		String emeralds = on(server, p -> {
			for (int i = 0; i < 400; i++) {
				LivingEntity husk = spawn(p, "husk");
				husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			}
			return String.valueOf(take(p, Items.EMERALD));
		});
		between("Gem Eye", emeralds, 400 * 0.09);

		rank(server, Upgrade.PLENTY, 3);
		on(server, p -> {
			int plain = 0;
			int doubled = 0;
			for (int i = 0; i < 300; i++) {
				spawn(p, "chicken").hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
				int n = take(p, Items.CHICKEN);
				plain += n == 1 ? 1 : 0;
				doubled += n == 2 ? 1 : 0;
			}
			check(plain + doubled == 300, "Every chicken drops one or two, not " + plain + " and " + doubled);
			between("Plenty", String.valueOf(doubled), 300 * 0.3);
			return 0;
		});

		server.runCommand("item replace entity @p weapon.mainhand with iron_pickaxe[unbreakable={}]");
		rank(server, Upgrade.RICH_SEAM, 3);
		between("Rich Seam", on(server, p -> {
			int twice = 0;
			for (int i = 0; i < 400; i++) {
				dig(p, Blocks.IRON_ORE);
				twice += take(p, Items.RAW_IRON) == 2 ? 1 : 0;
			}
			return String.valueOf(twice);
		}), 400 * 0.15);

		server.runCommand("item replace entity @p weapon.mainhand with iron_shovel[unbreakable={}]");
		rank(server, Upgrade.BURIED_RICHES, 3);
		between("Buried Riches", on(server, p -> {
			int found = 0;
			for (int i = 0; i < 3000; i++) {
				dig(p, Blocks.SAND);
				List<ItemEntity> items = p.level().getEntitiesOfClass(ItemEntity.class, new AABB(-20, Y - 5, -20, 20, Y + 10, 20));
				found += (int) items.stream().filter(e -> !e.getItem().is(Items.SAND)).count();
				items.forEach(ItemEntity::discard);
			}
			return String.valueOf(found);
		}), 3000 * 0.015);

		rank(server, Upgrade.CHARMED, 3);
		between("Charmed", on(server, p -> {
			LivingEntity husk = spawn(p, "husk");
			int missed = 0;
			for (int i = 0; i < 1000; i++) {
				if (!net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.invoker().allowDamage(p, p.damageSources().mobAttack(husk), 1)) {
					missed++;
				}
			}
			husk.discard();
			return String.valueOf(missed);
		}), 1000 * 0.09);

		server.runCommand("item replace entity @p weapon.mainhand with mace");
		rank(server, Upgrade.STUNNER, 3);
		between("Stunner", on(server, p -> {
			int stunned = 0;
			for (int i = 0; i < 400; i++) {
				LivingEntity husk = spawn(p, "husk");
				husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1);
				stunned += husk.hasEffect(MobEffects.WEAKNESS) ? 1 : 0;
				husk.discard();
			}
			return String.valueOf(stunned);
		}), 400 * 0.24);
	}

	private static void toughness(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @p weapon.mainhand with air");
		rank(server, Upgrade.STONE_BLOOD, 2);
		context.waitTicks(610);
		check(on(server, p -> p.getAbsorptionAmount()) == 8, "Stone Blood II is 4 absorption hearts: " + on(server, p -> p.getAbsorptionAmount()));
		TestCompat.clearToasts(context);
		context.takeScreenshot("stone_blood");
		on(server, p -> {
			p.hurtServer(p.level(), p.damageSources().generic(), 5);
			return 0;
		});
		context.waitTicks(500);
		check(on(server, p -> p.getAbsorptionAmount()) == 3, "Stone Blood must wait 30 seconds");
		context.waitTicks(120);
		check(on(server, p -> p.getAbsorptionAmount()) == 8, "Stone Blood must come back");

		rank(server, Upgrade.FIREPROOF, 1);
		on(server, p -> {
			float d = Skills.modifyIncomingDamage(p, p.damageSources().lava(), 9);
			check(Math.abs(d - 6) < 0.05, "Fireproof I: 9 became " + d);
			return 0;
		});
		rank(server, Upgrade.FIREPROOF, 3);
		server.runCommand("setblock 0 " + Y + " 0 lava");
		float health = on(server, p -> p.getHealth());
		context.waitTicks(40);
		check(on(server, p -> p.isInLava() && p.getHealth() == health), "Fireproof III must stand in lava unhurt");
		server.runCommand("setblock 0 " + Y + " 0 air");
	}

	// --- Helpers ---

	private static double visibility(TestServerContext server) {
		return on(server, p -> TestCompat.visibility(p, mob(p, "husk")));
	}

	/** Gives the player this rank and nothing else, in the last prestige. */
	private static void rank(TestServerContext server, Upgrade upgrade, int rank) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY.withPrestige(upgrade.skill(), 5).withPassed(upgrade.skill(), 4).withRank(upgrade, rank));
			return 0;
		});
	}

	private static void dig(ServerPlayer p, net.minecraft.world.level.block.Block block) {
		BlockPos at = new BlockPos(0, Y, 3);
		p.level().setBlockAndUpdate(at, block.defaultBlockState());
		p.gameMode.destroyBlock(at);
	}

	/** Counts the dropped items of one kind and clears them all away. */
	private static int take(ServerPlayer p, Item item) {
		int n = 0;
		for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, new AABB(-20, Y - 5, -20, 20, Y + 10, 20))) {
			n += e.getItem().is(item) ? e.getItem().getCount() : 0;
			e.discard();
		}
		return n;
	}

	private static LivingEntity spawn(ServerPlayer p, String type) {
		LivingEntity mob = (LivingEntity) BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(type))
			.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		mob.snapTo(0.5, Y, 3.5);
		p.level().addFreshEntity(mob);
		return mob;
	}

	/** Puts one mob in front of the player, alone of its kind. */
	private static void mob(TestServerContext server, String type) {
		server.runCommand("kill @e[type=" + type + "]");
		server.runCommand("summon " + type + " 0.5 " + Y + " 3.5 {NoAI:1b}");
	}

	private static LivingEntity mob(ServerPlayer p, String type) {
		return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(-20, Y - 5, -20, 20, Y + 10, 20),
			e -> e.isAlive() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(type)).getFirst();
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	/** Within five standard deviations, so that luck alone does not fail the test. */
	private static void between(String what, String count, double expected) {
		System.out.println("[PrestigeTest] " + what + ": " + count + ", expected about " + Math.round(expected));
		check(Math.abs(Integer.parseInt(count) - expected) <= 5 * Math.sqrt(expected), what + ": " + count + " instead of about " + expected);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
