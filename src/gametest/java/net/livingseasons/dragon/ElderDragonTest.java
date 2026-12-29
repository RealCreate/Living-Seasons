package net.livingseasons.dragon;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.end.EndItems;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.test.DragonTest;
import net.livingseasons.test.SmokeTest;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;


import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import static net.livingseasons.test.DragonTest.on;

/** The elder dragon. LS_PART picks a part: photos (LS_SCENES picks from side, face, air, breath, bolts, race), film. */
public class ElderDragonTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", "side|face|air|breath|bolts|race");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if (PART.equals("photos")) {
			photos(context);
			return;
		}
		if (PART.equals("lair")) {
			lairPhotos(context);
			return;
		}
		if (PART.equals("film")) {
			film(context);
			return;
		}
		story(context);
	}

	// --- From the first clue to the last call ---

	private static void story(ClientGameTestContext context) {
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "difficulty normal", "gamemode survival @p",
				"gamerule keep_inventory true", "gamerule immediate_respawn true"}) {
				server.runCommand(c);
			}
			context.waitTicks(40);
			clues(context, server);
			brew(context, server);
			lair(context, server);
			fight(context, server);
			friends(context, server);
			rematch(context, server);
		}
		try (TestSingleplayerContext sp = save.open()) {
			context.waitTicks(60);
			on(sp.getServer(), p -> {
				check(ElderStory.isFriend(p) && ElderStory.knowsRecipe(p), "The world must remember its friend");
				p.getCooldowns().removeCooldown(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ElderItems.HORN));
				ElderStory.call(p);
				return 0;
			});
			context.waitTicks(30);
			on(sp.getServer(), p -> {
				check(count(p) == 1, "One dragon after loading, not " + count(p));
				return 0;
			});
		}
	}

	private static void clues(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getInventory().clearContent();
			for (DragonKind kind : DragonKind.values()) {
				Dragon d = Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
				d.snapTo(p.getX() + 3, p.getY(), p.getZ(), 0, 0);
				d.setKind(kind);
				d.setGrowth(1);
				d.tame(p);
				p.level().addFreshEntity(d);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(EndItems.STAR_SHARD, 3));
				d.mobInteract(p, InteractionHand.MAIN_HAND);
				int left = p.getMainHandItem().getCount(); // not 2, the deed gives some back
				d.mobInteract(p, InteractionHand.MAIN_HAND);
				check(p.getMainHandItem().getCount() == left, "A dragon tells it once, for one shard");
				check(p.getInventory().contains(new ItemStack(ElderItems.memory(kind))), "No memory of " + kind + " in " + p.getInventory().getNonEquipmentItems());
				d.discard();
			}
			var input = CraftingInput.of(3, 3, java.util.stream.IntStream.range(0, 9).mapToObj(i -> i < 7 ? new ItemStack(ElderItems.memory(DragonKind.of(i))) : ItemStack.EMPTY).toList());
			var recipe = p.level().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, p.level());
			check(recipe.isPresent() && recipe.get().value().assemble(input).is(ElderItems.CHART), "Seven memories must make the chart");
			// A wild one leaves a memory of its kind.
			Dragon wild = Dragons.spawnWild(p.level(), p.position().add(0, 12, 0), DragonKind.TIDE, 1, p.blockPosition(), 20);
			wild.hurtServer(p.level(), p.damageSources().playerAttack(p), 100000);
			check(!p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(40), e -> e.getItem().is(ElderItems.memory(DragonKind.TIDE))).isEmpty(), "A wild dragon must leave its memory");
			return 0;
		});
		log("clues work");
	}

	private static void brew(ClientGameTestContext context, TestServerContext server) {
		BlockPos at = on(server, p -> {
			BlockPos pos = p.blockPosition().east(2);
			p.level().setBlockAndUpdate(pos, Blocks.BREWING_STAND.defaultBlockState());
			return pos;
		});
		for (int skill : new int[]{0, 50, 65}) {
			on(server, p -> {
				SkillData data = SkillData.EMPTY;
				for (Skill s : Skill.values()) {
					data = data.withPassed(s, 4).withXp(s, Leveling.totalXpFor(Math.max(1, skill)));
				}
				Skills.set(p, data);
				if (!ElderStory.knowsRecipe(p)) {
					ElderStory.learn(p);
				}
				check(ElderStory.knowsRecipe(p) == skill >= 40, "Reading the recipe at level " + skill);
				BrewingStandBlockEntity stand = (BrewingStandBlockEntity) p.level().getBlockEntity(at);
				stand.setItem(0, PotionContents.createItemStack(Items.POTION, Potions.AWKWARD));
				stand.setItem(3, new ItemStack(EndItems.ENDER_AMBER));
				stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
				p.level().getBlockState(at).useWithoutItem(p.level(), p, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
				p.closeContainer();
				return 0;
			});
			context.waitTicks(420);
			on(server, p -> {
				ItemStack bottle = ((BrewingStandBlockEntity) p.level().getBlockEntity(at)).getItem(0);
				boolean sight = bottle.get(DataComponents.POTION_CONTENTS).is(Elder.POTION);
				check(sight == skill >= 60, "Brewing at level " + skill + " gave " + bottle.getHoverName().getString());
				if (sight) {
					log(bottle.getHoverName().getString());
				}
				return 0;
			});
		}
		log("the potion works");
	}

	private static void lair(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			ServerLevel end = p.level().getServer().getLevel(Level.END);
			BlockPos c = ElderLair.center(end);
			p.setGameMode(GameType.CREATIVE);
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			p.teleportTo(end, c.getX() + 10, c.getY() - 60, c.getZ() + 10, Set.of(), 180, 0, true);
			return 0;
		});
		for (int i = 0; i < 40 && !on(server, p -> ElderStory.state(p.level().getServer()).lair() && ElderStory.dragon(p.level().getServer()) != null); i++) {
			context.waitTicks(20);
		}
		on(server, p -> {
			ElderDragon elder = ElderStory.dragon(p.level().getServer());
			check(elder != null && elder.isAsleep(), "It must sleep in its lair");
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ElderItems.CHART));
			p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
			check(p.position().distanceTo(ElderLair.arrival(p.level())) < 2, "The chart must carry you up");
			p.setGameMode(GameType.SURVIVAL);
			return 0;
		});
		context.waitTicks(60);
		context.runOnClient(mc -> {
			mc.player.setXRot(0);
			check(mc.level.getEntitiesOfClass(ElderDragon.class, mc.player.getBoundingBox().inflate(80)).stream().noneMatch(d -> mc.getEntityRenderDispatcher().getRenderer(d).shouldRender(d, null, 0, 0, 0, 1)), "Nobody sees it without the potion");
		});
		context.takeScreenshot("elder_lair_without_potion");
		on(server, p -> {
			check("needs_sight".equals(ElderLair.wake(p.level(), p, p.getMainHandItem())), "The altar must ask for the potion");
			p.addEffect(new MobEffectInstance(Elder.SIGHT, 9600));
			check("needs_chart".equals(ElderLair.wake(p.level(), p, ItemStack.EMPTY)), "The altar must ask for the chart");
			return 0;
		});
		context.waitTicks(20);
		context.takeScreenshot("elder_lair_with_potion");
		log("the lair works");
	}

	private static void fight(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
			p.setHealth(1000);
			String no = ElderLair.wake(p.level(), p, p.getMainHandItem());
			check(no == null, "It must wake: " + no);
			return 0;
		});
		context.waitTicks(140);
		for (int stage = 0; stage < ElderFight.STAGES; stage++) {
			int now = stage;
			on(server, p -> {
				ElderDragon elder = ElderStory.dragon(p.level().getServer());
				check(elder.stage() == now, "Stage " + now + ", not " + elder.stage());
				if (now < 7) {
					elder.fight.use(DragonKind.of(now), List.of(p));
				}
				return 0;
			});
			for (int i = 0; i < 3; i++) {
				context.waitTicks(i == 0 ? 22 : 14);
				context.takeScreenshot("elder_fight_" + stage + "_" + i);
			}
			context.waitTicks(50);
			on(server, p -> {
				ElderDragon elder = ElderStory.dragon(p.level().getServer());
				log("stage " + now + ": player " + (int) p.getHealth() + ", dragon " + (int) elder.getHealth() + " at " + elder.position().subtract(ElderLair.arrival(p.level())));
				p.setHealth(1000);
				p.clearFire();
				var to = ElderLair.arrival(p.level());
				p.teleportTo(to.x, to.y, to.z);
				float want = elder.getMaxHealth() * (ElderFight.STAGES - 1 - now) / ElderFight.STAGES;
				int blows = 0;
				p.getInventory().clearContent(); // room for what the winner gets
				while (elder.fight != null && elder.getHealth() > want) {
					elder.damageCooldownTime = 0;
					float before = elder.getHealth();
					elder.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
					check(before - elder.getHealth() <= 12.01f, "One blow must not take " + (before - elder.getHealth()));
					check(++blows < 200, "It can't be hurt");
				}
				return 0;
			});
			context.waitTicks(3);
		}
		on(server, p -> {
			ElderDragon elder = ElderStory.own(p);
			check(elder != null && elder.fight == null && elder.isTame() && elder.isOwnedBy(p), "Beaten, it must be your friend");
			check(ElderStory.isFriend(p) && p.getInventory().contains(new ItemStack(ElderItems.HORN)), "The winner gets the horn");
			return 0;
		});
		context.waitTicks(40);
		context.takeScreenshot("elder_won");
		log("the fight works");
	}

	private static int count(ServerPlayer p) {
		int n = 0;
		for (ServerLevel level : p.level().getServer().getAllLevels()) {
			for (Entity e : level.getAllEntities()) {
				n += e instanceof ElderDragon d && !d.isRemoved() ? 1 : 0;
			}
		}
		return n;
	}

	private static void friends(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			ElderDragon elder = ElderStory.own(p);
			p.setShiftKeyDown(false);
			elder.mobInteract(p, InteractionHand.MAIN_HAND);
			check(p.getVehicle() == elder, "Its friend must be able to ride it");
			p.stopRiding();
			p.getInventory().clearContent();
			check(ElderLair.wake(p.level(), p, ItemStack.EMPTY) == null && p.getInventory().contains(new ItemStack(ElderItems.HORN)), "The altar must give a friend a new horn");
			ServerLevel home = p.level().getServer().overworld();
			p.teleportTo(home, 0.5, 100, 0.5, Set.of(), 0, 0, true);
			return 0;
		});
		context.waitTicks(40);
		on(server, p -> {
			check(ElderStory.call(p), "It must come from the End");
			return 0;
		});
		context.waitTicks(60);
		on(server, p -> {
			ElderDragon elder = ElderStory.own(p);
			check(count(p) == 1 && elder.level() == p.level(), "There must be one, not " + count(p));
			elder.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			check(elder.getHealth() == elder.getMaxHealth(), "Its friend can't hurt it");
			elder.hurtServer(p.level(), p.damageSources().genericKill(), Float.MAX_VALUE);
			check(count(p) == 0 && !ElderStory.call(p), "It must heal before it comes back");
			check(ElderStory.state(p.level().getServer()).mount(p.getUUID()).healedAt() > 0, "It must know when it is healed");
			ElderStory.fell(p.level().getServer(), p.getUUID(), 0);
			check(ElderStory.call(p), "Healed, it must come");
			return 0;
		});
		context.waitTicks(20);
		log("its friends can call it");
	}

	/** After a week it can be fought again. It is stronger then, and leaves scales. */
	private static void rematch(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			var game = p.level().getServer();
			long week = ElderStory.untilRematch(game, p.getUUID());
			check(ElderStory.wins(p) == 1 && week > 7 * 24000 - 6000 && week <= 7 * 24000, "One win, and a week to wait, not " + ElderStory.wins(p) + " and " + week);
			ElderStory.State state = ElderStory.state(game);
			ElderStory.Mount mine = state.mount(p.getUUID());
			ElderStory.remember(game, state.mount(p.getUUID(), new ElderStory.Mount(mine.dragon(), 0, mine.wins(), 0)).beaten(0));
			p.stopRiding();
			ServerLevel end = game.getLevel(Level.END);
			var to = ElderLair.arrival(end);
			p.teleportTo(end, to.x, to.y, to.z, Set.of(), 180, 0, true);
			p.setHealth(p.getMaxHealth());
			p.removeAllEffects();
			return 0;
		});
		for (int i = 0; i < 40 && !on(server, p -> ElderStory.dragon(p.level().getServer()) != null); i++) {
			context.waitTicks(20);
		}
		on(server, p -> {
			p.getCooldowns().removeCooldown(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(ElderItems.HORN));
			check(ElderStory.call(p) && count(p) == 2, "Before the fight their own can come to the lair");
			check("rematch.ready".equals(ElderLair.wake(p.level(), p, ItemStack.EMPTY)), "The altar must ask for the horn");
			String no = ElderLair.wake(p.level(), p, new ItemStack(ElderItems.HORN));
			check(no == null && p.hasEffect(Elder.SIGHT), "The horn must wake it: " + no);
			return 0;
		});
		context.waitTicks(140);
		context.takeScreenshot("elder_rematch");
		on(server, p -> {
			ElderDragon wild = ElderStory.dragon(p.level().getServer());
			check(wild.fight != null && Math.abs(wild.fight.power() - 1.08f) < 0.001f, "It must hit harder");
			check(count(p) == 1 && !ElderStory.call(p), "Their own must stay out of it");
			p.getInventory().clearContent();
			while (wild.fight != null) {
				wild.damageCooldownTime = 0;
				wild.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			}
			check(wild.isRemoved() && ElderStory.wins(p) == 2, "Beaten again, it is gone");
			check(ElderStory.untilRematch(p.level().getServer(), p.getUUID()) == 7 * 24000, "The next week starts");
			int scales = p.getInventory().countItem(net.livingseasons.dragonarmor.DragonArmor.ELDER_SCALE);
			check(scales == net.livingseasons.dragonarmor.DragonConfig.INSTANCE.elderScalesForWin && !p.getInventory().contains(new ItemStack(ElderItems.HORN)), "It leaves scales and no second horn, not " + scales);
			check(ElderStory.call(p) && count(p) == 1, "Now their own comes again");
			return 0;
		});
		context.waitTicks(30);
		log("the rematch works");
	}

	private static void log(String s) {
		System.out.println("[Elder] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	// --- Pictures ---

	/** To the lair, with the dragon asleep in it, as someone who only watches. */
	private static void watch(ClientGameTestContext context, TestServerContext server) {
		for (String c : new String[]{"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "difficulty normal", "gamemode spectator @p"}) {
			server.runCommand(c);
		}
		DragonTest.star = ElderDragon.class;
		context.runOnClient(mc -> mc.options.renderDistance().set(8));
		on(server, p -> {
			ServerLevel end = p.level().getServer().getLevel(Level.END);
			BlockPos c = ElderLair.center(end);
			p.teleportTo(end, c.getX() + 0.5, c.getY() + 14, c.getZ() + 46, Set.of(), 180, 12, true);
			return 0;
		});
		for (int i = 0; i < 60 && !on(server, p -> ElderStory.state(p.level().getServer()).lair() && ElderStory.dragon(p.level().getServer()) != null); i++) {
			context.waitTicks(20);
		}
		context.waitTicks(80);
		on(server, p -> {
			BlockPos c = ElderLair.center(p.level());
			p.teleportTo(p.level(), c.getX() + 0.5, c.getY() + 14, c.getZ() + 46, Set.of(), 180, 12, true);
			return 0;
		});
		context.waitTicks(60);
	}

	private static void begin(ServerPlayer p) {
		ElderDragon elder = ElderStory.dragon(p.level().getServer());
		elder.fight = new ElderFight(elder, p.level(), Vec3.atBottomCenterOf(ElderLair.center(p.level()).above()), p);
	}

	private static void lairPhotos(ClientGameTestContext context) {
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			context.getInput().resizeWindow(1600, 900);
			watch(context, server);
			ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
			double[][] places = {{4, 58, 30, 4}, {52, 21, 10, 3}, {118, 24, 13, 3}, {20, 24, 8, 4}};
			for (int i = 0; i < places.length; i++) {
				view(context, "elder_lair_" + i, places[i][0], places[i][1], places[i][2], places[i][3]);
			}
			DragonTest.look = null;
			for (DragonKind kind : SCENES.equals("sleep") ? new DragonKind[0] : new DragonKind[]{DragonKind.VOID, DragonKind.TIDE, DragonKind.SUN}) {
				if (on(server, p -> {
					if (ElderStory.dragon(p.level().getServer()).fight != null) {
						return false;
					}
					begin(p);
					return true;
				})) {
					context.waitTicks(125);
				}
				on(server, p -> {
					BlockPos c = ElderLair.center(p.level());
					p.teleportTo(p.level(), c.getX() - 30, c.getY() + 22, c.getZ() + 46, Set.of(), 213, 18, true);
					ElderStory.dragon(p.level().getServer()).fight.use(kind, List.of());
					return 0;
				});
				context.waitTicks(kind == DragonKind.SUN ? 60 : 45);
				DragonTest.clear(context, "elder_power_" + kind.getSerializedName());
				context.waitTicks(kind == DragonKind.SUN ? 34 : 38);
				DragonTest.clear(context, "elder_power_" + kind.getSerializedName() + "_end");
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(5));
		}
	}

	/** One picture for every tick, 20 a second are true speed. LS_SCENES picks from wake, sky and ride. */
	private static void film(ClientGameTestContext context) {
		String scenes = System.getenv().getOrDefault("LS_SCENES", "wake|sky|ride");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			TestServerContext server = sp.getServer();
			context.getInput().resizeWindow(1280, 720);
			watch(context, server);
			context.getInput().pressKey(o -> o.keyToggleGui);
			ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
			ServerTickEvents.END_SERVER_TICK.register(running -> {
				Consumer<Dragon> act = DragonTest.act;
				ElderDragon elder = ElderStory.dragon(running);
				if (act != null && elder != null) {
					act.accept(elder);
				}
			});
			if (scenes.contains("wake")) {
				DragonTest.look = new double[]{14, 25, 6, 0.16, 5};
				context.waitTicks(20);
				on(server, p -> {
					begin(p);
					return 0;
				});
				DragonTest.roll(context, 170);
			}
			if (scenes.contains("sky")) {
				on(server, p -> {
					ElderDragon elder = ElderStory.dragon(p.level().getServer());
					if (elder.fight != null) {
						elder.fight.abandon(); // a new one, so that it does not end in the middle
					}
					begin(p);
					return 0;
				});
				DragonTest.look = new double[]{35, 34, 7, 0.3, 2};
				// Until it is in the air.
				for (int i = 0; i < 20 && !on(server, p -> ElderStory.dragon(p.level().getServer()).isFlying()); i++) {
					context.waitTicks(10);
				}
				context.waitTicks(20);
				int[] t = {0};
				DragonTest.act = d -> {
					t[0]++;
					if (t[0] == 30) {
						d.breathRest = 0;
						d.breathe();
					}
					if (t[0] == 125) {
						((ElderDragon) d).shoot();
					}
				};
				DragonTest.roll(context, 180);
			}
			DragonTest.look = null;
			if (scenes.contains("ride")) {
				on(server, p -> {
					ElderDragon elder = ElderStory.dragon(p.level().getServer());
					BlockPos c = ElderLair.center(p.level());
					ElderStory.remember(p.level().getServer(), ElderStory.state(p.level().getServer()).friend(p.getUUID()));
					ElderDragon d = ElderStory.bringOwn(p, Vec3.atCenterOf(c).add(0, 26, 130), 180);
					p.setGameMode(GameType.CREATIVE);
					p.teleportTo(p.level(), c.getX(), c.getY() + 30, c.getZ() + 130, Set.of(), 180, 8, true);
					p.startRiding(d, true, true);
					return 0;
				});
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				context.waitTicks(30);
				context.getInput().holdKey(o -> o.keyUp);
				DragonTest.rolling = true;
				context.waitTicks(45);
				context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
				DragonTest.steer = new float[]{0.35f, -0.05f};
				context.waitTicks(85);
				context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_G);
				DragonTest.steer = new float[]{-0.7f, 0};
				context.waitTicks(30);
				context.getInput().holdKey(o -> o.keySprint);
				context.waitTicks(70);
				DragonTest.rolling = false;
				DragonTest.steer = new float[]{0, 0};
				context.getInput().releaseKey(o -> o.keySprint);
				context.getInput().releaseKey(o -> o.keyUp);
			}
			context.waitTicks(5);
			context.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.options.renderDistance().set(5);
			});
			context.getInput().pressKey(o -> o.keyToggleGui);
		}
	}

	private static void photos(ClientGameTestContext context) {
		String seed = System.getenv("LS_SEED");
		var world = context.worldBuilder();
		try (TestSingleplayerContext sp = seed == null ? world.create() : world.setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"weather clear", "season set summer", "difficulty normal", "gamemode spectator @p", "time set " + System.getenv().getOrDefault("LS_TIME", "12600")}) {
				server.runCommand(c);
			}
			context.getInput().resizeWindow(seed == null ? 1066 : 1600, seed == null ? 600 : 900);
			context.runOnClient(mc -> mc.options.renderDistance().set(Integer.parseInt(System.getenv().getOrDefault("LS_VIEW", "6"))));
			BlockPos open = on(server, p -> {
				int y = seed == null ? 190 : DragonTest.ground(p, p.getBlockX(), p.getBlockZ()) + 24;
				BlockPos at = new BlockPos(p.getBlockX(), y, p.getBlockZ());
				if (seed == null) for (BlockPos b : BlockPos.betweenClosed(at.offset(-30, 0, -30), at.offset(30, 0, 50))) {
					p.level().setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.END_STONE.defaultBlockState());
				}
				p.teleportTo(at.getX(), y + 6, at.getZ() - 20);
				return at.above();
			});
			context.waitTicks(seed == null ? 60 : 200);
			ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
			ServerTickEvents.END_SERVER_TICK.register(running -> {
				Consumer<Dragon> act = DragonTest.act;
				if (act != null) {
					all(running.getPlayerList().getPlayers().getFirst()).forEach(act);
				}
			});
			if (SCENES.contains("side")) {
				place(context, server, open, false);
				view(context, "elder_side", 90, 25, 8, -2);
				view(context, "elder_quarter", 42, 24, 8, 2);
				view(context, "elder_behind", 145, 32, 14, 0);
			}
			if (SCENES.contains("face")) {
				place(context, server, open, false);
				view(context, "elder_face", 28, 15, 13, 13);
				view(context, "elder_face_low", 14, 20, 8, 12);
			}
			if (SCENES.contains("sleep")) {
				place(context, server, open, false);
				on(server, p -> { all(p).getFirst().setAsleep(true); return 0; });
				context.waitTicks(60);
				view(context, "elder_sleep", 60, 22, 12, 3);
			}
			if (SCENES.contains("air")) {
				for (int i = 0; i < 4; i++) {
					place(context, server, open, true);
					context.waitTicks(i * 7);
					view(context, "elder_air_" + i, i % 2 == 0 ? 40 : 90, 36, i < 2 ? 3 : 16, 0);
				}
			}
			if (SCENES.contains("breath")) {
				for (boolean air : seed == null ? new boolean[]{false, true} : new boolean[]{true}) {
					place(context, server, open, air);
					DragonTest.look = new double[]{66, 34, 9, 0, 16};
					context.waitTicks(10);
					on(server, p -> all(p).getFirst().breathe());
					for (int t : new int[]{12, 14, 18}) {
						context.waitTicks(t);
						DragonTest.clear(context, "elder_breath_" + (air ? "air_" : "") + t);
					}
				}
			}
			if (SCENES.contains("bolts")) {
				place(context, server, open, false);
				DragonTest.look = new double[]{60, 36, 9, 0, 18};
				context.waitTicks(10);
				on(server, p -> all(p).getFirst().shoot());
				for (int i = 0; i < 3; i++) {
					context.waitTicks(5);
					DragonTest.clear(context, "elder_bolts_" + i);
				}
			}
			DragonTest.look = null;
			if (SCENES.contains("race")) {
				on(server, p -> {
					all(p).forEach(Entity::discard);
					ElderDragon d = spawn(p, open, true);
					d.setNoAi(false);
					d.setFlying(true);
					p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
					p.teleportTo(open.getX(), open.getY() + 20, open.getZ());
					p.forceSetRotation(0, false, 12, false);
					p.startRiding(d, true, true);
					return 0;
				});
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				context.waitTicks(20);
				context.getInput().holdKey(o -> o.keyUp);
				context.waitTicks(30);
				DragonTest.clear(context, "elder_ride");
				double[] from = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
				context.waitTicks(20);
				double[] to = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
				System.out.println("[Elder] cruises at " + Math.hypot(to[0] - from[0], to[1] - from[1]) + " blocks a second");
				context.getInput().holdKey(o -> o.keySprint);
				context.waitTicks(5);
				DragonTest.clear(context, "elder_race_0");
				context.waitTicks(14);
				DragonTest.clear(context, "elder_race_1");
				from = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
				context.waitTicks(20);
				to = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
				System.out.println("[Elder] races at " + Math.hypot(to[0] - from[0], to[1] - from[1]) + " blocks a second");
				context.getInput().releaseKey(o -> o.keySprint);
				context.getInput().releaseKey(o -> o.keyUp);
				context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(5));
		}
	}

	private static void place(ClientGameTestContext context, TestServerContext server, BlockPos open, boolean air) {
		DragonTest.look = null;
		on(server, p -> {
			all(p).forEach(Entity::discard);
			spawn(p, open, air);
			return 0;
		});
		context.waitTicks(25);
	}

	private static ElderDragon spawn(ServerPlayer p, BlockPos open, boolean air) {
		ElderDragon d = Elder.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
		d.tame(p);
		DragonTest.still(d, 0);
		d.snapTo(open.getX() + 0.5, open.getY() + (air ? 14 : 0), open.getZ() + 0.5, 0, 0);
		DragonTest.still(d, 0);
		d.setFlying(air);
		p.level().addFreshEntity(d);
		return d;
	}

	/** A picture from this many degrees beside its nose, so far away, so high, looking at a place ahead of its middle. */
	private static void view(ClientGameTestContext context, String name, double turn, double far, double high, double ahead) {
		DragonTest.look = new double[]{turn, far, high, 0, ahead};
		context.waitTicks(12);
		DragonTest.clear(context, name);
	}

	private static List<ElderDragon> all(ServerPlayer p) {
		return p.level().getEntitiesOfClass(ElderDragon.class, p.getBoundingBox().inflate(300), Entity::isAlive);
	}
}
