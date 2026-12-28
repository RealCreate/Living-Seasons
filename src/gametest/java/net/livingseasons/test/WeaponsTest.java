package net.livingseasons.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.danger.Fights;
import net.livingseasons.skills.Exploring;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** The weapon skills, the shield and Exploration: what trains them, what a level adds, and every perk. */
public class WeaponsTest implements FabricClientGameTest {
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
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
				"gamerule natural_health_regeneration false", "time set noon", "weather clear", "season set summer", "difficulty normal",
				"fill -16 " + (Y - 1) + " -16 16 " + (Y - 1) + " 40 stone", "tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(20);
			melee(server);
			tridents(context, server);
			shields(context, server);
			exploring(context, server);
		}
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			village(context, sp.getServer());
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
		}
	}

	private static void melee(TestServerContext server) {
		record Weapon(Skill skill, String item) {
		}
		for (Weapon w : List.of(new Weapon(Skill.SWORDS, "iron_sword"), new Weapon(Skill.AXES, "iron_axe"), new Weapon(Skill.SPEARS, "iron_spear"),
			new Weapon(Skill.MACES, "mace"), new Weapon(Skill.TRIDENTS, "trident"))) {
			hold(server, w.item);
			reset(server);
			float novice = hit(server, 0);
			on(server, p -> {
				husks(p).getFirst().hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
				return 0;
			});
			int xp = on(server, p -> Skills.data(p).xp(w.skill));
			int others = on(server, p -> Skills.data(p).xp().size());
			level(server, w.skill, 100);
			float master = hit(server, 0);
			log(w.skill.displayName + ": 5 damage becomes " + novice + " at level 1 and " + master + " at level 100, " + xp + " XP for a husk");
			near(novice, hurt(5), w.skill + " at level 1");
			near(master, hurt(7), w.skill + " at level 100");
			check(xp == 10 && others == 1, w.skill + " must earn 10 XP and nothing else, got " + xp + " in " + others + " skills");
		}
		hold(server, "iron_sword");
		check(lesson(server, 10) == 20, "A husk at danger level X must teach twice as much");
		check(lesson(server, -1) == 1, "A husk in a farm must teach a tenth");

		// Axes
		hold(server, "iron_axe");
		perks(server, Skill.AXES, Perk.CLEAVE, Perk.CRIPPLING_BLOW);
		summon(server, 2);
		float side = on(server, p -> {
			List<Mob> husks = husks(p);
			husks.get(0).hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
			check(husks.get(0).hasEffect(MobEffects.WEAKNESS), "Crippling Blow must weaken");
			return husks.get(1).getMaxHealth() - husks.get(1).getHealth();
		});
		near(side, hurt(7 * 0.3f), "Cleave");
		perks(server, Skill.AXES, Perk.FRENZY, Perk.ARMOR_BREAKER);
		summon(server, 1);
		on(server, p -> {
			Mob husk = husks(p).getFirst();
			husk.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
			float before = Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 5);
			near(before, 7 * 1.3f, "Armor Breaker");
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(p.hasEffect(MobEffects.STRENGTH), "Frenzy must give Strength");
			p.removeAllEffects();
			return 0;
		});

		// Spears
		hold(server, "iron_spear");
		perks(server, Skill.SPEARS, Perk.FIRST_STRIKE, Perk.MOMENTUM);
		summon(server, 1);
		on(server, p -> {
			Mob husk = husks(p).getFirst();
			near(Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 5), 7 * 1.4f, "First Strike");
			husk.setHealth(10);
			near(Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 5), 7, "First Strike on a hurt enemy");
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(p.hasEffect(MobEffects.SPEED), "Momentum must give Speed");
			p.removeAllEffects();
			return 0;
		});
		perks(server, Skill.SPEARS, Perk.CAVALRY, Perk.PHALANX);
		summon(server, 1);
		on(server, p -> {
			Mob husk = husks(p).getFirst();
			near(Skills.modifyIncomingDamage(p, p.damageSources().mobAttack(husk), 10), 8, "Phalanx from the front");
			p.setYRot(180);
			near(Skills.modifyIncomingDamage(p, p.damageSources().mobAttack(husk), 10), 10, "Phalanx from behind");
			p.setYRot(0);
			return 0;
		});
		server.runCommand("summon horse 0.5 " + Y + " 0.5 {NoAI:1b,Tame:1b}");
		server.runCommand("ride @p mount @e[type=horse,limit=1]");
		on(server, p -> {
			check(p.isPassenger(), "Must ride the horse");
			near(Skills.modifyIncomingDamage(husks(p).getFirst(), p.damageSources().playerAttack(p), 5), 7 * 1.4f, "Cavalry");
			p.stopRiding();
			return 0;
		});
		server.runCommand("kill @e[type=horse]");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");

		// Maces: a smash is a hit while falling.
		hold(server, "mace");
		perks(server, Skill.MACES, Perk.HEAVY_HANDED, Perk.AFTERSHOCK);
		on(server, p -> {
			Skills.set(p, Skills.data(p).withPassed(Skill.MACES, 0));
			return 0;
		});
		summon(server, 2);
		on(server, p -> {
			List<Mob> husks = husks(p);
			p.fallDistance = 12;
			husks.get(0).hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
			p.fallDistance = 0;
			check(husks.get(0).hasEffect(MobEffects.SLOWNESS), "Heavy Handed must stagger");
			check(husks.get(1).getHealth() < husks.get(1).getMaxHealth(), "Aftershock must reach the second husk");
			check(Skills.data(p).trialCount(Skill.MACES.trials.getFirst()) == 1, "The smash must count for the trial, once");
			return 0;
		});
		perks(server, Skill.MACES, Perk.FEATHERWEIGHT, Perk.METEOR);
		summon(server, 1);
		on(server, p -> {
			Mob husk = husks(p).getFirst();
			near(Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 5), 7, "Meteor without a fall");
			p.fallDistance = 5;
			near(Skills.modifyIncomingDamage(husk, p.damageSources().playerAttack(p), 5), 7 * 1.3f, "Meteor");
			p.fallDistance = 0;
			near(Skills.modifyIncomingDamage(p, p.damageSources().fall(), 10), 5, "Featherweight");
			return 0;
		});
	}

	private static void tridents(ClientGameTestContext context, TestServerContext server) {
		hold(server, "trident");
		reset(server);
		summon(server, 1);
		server.runCommand("tp @e[type=husk] 0.5 " + Y + " 18.5");
		on(server, p -> {
			Mob husk = husks(p).getFirst();
			husk.hurtServer(p.level(), thrown(p), 6);
			SkillData d = Skills.data(p);
			check(d.xp(Skill.TRIDENTS) > 0 && d.xp(Skill.ARCHERY) == 0, "A thrown trident must train Tridents, not Archery: " + d.xp());
			return 0;
		});
		perks(server, Skill.TRIDENTS, Perk.HARPOON, Perk.TIDEWALKER);
		server.runCommand("kill @e[type=husk]");
		server.runCommand("summon husk 0.5 " + Y + " 12.5");
		context.waitTicks(3);
		double before = on(server, p -> husks(p).getFirst().getZ());
		on(server, p -> {
			husks(p).getFirst().hurtServer(p.level(), thrown(p), 2);
			return 0;
		});
		context.waitTicks(20);
		double after = on(server, p -> husks(p).getFirst().getZ());
		log("Harpoon pulled a husk from " + before + " to " + after);
		check(after < before - 3, "Harpoon must pull");
		server.runCommand("fill -2 " + (Y - 1) + " -8 2 " + (Y + 3) + " -4 stone");
		server.runCommand("fill -1 " + Y + " -7 1 " + (Y + 3) + " -5 water");
		server.runCommand("tp @p 0.5 " + Y + " -5.5 0 0");
		context.waitTicks(110);
		check(on(server, p -> p.hasEffect(MobEffects.WATER_BREATHING) && p.hasEffect(MobEffects.DOLPHINS_GRACE)), "Tidewalker must work in water");
		perks(server, Skill.TRIDENTS, Perk.SEA_HUNTER, Perk.THUNDERHEAD);
		summon(server, 1);
		on(server, p -> {
			near(Skills.modifyIncomingDamage(husks(p).getFirst(), p.damageSources().playerAttack(p), 5), 7 * 1.3f, "Sea Hunter");
			int strikes = 0;
			for (int i = 0; i < 400; i++) {
				if (Skills.modifyIncomingDamage(husks(p).getFirst(), thrown(p), 5) > 7 * 1.3f + 1) {
					strikes++;
				}
			}
			check(strikes > 30 && strikes < 95, "Thunderhead must strike 15% of the time, got " + strikes + " of 400");
			p.removeAllEffects();
			return 0;
		});
		server.runCommand("kill @e[type=lightning_bolt]");
		server.runCommand("fill -2 " + Y + " -8 2 " + (Y + 3) + " -4 air");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
	}

	private static DamageSource thrown(ServerPlayer p) {
		return p.damageSources().trident(new ThrownTrident(p.level(), p, new ItemStack(Items.TRIDENT)), p);
	}

	private static void shields(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("item replace entity @p weapon.mainhand with shield");
		perks(server, Skill.SHIELDS, Perk.SHIELD_BASH, Perk.RALLY);
		on(server, p -> {
			Skills.set(p, Skills.data(p).withXp(Skill.SHIELDS, Leveling.totalXpFor(99)));
			return 0;
		});
		int xp = on(server, p -> Skills.data(p).xp(Skill.SHIELDS));
		server.runCommand("kill @e[type=husk]");
		server.runCommand("summon husk 0.5 " + Y + " 3.5");
		context.getInput().holdKey(o -> o.keyUse);
		context.waitTicks(15);
		String blocked = on(server, p -> {
			Mob husk = husks(p).getFirst();
			husk.setHealth(20);
			p.setHealth(10);
			p.hurtServer(p.level(), p.damageSources().mobAttack(husk), 10);
			return p.getHealth() + " health, husk " + husk.getHealth() + ", XP " + (Skills.data(p).xp(Skill.SHIELDS) - xp);
		});
		TestCompat.clearToasts(context);
		context.takeScreenshot("shield");
		double z = on(server, p -> husks(p).getFirst().getZ());
		context.waitTicks(6);
		double thrown = on(server, p -> husks(p).getFirst().getZ());
		log("Blocked: " + blocked + ", thrown back from " + z + " to " + thrown);
		check(blocked.startsWith("11.0 health"), "Rally must heal half a heart: " + blocked);
		check(on(server, p -> husks(p).getFirst().getHealth()) < 17.5f, "The blow must come back: " + blocked);
		check(blocked.endsWith("XP 20"), "Blocking 10 damage is 20 XP: " + blocked);
		check(thrown > z + 0.8, "Shield Bash must throw the attacker back");

		perks(server, Skill.SHIELDS, Perk.BULWARK, Perk.ARROW_CATCHER);
		server.runCommand("kill @e[type=husk]");
		server.runCommand("summon arrow 0.5 " + (Y + 1.3) + " 6.5 {Motion:[0.0,0.1,-1.5]}");
		context.waitTicks(15);
		context.getInput().releaseKey(o -> o.keyUse);
		check(on(server, p -> p.getInventory().countItem(Items.ARROW)) == 1, "Arrow Catcher must catch the arrow");
		on(server, p -> {
			near(Skills.modifyIncomingDamage(p, p.damageSources().generic(), 10), 9, "Bulwark");
			p.setHealth(p.getMaxHealth());
			return 0;
		});
	}

	private static void exploring(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("clear @p");
		reset(server);
		String first = on(server, p -> {
			p.setAttached(Exploring.SEEN, new Exploring.Seen(Set.of(), Set.of(), Set.of(), Set.of()));
			Exploring.look(p);
			int once = Skills.data(p).xp(Skill.EXPLORATION);
			Exploring.look(p);
			return once + " " + Skills.data(p).xp(Skill.EXPLORATION) + " " + Skills.data(p).trialCount(Skill.EXPLORATION.trials.getFirst());
		});
		check(first.equals("105 105 1"), "New land and a new biome are 25 + 80 XP, once, and count for the trial. Got " + first);

		reset(server);
		float tired = hunger(context, server);
		level(server, Skill.EXPLORATION, 100);
		hunger(context, server); // uses up what is left from before
		float fresh = hunger(context, server);
		log("The same effort costs " + tired + " saturation at level 1 and " + fresh + " at level 100");
		check(fresh <= tired - 1, "Exploration must save hunger");

		// Perks. What was seen before a perk was chosen stays seen, so start blank for each discovery.
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		perks(server, Skill.EXPLORATION, Perk.FRESH_EYES, Perk.TRAILBLAZER);
		on(server, p -> {
			p.removeAllEffects();
			p.setAttached(Exploring.SEEN, new Exploring.Seen(Set.of(), Set.of(), Set.of(), Set.of()));
			Exploring.look(p);
			check(p.hasEffect(MobEffects.REGENERATION) && p.hasEffect(MobEffects.SPEED), "Trailblazer must reward a discovery");
			Skills.addXp(p, Skill.MINING, 100);
			check(Skills.data(p).xp(Skill.MINING) == 150, "Fresh Eyes must give half again as much XP");
			p.removeAllEffects();
			return 0;
		});
		perks(server, Skill.EXPLORATION, Perk.PATHFINDER, Perk.CAVE_EYES);
		context.waitTicks(15);
		double plain = on(server, p -> p.getAttributeValue(Attributes.MOVEMENT_SPEED));
		server.runCommand("setblock 0 " + (Y - 1) + " 0 cobblestone");
		context.waitTicks(15);
		double road = on(server, p -> p.getAttributeValue(Attributes.MOVEMENT_SPEED));
		check(Math.abs(road / plain - 1.2) < 0.01, "Pathfinder must be 20% faster on a road: " + plain + " and " + road);
		check(on(server, p -> !p.hasEffect(MobEffects.NIGHT_VISION)), "Cave Eyes must wait for a cave");
		server.runCommand("fill -2 " + (Y - 1) + " -2 2 " + (Y + 3) + " 2 stone hollow");
		context.waitTicks(130);
		check(on(server, p -> p.hasEffect(MobEffects.NIGHT_VISION)), "Cave Eyes must work without daylight");
	}

	/** How much saturation the same effort costs. */
	private static float hunger(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getFoodData().setFoodLevel(20);
			p.getFoodData().setSaturation(20);
			p.causeFoodExhaustion(20);
			return 0;
		});
		context.waitTicks(12);
		return on(server, p -> 20 - p.getFoodData().getSaturationLevel());
	}

	/** Walks into a real village, in the street and from the middle. */
	private static void village(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamemode spectator @p");
		BlockPos at = on(server, p -> p.level().findNearestMapStructure(StructureTags.VILLAGE, p.blockPosition(), 50, false));
		check(at != null, "No village near the start");
		server.runCommand("tp @p " + at.getX() + " 120 " + at.getZ());
		context.waitTicks(200);
		String result = on(server, p -> {
			int x = at.getX() + 3;
			int z = at.getZ() + 3;
			p.teleportTo(x + 0.5, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
			p.setGameMode(GameType.SURVIVAL);
			Skills.set(p, SkillData.EMPTY);
			p.setAttached(Exploring.SEEN, new Exploring.Seen(Set.of(), Set.of(), Set.of(), Set.of()));
			Exploring.look(p);
			int xp = Skills.data(p).xp(Skill.EXPLORATION);
			Exploring.look(p);
			check(Skills.data(p).xp(Skill.EXPLORATION) == xp, "A village must pay once");
			return xp + " " + p.getAttached(Exploring.SEEN).kinds();
		});
		log("Village at " + at.toShortString() + ": " + result);
		check(result.startsWith("255 "), "A first village is 25 + 80 + 60 + 90 XP, got " + result);
		context.waitTicks(20);
		TestCompat.clearToasts(context);
		context.takeScreenshot("discovered");
	}

	// --- Helpers ---

	/** Hits a fresh husk for 5 and returns the damage it took. */
	private static float hit(TestServerContext server, int index) {
		summon(server, 1);
		return on(server, p -> {
			Mob husk = husks(p).get(index);
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 5);
			return husk.getMaxHealth() - husk.getHealth();
		});
	}

	/** The Swords XP for a husk that fights at this danger level, or that sits in a farm if it is -1. */
	private static int lesson(TestServerContext server, int danger) {
		reset(server);
		summon(server, 1);
		return on(server, p -> {
			Mob husk = husks(p).getFirst();
			Fights.setFought(husk, danger);
			husk.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			return Skills.data(p).xp(Skill.SWORDS);
		});
	}

	/** What is left of a hit after the 2 armor every husk has. */
	private static float hurt(float damage) {
		return damage * (1 - Math.clamp(2 - damage / 2, 2 * 0.2f, 20) / 25);
	}

	private static void summon(TestServerContext server, int count) {
		server.runCommand("kill @e[type=husk]");
		for (int i = 0; i < count; i++) {
			server.runCommand("summon husk " + (0.5 + i) + " " + Y + " 3.5 {NoAI:1b}");
		}
		// They stand still for the test, but count as mobs that fight back.
		on(server, p -> {
			husks(p).forEach(h -> Fights.setFought(h, 0));
			return 0;
		});
	}

	private static List<Mob> husks(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Mob.class, new AABB(-20, Y - 5, -20, 20, Y + 10, 45),
			e -> e.isAlive() && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("husk"));
	}

	private static void hold(TestServerContext server, String item) {
		server.runCommand("item replace entity @p weapon.mainhand with " + item);
	}

	private static void reset(TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			return 0;
		});
	}

	private static void level(TestServerContext server, Skill skill, int level) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY.withPassed(skill, 4).withXp(skill, Leveling.totalXpFor(level)));
			return 0;
		});
	}

	private static void perks(TestServerContext server, Skill skill, Perk journeyman, Perk master) {
		level(server, skill, 100);
		on(server, p -> {
			Skills.set(p, Skills.data(p).withPerk(skill, 0, journeyman).withPerk(skill, 1, master));
			return 0;
		});
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void near(float value, float expected, String what) {
		check(Math.abs(value - expected) < 0.15f, what + ": expected " + expected + ", got " + value);
	}

	private static void log(String s) {
		System.out.println("[WeaponsTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
