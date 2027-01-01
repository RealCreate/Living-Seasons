package net.livingseasons.dragon;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.livingseasons.test.Bot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;

/** What the duskveil, quillcrest, emberlash, cragback and twinreed do for their owner, on a real server with a second player on it. */
final class FiveWays {
	private static final int Y = -60;
	private final ClientGameTestContext context;
	private TestDedicatedServerContext server;
	private Drake drake;
	private Mob enemy, friend;
	private ServerPlayer other;

	FiveWays(ClientGameTestContext context) {
		this.context = context;
	}

	/** The server keeps its own time, so its ticks are the ones that count. */
	private void waits(int ticks) {
		int until = server.computeOnServer(s -> s.getTickCount()) + ticks;
		while (server.computeOnServer(s -> s.getTickCount()) < until) {
			context.waitTick();
		}
	}

	private static void log(String s) {
		System.out.println("[FiveWays] " + s);
	}

	private static final List<String> WRONG = new java.util.ArrayList<>();

	/** Goes on after a failure, so that one run tells everything. */
	private static void check(boolean ok, String message) {
		log((ok ? "ok: " : "WRONG: ") + message);
		if (!ok) {
			WRONG.add(message);
		}
	}

	private <T> T on(Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().stream().filter(p -> p != other).findFirst().orElseThrow()));
	}

	void run() {
		Properties properties = new Properties();
		properties.setProperty("online-mode", "false");
		properties.setProperty("level-type", "minecraft:flat");
		properties.setProperty("generate-structures", "false");
		try (TestDedicatedServerContext s = context.worldBuilder().setUseConsistentSettings(false).createServer(properties); TestDedicatedServerConnection connection = s.connect()) {
			server = s;
			for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 6000", "weather clear", "difficulty normal", "gamemode survival @a")) {
				s.runCommand(c);
			}
			context.getInput().resizeWindow(320, 200);
			s.runOnServer(game -> {
				other = Bot.join(game, "Other").player();
				other.setGameMode(GameType.SURVIVAL);
			});
			waits(40);
			on(p -> {
				Drake d = Species.DUSKVEIL.type().create(p.level(), EntitySpawnReason.COMMAND);
				d.snapTo(3.5, Y, 0.5);
				p.level().addFreshEntity(d);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RABBIT, 16));
				d.interact(p, InteractionHand.MAIN_HAND, d.position());
				check(p.getMainHandItem().getCount() == 16 && !d.knows(p), "a duskveil eats nothing from someone who cannot ride it yet");
				d.discard();
				return 0;
			});
			for (String skill : List.of("riding", "swords", "toughness", "luck")) {
				s.runCommand("skills set " + on(p -> p.getPlainTextName()) + " " + skill + " 40");
			}
			waits(5);
			String lies = on(p -> {
				java.util.Map<String, Integer> found = new java.util.TreeMap<>();
				for (BlockPos pos : BlockPos.betweenClosed(-20, Y, -25, 36, Y + 11, 12)) {
					if (!p.level().getBlockState(pos).isAir()) {
						found.merge(p.level().getBlockState(pos).getBlock().toString(), 1, Integer::sum);
					}
				}
				return found.toString();
			});
			log("on the field lies " + lies);
			s.runCommand("fill -20 -60 -25 36 -49 12 air");
			s.runCommand("fill -20 -61 -25 36 -61 12 grass_block");
			for (Species species : List.of(Species.DUSKVEIL, Species.QUILLCREST, Species.EMBERLASH, Species.CRAGBACK, Species.TWINREED)) {
				if (!species.id.matches(System.getenv().getOrDefault("LS_SCENE", ".*"))) {
					continue;
				}
				court(species);
				switch (species) {
					case DUSKVEIL -> duskveil();
					case QUILLCREST -> quillcrest();
					case EMBERLASH -> emberlash();
					case CRAGBACK -> cragback();
					default -> twinreed();
				}
				on(p -> {
					p.stopRiding();
					drake.discard();
					enemy = discard(enemy);
					friend = discard(friend);
					return 0;
				});
			}
			if (!WRONG.isEmpty()) {
				throw new AssertionError(String.join("; ", WRONG));
			}
		}
	}

	private static Mob discard(Mob mob) {
		if (mob != null) {
			mob.discard();
		}
		return null;
	}

	/** Finds one, feeds it until it trusts them, and sees that the second player cannot take it. */
	private void court(Species species) {
		on(p -> {
			p.teleportTo(p.level(), 0.5, Y, 0.5, Set.of(), -90, 0, true);
			other.teleportTo(p.level(), 0.5, Y, 6.5, Set.of(), -90, 0, true);
			drake = species.type().create(p.level(), EntitySpawnReason.COMMAND);
			drake.setNoAi(true);
			drake.setCoat(species.coats.getLast());
			drake.snapTo(5.5, Y, 0.5, -90, 0);
			check(p.level().addFreshEntity(drake), species.id + " is there");
			Item food = p.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ITEM).getOrThrow(species.food).get(0).value();
			if (species.temper == Species.Temper.PROUD) {
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 16));
				drake.interact(p, InteractionHand.MAIN_HAND, drake.position());
				check(p.getMainHandItem().getCount() == 16, species.id + " takes nothing before it is beaten");
				p.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.RESISTANCE, 100000, 5));
			}
			return 0;
		});
		if (species.temper == Species.Temper.PROUD) {
			// Hits only count with a pause between them.
			for (int i = 0; i < 40 && !on(p -> drake.isDown()); i++) {
				on(p -> drake.hurtServer(p.level(), p.damageSources().playerAttack(p), 14));
				waits(11);
			}
			on(p -> {
				check(drake.isDown() && drake.isAlive(), species.id + " gives up and lives");
				return 0;
			});
		}
		waits(5);
		for (int meal = 0; meal < species.meals; meal++) {
			on(p -> {
				Item food = p.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ITEM).getOrThrow(species.food).get(0).value();
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 16));
				drake.interact(p, InteractionHand.MAIN_HAND, drake.position());
				return 0;
			});
			// Swallowed at once, or the test would take minutes.
			on(p -> drake.chews = 0);
			waits(3);
		}
		on(p -> {
			check(drake.isTame() && drake.isOwnedBy(p), species.id + " trusts after " + species.meals + " meals");
			check(!drake.isOwnedBy(other), species.id + " is not the other player's");
			drake.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			p.getInventory().clearContent();
			return 0;
		});
		String seen = context.computeOnClient(mc -> {
			for (var e : mc.level.entitiesForRendering()) {
				if (e instanceof Drake d && d.species() == species) {
					return d.coat();
				}
			}
			return "none";
		});
		check(seen.equals(species.coats.getLast()), "a player sees the rare coat of the " + species.id);
	}

	private Mob put(EntityType<? extends Mob> type, double x, double z) {
		return on(p -> {
			Mob mob = type.create(p.level(), EntitySpawnReason.COMMAND);
			mob.setNoAi(true);
			mob.setPersistenceRequired();
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			mob.snapTo(x, Y, z, 90, 0);
			p.level().addFreshEntity(mob);
			return mob;
		});
	}

	private void ride() {
		on(p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			check(p.startRiding(drake, true, true), "its owner can ride the " + drake.species().id);
			return 0;
		});
		waits(25);
	}

	private void duskveil() {
		ride();
		server.runCommand("time set 16000");
		enemy = put(EntityTypes.ZOMBIE, 13.5, 0.5);
		friend = put(EntityTypes.COW, 12.5, 1.5);
		context.runOnClient(mc -> {
			mc.player.setYRot(-90);
			mc.player.setXRot(8);
		});
		waits(25);
		on(p -> {
			check(p.hasEffect(MobEffects.NIGHT_VISION), "the rider of a duskveil sees in the dark");
			drake.breatheFor(p);
			return 0;
		});
		waits(50);
		on(p -> {
			check(enemy.getHealth() < enemy.getMaxHealth() || !enemy.isAlive(), "its breath hurts a zombie");
			check(friend.getLastDamageSource() == null, "and spares a cow" + ", " + friend.getHealth() + " of " + friend.getMaxHealth() + ", " + friend.getLastDamageSource());
			return 0;
		});
		server.runCommand("time set 6000");
	}

	private void quillcrest() {
		enemy = put(EntityTypes.HUSK, 16.5, 0.5);
		friend = put(EntityTypes.COW, 12.5, 0.5);
		on(p -> {
			drake.setOrderedToSit(true);
			return 0;
		});
		waits(160);
		on(p -> {
			check(!enemy.isAlive() || enemy.getHealth() < enemy.getMaxHealth(), "a quillcrest that stays guards against a husk");
			check(friend.getLastDamageSource() == null, "and its quills pass a cow" + ", " + friend.getHealth() + " of " + friend.getMaxHealth() + ", " + friend.getLastDamageSource());
			return 0;
		});
		waits(130);
		on(p -> {
			check(p.level().getEntitiesOfClass(ItemEntity.class, new AABB(-40, Y - 2, -40, 60, Y + 20, 40), e -> e.getItem().is(Items.ARROW)).isEmpty(), "thrown quills cannot be gathered");
			enemy.discard();
			return 0;
		});
		waits(130);
		check(on(p -> p.level().getEntitiesOfClass(Arrow.class, new AABB(-60, Y - 2, -60, 90, Y + 40, 60)).size()) == 0, "no quills are left lying");
	}

	private void emberlash() {
		enemy = put(EntityTypes.HUSK, 5.5, 4.5);
		friend = put(EntityTypes.COW, 5.5, -3.5);
		on(p -> {
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.RAW_IRON, 20));
			drake.interact(p, InteractionHand.MAIN_HAND, drake.position());
			check(p.getInventory().countItem(Items.IRON_INGOT) == 16 && p.getInventory().countItem(Items.RAW_IRON) == 4, "an emberlash melts 16 raw iron");
			drake.interact(p, InteractionHand.MAIN_HAND, drake.position());
			check(p.getInventory().countItem(Items.RAW_IRON) == 4, "and then has to wait");
			check(drake.breathe(), "it cracks its tail");
			return 0;
		});
		waits(20);
		on(p -> {
			check(enemy.getHealth() < enemy.getMaxHealth() && enemy.isOnFire(), "the tail burns a husk beside it");
			check(friend.getLastDamageSource() == null, "and spares a cow" + ", " + friend.getHealth() + " of " + friend.getMaxHealth() + ", " + friend.getLastDamageSource());
			for (BlockPos pos : BlockPos.betweenClosed(-6, Y - 1, -22, 16, Y - 1, -12)) {
				p.level().setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
			}
			drake.setNoAi(false);
			drake.setOrderedToSit(true);
			drake.setDeltaMovement(0, 0, 0);
			drake.snapTo(5.5, Y + 0.5, -17, 0, 0);
			return 0;
		});
		waits(30);
		on(p -> {
			check(Math.abs(drake.getY() - (Y - 0.5)) < 0.05 && drake.onGround(), "it lands on lava, at " + drake.position());
			// And once from below.
			drake.snapTo(5.5, Y - 1, -17, 0, 0);
			return 0;
		});
		waits(40);
		on(p -> {
			check(Math.abs(drake.getY() - (Y - 0.5)) < 0.15 && !drake.isOnFire(), "it stands on lava, at " + drake.position() + " " + p.level().getBlockState(drake.blockPosition()) + ", on ground " + drake.onGround() + ", flying " + drake.isFlying() + ", alive " + drake.isAlive() + ", size " + drake.getBbWidth());
			for (BlockPos pos : BlockPos.betweenClosed(-6, Y - 1, -22, 16, Y - 1, -12)) {
				p.level().setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
			}
			return 0;
		});
	}

	private void cragback() {
		on(p -> {
			ServerLevel level = p.level();
			for (BlockPos pos : BlockPos.betweenClosed(14, Y, -6, 30, Y + 8, 6)) {
				level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
			}
			level.setBlockAndUpdate(new BlockPos(18, Y + 1, 0), Blocks.DIAMOND_ORE.defaultBlockState());
			for (BlockPos pos : BlockPos.betweenClosed(24, Y, -6, 24, Y + 8, 6)) {
				level.setBlockAndUpdate(pos, Blocks.STONE_BRICKS.defaultBlockState());
			}
			drake.setNoAi(false);
			drake.snapTo(5.5, Y, 0.5, -90, 0);
			return 0;
		});
		ride();
		context.runOnClient(mc -> {
			mc.player.setYRot(-90);
			mc.player.setXRot(0);
		});
		waits(20);
		double from = on(p -> drake.getX());
		on(p -> {
			drake.breatheFor(p);
			check(((Cragback) drake).isRolling(), "a cragback rolls up");
			return 0;
		});
		waits(90);
		on(p -> {
			ServerLevel level = p.level();
			check(drake.getX() > from + 10, "it rolls " + (drake.getX() - from) + " blocks with its rider");
			check(level.getBlockState(new BlockPos(18, Y + 1, 0)).isAir() && level.getBlockState(new BlockPos(17, Y + 2, 0)).isAir(), "right through rock");
			check(!level.getEntitiesOfClass(ItemEntity.class, new AABB(10, Y - 1, -8, 32, Y + 10, 8), e -> e.getItem().is(Items.DIAMOND)).isEmpty() || p.getInventory().countItem(Items.DIAMOND) > 0, "the diamond fell out");
			check(level.getBlockState(new BlockPos(24, Y + 1, 0)).is(Blocks.STONE_BRICKS) && drake.getX() < 24, "and it stops at a wall that someone built");
			check(level.getBlockState(new BlockPos(18, Y - 1, 0)).is(Blocks.GRASS_BLOCK), "the floor is whole");
			check(!((Cragback) drake).isRolling() && p.getHealth() == p.getMaxHealth(), "its rider is well");
			for (BlockPos pos : BlockPos.betweenClosed(14, Y, -6, 30, Y + 8, 6)) {
				level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}
			return 0;
		});
	}

	private void twinreed() {
		enemy = put(EntityTypes.HUSK, 11.5, 2.5);
		friend = put(EntityTypes.COW, 10.5, -1.5);
		waits(90);
		on(p -> {
			check(enemy.getHealth() < enemy.getMaxHealth(), "the second head of a twinreed keeps a husk away");
			check(friend.getLastDamageSource() == null, "and spares a cow" + ", " + friend.getHealth() + " of " + friend.getMaxHealth() + ", " + friend.getLastDamageSource());
			check(drake.comfort(-1) == -0.1f && drake.comfort(1) == 0.1f, "neither cold nor heat reaches its rider");
			check(other.startRiding(drake, true, true) && p.startRiding(drake, true, true) && drake.getPassengers().size() == 2, "it carries two");
			check(drake.getControllingPassenger() == p, "and its owner steers");
			return 0;
		});
		waits(20);
		on(p -> {
			other.stopRiding();
			log(BuiltInRegistries.ENTITY_TYPE.getKey(drake.getType()) + " done");
			return 0;
		});
	}
}
