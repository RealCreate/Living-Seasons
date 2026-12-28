package net.livingseasons.test;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.dragonarmor.DragonForgeScreen;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonElements;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonPayloads;
import net.livingseasons.dragonarmor.DragonSpoils;
import net.livingseasons.dragonarmor.DragonWings;
import net.livingseasons.dragonarmor.Dragoncraft;
import net.livingseasons.dragonarmor.Work;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Dragon armor in a real world. LS_DRAGON picks a part: forge, powers, wings, spoils, elements, looks for pictures of the seven kinds, photos for pictures of the armor, the wings and the forge, film for the
 * frames of a flight.
 */
public class DragonArmorTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final BlockPos FORGE = new BlockPos(0, Y, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String part = System.getenv().getOrDefault("LS_DRAGON", "");
		String difficulty = SeasonsConfig.INSTANCE.difficulty;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			SeasonsConfig.INSTANCE.difficulty = "cozy";
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 4000", "weather clear",
				"season set summer", "difficulty normal", "fill -14 " + (Y - 1) + " -14 14 " + (Y - 1) + " 14 end_stone_bricks", "setblock 0 " + Y + " 2 livingseasons:dragon_forge",
				"tp @p 0.5 " + Y + " 0.0 0 35", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(120);
			if (part.isEmpty() || part.equals("forge")) {
				learning(context, server);
				grafting(context, server);
				keeping(server);
			}
			if (part.isEmpty() || part.equals("powers")) {
				powers(context, server);
			}
			if (part.isEmpty() || part.equals("wings")) {
				guarding(context, server);
				flying(context, server);
			}
			if (part.isEmpty() || part.equals("spoils")) {
				spoils(context, server);
			}
			if (part.isEmpty() || part.equals("elements")) {
				climbing(context, server);
				dusting(context, server);
				elements(context, server);
				weapons(context, server);
				digging(context, server);
				brushing(context, server);
			}
			if (part.equals("looks")) {
				looks(context, server);
			}
			if (part.equals("photos")) {
				photos(context, server);
			}
			if (part.equals("film")) {
				film(context, server);
			}
		} finally {
			SeasonsConfig.INSTANCE.difficulty = difficulty;
			FilmCamera.off(context);
		}
	}

	// --- Rules ---

	/** The forge stays shut until the scroll is read, and it can be read only in the End. */
	private static void learning(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			p.getInventory().clearContent();
			return null;
		});
		context.waitTicks(5);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) == null), "The forge must stay shut for someone who has not learned the craft");
		server.runCommand("give @p livingseasons:dragon_scroll");
		read(server);
		check(!knows(server), "The scroll must not work outside the End");
		server.runCommand("execute in the_end run forceload add 0 100");
		context.waitTicks(60);
		server.runCommand("execute in the_end run fill -2 129 98 2 129 102 end_stone_bricks");
		server.runCommand("execute in the_end run tp @p 0.5 130 100.5");
		context.waitTicks(40);
		read(server);
		check(knows(server) && on(server, p -> p.getInventory().countItem(DragonArmor.SCROLL)) == 0, "Reading the scroll in the End must teach the craft and use it up");
		server.runCommand("execute in the_end run kill @e[type=!player]");
		server.runCommand("execute in overworld run tp @p 0.5 " + Y + " 0.0 0 35");
		context.waitTicks(60);
		check(knows(server), "The craft must stay learned");
	}

	private static void read(TestServerContext server) {
		on(server, p -> p.getMainHandItem().use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND));
	}

	private static boolean knows(TestServerContext server) {
		return on(server, p -> Dragoncraft.knows(Skills.data(p)));
	}

	/** What each kind of work takes, what stops it, and the order in which it opens. */
	private static void grafting(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			p.setExperienceLevels(100);
			ItemStack chest = new ItemStack(Items.DIAMOND_CHESTPLATE);
			EnchantmentHelper.updateEnchantments(chest, e -> e.set(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION), 3));
			p.getInventory().setItem(0, chest);
			p.getInventory().setItem(1, new ItemStack(Items.ELYTRA));
			p.getInventory().setItem(2, new ItemStack(Items.DIAMOND_SWORD));
			p.getInventory().setItem(3, new ItemStack(DragonArmor.WINGS));
			return null;
		});
		context.waitTicks(5);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof DragonForgeScreen), "A click must open the book of the forge");
		click(context, 300, 197);
		check(gear(server, 0).scales() == 0, "Without scales nothing may happen");
		on(server, p -> p.addItem(new ItemStack(DragonArmor.SCALE, 64)) & p.addItem(new ItemStack(DragonArmor.glue(), 16)));
		context.waitTicks(5);
		click(context, 300, 197);
		context.waitTicks(5);
		check(gear(server, 0).scales() == 1, "The button must add the first scales");
		check(have(server, DragonArmor.SCALE) == 62 && have(server, DragonArmor.glue()) == 15 && on(server, p -> p.experienceLevel) < 98, "Scales I must take 2 scales, 1 glue and 5 levels");
		check(on(server, p -> Skills.data(p).xp(Skill.DRAGONCRAFT)) > 0, "Work must give XP");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));

		ask(context, Work.SCALES, 0, 2);
		check(gear(server, 0).scales() == 1, "Scales II need level 15");
		ask(context, Work.WINGS, 0, 1);
		check(!gear(server, 0).wings(), "Wings need level 20");
		ask(context, Work.SPLIT, 0, 1);
		check(have(server, DragonArmor.SHARD) == 0, "Splitting needs level 10");
		on(server, p -> {
			Skills.set(p, craft(10));
			return null;
		});
		ask(context, Work.SPLIT, 0, 1);
		check(have(server, DragonArmor.SHARD) == 3 && have(server, DragonArmor.SCALE) == 61, "A scale must give 3 shards");
		on(server, p -> {
			Skills.set(p, craft(70));
			p.addItem(new ItemStack(DragonArmor.SHARD, 60));
			p.setExperienceLevels(300);
			p.getInventory().setItem(20, new ItemStack(Items.IRON_CHESTPLATE));
			return null;
		});
		ask(context, Work.WINGS, 20, 1);
		check(!gear(server, 20).wings() && have(server, DragonArmor.WINGS) == 1, "Wings go only on dragon armor");
		ask(context, Work.SHARDS, 0, 1);
		check(gear(server, 0).shards() == 0, "Shards go only on wings");
		for (int slot = 1; slot <= 2; slot++) {
			ask(context, Work.SCALES, slot, 1);
			check(gear(server, slot).scales() == 0, "No scales on an elytra or a sword");
		}
		ask(context, Work.SCALES, 0, 1);
		check(gear(server, 0).scales() == 1, "A late click must do nothing");
		ask(context, Work.WINGS, 0, 1);
		check(gear(server, 0).wings() && have(server, DragonArmor.WINGS) == 0, "The wings must go on");
		for (int i = 1; i <= 4; i++) {
			ask(context, Work.SCALES, 0, i);
			ask(context, Work.SHARDS, 0, i);
		}
		check(gear(server, 0).equals(new DragonGear(3, true, 3)), "Everything must go to III, not " + gear(server, 0));
		check(on(server, p -> level(p, p.getInventory().getItem(0))) == 3, "The runes must stay");
	}

	/** What is on armor stays on it when it is worked on elsewhere. */
	private static void keeping(TestServerContext server) {
		String wrong = on(server, p -> {
			StringBuilder out = new StringBuilder();
			var access = ContainerLevelAccess.create(p.level(), p.blockPosition());
			SmithingMenu smithing = new SmithingMenu(0, p.getInventory(), access);
			smithing.getSlot(0).set(new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
			smithing.getSlot(1).set(p.getInventory().getItem(0).copy());
			smithing.getSlot(2).set(new ItemStack(Items.NETHERITE_INGOT));
			smithing.createResult();
			ItemStack made = smithing.getSlot(3).getItem();
			if (!made.is(Items.NETHERITE_CHESTPLATE) || !DragonGear.of(made).equals(new DragonGear(3, true, 3)) || !made.has(DataComponents.GLIDER) || level(p, made) != 3) {
				out.append("diamond to netherite gave ").append(made).append(DragonGear.of(made)).append('\n');
			}
			GrindstoneMenu grindstone = new GrindstoneMenu(0, p.getInventory(), access);
			grindstone.getSlot(0).set(made.copy());
			ItemStack ground = grindstone.getSlot(2).getItem();
			if (ground.isEmpty() || !DragonGear.of(ground).equals(DragonGear.of(made))) {
				out.append("the grindstone gave ").append(ground).append(DragonGear.of(ground)).append('\n');
			}
			AnvilMenu anvil = new AnvilMenu(0, p.getInventory(), access);
			ItemStack worn = made.copy();
			worn.setDamageValue(200);
			anvil.getSlot(0).set(worn);
			anvil.getSlot(1).set(new ItemStack(Items.NETHERITE_INGOT));
			anvil.createResult();
			ItemStack mended = anvil.getSlot(2).getItem();
			if (mended.isEmpty() || !DragonGear.of(mended).equals(DragonGear.of(made))) {
				out.append("the anvil gave ").append(mended).append(DragonGear.of(mended)).append('\n');
			}
			for (boolean scales : new boolean[]{false, true}) {
				ItemStack a = made(Items.IRON_HELMET, scales ? 1 : 0, false, 0);
				ItemStack b = new ItemStack(Items.IRON_HELMET);
				a.setDamageValue(50);
				b.setDamageValue(50);
				var grid = CraftingInput.of(2, 1, List.of(a, b));
				boolean fits = p.level().getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, p.level()).isPresent();
				if (fits == scales) {
					out.append(scales ? "crafting two helmets into one would lose the scales\n" : "plain helmets can't be put together any more\n");
				}
			}
			return out.toString();
		});
		check(wrong.isEmpty(), wrong);
	}

	private static void powers(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			Skills.set(p, SkillData.EMPTY);
			dress(p, 0, false, 0);
			return null;
		});
		context.waitTicks(20);
		double[] plain = on(server, DragonArmorTest::body);
		float[] harmPlain = harm(context, server);
		server.runCommand("summon enderman 0.5 " + Y + " 6 {NoAI:1b,Silent:1b,Rotation:[180f,0f]}");
		server.runCommand("tp @p 0.5 " + Y + " 0 0 0");
		context.waitTicks(3);
		check(stared(server), "The enderman must mind the eyes of someone without scales");
		on(server, p -> {
			dress(p, 3, true, 3);
			return null;
		});
		context.waitTicks(20);
		check(!stared(server), "The enderman must stay calm");
		server.runCommand("kill @e[type=enderman]");
		double[] scaly = on(server, DragonArmorTest::body);
		check(near(scaly[0], plain[0] + 9) && near(scaly[1], plain[1] + 6) && near(scaly[2], plain[2] + 6), "Full dragon armor gives 9 armor, 6 toughness and 3 hearts, not " + java.util.Arrays.toString(plain) + " to " + java.util.Arrays.toString(scaly));
		float[] harm = harm(context, server);
		check(Math.abs(harm[0] / harmPlain[0] - 0.1f) < 0.04f && harmPlain[1] > 5 && harm[1] == 0 && harmPlain[2] > 0 && harm[2] == 0,
			"Fire, falls and dragon's breath: " + java.util.Arrays.toString(harmPlain) + " and with scales " + java.util.Arrays.toString(harm));

		// Eyes and ears of the helmet.
		server.runCommand("summon zombie 6.5 " + Y + " 0.5 {NoAI:1b,Silent:1b,IsBaby:0b}");
		context.getInput().holdKey(o -> o.keyShift);
		context.waitTicks(20);
		check(on(server, p -> zombie(p).hasEffect(MobEffects.GLOWING)), "Sneaking must show the monsters around");
		context.getInput().releaseKey(o -> o.keyShift);

		// The roar, once and not again right away.
		for (int i = 0; i < 2; i++) {
			server.runCommand("tp @e[type=zombie] 3.5 " + Y + " 0.5");
			server.runCommand("effect clear @e");
			context.waitTicks(22);
			on(server, p -> {
				p.setHealth(6);
				p.setInvulnerableTime(0);
				return p.hurtServer(p.level(), p.damageSources().generic(), 1);
			});
			boolean weak = on(server, p -> zombie(p).hasEffect(MobEffects.WEAKNESS));
			check(weak == (i == 0) && on(server, p -> p.hasEffect(MobEffects.STRENGTH)) == (i == 0), i == 0 ? "The armor must roar in danger" : "The roar needs a rest");
		}
		server.runCommand("kill @e[type=zombie]");
		on(server, p -> {
			p.setHealth(p.getMaxHealth());
			p.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
			return null;
		});
		context.waitTicks(20);
		check(near(on(server, DragonArmorTest::body)[2], plain[2]) && on(server, p -> p.getHealth() <= p.getMaxHealth()), "The hearts must go with the chestplate");
	}

	/** Armor, toughness and most health. */
	private static double[] body(ServerPlayer p) {
		return new double[]{p.getAttributeValue(Attributes.ARMOR), p.getAttributeValue(Attributes.ARMOR_TOUGHNESS), p.getMaxHealth()};
	}

	/** What fire, a fall from 16 blocks and dragon's breath take. */
	private static float[] harm(ClientGameTestContext context, TestServerContext server) {
		float[] out = new float[3];
		for (int i = 0; i < 3; i++) {
			int which = i;
			context.waitTicks(22);
			out[i] = on(server, p -> {
				Skills.set(p, SkillData.EMPTY);
				p.setHealth(p.getMaxHealth());
				p.setInvulnerableTime(0);
				float before = p.getHealth();
				if (which == 1) {
					p.causeFallDamage(16, 1, p.damageSources().fall());
				} else {
					p.hurtServer(p.level(), which == 0 ? p.damageSources().inFire() : p.damageSources().dragonBreath(), 10);
				}
				float lost = before - p.getHealth();
				p.setHealth(p.getMaxHealth());
				return lost;
			});
		}
		return out;
	}

	private static boolean stared(TestServerContext server) {
		return on(server, p -> {
			var enderman = p.level().getEntitiesOfClass(Enderman.class, p.getBoundingBox().inflate(12)).getFirst();
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, enderman.getEyePosition());
			try {
				var method = Enderman.class.getDeclaredMethod("isBeingStaredBy", net.minecraft.world.entity.player.Player.class);
				method.setAccessible(true);
				return (boolean) method.invoke(enderman, p);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	private static LivingEntity zombie(ServerPlayer p) {
		return p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(16)).getFirst();
	}

	/** Folded wings stop arrows from behind, wrapped ones from every side, until they are tired. */
	private static void guarding(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			dress(p, 1, true, 0);
			return null;
		});
		server.runCommand("setblock 0 " + Y + " 2 air");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		context.waitTicks(20);
		context.waitTicks(160);
		check(on(server, p -> DragonWings.state(p).guard()) == 3, "Rested wings must hold 3 arrows");
		check(shoot(context, server, 1) > 0, "An arrow from the front must hit");
		check(shoot(context, server, -1) == 0, "An arrow from behind must be stopped");
		context.getInput().holdKey(o -> o.keyShift);
		context.waitTicks(10);
		check(shoot(context, server, 1) == 0, "Wrapped wings must stop an arrow from the front");
		on(server, p -> {
			p.setAttached(DragonWings.STATE, new net.livingseasons.dragonarmor.WingState(3, 0, 0, 0));
			return null;
		});
		check(shoot(context, server, 1) > 0, "Tired wings must let arrows through");
		context.getInput().releaseKey(o -> o.keyShift);

		// Shards III send the arrow back.
		on(server, p -> {
			p.setItemSlot(EquipmentSlot.CHEST, made(Items.NETHERITE_CHESTPLATE, 1, true, 3));
			return null;
		});
		server.runCommand("summon skeleton 0.5 " + Y + " -9.5 {NoAI:1b,Silent:1b,equipment:{head:{id:iron_helmet}}}");
		context.waitTicks(120);
		float before = on(server, p -> skeleton(p).getHealth());
		check(shoot(context, server, -1) == 0, "Shards must stop an arrow too");
		context.waitTicks(20);
		check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.skeleton.Skeleton.class, p.getBoundingBox().inflate(20)).stream().allMatch(s -> s.getHealth() < before)),
			"The arrow must fly back to the skeleton");
		server.runCommand("kill @e[type=skeleton]");
		server.runCommand("kill @e[type=arrow]");
	}

	private static LivingEntity skeleton(ServerPlayer p) {
		return p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.skeleton.Skeleton.class, p.getBoundingBox().inflate(20)).getFirst();
	}

	/** Shoots an arrow at the player along z, from the front (1) or from behind (-1), and returns the health it takes. */
	private static float shoot(ClientGameTestContext context, TestServerContext server, int side) {
		float before = on(server, p -> {
			p.setHealth(p.getMaxHealth());
			p.setInvulnerableTime(0);
			Arrow arrow = new Arrow(p.level(), 0.5, Y + 1.1, 0.5 + side * 5, new ItemStack(Items.ARROW), null);
			p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.skeleton.Skeleton.class, p.getBoundingBox().inflate(20)).forEach(arrow::setOwner);
			arrow.setBaseDamage(4);
			arrow.setDeltaMovement(0, 0.05, -side * 1.6);
			p.level().addFreshEntity(arrow);
			return p.getHealth();
		});
		context.waitTicks(8);
		float lost = before - on(server, p -> p.getHealth());
		context.waitTicks(14);
		return lost;
	}

	/** The keys a player uses: a leap from the ground, a glide, and a wingbeat in the air. */
	private static void flying(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			dress(p, 1, true, 0);
			return null;
		});
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 -60");
		context.waitTicks(170);
		check(on(server, p -> DragonWings.state(p).beats()) == 3, "Rested wings must have 3 beats");
		context.getInput().holdKey(o -> o.keyShift);
		context.waitTicks(5);
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(3);
		context.getInput().releaseKey(o -> o.keyShift);
		context.waitTicks(14);
		context.runOnClient(mc -> mc.player.setXRot(0));
		check(on(server, p -> p.getY()) > Y + 5 && on(server, p -> DragonWings.flying(p)), "Take-off must carry the player up and into a glide, not to " + on(server, p -> p.getY() + " " + p.isFallFlying()));
		check(on(server, p -> DragonWings.state(p).beats()) == 2, "Take-off must take a beat");
		context.getInput().releaseKey(o -> o.keyJump);
		context.waitTicks(4);
		double speed = context.computeOnClient(mc -> mc.player.getDeltaMovement().horizontalDistance());
		int wear = on(server, p -> p.getItemBySlot(EquipmentSlot.CHEST).getDamageValue());
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(3);
		context.getInput().releaseKey(o -> o.keyJump);
		double after = context.computeOnClient(mc -> mc.player.getDeltaMovement().horizontalDistance());
		check(after > speed + 0.25 && on(server, p -> DragonWings.state(p).beats()) == 1, "A beat must push ahead: " + speed + " to " + after);
		server.runCommand("tp @p 0.5 " + (Y + 60) + " 0.5 0 0");
		context.waitTicks(45);
		check(on(server, p -> p.getItemBySlot(EquipmentSlot.CHEST).getDamageValue()) == wear, "Flying must not wear out the chestplate");
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		context.waitTicks(20);
	}

	private static void spoils(ClientGameTestContext context, TestServerContext server) {
		String wrong = on(server, p -> {
			StringBuilder out = new StringBuilder();
			p.getInventory().clearContent();
			DragonSpoils.reward(p, 1f);
			int first = p.getInventory().countItem(DragonArmor.SCALE);
			if (first != 8) {
				out.append("the first dragon gave ").append(first).append('\n');
			}
			int wings = p.getInventory().countItem(DragonArmor.WINGS);
			if (wings != 1) {
				out.append("the first dragon gave ").append(wings).append(" wings\n");
			}
			int dry = 0;
			for (int i = 0; i < 60; i++) {
				p.getInventory().clearContent();
				DragonSpoils.reward(p, 1f);
				int scales = p.getInventory().countItem(DragonArmor.SCALE);
				dry = p.getInventory().countItem(DragonArmor.WINGS) > 0 ? 0 : dry + 1;
				if (scales < 6 || scales > 9 || dry >= 4) {
					out.append("a dragon gave ").append(scales).append(" scales, dry ").append(dry).append('\n');
				}
			}
			p.getInventory().clearContent();
			return out.toString();
		});
		check(wrong.isEmpty(), wrong);
		// A real dragon, killed by the player.
		server.runCommand("summon ender_dragon 0.5 " + (Y + 20) + " 30 {NoAI:1b,Silent:1b}");
		context.waitTicks(5);
		on(server, p -> {
			var dragon = p.level().getEntitiesOfClass(EnderDragon.class, p.getBoundingBox().inflate(80)).getFirst();
			return dragon.hurt(p.level(), dragon.head, p.damageSources().playerAttack(p), 5000);
		});
		context.waitTicks(10);
		int scales = have(server, DragonArmor.SCALE);
		check(scales >= 6 && scales <= 9, "A killed dragon must give its scales once, not " + scales);
		server.runCommand("kill @e[type=!player]");
		// A hundred hours in the air.
		int shed = on(server, p -> {
			var parrot = net.minecraft.world.entity.EntityTypes.PARROT.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			parrot.setPos(p.position());
			for (int i = 0; i < 7_200_000; i++) {
				DragonSpoils.shed(parrot);
			}
			return p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(6), e -> e.getItem().is(DragonArmor.SCALE)).stream().mapToInt(e -> e.getItem().getCount()).sum();
		});
		check(shed > 60 && shed < 145, "A dragon must lose about one scale per hour in the air, not " + shed + " in 100 hours");
		server.runCommand("kill @e[type=item]");
	}

	// --- The seven kinds and the elder dragon ---

	private static DragonEssence essence(TestServerContext server, int slot) {
		return on(server, p -> DragonEssence.of(p.getInventory().getItem(slot)));
	}

	/** Scales of the Ender Dragon first, then the seven kinds, each harder than the last, then the elder dragon. */
	private static void climbing(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("setblock 0 " + Y + " 2 livingseasons:dragon_forge");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		on(server, p -> {
			p.getInventory().clearContent();
			Skills.set(p, craft(75));
			p.setExperienceLevels(1000);
			p.getInventory().setItem(0, made(Items.DIAMOND_HELMET, 2, false, 0));
			for (DragonKind kind : DragonKind.values()) {
				p.addItem(new ItemStack(DragonArmor.SCALES.get(kind), 64));
			}
			p.addItem(new ItemStack(DragonArmor.ELDER_SCALE, 20));
			p.addItem(new ItemStack(DragonArmor.glue(), 64));
			return null;
		});
		context.waitTicks(3);
		ask(context, Work.ELEMENT, DragonKind.EMBER, 0, 1);
		check(essence(server, 0).isEmpty(), "Scales of the kinds need dragon scales III first");
		on(server, p -> {
			p.getInventory().setItem(0, made(Items.DIAMOND_HELMET, 3, false, 0));
			return null;
		});
		ask(context, Work.ELDER, null, 0, 1);
		check(essence(server, 0).isEmpty(), "Elder scales need all seven kinds first");
		int spent = 0;
		for (DragonKind kind : DragonKind.values()) {
			ask(context, Work.ELEMENT, kind, 0, kind.ordinal() + 1);
			check(essence(server, 0).size() == kind.ordinal() + 1, kind + " must go on");
			int took = 64 - have(server, DragonArmor.SCALES.get(kind));
			check(took >= spent, "Each kind must take at least as much as the one before");
			spent = took;
		}
		ask(context, Work.ELEMENT, DragonKind.VOID, 0, 1);
		check(have(server, DragonArmor.SCALES.get(DragonKind.VOID)) == 62, "The same kind does not go on twice");
		ask(context, Work.ELDER, null, 0, 1);
		check(!essence(server, 0).elder(), "Elder scales need Dragoncraft 90");
		on(server, p -> {
			Skills.set(p, craft(90));
			return null;
		});
		ask(context, Work.ELDER, null, 0, 1);
		check(essence(server, 0).elder() && have(server, DragonArmor.ELDER_SCALE) == 4, "16 elder scales must go on");
		check(on(server, p -> p.getInventory().getItem(0).has(DataComponents.UNBREAKABLE)), "Elder armor must not break");
	}

	/** Scales to shards to dust, and dust into tools, two kinds at most. */
	private static void dusting(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			Skills.set(p, craft(40));
			p.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
			p.getInventory().setItem(1, new ItemStack(DragonArmor.SCALES.get(DragonKind.EMBER), 10));
			p.getInventory().setItem(2, new ItemStack(DragonArmor.DUSTS.get(DragonKind.FROST), 64));
			p.getInventory().setItem(3, new ItemStack(DragonArmor.DUSTS.get(DragonKind.TIDE), 64));
			p.getInventory().setItem(4, new ItemStack(DragonArmor.glue(), 64));
			return null;
		});
		ask(context, Work.SPLIT, DragonKind.EMBER, 0, 1);
		check(have(server, DragonArmor.SHARDS.get(DragonKind.EMBER)) == 3 && have(server, DragonArmor.SCALES.get(DragonKind.EMBER)) == 9, "One scale must give three shards of its kind");
		ask(context, Work.SPLIT, DragonKind.EMBER, 0, 64);
		ask(context, Work.GRIND, DragonKind.EMBER, 0, 64);
		check(have(server, DragonArmor.DUSTS.get(DragonKind.EMBER)) == 60 && have(server, DragonArmor.SHARDS.get(DragonKind.EMBER)) == 0, "Ten scales must give 60 dust");
		ask(context, Work.INFUSE, DragonKind.EMBER, 0, 1);
		ask(context, Work.INFUSE, DragonKind.EMBER, 0, 2);
		check(essence(server, 0).level(DragonKind.EMBER) == 2, "Dust must go in up to II");
		ask(context, Work.INFUSE, DragonKind.EMBER, 0, 3);
		check(essence(server, 0).level(DragonKind.EMBER) == 2, "Dust III needs level 60");
		ask(context, Work.INFUSE, DragonKind.FROST, 0, 1);
		check(!essence(server, 0).has(DragonKind.FROST), "A second kind needs level 50");
		on(server, p -> {
			Skills.set(p, craft(60));
			return null;
		});
		ask(context, Work.INFUSE, DragonKind.FROST, 0, 1);
		check("ember_frost".equals(essence(server, 0).fusion()), "Two kinds must fuse");
		ask(context, Work.INFUSE, DragonKind.TIDE, 0, 1);
		check(essence(server, 0).size() == 3, "A third kind needs level 55 and has it");
		ask(context, Work.ELDER, null, 0, 1);
		check(!essence(server, 0).elder(), "Elder scales need all seven kinds first");
		ask(context, Work.SCRAPE, DragonKind.TIDE, 0, 1);
		ask(context, Work.SCRAPE, DragonKind.FROST, 0, 1);
		check(essence(server, 0).size() == 1 && essence(server, 0).level(DragonKind.EMBER) == 2, "Scraping must take off one kind");
		on(server, p -> {
			p.getInventory().clearContent();
			Skills.set(p, craft(89));
			p.setExperienceLevels(100);
			p.getInventory().setItem(0, dusted(Items.DIAMOND_SWORD, 3, DragonKind.values()));
			p.getInventory().setItem(1, new ItemStack(DragonArmor.ELDER_SCALE, 32));
			p.getInventory().setItem(2, new ItemStack(DragonArmor.glue(), 64));
			return null;
		});
		ask(context, Work.ELDER, null, 0, 1);
		check(!essence(server, 0).elder(), "An elder sword needs level 90");
		on(server, p -> {
			Skills.set(p, craft(90));
			return null;
		});
		ask(context, Work.ELDER, null, 0, 1);
		check(essence(server, 0).elder() && have(server, DragonArmor.ELDER_SCALE) == 16, "Elder scales must go on a sword with all seven kinds");
		ask(context, Work.SCRAPE, DragonKind.TIDE, 0, 3);
		check(essence(server, 0).whole(), "Nothing comes off an elder sword");
	}

	private static void wear(ServerPlayer p, boolean elder, DragonKind... kinds) {
		for (Item item : new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}) {
			ItemStack s = with(made(item, 3, false, 0), elder, kinds);
			p.setItemSlot(DragonGear.slot(s), s);
		}
	}

	private static ItemStack with(ItemStack s, boolean elder, DragonKind... kinds) {
		for (DragonKind kind : kinds) {
			DragonArmor.apply(s, Work.ELEMENT, kind);
		}
		if (elder) {
			DragonArmor.apply(s, Work.ELDER, null);
		}
		return s;
	}

	private static float hit(ClientGameTestContext context, TestServerContext server, Function<ServerPlayer, net.minecraft.world.damagesource.DamageSource> source, float amount) {
		context.waitTicks(22);
		return on(server, p -> {
			p.setHealth(p.getMaxHealth());
			p.setInvulnerableTime(0);
			float before = p.getHealth();
			p.hurtServer(p.level(), source.apply(p), amount);
			float lost = before - p.getHealth();
			p.setHealth(p.getMaxHealth());
			return lost;
		});
	}

	private static void elements(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			Skills.set(p, SkillData.EMPTY);
			wear(p, false);
			return null;
		});
		context.waitTicks(20);
		float[] ender = {hit(context, server, p -> p.damageSources().magic(), 8), hit(context, server, p -> p.damageSources().generic(), 10)};
		on(server, p -> {
			wear(p, false, DragonKind.values());
			return null;
		});
		context.waitTicks(20);
		float[] seven = {hit(context, server, p -> p.damageSources().magic(), 8), hit(context, server, p -> p.damageSources().generic(), 10), hit(context, server, p -> p.damageSources().wither(), 8),
			hit(context, server, p -> p.damageSources().drown(), 8)};
		check(seven[0] < ender[0] * 0.3f && seven[1] < ender[1] * 0.8f && seven[2] == 0 && seven[3] == 0, "Seven kinds must guard: " + java.util.Arrays.toString(ender) + " to " + java.util.Arrays.toString(seven));
		check(on(server, DragonElements::full).size() == 7, "All seven must be whole");
		float hearts = on(server, p -> p.getMaxHealth());
		on(server, p -> {
			p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 200));
			p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.BLINDNESS, 200));
			p.igniteForSeconds(8);
			return null;
		});
		context.waitTicks(3);
		check(on(server, p -> !p.hasEffect(MobEffects.POISON) && !p.hasEffect(MobEffects.BLINDNESS) && !p.isOnFire()), "Poison, blindness and fire must not stay");
		on(server, p -> {
			wear(p, true, DragonKind.values());
			return null;
		});
		context.waitTicks(20);
		float elder = hit(context, server, p -> p.damageSources().generic(), 10);
		check(elder < seven[1] * 0.7f && near(on(server, p -> p.getMaxHealth()), hearts + 8), "Elder armor must beat all others: " + seven[1] + " to " + elder + ", most health " + on(server, p -> p.getMaxHealth()));
		// A blow that would kill.
		for (int i = 0; i < 2; i++) {
			context.waitTicks(22);
			// The advancement for the first time gives totems, and one in the hand would save the player too.
			server.runCommand("clear @p totem_of_undying");
			boolean alive = on(server, p -> {
				p.setHealth(1);
				p.setInvulnerableTime(0);
				p.removeAllEffects();
				p.hurtServer(p.level(), p.damageSources().generic(), 500);
				return p.isAlive();
			});
			check(alive == (i == 0), i == 0 ? "Elder armor must save its wearer" : "But only once in a while");
		}
		context.waitTicks(20);
		context.runOnClient(mc -> mc.player.respawn());
		context.waitTicks(20);
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
		server.runCommand("kill @e[type=item]");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		context.waitTicks(40);
	}

	private static ItemStack dusted(Item item, int level, DragonKind... kinds) {
		ItemStack s = new ItemStack(item);
		for (DragonKind kind : kinds) {
			for (int i = 0; i < level; i++) {
				DragonArmor.apply(s, Work.INFUSE, kind);
			}
		}
		return s;
	}

	private static ItemStack elder(Item item) {
		ItemStack s = dusted(item, 3, DragonKind.values());
		DragonArmor.apply(s, Work.ELDER, null);
		return s;
	}

	private static void weapons(ClientGameTestContext context, TestServerContext server) {
		float[] lost = new float[2];
		for (int i = 0; i < 2; i++) {
			int which = i;
			server.runCommand("kill @e[type=!player]");
			server.runCommand("summon zombie 0.5 " + Y + " -3 {NoAI:1b,Silent:1b,IsBaby:0b,attributes:[{id:max_health,base:400}],Health:400f}");
			server.runCommand("summon zombie 2.0 " + Y + " -3 {NoAI:1b,Silent:1b,IsBaby:0b,attributes:[{id:max_health,base:400}],Health:400f}");
			on(server, p -> {
				p.getInventory().clearContent();
				Skills.set(p, SkillData.EMPTY);
				p.setItemSlot(EquipmentSlot.MAINHAND, which == 0 ? new ItemStack(Items.DIAMOND_SWORD) : dusted(Items.DIAMOND_SWORD, 3, DragonKind.VOID, DragonKind.EMBER));
				return null;
			});
			context.waitTicks(20);
			for (int k = 0; k < 5; k++) {
				context.waitTicks(12);
				float took = on(server, p -> {
					LivingEntity z = near(p);
					float before = z.getHealth();
					z.setInvulnerableTime(0);
					z.hurtServer(p.level(), p.damageSources().playerAttack(p), 7);
					return before - z.getHealth();
				});
				lost[which] = k == 0 ? took : lost[which];
			}
		}
		check(lost[1] > lost[0] * 1.5f, "Dust must make a sword stronger: " + lost[0] + " to " + lost[1]);
		check(on(server, p -> near(p).isOnFire()), "Ember must burn");
		check(on(server, p -> p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(16)).stream().allMatch(z -> z.getHealth() < 395)), "The fifth hit of a fusion must burst over the others");
		server.runCommand("kill @e[type=!player]");
	}

	private static LivingEntity near(ServerPlayer p) {
		return p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(16)).stream().min(java.util.Comparator.comparingDouble(z -> Math.abs(z.getX() - 0.5))).orElseThrow();
	}

	private static void digging(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("setblock 1 " + Y + " 1 iron_ore");
		server.runCommand("setblock 1 " + (Y - 1) + " 1 lava");
		String got = on(server, p -> {
			p.getInventory().clearContent();
			p.setItemSlot(EquipmentSlot.MAINHAND, dusted(Items.DIAMOND_PICKAXE, 3, DragonKind.EMBER, DragonKind.VOID));
			p.gameMode.destroyBlock(new BlockPos(1, Y, 1));
			return p.getInventory().countItem(Items.IRON_INGOT) + " " + p.getInventory().countItem(Items.RAW_IRON);
		});
		check(got.equals("1 0"), "Ember must smelt and void must gather, got " + got);
		server.runCommand("setblock 1 " + Y + " 1 stone");
		check(on(server, p -> {
			p.setItemSlot(EquipmentSlot.MAINHAND, dusted(Items.DIAMOND_PICKAXE, 1, DragonKind.FROST));
			p.gameMode.destroyBlock(new BlockPos(1, Y, 1));
			return p.level().getBlockState(new BlockPos(1, Y - 1, 1)).is(net.minecraft.world.level.block.Blocks.OBSIDIAN);
		}), "Frost must harden lava");
		server.runCommand("setblock 1 " + (Y - 1) + " 1 end_stone_bricks");
		on(server, p -> {
			ItemStack s = dusted(Items.DIAMOND_PICKAXE, 3, DragonKind.BLOOM);
			s.setDamageValue(100);
			p.setItemSlot(EquipmentSlot.MAINHAND, s);
			return null;
		});
		context.waitTicks(125);
		check(on(server, p -> p.getMainHandItem().getDamageValue()) < 100, "Bloom must mend");
		// An elder pickaxe takes a wall of nine, but not what is much harder or holds something.
		for (boolean sneak : new boolean[]{false, true}) {
			server.runCommand("fill -1 " + Y + " 3 1 " + (Y + 2) + " 4 stone");
			server.runCommand("setblock 1 " + (Y + 2) + " 3 obsidian");
			server.runCommand("setblock -1 " + Y + " 3 chest");
			int left = on(server, p -> {
				p.setItemSlot(EquipmentSlot.MAINHAND, elder(Items.DIAMOND_PICKAXE));
				p.setYRot(0);
				p.setXRot(0);
				p.setShiftKeyDown(sneak);
				p.gameMode.destroyBlock(new BlockPos(0, Y + 1, 3));
				p.setShiftKeyDown(false);
				int n = 0;
				for (BlockPos at : BlockPos.betweenClosed(-1, Y, 3, 1, Y + 2, 4)) {
					n += p.level().getBlockState(at).isAir() ? 0 : 1;
				}
				return n;
			});
			check(left == (sneak ? 17 : 11), "An elder pickaxe must dig " + (sneak ? "one block" : "seven of nine blocks") + ", left " + left + " of 18");
		}
		server.runCommand("fill -1 " + Y + " 3 1 " + (Y + 2) + " 4 air");
	}

	private static void brushing(ClientGameTestContext context, TestServerContext server) {
		int[] got = on(server, p -> {
			p.getInventory().clearContent();
			Dragon d = (Dragon) Dragons.DRAGON.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			d.setPos(p.position().add(0, 0, -6));
			d.setKind(DragonKind.TIDE);
			d.setGrowth(1);
			d.tame(p);
			p.level().addFreshEntity(d);
			p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BRUSH));
			int[] out = new int[3];
			var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
			d.mobInteract(p, hand);
			out[0] = p.getInventory().countItem(DragonArmor.SCALES.get(DragonKind.TIDE));
			d.setMolt(0);
			d.mobInteract(p, hand);
			out[1] = p.getInventory().countItem(DragonArmor.SCALES.get(DragonKind.TIDE));
			d.mobInteract(p, hand);
			out[2] = p.getInventory().countItem(DragonArmor.SCALES.get(DragonKind.TIDE));
			d.discard();
			return out;
		});
		check(got[0] == 0 && got[1] >= 1 && got[1] <= 2 && got[2] == got[1], "A brush must take loose scales once: " + java.util.Arrays.toString(got));
	}

	/** Pictures: the ladder of armor, glowing tools, and both pages of the forge. */
	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1600, 900);
		context.runOnClient(mc -> mc.options.gamma().set(0.7));
		server.runCommand("setblock 0 " + Y + " 2 air");
		server.runCommand("tp @p 0.5 " + Y + " 1.8 0 10");
		server.runCommand("gamemode creative @p");
		context.waitTicks(20);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		DragonKind[] all = DragonKind.values();
		DragonKind[][] rows = {{DragonKind.EMBER}, {DragonKind.FROST}, {DragonKind.BLOOM}, {DragonKind.SUN}, {DragonKind.SOUL}, {DragonKind.TIDE}, {DragonKind.VOID}};
		stands(server, rows, 0, 0);
		context.waitTicks(20);
		shot(context, "looks_kinds");
		server.runCommand("kill @e[type=armor_stand]");
		stands(server, rows, 0, 145);
		context.waitTicks(20);
		shot(context, "looks_kinds_back");
		server.runCommand("kill @e[type=armor_stand]");
		stands(server, new DragonKind[][]{{}, {DragonKind.EMBER}, {DragonKind.EMBER, DragonKind.FROST, DragonKind.SUN}, all, all}, 1, 0);
		context.waitTicks(20);
		shot(context, "looks_ladder");
		server.runCommand("time set midnight");
		context.waitTicks(20);
		shot(context, "looks_ladder_night");
		server.runCommand("kill @e[type=armor_stand]");
		on(server, p -> {
			wear(p, true, all);
			ItemStack chest = with(made(Items.NETHERITE_CHESTPLATE, 3, true, 3), true, all);
			p.setItemSlot(EquipmentSlot.CHEST, chest);
			p.setItemSlot(EquipmentSlot.MAINHAND, dusted(Items.NETHERITE_SWORD, 3, DragonKind.EMBER, DragonKind.FROST));
			return null;
		});
		server.runCommand("tp @p 0.5 " + Y + " 4 0 0");
		context.waitTicks(20);
		for (int yaw : new int[]{180, 215, 30}) {
			FilmCamera.set(context, yaw, 8, 2.6f);
			context.waitTicks(2);
			shot(context, "looks_elder_" + yaw);
		}
		// Flames that move, with the time in the name, for a clip.
		on(server, p -> {
			wear(p, false, DragonKind.EMBER);
			p.setItemSlot(EquipmentSlot.MAINHAND, dusted(Items.NETHERITE_SWORD, 3, DragonKind.EMBER));
			return null;
		});
		context.getInput().resizeWindow(800, 800);
		context.waitTicks(20);
		FilmCamera.set(context, 215, 8, 2.6f);
		context.waitTicks(2);
		for (int i = 0; i < 30; i++) {
			shot(context, "film_" + net.minecraft.util.Util.getMillis());
		}
		context.getInput().resizeWindow(1600, 900);
		server.runCommand("time set noon");
		on(server, p -> {
			wear(p, true, all);
			p.setItemSlot(EquipmentSlot.CHEST, with(made(Items.NETHERITE_CHESTPLATE, 3, true, 3), true, all));
			return null;
		});
		FilmCamera.off(context);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		// Swords of every level and with one dragon more each, then other tools, side by side.
		DragonKind[] all7 = DragonKind.values();
		List<List<ItemStack>> walls = new ArrayList<>();
		List<ItemStack> swords = new ArrayList<>();
		for (int l = 1; l <= 3; l++) {
			for (DragonKind kind : all7) {
				swords.add(dusted(Items.DIAMOND_SWORD, l, kind));
			}
		}
		for (int n = 2; n <= 7; n++) {
			swords.add(dusted(Items.DIAMOND_SWORD, 3, java.util.Arrays.copyOf(all7, n)));
		}
		swords.add(elder(Items.NETHERITE_SWORD));
		walls.add(swords);
		List<ItemStack> tools7 = new ArrayList<>();
		for (Item item : new Item[]{Items.NETHERITE_AXE, Items.DIAMOND_PICKAXE, Items.IRON_SHOVEL, Items.DIAMOND_HOE, Items.MACE, Items.TRIDENT, Items.BOW}) {
			tools7.add(dusted(item, 3, DragonKind.EMBER));
		}
		for (Item item : new Item[]{Items.NETHERITE_AXE, Items.DIAMOND_PICKAXE, Items.IRON_SHOVEL, Items.NETHERITE_SPEAR, Items.MACE, Items.CROSSBOW, Items.BOW}) {
			tools7.add(dusted(item, 3, DragonKind.FROST, DragonKind.BLOOM));
		}
		for (Item item : new Item[]{Items.NETHERITE_AXE, Items.NETHERITE_PICKAXE, Items.NETHERITE_SHOVEL, Items.NETHERITE_SPEAR, Items.MACE, Items.TRIDENT, Items.BOW}) {
			tools7.add(elder(item));
		}
		walls.add(tools7);
		for (int w = 0; w < walls.size(); w++) {
			List<ItemStack> wall = walls.get(w);
			server.runCommand("fill -5 " + Y + " 6 5 " + (Y + 7) + " 6 black_concrete");
			on(server, p -> {
				for (int i = 0; i < wall.size(); i++) {
					var frame = new net.minecraft.world.entity.decoration.GlowItemFrame(p.level(), new BlockPos(3 - i % 7, Y + 4 - i / 7, 5), net.minecraft.core.Direction.NORTH);
					frame.setInvisible(true);
					frame.setItem(wall.get(i), false);
					p.level().addFreshEntity(frame);
				}
				p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
				return null;
			});
			server.runCommand("tp @p 0.5 " + (Y + 1) + " 1.4 0 0");
			server.runCommand("setblock 0 " + Y + " 1 barrier");
			context.runOnClient(mc -> mc.gui.hud.toggle());
			context.waitTicks(20);
			shot(context, "looks_wall_" + w);
			context.runOnClient(mc -> mc.gui.hud.toggle());
			server.runCommand("kill @e[type=glow_item_frame]");
			server.runCommand("kill @e[type=item]");
		}
		server.runCommand("setblock 0 " + Y + " 1 air");
		server.runCommand("fill -5 " + Y + " 6 5 " + (Y + 7) + " 6 air");
		server.runCommand("tp @p 0.5 " + Y + " 4 0 0");
		on(server, p -> {
			p.setItemSlot(EquipmentSlot.MAINHAND, elder(Items.NETHERITE_SWORD));
			return null;
		});
		context.runOnClient(mc -> mc.gui.hud.toggle());
		context.waitTicks(20);
		FilmCamera.set(context, 215, 8, 2.6f);
		context.waitTicks(2);
		shot(context, "looks_elder_sword");
		FilmCamera.off(context);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		DragonKind[][] pairs = {{DragonKind.EMBER, DragonKind.FROST}, {DragonKind.SOUL, DragonKind.VOID}, {DragonKind.SUN}, {DragonKind.BLOOM, DragonKind.TIDE}};
		Item[] tools = {Items.DIAMOND_SWORD, Items.NETHERITE_AXE, Items.IRON_PICKAXE, Items.BOW};
		for (int i = 0; i < 4; i++) {
			int k = i;
			on(server, p -> {
				p.setItemSlot(EquipmentSlot.MAINHAND, dusted(tools[k], 3, pairs[k]));
				return null;
			});
			context.waitTicks(20);
			shot(context, "looks_tool_" + i);
		}

		server.runCommand("setblock 0 " + Y + " 2 livingseasons:dragon_forge");
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		on(server, p -> {
			Skills.set(p, craft(72));
			p.setExperienceLevels(64);
			p.getInventory().clearContent();
			p.setItemSlot(EquipmentSlot.HEAD, with(made(Items.NETHERITE_HELMET, 3, false, 0), true, all));
			p.setItemSlot(EquipmentSlot.CHEST, with(made(Items.NETHERITE_CHESTPLATE, 3, true, 2), false, DragonKind.EMBER, DragonKind.FROST, DragonKind.SOUL));
			p.setItemSlot(EquipmentSlot.LEGS, with(made(Items.DIAMOND_LEGGINGS, 3, false, 0), false, all));
			p.setItemSlot(EquipmentSlot.FEET, made(Items.DIAMOND_BOOTS, 2, false, 0));
			var inv = p.getInventory();
			inv.setItem(0, inv.getItem(0));
			inv.setItem(0, dusted(Items.NETHERITE_SWORD, 2, DragonKind.EMBER, DragonKind.FROST));
			inv.setItem(1, dusted(Items.DIAMOND_PICKAXE, 1, DragonKind.SUN));
			inv.setItem(2, new ItemStack(Items.NETHERITE_AXE));
			inv.setItem(3, new ItemStack(Items.BOW));
			inv.setItem(4, dusted(Items.DIAMOND_SWORD, 3, all));
			inv.setItem(5, elder(Items.NETHERITE_SWORD));
			int at = 9;
			for (DragonKind kind : all) {
				inv.setItem(at++, new ItemStack(DragonArmor.SCALES.get(kind), 3 + kind.ordinal() * 2));
				inv.setItem(at++, new ItemStack(DragonArmor.SHARDS.get(kind), 30 - kind.ordinal() * 4));
				if (kind != DragonKind.TIDE) {
					inv.setItem(at++, new ItemStack(DragonArmor.DUSTS.get(kind), 24 + kind.ordinal()));
				}
			}
			inv.setItem(at++, new ItemStack(DragonArmor.SCALE, 14));
			inv.setItem(at++, new ItemStack(DragonArmor.SHARD, 9));
			inv.setItem(at++, new ItemStack(DragonArmor.ELDER_SCALE, 10));
			inv.setItem(at, new ItemStack(DragonArmor.glue(), 12));
			inv.setSelectedSlot(0);
			p.inventoryMenu.broadcastChanges();
			return null;
		});
		context.waitTicks(20);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof DragonForgeScreen), "The forge must open");
		hover(context, 200, 3);
		shot(context, "looks_forge_sword");
		click(context, 28 + 27, 51);
		hover(context, 200, 3);
		shot(context, "looks_forge_chest");
		click(context, 218, 196);
		hover(context, 200, 3);
		shot(context, "looks_forge_shards");
		click(context, 28 + 54, 51);
		hover(context, 200, 3);
		shot(context, "looks_forge_elder");
		click(context, 28, 51);
		hover(context, 200, 3);
		shot(context, "looks_forge_elder_done");
		hover(context, 28 + 54, 51);
		shot(context, "looks_forge_tooltip");
		click(context, 55, 193);
		hover(context, 200, 3);
		shot(context, "looks_forge_mill");
		click(context, 28 + 54, 105);
		context.waitTicks(5);
		shot(context, "looks_forge_seven");
		click(context, 28, 132);
		context.waitTicks(5);
		shot(context, "looks_forge_elder_sword");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		context.waitTicks(5);
		shot(context, "looks_inventory");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** Armor stands next to each other, with these kinds on their armor. The last few also wear the scales of the elder dragon. */
	private static void stands(TestServerContext server, DragonKind[][] rows, int elders, int turn) {
		for (int i = 0; i < rows.length; i++) {
			int k = i;
			String tag = "look" + i;
			server.runCommand("summon armor_stand " + (0.5 - (i - (rows.length - 1) / 2.0) * 1.7) + " " + Y + " 6 {ShowArms:1b,NoBasePlate:1b,Rotation:[" + (180 + turn + (i - rows.length / 2) * -8) + "f,0f],Tags:[\"" + tag + "\"]}");
			on(server, p -> {
				p.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(20), a -> a.entityTags().contains(tag)).forEach(a -> {
					for (Item item : new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}) {
						ItemStack s = with(made(item, 3, false, 0), k >= rows.length - elders, rows[k]);
						a.setItemSlot(DragonGear.slot(s), s);
					}
				});
				return null;
			});
		}
	}

	private static DragonGear gear(TestServerContext server, int slot) {
		return on(server, p -> DragonGear.of(p.getInventory().getItem(slot)));
	}

	private static int have(TestServerContext server, Item item) {
		return on(server, p -> p.getInventory().countItem(item));
	}

	/** Asks for a piece of work the way the button does, without the checks that the button makes. */
	private static void ask(ClientGameTestContext context, Work work, int slot, int level) {
		ask(context, work, null, slot, level);
	}

	private static void ask(ClientGameTestContext context, Work work, DragonKind kind, int slot, int level) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new DragonPayloads.Graft(FORGE, work, kind, slot, level)));
		context.waitTicks(4);
	}

	private static int level(ServerPlayer p, ItemStack s) {
		return EnchantmentHelper.getEnchantmentsForCrafting(s).getLevel(p.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION));
	}

	private static boolean near(double a, double b) {
		return Math.abs(a - b) < 0.01;
	}

	// --- Pictures ---

	private static void photos(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		on(server, p -> {
			Skills.set(p, craft(1));
			p.getInventory().clearContent();
			return null;
		});
		// The three levels side by side.
		for (int i = 0; i <= 3; i++) {
			int level = i;
			server.runCommand("summon armor_stand " + (-2.5 + i * 2) + " " + Y + " 6 {ShowArms:1b,NoBasePlate:1b,Rotation:[180f,0f],Tags:[\"show\"]}");
			on(server, p -> {
				p.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, p.getBoundingBox().inflate(20), a -> a.getItemBySlot(EquipmentSlot.CHEST).isEmpty()).forEach(a -> {
					for (Item item : new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}) {
						ItemStack s = made(item, level, level > 0, level);
						a.setItemSlot(DragonGear.slot(s), s);
					}
				});
				return null;
			});
		}
		server.runCommand("setblock 0 " + Y + " 2 air");
		server.runCommand("tp @p 0.5 " + Y + " 2 0 8");
		server.runCommand("gamemode creative @p");
		context.waitTicks(30);
		context.runOnClient(mc -> mc.gui.hud.toggle());
		shot(context, "dragon_levels");
		server.runCommand("tp @p 0.5 " + Y + " 10 180 8");
		context.waitTicks(10);
		shot(context, "dragon_levels_back");
		server.runCommand("kill @e[type=armor_stand]");

		on(server, p -> {
			dress(p, 3, true, 3);
			return null;
		});
		server.runCommand("tp @p 0.5 " + Y + " 4 0 0");
		context.waitTicks(20);
		for (int[] a : new int[][]{{180, 10}, {215, 8}, {90, 5}, {30, 15}, {0, 5}}) {
			FilmCamera.set(context, a[0], a[1], 2.6f);
			context.waitTicks(2);
			shot(context, "dragon_folded_" + a[0]);
		}
		context.getInput().holdKey(o -> o.keyShift);
		context.waitTicks(16);
		for (int[] a : new int[][]{{180, 8}, {215, 8}, {90, 5}, {30, 15}}) {
			FilmCamera.set(context, a[0], a[1], 2.6f);
			context.waitTicks(2);
			shot(context, "dragon_wrapped_" + a[0]);
		}
		context.getInput().releaseKey(o -> o.keyShift);
		FilmCamera.off(context);
		context.runOnClient(mc -> mc.gui.hud.toggle());

		server.runCommand("setblock 0 " + Y + " 2 livingseasons:dragon_forge");
		server.runCommand("tp @p 2.2 " + Y + " 0.6 45 28");
		context.waitTicks(10);
		shot(context, "dragon_forge_block");
		server.runCommand("gamemode survival @p");
		server.runCommand("tp @p 0.5 " + Y + " 0.0 0 35");
		on(server, p -> {
			Skills.set(p, craft(47));
			p.setExperienceLevels(34);
			p.getInventory().clearContent();
			dress(p, 1, true, 1);
			p.getInventory().setItem(0, made(Items.DIAMOND_CHESTPLATE, 2, false, 0));
			p.getInventory().setItem(1, new ItemStack(Items.IRON_BOOTS));
			p.getInventory().setItem(2, new ItemStack(DragonArmor.SCALE, 14));
			p.getInventory().setItem(3, new ItemStack(DragonArmor.SHARD, 9));
			p.getInventory().setItem(4, new ItemStack(DragonArmor.glue(), 5));
			p.getInventory().setItem(5, new ItemStack(DragonArmor.WINGS));
			return null;
		});
		context.waitTicks(10);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(10);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof DragonForgeScreen), "The forge must open its book");
		hover(context, 200, 3);
		shot(context, "dragon_forge_scales");
		click(context, 174, 196);
		hover(context, 200, 3);
		shot(context, "dragon_forge_wings");
		click(context, 218, 196);
		hover(context, 200, 3);
		shot(context, "dragon_forge_shards");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		context.waitTicks(5);
		shot(context, "dragon_inventory");
		context.runOnClient(mc -> ClientCompat.setScreen(mc, null));
	}

	/** Takes off, beats, glides and dives with the keys a player uses, one picture per tick. */
	private static void film(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> {
			mc.options.renderDistance().set(12);
			mc.options.gamma().set(1.0);
		});
		on(server, p -> {
			Skills.set(p, craft(60));
			dress(p, 3, true, 3);
			return null;
		});
		server.runCommand("execute in the_end run forceload add 40 -100 70 -60");
		context.waitTicks(100);
		server.runCommand("execute in the_end run fill 56 98 -86 64 98 -76 end_stone_bricks");
		server.runCommand("execute in the_end run tp @p 60.5 99 -80.5 0 0");
		context.waitTicks(40);
		server.runCommand("execute in the_end run kill @e[type=!player]");
		context.waitTicks(500); // rested wings, and the land drawn
		context.runOnClient(mc -> mc.gui.hud.toggle());
		TestCompat.clearToasts(context);
		int every = Integer.parseInt(System.getenv().getOrDefault("LS_EVERY", "1"));
		int length = Integer.parseInt(System.getenv().getOrDefault("LS_LENGTH", "250"));
		int start = context.computeOnClient(mc -> mc.player.tickCount);
		int done = -1;
		for (int t = 0; t < length; t = Math.max(t, context.computeOnClient(mc -> mc.player.tickCount) - start)) {
			for (int k = done + 1; k <= t; k++) {
				switch (k) {
					case 14 -> context.getInput().holdKey(o -> o.keyShift);
					case 44 -> context.getInput().holdKey(o -> o.keyJump);
					case 48 -> context.getInput().releaseKey(o -> o.keyShift);
					case 80, 95, 165, 205 -> context.getInput().releaseKey(o -> o.keyJump);
					case 90, 160, 200 -> context.getInput().holdKey(o -> o.keyJump);
					default -> {
					}
				}
			}
			int before = t;
			done = t;
			float pitch = key(t, 14, 0, 30, 0, 44, -60, 60, -45, 74, -8, 120, 2, 130, 48, 150, 52, 164, -25, 190, -12, 215, 4);
			float turn = key(t, 74, 0, 100, 0, 190, -40, 230, -75);
			FilmCamera.set(context, key(t, 0, 205, 44, 150, 80, 40, 120, 10, 150, 0, 190, -30, 230, 60), key(t, 0, 8, 44, 0, 60, 14, 90, 28, 122, 24, 140, 12, 160, 14, 200, -14, 230, 24), key(t, 0, 3, 44, 3.4f, 60, 5, 100, 4.4f, 160, 4.6f, 230, 5.2f));
			context.runOnClient(mc -> {
				mc.player.setXRot(pitch);
				mc.player.setYRot(turn);
			});
			if (t % every == 0) {
				// The frame on the screen as it is. The test's own screenshots take a tick each, which would halve the frames.
				context.runOnClient(mc -> net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
					try (image) {
						var file = mc.gameDirectory.toPath().resolve("screenshots").resolve(String.format("film_%04d.png", before));
						java.nio.file.Files.createDirectories(file.getParent());
						image.writeToFile(file);
					} catch (java.io.IOException e) {
						throw new java.io.UncheckedIOException(e);
					}
				}));
			}
			context.waitTicks(1);
			if (t % 10 == 0) {
				System.out.println("[DragonArmorTest] " + t + " " + context.computeOnClient(mc -> mc.player.position() + " " + mc.player.isFallFlying() + " beats " + DragonWings.state(mc.player).beats() + " speed " + mc.player.getDeltaMovement().length()));
			}
		}
		context.getInput().releaseKey(o -> o.keyJump);
		context.runOnClient(mc -> mc.gui.hud.toggle());
	}

	/** A value that moves softly between keys, given as time, value, time, value. */
	private static float key(int t, float... keys) {
		if (t <= keys[0]) {
			return keys[1];
		}
		for (int i = 2; i < keys.length; i += 2) {
			if (t <= keys[i]) {
				float f = (t - keys[i - 2]) / (keys[i] - keys[i - 2]);
				return keys[i - 1] + (keys[i + 1] - keys[i - 1]) * f * f * (3 - 2 * f);
			}
		}
		return keys[keys.length - 1];
	}

	// --- Helpers ---

	private static SkillData craft(int level) {
		return Dragoncraft.learned(SkillData.EMPTY).withXp(Skill.DRAGONCRAFT, Leveling.totalXpFor(level)).withPassed(Skill.DRAGONCRAFT, 4);
	}

	static ItemStack made(Item item, int scales, boolean wings, int shards) {
		ItemStack s = new ItemStack(item);
		for (int i = 0; i < scales; i++) {
			DragonArmor.apply(s, Work.SCALES, null);
		}
		if (wings && DragonGear.slot(s) == EquipmentSlot.CHEST) {
			DragonArmor.apply(s, Work.WINGS, null);
			for (int i = 0; i < shards; i++) {
				DragonArmor.apply(s, Work.SHARDS, null);
			}
		}
		return s;
	}

	private static void dress(ServerPlayer p, int scales, boolean wings, int shards) {
		for (Item item : new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}) {
			ItemStack s = made(item, scales, wings, shards);
			p.setItemSlot(DragonGear.slot(s), s);
		}
	}

	private static void shot(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot(name);
	}

	/** Moves the mouse to a place in the book. */
	private static void hover(ClientGameTestContext context, int x, int y) {
		double[] at = context.computeOnClient(mc -> {
			int w = mc.getWindow().getGuiScaledWidth();
			int h = mc.getWindow().getGuiScaledHeight();
			double scale = Math.min(1, Math.min((w - 4) / 400.0, (h - 4) / 228.0));
			double gui = mc.getWindow().getGuiScale();
			return new double[]{((w - 400 * scale) / 2 + x * scale) * gui, ((h - 228 * scale) / 2 + y * scale) * gui};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		hover(context, x, y);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(4);
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
