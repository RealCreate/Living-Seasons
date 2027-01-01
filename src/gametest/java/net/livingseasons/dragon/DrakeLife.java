package net.livingseasons.dragon;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.test.Bot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.function.Function;

/** How the wild dragons live: whom they trust, who must be beaten, how they carry and fight, where they come from, and two players with one of them. LS_LIFE picks parts: trust, attack, garden, land, shared. */
final class DrakeLife {
	private static final String PARTS = System.getenv().getOrDefault("LS_LIFE", ".*");
	private static final int Y = -60;
	private final ClientGameTestContext context;
	private TestServerContext server;
	private Drake drake;

	DrakeLife(ClientGameTestContext context) {
		this.context = context;
	}

	void run() {
		if (!"comfort".matches(PARTS) && !"trust".matches(PARTS) && !"attack".matches(PARTS) && !"garden".matches(PARTS)) {
			real();
			return;
		}
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			server = sp.getServer();
			for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 4000", "weather clear", "season set summer 3", "gamemode survival @a", "kill @e[type=!player]")) {
				server.runCommand(c);
			}
			context.waitTicks(10);
			if ("trust".matches(PARTS)) {
				for (Species s : Species.values()) {
					if (!s.id.matches(System.getenv().getOrDefault("LS_SCENE", ".*"))) {
						continue;
					}
					trust(s);
				}
				shy();
			}
			if ("attack".matches(PARTS)) {
				for (Species s : Species.values()) {
					attack(s);
				}
			}
			if ("comfort".matches(PARTS)) {
				comfort(Species.RIMEFEATHER, "winter", "midnight");
				comfort(Species.DUNESTRIDER, "summer", "noon");
				comfort(Species.ASHMANE, "summer", "noon");
			}
			if ("garden".matches(PARTS)) {
				garden();
			}
		}
		real();
	}

	private void real() {
		if ("land".matches(PARTS)) {
			land();
		}
		if ("shared".matches(PARTS)) {
			shared();
		}
	}

	private static void check(boolean fine, String what) {
		if (!fine) {
			throw new AssertionError(what);
		}
	}

	private static void log(String text) {
		System.out.println("[DrakeTest] " + text);
	}

	private <T> T on(Function<ServerPlayer, T> what) {
		return server.computeOnServer(s -> what.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private void put(Species species, double x, double z) {
		on(p -> {
			p.level().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new AABB(p.blockPosition()).inflate(200), e -> e != p).forEach(net.minecraft.world.entity.Entity::discard);
			p.stopRiding();
			p.setHealth(20);
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			p.connection.teleport(0.5, Y, 0.5, 0, 0);
			drake = species.type().create(p.level(), EntitySpawnReason.COMMAND);
			drake.anyCoat();
			drake.snapTo(x, Y, z, 180, 0);
			return p.level().addFreshEntity(drake);
		});
	}

	private static ItemStack food(Species species) {
		return new ItemStack(BuiltInRegistries.ITEM.getTagOrEmpty(species.food).iterator().next(), 16);
	}

	/** One of them from a stranger to an egg and back. */
	private void trust(Species species) {
		put(species, 0.5, 5.5);
		context.waitTicks(20);
		boolean proud = species.temper == Species.Temper.PROUD;
		on(p -> {
			check(drake.isFree() && !drake.isTame(), species.id + " is not free");
			check(drake.getMaxHealth() == species.health, species.id + " has health " + drake.getMaxHealth());
			check(!drake.canUseSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE), species.id + " can be saddled while it is free");
			p.setItemInHand(InteractionHand.MAIN_HAND, food(species));
			if (proud) {
				drake.mobInteract(p, InteractionHand.MAIN_HAND);
				check(p.getMainHandItem().getCount() == 16, "a proud one eats before it is beaten");
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 100000, 5));
			}
			return 0;
		});
		if (proud) {
			for (int i = 0; i < 60 && !on(p -> drake.isDown()); i++) {
				on(p -> drake.hurtServer(p.level(), p.damageSources().playerAttack(p), 14));
				context.waitTicks(11);
			}
			on(p -> {
				check(drake.isDown() && drake.isAlive(), "it does not give up: " + drake.getHealth());
				return 0;
			});
			context.waitTicks(30);
			on(p -> {
				check(drake.getTarget() == null, "beaten, and still it fights");
				return 0;
			});
			context.takeScreenshot("drake_beaten");
		}
		for (int i = 0; i < species.meals; i++) {
			int meal = i;
			on(p -> {
				check(!drake.isTame(), species.id + " is won after " + meal);
				drake.mobInteract(p, InteractionHand.MAIN_HAND);
				int left = p.getMainHandItem().getCount();
				check(meal == species.meals - 1 || left == 15 - meal, species.id + " ate " + (16 - left) + " after " + (meal + 1));
				if (meal == 0) {
					drake.mobInteract(p, InteractionHand.MAIN_HAND);
					check(p.getMainHandItem().getCount() == left, species.id + " eats with a full mouth");
				}
				return 0;
			});
			if (i < species.meals - 1) {
				context.waitTicks(Drake.CHEWS + 5);
			}
		}
		on(p -> {
			check(drake.isTame() && drake.isOwnedBy(p) && !drake.isDown(), species.id + " is not won");
			drake.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			check(p.startRiding(drake, true, false) && drake.getControllingPassenger() == p, species.id + " carries nobody");
			return 0;
		});
		context.waitTicks(15);
		Vec3 from = on(p -> drake.position());
		context.getInput().holdKey(o -> o.keyUp);
		if (species.flies()) {
			context.getInput().holdKey(o -> o.keyJump);
		}
		context.waitTicks(40);
		context.getInput().releaseKey(o -> o.keyJump);
		context.waitTicks(20);
		context.takeScreenshot("drake_ride_" + species.id);
		context.getInput().releaseKey(o -> o.keyUp);
		on(p -> {
			Vec3 way = drake.position().subtract(from);
			log("%s carried its rider %.0f blocks in three seconds, %.0f up".formatted(species.id, way.horizontalDistance(), way.y));
			check(way.horizontalDistance() > 5 && (!species.flies() || way.y > 2), species.id + " does not move: " + way);
			p.stopRiding();
			p.connection.teleport(0.5, Y, 0.5, 0, 0);
			String coat = drake.coat();
			DragonSoul soul = drake.soul();
			check(soul != null, species.id + " has no soul");
			Drake again = species.type().create(p.level(), EntitySpawnReason.COMMAND);
			again.take(soul);
			check(again.coat().equals(coat) && again.species() == species && soul.wild().orElse("").equals(species.id + "/" + coat), species.id + " comes back as another: " + soul.wild());
			drake.hurtServer(p.level(), p.level().damageSources().genericKill(), 10000);
			return 0;
		});
		context.waitTicks(50);
		on(p -> {
			check(!drake.isAlive(), species.id + " does not fall");
			boolean egg = p.getInventory().hasAnyMatching(i -> i.is(Dragons.EGG_ITEM)) || !p.level().getEntitiesOfClass(ItemEntity.class, drake.getBoundingBox().inflate(40), e -> e.getItem().is(Dragons.EGG_ITEM)).isEmpty()
				|| BlockPos.betweenClosedStream(drake.getBoundingBox().inflate(6)).anyMatch(b -> p.level().getBlockState(b).is(Dragons.EGG));
			check(egg, species.id + " leaves no egg");
			p.getInventory().clearContent();
			return 0;
		});
		log(species.id + " trusts, carries and returns");
	}

	/** A shy one runs from who runs at it, and comes to who holds out its food. */
	private void shy() {
		put(Species.DUNESTRIDER, 0.5, 7.5);
		context.waitTicks(80);
		double far = on(p -> (double) drake.distanceTo(p));
		check(far > 9, "a shy one stays at " + far);
		put(Species.DUNESTRIDER, 0.5, 13.5);
		on(p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, food(Species.DUNESTRIDER));
			return 0;
		});
		context.waitTicks(160);
		double near = on(p -> (double) drake.distanceTo(p));
		check(near < 7, "it does not come for its food: " + near);
		log("shy: runs to %.0f, comes to %.0f".formatted(far, near));
	}

	/** What its attack does to a zombie in front of it. */
	private void attack(Species species) {
		put(species, 0.5, 0.5);
		LivingEntity[] foe = {null};
		on(p -> {
			p.connection.teleport(-9.5, Y, 0.5, -90, 0);
			drake.won(p);
			drake.setOrderedToSit(false);
			foe[0] = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
			foe[0].snapTo(0.5, Y, 5.5, 180, 0);
			((net.minecraft.world.entity.Mob) foe[0]).setNoAi(species != Species.GALEWING && species != Species.MOSSBACK);
			foe[0].getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
			foe[0].setHealth(400);
			p.level().addFreshEntity(foe[0]);
			drake.setTarget(foe[0]);
			return 0;
		});
		boolean slow = false, blind = false, burns = false;
		double up = 0;
		for (int i = 0; i < 60; i++) {
			context.waitTicks(3);
			slow |= on(p -> foe[0].hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS));
			blind |= on(p -> foe[0].hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS));
			burns |= on(p -> foe[0].isOnFire());
			up = Math.max(up, on(p -> foe[0].getY() - Y));
		}
		float hurt = on(p -> 400 - foe[0].getHealth());
		log("%s in nine seconds: %.0f damage, slow %s, blind %s, burns %s, thrown up %.1f".formatted(species.id, hurt, slow, blind, burns, up));
		check(hurt > 5, species.id + " does no harm");
		check(species != Species.ASHMANE && species != Species.EMBERLASH || burns, "no fire");
		check(species != Species.DUSKVEIL || blind, "no dusk");
		check(species != Species.TWINREED || slow, "no frost");
		check(species != Species.DUNESTRIDER || blind, "no sand");
		check(species != Species.MOSSBACK || slow && up > 0.3, "no stamp");
		check(species != Species.GALEWING || up > 0.3, "no gale");
	}

	/** What it does for who sits on it. */
	private void comfort(Species species, String season, String time) {
		server.runCommand("season set " + season + " 4");
		server.runCommand("time set " + time);
		if (species == Species.DUNESTRIDER) {
			server.runCommand("fillbiome -20 -64 -20 20 -40 20 desert");
		}
		put(species, 0.5, 4.5);
		context.waitTicks(20);
		on(p -> {
			p.removeAllEffects();
			float before = net.livingseasons.survival.BodyTemperature.feelsLike(p.level(), p);
			var husk = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
			husk.snapTo(0.5, Y, 20.5, 180, 0);
			double seen = p.getVisibilityPercent(p.level(), husk);
			drake.won(p);
			drake.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			check(p.startRiding(drake, true, false), "cannot sit on it");
			float after = net.livingseasons.survival.BodyTemperature.feelsLike(p.level(), p);
			double hidden = p.getVisibilityPercent(p.level(), husk);
			log("%s: feels %.2f on foot and %.2f on it, seen %.2f and %.2f".formatted(species.id, before, after, seen, hidden));
			check(species != Species.RIMEFEATHER || before < -0.1 && after > -0.06 && hidden < seen * 0.5, "no warmth or no hiding");
			check(species != Species.DUNESTRIDER || before > 0.3 && after < 0.31, "no shade");
			return 0;
		});
		context.waitTicks(25);
		on(p -> {
			check(species != Species.ASHMANE || p.hasEffect(net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE), "no help against fire");
			p.stopRiding();
			return 0;
		});
	}

	private void garden() {
		put(Species.MOSSBACK, 0.5, 5.5);
		on(p -> {
			Mossback moss = (Mossback) drake;
			moss.won(p);
			moss.setOrderedToSit(true);
			for (String season : List.of("spring", "summer", "fall", "winter")) {
				var loot = p.level().getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, net.livingseasons.LivingSeasons.id("gameplay/mossback_garden/" + season)));
				check(loot != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "nothing grows in " + season);
			}
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
			moss.mobInteract(p, InteractionHand.MAIN_HAND);
			check(!moss.hasGarden(), "it is not cut");
			var fell = p.level().getEntitiesOfClass(ItemEntity.class, moss.getBoundingBox().inflate(5));
			log("garden: " + fell.stream().map(e -> e.getItem().toString()).toList());
			check(!fell.isEmpty(), "nothing falls");
			fell.forEach(net.minecraft.world.entity.Entity::discard);
			moss.mobInteract(p, InteractionHand.MAIN_HAND);
			check(p.level().getEntitiesOfClass(ItemEntity.class, moss.getBoundingBox().inflate(5)).isEmpty(), "it can be cut twice");
			for (int x = -4; x <= 4; x++) {
				for (int z = 9; z < 12; z++) {
					p.level().setBlockAndUpdate(new BlockPos(x, Y - 1, z), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7));
					p.level().setBlockAndUpdate(new BlockPos(x, Y, z), net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState());
				}
			}
			for (int i = 0; i < 400; i++) {
				moss.tickCount = 160 * (i + 1);
				moss.live(p.level());
			}
			int grown = 0;
			for (int x = -4; x <= 4; x++) {
				for (int z = 9; z < 12; z++) {
					var s = p.level().getBlockState(new BlockPos(x, Y, z));
					grown += s.is(net.minecraft.world.level.block.Blocks.WHEAT) ? s.getValue(net.minecraft.world.level.block.CropBlock.AGE) : 0;
				}
			}
			log("wheat around it grew " + grown + " steps");
			check(grown > 20, "nothing grows near it");
			return 0;
		});
	}

	/** Who comes in which land. */
	private void land() {
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("4242")).create()) {
			server = sp.getServer();
			for (String c : List.of("gamerule advance_time false", "gamerule spawn_mobs false", "time set 4000", "gamemode creative @a", "season set summer 3")) {
				server.runCommand(c);
			}
			context.runOnClient(mc -> mc.options.renderDistance().set(8));
			for (Species species : Species.values()) {
				if (!species.id.matches(System.getenv().getOrDefault("LS_SCENE", ".*"))) {
					continue;
				}
				var found = on(p -> p.level().findClosestBiome3d(b -> b.is(species.home), p.blockPosition(), 6000, 64, 64));
				if (found == null) {
					log("no land for " + species.id);
					continue;
				}
				BlockPos at = found.getFirst();
				on(p -> {
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					p.teleportTo(p.level(), at.getX() + 0.5, 160, at.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
					return 0;
				});
				for (int i = 0; i < 60 && !on(p -> p.level().isPositionEntityTicking(at)); i++) {
					context.waitTicks(20);
				}
				context.waitTicks(100);
				Map<String, Integer> who = new TreeMap<>();
				double cost = on(p -> {
					int ground = p.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
					p.teleportTo(p.level(), at.getX() + 0.5, ground + 4, at.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
					long start = System.nanoTime();
					for (int i = 0; i < 40; i++) {
						Drake d = DrakeSpawns.someone(p.level(), p);
						if (d != null) {
							who.merge(d.species().id, 1, Integer::sum);
							check(DrakeSpawns.someone(p.level(), p) == null, "a second one comes");
							if (i < 39) {
								p.level().getEntitiesOfClass(Drake.class, p.getBoundingBox().inflate(200)).forEach(net.minecraft.world.entity.Entity::discard);
							}
						}
					}
					return (System.nanoTime() - start) / 4e7;
				});
				log("%s at %s: %s of 40, %.2f ms a try".formatted(species.id, on(p -> p.level().getBiome(at).getRegisteredName()), who, cost));
			}
		}
	}

	/** Two players on a real server: one wins it, the other sees it, cannot take it, and neither loses it when they leave. */
	private void shared() {
		Properties properties = new Properties();
		properties.setProperty("online-mode", "false");
		properties.setProperty("level-type", "minecraft:flat");
		try (TestDedicatedServerContext dedicated = context.worldBuilder().createServer(properties); TestDedicatedServerConnection connection = dedicated.connect()) {
			server = dedicated;
			for (String c : List.of("gamerule advance_time false", "gamerule spawn_mobs false", "time set 4000", "season set summer 3", "gamemode creative @a")) {
				server.runCommand(c);
			}
			context.waitTicks(20);
			put(Species.GALEWING, 0.5, 6.5);
			Bot[] bot = {null};
			on(p -> {
				bot[0] = Bot.join(p.level().getServer(), "Other");
				ServerPlayer other = bot[0].player();
				other.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				other.connection.teleport(3.5, Y, 6.5, 0, 0);
				drake.setCoat("storm");
				drake.won(other);
				drake.setItemSlot(net.minecraft.world.entity.EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
				return 0;
			});
			context.waitTicks(20);
			int id = on(p -> drake.getId());
			context.runOnClient(mc -> {
				check(mc.level.getEntity(id) instanceof Drake d && d.coat().equals("storm") && d.isTame(), "the other player sees another dragon");
			});
			on(p -> {
				check(!drake.isOwnedBy(p), "it belongs to both");
				p.setItemInHand(InteractionHand.MAIN_HAND, food(Species.GALEWING));
				drake.mobInteract(p, InteractionHand.MAIN_HAND);
				check(drake.isOwnedBy(bot[0].player()), "it was taken away");
				check(bot[0].player().startRiding(drake, true, false), "the other cannot ride");
				return 0;
			});
			context.waitTicks(5);
			on(p -> {
				drake.setOnGround(false);
				bot[0].steer(drake.position().add(0, 9, 0));
				return 0;
			});
			context.waitTicks(25);
			on(p -> {
				drake.setOnGround(false);
				bot[0].steer(drake.position().add(0, 0, 4));
				return 0;
			});
			context.waitTicks(3);
			log("on the server: " + on(p -> drake.isVehicle() + " " + drake.isFlying() + " " + drake.position()));
			context.runOnClient(mc -> check(mc.level.getEntity(id) instanceof Drake d && d.isVehicle() && d.isFlying(), "the flight is not seen: " + (mc.level.getEntity(id) instanceof Drake d ? d.isVehicle() + " " + d.isFlying() + " " + d.position() : "no dragon")));
			context.takeScreenshot("drake_shared");
			log("two players: seen, owned, ridden");
		}
	}
}
