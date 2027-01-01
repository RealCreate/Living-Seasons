package net.livingseasons.test;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.DragonSoul;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.dragon.WakingEggBlock;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * The dragon from the egg in a real world: waking and hatching, food and varieties, the skills it asks for, flying with
 * the real keys, breath, and above all that nobody loses it. LS_PART picks parts by name: looks, hatch, ride, fight, wild, load.
 * With LS_PART=photos it only takes pictures over real land (LS_SEED), and with film the frames of a film.
 */
public class DragonTest implements FabricClientGameTest {
	private static final int Y = 150;
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		if (PART.equals("photos")) {
			photos(context);
			return;
		}
		if (PART.equals("film")) {
			film(context);
			return;
		}
		TestWorldSave save;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			save = sp.getWorldSave();
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"time set 3000", "weather clear", "season set summer", "difficulty normal", "forceload add -48 -48 48 160",
				"fill -45 " + (Y - 1) + " -45 45 " + (Y - 1) + " 45 grass_block", "fill -45 " + (Y - 1) + " 46 45 " + (Y - 1) + " 150 grass_block",
				"tp @p 0.5 " + Y + " 0.5 0 0", "gamemode survival @p"}) {
				server.runCommand(c);
			}
			context.waitTicks(140);
			server.runCommand("clear @p");
			if ("hatch".matches(PART)) {
				hatch(context, server);
			}
			if ("ride".matches(PART)) {
				ride(context, server);
			}
			if ("fight".matches(PART)) {
				fight(context, server);
			}
			if ("wild".matches(PART)) {
				wild(context, server);
			}
			if ("looks".matches(PART)) {
				looks(context, server);
			}
			if ("load".matches(PART)) {
				load(context, server);
			}
		}
		if ("load".matches(PART)) {
			relog(context, save);
		}
	}

	// --- Hatching and growing ---

	private static void hatch(ClientGameTestContext context, TestServerContext server) {
		BlockPos egg = new BlockPos(0, Y + 1, 4);
		int minutes = SeasonsConfig.INSTANCE.dragonHatchMinutes;
		on(server, p -> {
			p.level().setBlockAndUpdate(egg.east(3).below(), Blocks.STONE.defaultBlockState());
			p.level().setBlockAndUpdate(egg.east(3), Blocks.DRAGON_EGG.defaultBlockState());
			p.level().setBlockAndUpdate(egg.below(), Blocks.MAGMA_BLOCK.defaultBlockState());
			p.level().setBlockAndUpdate(egg, Blocks.DRAGON_EGG.defaultBlockState());
			SeasonsConfig.INSTANCE.dragonHatchMinutes = 1;
			return 0;
		});
		context.waitTicks(20);
		on(server, p -> {
			check(p.level().getBlockState(egg).is(Dragons.EGG), "On magma the egg must wake, not stay " + p.level().getBlockState(egg));
			check(p.level().getBlockState(egg.east(3)).is(Blocks.DRAGON_EGG), "On stone it must stay as it is");
			return 0;
		});
		context.waitTicks(500);
		photo(context, server, "dragon_egg", 1.5, 2.6, 1.8, 0.5, 1.4, 4.5);
		int cracks = on(server, p -> p.level().getBlockState(egg).getValue(WakingEggBlock.CRACKS));
		check(cracks > 0 && cracks < 4, "After 26 of 60 seconds it must have some cracks, not " + cracks);
		// Broken off in between, and set again: the plain egg, nothing is lost.
		on(server, p -> {
			p.level().destroyBlock(egg, true, p);
			List<ItemEntity> drops = p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(12));
			check(drops.size() == 1 && drops.getFirst().getItem().is(Items.DRAGON_EGG), "Broken off it must drop the dragon egg, not " + drops);
			drops.getFirst().discard();
			p.level().setBlockAndUpdate(egg, Blocks.DRAGON_EGG.defaultBlockState());
			return 0;
		});
		context.waitTicks(1240);
		on(server, p -> {
			check(p.level().getBlockState(egg).getValue(WakingEggBlock.CRACKS) == 4, "After a minute it must be ready");
			return 0;
		});
		photo(context, server, "dragon_egg_ready", 1.5, 2.6, 1.8, 0.5, 1.4, 4.5);
		// With the real key, from where the player stands.
		photo(context, server, "dragon_egg_touch", 1.2, 1.62, 2.2, 0.5, 1.5, 4.5);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(15);
		on(server, p -> {
			SeasonsConfig.INSTANCE.dragonHatchMinutes = minutes;
			Dragon d = dragon(p);
			check(d.isOwnedBy(p) && d.growth() < 0.02f && p.level().getBlockState(egg).isAir(), "It must hatch, small and yours");
			// The first tamed animal earns a lead, and that would go on.
			p.getInventory().clearContent();
			check(click(p, d) && p.getVehicle() == null, "A hatchling can't be ridden");
			check(d.isOrderedToSit(), "A click must make it sit");
			return 0;
		});
		TestCompat.clearToasts(context);
		photo(context, server, "dragon_hatchling", 1.3, 1.62, 2.6, 0.5, 1.2, 4.5);

		// Food. A few snowballs and one frost morsel against some meat.
		on(server, p -> {
			Dragon d = dragon(p);
			float before = d.growth();
			feed(p, d, Items.BEEF);
			check(d.growth() > before + 0.02f && p.getMainHandItem().getCount() == 9, "Meat must let it grow: " + before + " to " + d.growth() + ", " + p.getMainHandItem());
			check(d.kind() == DragonKind.VOID, "Meat must not change it");
			feed(p, d, Items.BEEF);
			check(p.getMainHandItem().getCount() == 10, "A full dragon must not take more");
			feed(p, d, morsel(DragonKind.FROST));
			check(d.kind() == DragonKind.FROST && p.getMainHandItem().getCount() == 9, "A frost morsel must make a hatchling a frost dragon");
			feed(p, d, morsel(DragonKind.EMBER));
			feed(p, d, morsel(DragonKind.EMBER));
			check(d.kind() == DragonKind.EMBER, "More ember than frost must make it an ember dragon, not " + d.kind());
			d.setGrowth(1);
			for (int i = 1; i <= Dragon.TURNING; i++) {
				check(d.kind() == DragonKind.EMBER, "A grown one must not turn after " + (i - 1));
				feed(p, d, morsel(DragonKind.TIDE));
			}
			check(d.kind() == DragonKind.TIDE, "Five morsels must turn a grown one");
			for (DragonKind kind : DragonKind.values()) {
				check(BuiltInRegistries.ITEM.stream().anyMatch(i -> new ItemStack(i).is(kind.food)), "There must be food for " + kind);
			}
			return 0;
		});
		clean(context, server);
		log("Hatching and feeding work");
	}

	// --- Riding ---

	private static void ride(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, SkillData.EMPTY);
			Dragon d = own(p, DragonKind.VOID, 1, 0.5, 6);
			check(click(p, d) && p.getVehicle() == null, "Without a saddle nobody rides it");
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SADDLE));
			p.interactOn(d, InteractionHand.MAIN_HAND, d.position());
			check(d.isSaddled() && p.getMainHandItem().isEmpty(), "The saddle must go on");
			check(!d.isInSittingPose(), "It must be free");
			click(p, d);
			check(p.getVehicle() == null, "Without the skills it must refuse");
			Skills.set(p, skilled());
			click(p, d);
			check(p.getVehicle() == d && d.getControllingPassenger() == p, "With them it must carry you, not leave you on " + p.getVehicle());
			return 0;
		});
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
		context.waitTicks(40);
		shot(context, "dragon_ride_ground");
		Vec3 start = at(server);
		context.getInput().holdKeyFor(o -> o.keyUp, 30);
		Vec3 walked = at(server);
		check(walked.z > start.z + 2 && walked.y < Y + 0.6, "On the ground it must walk: " + start + " to " + walked);
		context.getInput().holdKeyFor(o -> o.keyJump, 50);
		Vec3 up = at(server);
		check(up.y > Y + 8, "Jump must take it up, not to " + up);
		check(on(server, p -> dragon(p).isFlying()), "The server must know that it flies");
		context.waitTicks(40);
		check(Math.abs(at(server).y - up.y) < 6 && at(server).y > Y + 5, "Without keys it must hover, not go from " + up + " to " + at(server));
		shot(context, "dragon_ride_hover");
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(20);
		Vec3 a = at(server);
		context.waitTicks(20);
		shot(context, "dragon_ride_fly");
		context.waitTicks(20);
		Vec3 b = at(server);
		double speed = b.subtract(a).horizontalDistance() / 40;
		log("Speed in level flight: " + speed * 20 + " blocks per second");
		check(speed > 0.5 && speed < 1.4, "Its speed must be about 0.8 blocks per tick, not " + speed);
		context.getInput().releaseKey(o -> o.keyUp);
		context.waitTicks(40);
		double high = at(server).y;
		context.getInput().holdKeyFor(o -> o.keyShift, 20);
		check(on(server, p -> p.getVehicle() instanceof Dragon), "Sneaking in the air must not get you off");
		check(at(server).y < high - 3, "Sneaking must take it down");
		// Breath on the real key.
		context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
		context.waitTicks(12);
		check(on(server, p -> dragon(p).isBreathing()), "R must make it breathe");
		shot(context, "dragon_ride_breath");
		on(server, p -> {
			// Over ground again.
			dragon(p).teleportTo(0.5, Y + 4, 10);
			return 0;
		});
		context.waitTicks(10);
		context.getInput().holdKeyFor(o -> o.keyShift, 40);
		check(at(server).y < Y + 1, "It must land");
		context.waitTicks(5);
		context.getInput().holdKeyFor(o -> o.keyShift, 4);
		context.waitTicks(5);
		on(server, p -> {
			check(p.getVehicle() == null, "On the ground sneaking must get you off");
			check(p.getHealth() >= p.getMaxHealth(), "And nobody got hurt");
			return 0;
		});
		context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		// It follows you by itself, also up a tower.
		on(server, p -> {
			dragon(p).setOrderedToSit(false);
			for (int i = 0; i < 25; i++) {
				p.level().setBlockAndUpdate(new BlockPos(20, Y + i, 20), Blocks.STONE.defaultBlockState());
			}
			p.level().setBlockAndUpdate(new BlockPos(20, Y + 25, 20), Blocks.SMOOTH_STONE.defaultBlockState());
			p.teleportTo(20.5, Y + 26, 20.5);
			return 0;
		});
		context.waitTicks(160);
		double near = on(server, p -> (double) dragon(p).distanceTo(p));
		log("It is " + near + " from its owner on the tower");
		check(near < 20, "It must fly to its owner, not stay " + near + " away");
		on(server, p -> {
			p.teleportTo(0.5, Y, 0.5);
			return 0;
		});
		clean(context, server);
		log("Riding and flying work");
	}

	// --- Fighting, and what happens if it falls ---

	private static void fight(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Dragon d = own(p, DragonKind.EMBER, 1, 0.5, 6);
			d.setCustomName(Component.literal("Cinder"));
			d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			Mob cow = spawn(p, "cow", 3, 12);
			cow.setNoAi(true);
			Mob zombie = spawn(p, "husk", 0.5, 14);
			zombie.setNoAi(true);
			zombie.setPersistenceRequired();
			d.setTarget(zombie);
			return 0;
		});
		context.waitTicks(200);
		on(server, p -> {
			check(p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, p.getBoundingBox().inflate(40)).isEmpty(), "It must win against a husk");
			var cows = p.level().getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class, p.getBoundingBox().inflate(40));
			check(cows.size() == 1 && cows.getFirst().getHealth() == cows.getFirst().getMaxHealth(), "Its breath must spare animals");
			cows.getFirst().discard();
			// Now it falls.
			Dragon d = dragon(p);
			d.hurtServer(p.level(), p.damageSources().fellOutOfWorld(), 10000);
			check(d.isRemoved(), "It must be gone");
			ItemStack egg = find(p, Dragons.EGG_ITEM);
			DragonSoul soul = egg.get(Dragons.SOUL);
			check(soul != null && soul.kind() == DragonKind.EMBER && soul.growth() >= 1 && soul.saddled() && soul.name().orElseThrow().getString().equals("Cinder"),
				"Its egg must come back with everything, not " + soul);
			// Thrown into the void, it comes back too.
			p.getInventory().clearContent();
			ItemEntity item = new ItemEntity(p.level(), 60, p.level().getMinY() - 70, 0, egg.copy());
			p.level().addFreshEntity(item);
			return 0;
		});
		context.waitTicks(20);
		BlockPos place = new BlockPos(0, Y + 1, 5);
		int minutes = SeasonsConfig.INSTANCE.dragonHatchMinutes;
		on(server, p -> {
			ItemStack egg = find(p, Dragons.EGG_ITEM);
			check(egg.has(Dragons.SOUL), "The void must give it back");
			SeasonsConfig.INSTANCE.dragonHatchMinutes = 1;
			p.level().setBlockAndUpdate(place.below(), Blocks.MAGMA_BLOCK.defaultBlockState());
			p.setItemInHand(InteractionHand.MAIN_HAND, egg.copy());
			p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND,
				new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(place.below()), net.minecraft.core.Direction.UP, place.below(), false)));
			check(p.level().getBlockState(place).is(Dragons.EGG) && p.level().getBlockState(place).getValue(WakingEggBlock.KIND) == DragonKind.EMBER, "It must stand there again, with an ember glow");
			return 0;
		});
		context.waitTicks(1240);
		on(server, p -> {
			SeasonsConfig.INSTANCE.dragonHatchMinutes = minutes;
			p.getInventory().clearContent();
			p.teleportTo(0.5, Y, 1.5);
			p.gameMode.useItemOn(p, p.level(), ItemStack.EMPTY, InteractionHand.MAIN_HAND,
				new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(place), net.minecraft.core.Direction.NORTH, place, false));
			Dragon d = dragon(p);
			check(d.growth() >= 1 && d.isSaddled() && d.kind() == DragonKind.EMBER && "Cinder".equals(d.getCustomName().getString()) && d.isOwnedBy(p), "The same dragon must be back");
			return 0;
		});
		clean(context, server);
		log("It fights, and it comes back");
	}

	// --- Wild ones ---

	private static void wild(ClientGameTestContext context, TestServerContext server) {
		BlockPos home = new BlockPos(0, Y, 100);
		on(server, p -> {
			Dragon d = Dragons.spawnWild(p.level(), new Vec3(0, Y + 12, 100), DragonKind.SOUL, 1.5f, home, 30);
			check(d != null && d.isWild(), "A wild one must appear");
			return 0;
		});
		context.waitTicks(200);
		on(server, p -> {
			Dragon d = dragon(p);
			check(d.isFlying() && d.blockPosition().closerThan(home, 60), "It must circle its home, not be at " + d.blockPosition());
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 3));
			click(p, d);
			check(p.getMainHandItem().getCount() == 3 && !d.isTame(), "It can't be tamed");
			p.teleportTo(0.5, Y, 90);
			p.setHealth(p.getMaxHealth());
			return 0;
		});
		float worst = 20;
		for (int i = 0; i < 30; i++) {
			context.waitTicks(10);
			worst = Math.min(worst, on(server, ServerPlayer::getHealth));
			if (worst < 19) {
				break;
			}
		}
		context.takeScreenshot("dragon_wild");
		check(worst < 19, "It must attack whoever comes near");
		on(server, p -> {
			p.setHealth(p.getMaxHealth());
			p.removeAllEffects();
			p.teleportTo(0.5, Y, 0.5);
			dragon(p).hurtServer(p.level(), p.damageSources().playerAttack(p), 10000);
			return 0;
		});
		context.waitTicks(30);
		on(server, p -> {
			check(all(p).isEmpty() && !p.getInventory().contains(new ItemStack(Dragons.EGG_ITEM)), "A wild one must simply die");
			return 0;
		});
		clean(context, server);
		log("Wild ones circle and attack");
	}

	// --- Looks ---

	private static void looks(ClientGameTestContext context, TestServerContext server) {
		context.getInput().resizeWindow(1280, 720);
		server.runCommand("gamemode spectator @p");
		DragonKind[] kinds = DragonKind.values();
		on(server, p -> {
			for (int i = 0; i < kinds.length; i++) {
				still(own(p, kinds[i], 1, (3 - i) * 8.5, 25), 160 + i * 6);
			}
			return 0;
		});
		context.waitTicks(60);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		photo(context, server, "dragon_all", 0, 8, 1, 0, 1.5, 25);
		server.runCommand("time set 18000");
		context.waitTicks(20);
		photo(context, server, "dragon_all_night", 0, 8, 1, 0, 1.5, 25);
		server.runCommand("time set 3000");
		context.waitTicks(20);
		for (int i = 0; i < kinds.length; i++) {
			double x = (3 - i) * 8.5;
			photo(context, server, "dragon_" + kinds[i].getSerializedName(), x - 4.4, 3.2, 17.5, x, 1.7, 25);
		}
		photo(context, server, "dragon_side", 34, 2.5, 25, 25.5, 1.7, 25);
		// In the air, wings spread.
		on(server, p -> {
			for (Dragon d : all(p)) {
				d.setFlying(true);
				d.snapTo(d.getX() * 1.4, Y + 14, 30, 160, 0);
			}
			return 0;
		});
		context.waitTicks(60);
		photo(context, server, "dragon_all_air", 0, 22, -2, 0, 14, 30);
		for (int i = 0; i < kinds.length; i++) {
			double x = (3 - i) * 8.5 * 1.4;
			photo(context, server, "dragon_" + kinds[i].getSerializedName() + "_air", x - 6, 11.5, 21, x, 15.2, 30);
		}
		// Sizes: hatchling, young, grown, ancient.
		on(server, p -> {
			all(p).forEach(Entity::discard);
			float[] growth = {0, 0.4f, 1, 3};
			double[] x = {9, 5.5, -1, -13};
			for (int i = 0; i < 4; i++) {
				still(own(p, DragonKind.VOID, growth[i], x[i], 25), 170);
			}
			return 0;
		});
		context.waitTicks(40);
		photo(context, server, "dragon_sizes", 0, 5, 7, -2, 2, 25);
		server.runCommand("gamemode survival @p");
		clean(context, server);
		// The foods as items.
		on(server, p -> {
			for (DragonKind kind : kinds) {
				p.getInventory().add(new ItemStack(morsel(kind)));
			}
			p.getInventory().add(new ItemStack(Dragons.EGG_ITEM));
			return 0;
		});
		context.waitTicks(10);
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitTicks(10);
		context.takeScreenshot("dragon_items");
		context.setScreen(() -> null);
		server.runCommand("clear @p");
	}

	/** Pictures in a real landscape. */
	private static void photos(ClientGameTestContext context) {
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"weather clear", "season set summer", "difficulty peaceful", "gamemode creative @p", "time set 12200"}) {
				server.runCommand(c);
			}
			context.getInput().resizeWindow(1600, 900);
			context.runOnClient(mc -> {
				mc.options.renderDistance().set(14);
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
			});
			context.waitTicks(200);
			// From above, over the wings.
			on(server, p -> {
				int top = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ());
				Dragon d = own(p, DragonKind.VOID, 1.6f, p.getX(), p.getZ());
				d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				d.snapTo(p.getX(), top + 45, p.getZ(), 90, 0);
				d.setFlying(true);
				p.forceSetRotation(90, false, 14, false);
				p.startRiding(d, true, true);
				return 0;
			});
			context.waitTicks(20);
			context.getInput().holdKeyFor(o -> o.keyUp, 60);
			context.runOnClient(mc -> mc.player.setXRot(38));
			context.waitTicks(3);
			clear(context, "dragon_photo_ride");
			server.runCommand("time set 1500");
			server.runCommand("gamemode spectator @p");
			Vec3 c = on(server, p -> {
				p.stopRiding();
				all(p).forEach(Entity::discard);
				double[][] places = {{0, 0, 0}, {-13, -3, 11}, {12, 3, 13}, {-3, 6, 24}, {22, -4, 27}, {-24, 2, 25}, {9, -9, 5}};
				for (int i = 0; i < places.length; i++) {
					Dragon d = own(p, DragonKind.values()[i], 1.4f, 0, 0);
					still(d, 0);
					d.setFlying(true);
					d.snapTo(p.getX() + places[i][0], p.getY() + places[i][1], p.getZ() + places[i][2], 180 + (i % 3 - 1) * 32, 0);
					still(d, d.getYRot());
				}
				return p.position();
			});
			context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			context.waitTicks(20);
			server.runCommand(String.format(Locale.ROOT, "tp @p %.1f %.1f %.1f 0 22", c.x + 1, c.y + 8, c.z - 13));
			context.waitTicks(60);
			for (int i = 0; i < 4; i++) {
				context.waitTicks(4);
				clear(context, "dragon_photo_flock_" + i);
			}
			// All seven at night, on the ground.
			context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
			server.runCommand("time set 16000");
			server.runCommand("gamemode spectator @p");
			int[] at = on(server, p -> {
				p.stopRiding();
				all(p).forEach(Entity::discard);
				int y = 200;
				for (BlockPos b : BlockPos.betweenClosed(p.getBlockX() - 16, y, p.getBlockZ() - 16, p.getBlockX() + 16, y, p.getBlockZ() + 16)) {
					p.level().setBlockAndUpdate(b, Blocks.BLACKSTONE.defaultBlockState());
				}
				for (int i = 0; i < DragonKind.values().length; i++) {
					double turn = (i - 3) * 0.36;
					Dragon d = own(p, DragonKind.values()[i], 1, 0, 0);
					still(d, 180);
					d.snapTo(p.getX() + 15 * Math.sin(turn), y + 1, p.getZ() + 15 * Math.cos(turn), (float) Math.toDegrees(-turn) + 180 + 40, 0);
					still(d, d.getYRot());
				}
				return new int[]{p.getBlockX(), y, p.getBlockZ()};
			});
			context.waitTicks(80);
			server.runCommand("tp @p " + at[0] + " " + (at[1] + 4) + " " + (at[2] - 1) + " 0 14");
			context.waitTicks(20);
			clear(context, "dragon_photo_night");
			context.runOnClient(mc -> mc.options.renderDistance().set(5));
		}
	}

	/** The dragon in motion, a frame for every tick. LS_SCENES picks from walk, sit, fly, breath and ride. */
	private static void film(ClientGameTestContext context) {
		String seed = System.getenv().getOrDefault("LS_SEED", "4242");
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(seed)).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false",
				"weather clear", "season set summer", "difficulty normal", "gamemode spectator @p", "time set 2500"}) {
				server.runCommand(c);
			}
			context.getInput().resizeWindow(854, 480);
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			BlockPos open = on(server, p -> {
				var found = p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.PLAINS) || b.is(net.minecraft.world.level.biome.Biomes.MEADOW), p.blockPosition(), 4000, 32, 64);
				BlockPos at = found == null ? p.blockPosition() : found.getFirst();
				p.teleportTo(at.getX() + 48, 160, at.getZ() + 48);
				return at.offset(48, 0, 48);
			});
			context.waitTicks(200);
			context.getInput().pressKey(o -> o.keyToggleGui);
			// A smooth meadow, so that nothing stands in front of the camera.
			on(server, p -> {
				int y = ground(p, open.getX(), open.getZ()) + 1;
				for (BlockPos b : BlockPos.betweenClosed(open.getX() - 24, y - 4, open.getZ() - 16, open.getX() + 24, y + 14, open.getZ() + 40)) {
					p.level().setBlock(b, (b.getY() < y ? b.getY() < y - 1 ? Blocks.DIRT : Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
				}
				return 0;
			});
			context.waitTicks(40);
			ServerTickEvents.END_SERVER_TICK.register(running -> {
				if (act != null) {
					act.accept(dragon(running.getPlayerList().getPlayers().getFirst()));
				}
			});
			ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
			context.getInput().resizeWindow(1280, 720);
			String scenes = System.getenv().getOrDefault("LS_SCENES", "walk|fly|breath|ride");
			if (scenes.contains("walk")) {
				for (double[] view : new double[][]{{88, 5.6, 2, 0, 0}, {28, 7.5, 1.5, 0.25, 0}, {150, 7, 3.2, 0, 0}}) {
					on(server, p -> {
						all(p).forEach(Entity::discard);
						Dragon d = own(p, DragonKind.EMBER, 1.4f, 0, 0);
						d.setOrderedToSit(false);
						d.snapTo(open.getX() + 0.5, ground(p, open.getX(), open.getZ()), open.getZ() - 12.5, 0, 0);
						return 0;
					});
					look = view;
					act = d -> d.getNavigation().moveTo(open.getX() + 0.5, d.getY(), open.getZ() + 30, 0.68);
					context.waitTicks(30);
					roll(context, 100);
				}
				on(server, p -> {
					all(p).forEach(Entity::discard);
					return 0;
				});
			}
			if (scenes.contains("sit")) {
				on(server, p -> {
					all(p).forEach(Entity::discard);
					Dragon d = own(p, DragonKind.FROST, 1.4f, 0, 0);
					d.snapTo(open.getX() + 0.5, ground(p, open.getX(), open.getZ()), open.getZ() + 0.5, 0, 0);
					d.setOrderedToSit(true);
					return 0;
				});
				look = new double[]{75, 6, 2, 3, 0};
				context.waitTicks(40);
				roll(context, 60);
				on(server, p -> {
					all(p).forEach(Entity::discard);
					return 0;
				});
			}
			if (scenes.contains("fly")) {
				on(server, p -> {
					Dragon d = (Dragon) Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
					d.snapTo(open.getX() + 0.5, ground(p, open.getX(), open.getZ()), open.getZ() + 0.5, 0, 0);
					d.setKind(DragonKind.VOID);
					d.setGrowth(1.4f);
					d.setHealth(d.getMaxHealth());
					p.level().addFreshEntity(d);
					return 0;
				});
				look = new double[]{65, 8, 2.6, -0.3, 0};
				context.waitTicks(15);
				act = d -> d.getNavigation().moveTo(open.getX() + 0.5, d.getY(), open.getZ() + 36, 1);
				context.waitTicks(10);
				roll(context, 70);
				double[] turn = {-0.4};
				Vec3 middle = on(server, p -> dragon(p).position().add(-34, 0, 0));
				look = new double[]{44, 10, 3, 0.45, 0};
				act = d -> {
					turn[0] += 0.022;
					if (turn[0] > 2.7 && turn[0] < 2.72) {
						d.breathe();
					}
					if (turn[0] > -0.2) {
						d.steer(middle.add(38 * Math.cos(turn[0] + 0.25), 4 + Math.min(18, (turn[0] + 0.4) * 10), 38 * Math.sin(turn[0] + 0.25)), 1);
					}
				};
				roll(context, 215);
				on(server, p -> {
					all(p).forEach(Entity::discard);
					return 0;
				});
			}
			if (scenes.contains("breath")) {
				look = null;
				on(server, p -> {
					p.teleportTo(open.getX() + 8.5, open.getY() + 4, open.getZ() + 0.5);
					return 0;
				});
				context.waitTicks(20);
				look = new double[]{66, 12, 2.6, 0, 7};
				for (DragonKind kind : DragonKind.values()) {
					on(server, p -> {
						all(p).forEach(Entity::discard);
						p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(60)).forEach(Entity::discard);
						int y = ground(p, open.getX(), open.getZ());
						Dragon d = own(p, kind, 1.4f, 0, 0);
						d.setNoAi(true);
						d.snapTo(open.getX() + 0.5, y, open.getZ() + 0.5, 0, 0);
						d.setYBodyRot(0);
						d.setYHeadRot(0);
						Mob husk = spawn(p, "husk", 0, 0);
						husk.setNoAi(true);
						husk.snapTo(open.getX() + 0.5, y, open.getZ() + 14.5, 180, 0);
						d.setTarget(husk);
						return 0;
					});
					context.waitTicks(15);
					on(server, p -> dragon(p).breathe());
					roll(context, 55);
				}
				on(server, p -> {
					all(p).forEach(Entity::discard);
					return 0;
				});
			}
			look = null;
			if (scenes.contains("ride")) {
				on(server, p -> {
					int y = ground(p, open.getX(), open.getZ());
					Dragon d = own(p, DragonKind.EMBER, 1.4f, 0, 0);
					d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
					d.snapTo(open.getX() + 0.5, y, open.getZ() - 9.5, 0, 0);
					p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack(), "gamemode creative @a");
					p.teleportTo(open.getX() + 0.5, y, open.getZ() - 9.5);
					p.forceSetRotation(0, false, 10, false);
					p.startRiding(d, true, true);
					return 0;
				});
				context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
				context.waitTicks(30);
				rolling = true;
				context.getInput().holdKey(o -> o.keyUp);
				context.waitTicks(45);
				context.getInput().holdKey(o -> o.keyJump);
				context.waitTicks(70);
				context.getInput().releaseKey(o -> o.keyJump);
				steer = new float[]{0.9f, 0.05f};
				context.waitTicks(60);
				steer = new float[]{0, 0};
				context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
				context.waitTicks(60);
				rolling = false;
				context.getInput().releaseKey(o -> o.keyUp);
			}
			context.waitTicks(5);
			context.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				mc.options.renderDistance().set(5);
			});
			context.getInput().pressKey(o -> o.keyToggleGui);
		}
	}

	private static int frame;
	public static volatile boolean rolling;
	/** Which dragon the camera follows. */
	public static volatile Class<? extends Dragon> star = Dragon.class;
	public static volatile java.util.function.Consumer<Dragon> act;
	/** The camera: degrees beside the dragon's nose, how far, how high, degrees more every tick, and how far ahead of the dragon it looks. */
	public static volatile double[] look;
	public static volatile float[] steer = {0, 0};

	public static void roll(ClientGameTestContext context, int ticks) {
		rolling = true;
		context.waitTicks(ticks);
		rolling = false;
		act = null;
		context.waitTicks(1);
	}

	/** Runs at the end of every tick of the client: moves the camera, and keeps the picture. One for each tick, so 20 a second are true speed. */
	public static void shoot(net.minecraft.client.Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		double[] l = look;
		if (l != null) {
			mc.level.getEntitiesOfClass(Dragon.class, mc.player.getBoundingBox().inflate(120), Entity::isAlive).stream().filter(star::isInstance).findFirst().ifPresent(d -> {
				if (rolling) {
					l[0] += l[3];
				}
				Vec3 nose = Vec3.directionFromRotation(0, d.getYRot());
				Vec3 to = d.position().add(nose.scale(l[4])).add(0, 2, 0);
				Vec3 from = to.add(Vec3.directionFromRotation(0, (float) (d.getYRot() - l[0])).scale(l[1])).add(0, l[2] - 2, 0);
				Vec3 way = to.subtract(from);
				Vec3 was = mc.player.position();
				mc.player.setPos(from.x, from.y - mc.player.getEyeHeight(), from.z);
				boolean near = was.distanceTo(mc.player.position()) < 5;
				mc.player.xo = mc.player.xOld = near ? was.x : mc.player.getX();
				mc.player.yo = mc.player.yOld = near ? was.y : mc.player.getY();
				mc.player.zo = mc.player.zOld = near ? was.z : mc.player.getZ();
				mc.player.setDeltaMovement(Vec3.ZERO);
				mc.player.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
				mc.player.setXRot((float) Math.toDegrees(Math.atan2(-way.y, way.horizontalDistance())));
			});
		} else if (rolling) {
			mc.player.setYRot(mc.player.getYRot() + steer[0]);
			mc.player.setXRot(mc.player.getXRot() + steer[1]);
		}
		if (rolling) {
			java.nio.file.Path file = mc.gameDirectory.toPath().resolve("screenshots").resolve(String.format(Locale.ROOT, "film_%04d.png", frame++));
			net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
				try (image) {
					java.nio.file.Files.createDirectories(file.getParent());
					image.writeToFile(file);
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
			});
		}
	}

	public static int ground(ServerPlayer p, int x, int z) {
		return p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
	}

	/** Without the things on the screen. */
	public static void clear(ClientGameTestContext context, String name) {
		context.getInput().pressKey(o -> o.keyToggleGui);
		context.waitTicks(1);
		context.takeScreenshot(name);
		context.getInput().pressKey(o -> o.keyToggleGui);
	}

	public static void still(Dragon d, float yaw) {
		d.setNoAi(true);
		d.setNoGravity(true);
		d.setYRot(yaw);
		d.setYBodyRot(yaw);
		d.setYHeadRot(yaw);
	}

	// --- Saving ---

	private static void load(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			Skills.set(p, skilled());
			Dragon d = own(p, DragonKind.SUN, 1.7f, 0.5, 6);
			d.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			p.teleportTo(0.5, Y, 2);
			click(p, d);
			check(p.getVehicle() == d, "To sit on it");
			return 0;
		});
		context.waitTicks(20);
		context.getInput().holdKeyFor(o -> o.keyJump, 40);
		// Another dragon of this player falls while they are away: its soul waits in the world.
		server.runOnServer(s -> {
			try {
				var field = Dragons.class.getDeclaredField("WAITING");
				field.setAccessible(true);
				@SuppressWarnings("unchecked")
				var waiting = (net.fabricmc.fabric.api.attachment.v1.AttachmentType<List<DragonSoul>>) field.get(null);
				s.overworld().setAttached(waiting, List.of(new DragonSoul(DragonKind.BLOOM, 2, List.of(), java.util.Optional.empty(), s.getPlayerList().getPlayers().getFirst().getUUID(), "", true, java.util.Optional.empty(), java.util.Optional.empty())));
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	private static void relog(ClientGameTestContext context, TestWorldSave save) {
		try (TestSingleplayerContext sp = save.open()) {
			TestServerContext server = sp.getServer();
			context.waitTicks(60);
			on(server, p -> {
				check(p.getVehicle() instanceof Dragon, "The player must sit on the dragon again, not on " + p.getVehicle());
				Dragon d = (Dragon) p.getVehicle();
				check(d.kind() == DragonKind.SUN && d.growth() >= 1.7f && d.growth() < 1.8f && d.isSaddled() && d.isOwnedBy(p) && d.getY() > Y + 4, "In the air, and still the same: " + d.growth() + " at " + d.position());
				DragonSoul waited = find(p, Dragons.EGG_ITEM).get(Dragons.SOUL);
				check(waited.kind() == DragonKind.BLOOM && waited.growth() == 2, "The egg of a dragon that fell meanwhile must be there");
				check(d.getMaxHealth() > 130 && d.getHealth() > 130, "With its health, not " + d.getHealth());
				return 0;
			});
			double from = at(server).z;
			context.getInput().holdKeyFor(o -> o.keyUp, 40);
			check(at(server).z > from + 8, "And it must fly on");
			log("Saved in the air and back");
		}
	}

	// --- Helpers ---

	public static SkillData skilled() {
		SkillData data = SkillData.EMPTY;
		for (Skill skill : new Skill[]{Skill.RIDING, Skill.SWORDS, Skill.TOUGHNESS, Skill.LUCK}) {
			data = data.withPassed(skill, 4).withXp(skill, Leveling.totalXpFor(45));
		}
		return data;
	}

	private static Dragon own(ServerPlayer p, DragonKind kind, float growth, double x, double z) {
		Dragon d = (Dragon) Dragons.DRAGON.create(p.level(), EntitySpawnReason.COMMAND);
		d.snapTo(x, Y, z, 180, 0);
		d.setKind(kind);
		d.setGrowth(growth);
		d.setHealth(d.getMaxHealth());
		d.tame(p);
		p.level().addFreshEntity(d);
		// The lead for the first tamed animal.
		p.getInventory().clearContent();
		return d;
	}

	private static List<Dragon> all(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(200), Entity::isAlive);
	}

	private static Dragon dragon(ServerPlayer p) {
		return all(p).stream().findFirst().orElseThrow(() -> new AssertionError("No dragon"));
	}

	private static void feed(ServerPlayer p, Dragon d, Item food) {
		p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 10));
		check(click(p, d), "It must react to " + food);
	}

	private static Item morsel(DragonKind kind) {
		return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("livingseasons", kind.getSerializedName() + "_morsel"));
	}

	private static ItemStack find(ServerPlayer p, Item item) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			if (p.getInventory().getItem(i).is(item)) {
				return p.getInventory().getItem(i);
			}
		}
		throw new AssertionError("No " + item + " in the inventory");
	}

	private static Mob spawn(ServerPlayer p, String type, double x, double z) {
		Mob mob = (Mob) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(type)).create(p.level(), EntitySpawnReason.COMMAND);
		mob.snapTo(x, Y, z, 0, 0);
		p.level().addFreshEntity(mob);
		return mob;
	}

	private static boolean click(ServerPlayer p, Entity entity) {
		return entity.interact(p, InteractionHand.MAIN_HAND, entity.position()).consumesAction();
	}

	private static Vec3 at(TestServerContext server) {
		return on(server, p -> p.getVehicle() == null ? p.position() : p.getVehicle().position());
	}

	private static void clean(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			p.stopRiding();
			all(p).forEach(Entity::discard);
			p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(200)).forEach(Entity::discard);
			p.getInventory().clearContent();
			return 0;
		});
		server.runCommand("tp @p 0.5 " + Y + " 0.5 0 0");
		context.waitTicks(10);
	}

	private static void photo(ClientGameTestContext context, TestServerContext server, String name, double x, double y, double z, double atX, double atY, double atZ) {
		double yaw = Math.toDegrees(Math.atan2(-(atX - x), atZ - z));
		double pitch = Math.toDegrees(Math.atan2(y - atY, Math.hypot(atX - x, atZ - z)));
		server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.2f %.2f", x, Y + y - 1.62, z, yaw, pitch));
		context.waitTicks(8);
		context.takeScreenshot(name);
	}

	private static void shot(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		TestCompat.clearToasts(context);
		context.waitTicks(1);
		context.takeScreenshot(name);
	}

	public static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[DragonTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
