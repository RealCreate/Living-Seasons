package net.livingseasons.wild;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.livingseasons.test.Bot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Each animal on a flat world with just what it needs. The second player is the one that they fear. */
final class Life {
	private static final int Y = -60;
	private final ClientGameTestContext context;
	private final TestServerContext server;
	private ServerLevel level;
	private Bot bot;
	private final List<String> failed = new java.util.ArrayList<>();

	Life(ClientGameTestContext context, TestServerContext server) {
		this.context = context;
		this.server = server;
	}

	void run() {
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("tp @a 0 -50 0");
		server.runOnServer(s -> {
			level = s.overworld();
			bot = Bot.join(s, "Walker");
			away();
		});
		context.waitTicks(20);
		scene("squirrel", this::squirrel);
		scene("hedgehog", this::hedgehog);
		scene("bear", this::bear);
		scene("deer", this::deer);
		scene("birds", this::birds);
		scene("owl", this::owl);
		scene("stork", this::stork);
		scene("geese", this::geese);
		scene("coats", this::coats);
		WildTest.check(failed.isEmpty(), "failed: " + failed);
	}

	private void scene(String name, Runnable test) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		cmd("kill @e[type=!player]", "fill -15 -60 -15 16 -45 16 air", "fill -15 -61 -15 16 -61 16 grass_block", "gamerule spawn_mobs false", "season set summer 3", "time set 5000", "weather clear");
		server.runOnServer(s -> away());
		context.waitTicks(5);
		try {
			test.run();
			WildTest.log(name + " ok");
		} catch (AssertionError e) {
			WildTest.log(name + " FAILED: " + e.getMessage());
			failed.add(name);
		}
	}

	private void cmd(String... commands) {
		for (String c : commands) {
			server.runCommand(c);
		}
	}

	private void away() {
		put(new Vec3(60, Y, 60));
		bot.player().setGameMode(GameType.CREATIVE);
	}

	private void put(Vec3 at) {
		bot.player().teleportTo(level, at.x, at.y, at.z, java.util.Set.of(), 0, 0, true);
	}

	private void walker(double x, double z) {
		server.runOnServer(s -> {
			ServerPlayer p = bot.player();
			p.setGameMode(GameType.SURVIVAL);
			put(new Vec3(x, Y, z));
		});
	}

	private <T extends WildAnimal> T spawn(EntityType<T> type, double x, double y, double z) {
		return server.computeOnServer(s -> {
			T a = type.create(level, EntitySpawnReason.EVENT);
			a.snapTo(x, y, z, 0, 0);
			level.addFreshEntity(a);
			return a;
		});
	}

	/** Waits for something to come true, and tells how long it took. */
	private void until(String what, int ticks, Supplier<String> state, BooleanSupplier done) {
		for (int t = 0; t < ticks; t += 2) {
			if (server.computeOnServer(s -> done.getAsBoolean())) {
				WildTest.log("  " + what + " after " + t);
				return;
			}
			context.waitTicks(2);
		}
		throw new AssertionError(what + " did not happen in " + ticks + " ticks: " + server.computeOnServer(s -> state.get()));
	}

	private static String where(WildAnimal a) {
		return String.format("at %.1f %.1f %.1f act %d ground %s flies %s%s", a.getX(), a.getY(), a.getZ(), a.act(), a.onGround(), a.isFlying(), a.isRemoved() ? " gone" : "");
	}

	private void tree(int x, int z, String wood) {
		cmd("fill %d -57 %d %d -53 %d %s_leaves[persistent=true]".formatted(x - 2, z - 2, x + 2, z + 2, wood), "fill %d -60 %d %d -54 %d %s_log".formatted(x, z, x, z, wood));
	}

	private void squirrel() {
		tree(0, 0, "oak");
		tree(6, 1, "oak");
		Squirrel q = spawn(WildAnimals.SQUIRREL, 4.5, Y, -4.5);
		context.waitTicks(10);
		walker(7.5, -5.5);
		until("runs to a tree and up", 300, () -> where(q), q::isClimbing);
		until("is in the top", 200, () -> where(q), () -> q.getY() >= -52.1 && q.onGround());
		int[] leaps = {0};
		double[] was = {q.getX()};
		until("leaps", 900, () -> where(q), () -> {
			WildTest.check(!q.isRemoved() && q.getHealth() == q.getMaxHealth(), "hurt");
			boolean far = Math.abs(q.getX() - was[0]) > 2;
			was[0] = q.getX();
			return far || !q.onGround() && q.getDeltaMovement().horizontalDistance() > 0.12;
		});
		server.runOnServer(s -> away());
		until("comes down again", 3000, () -> where(q), () -> q.getY() < -59.5 && !q.isClimbing());
		server.runOnServer(s -> {
			WildTest.check(!Squirrel.plant(level, new BlockPos(1, Y, 3)), "planted at a tree");
			WildTest.check(Squirrel.plant(level, new BlockPos(6, Y, -6)), "did not plant");
			WildTest.check(level.getBlockState(new BlockPos(6, Y, -6)).is(Blocks.OAK_SAPLING), "no oak");
			WildTest.check(!Squirrel.plant(level, new BlockPos(9, Y, -9)), "planted next to a sapling");
		});
	}

	private void hedgehog() {
		cmd("time set 14000", "fill -4 -61 -4 4 -61 4 farmland[moisture=7]", "fill -4 -60 -4 4 -60 4 wheat", "gamerule random_tick_speed 0");
		Hedgehog h = spawn(WildAnimals.HEDGEHOG, 0.5, Y, 0.5);
		until("lets plants grow", 1500, () -> where(h), () -> BlockPos.betweenClosedStream(-4, Y, -4, 4, Y, 4).anyMatch(p -> level.getBlockState(p).getBlock() instanceof CropBlock c && c.getAge(level.getBlockState(p)) > 0));
		context.waitTicks(20);
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(h.position().add(1.5, 0, 0));
		});
		until("curls up", 60, () -> where(h), () -> h.act() == Hedgehog.CURL);
		server.runOnServer(s -> {
			float health = bot.player().getHealth();
			h.hurtServer(level, level.damageSources().playerAttack(bot.player()), 2);
			WildTest.check(bot.player().getHealth() < health, "no spines");
			WildTest.check(h.getHealth() > h.getMaxHealth() - 1, "the ball did not help");
			away();
		});
		until("opens again", 300, () -> where(h), () -> h.act() == 0);
		cmd("time set 5000", "gamerule random_tick_speed 3");
		until("sleeps by day", 500, () -> where(h), () -> h.act() == Hedgehog.SLEEP);
	}

	private void bear() {
		cmd("fill 4 -57 -3 12 -57 5 stone", "season set winter 3");
		Bear b = spawn(WildAnimals.BEAR, 0.5, Y, 0.5);
		until("sleeps under the roof", 900, () -> where(b), () -> b.isAsleep() && b.getX() > 3.3);
		context.waitTicks(200);
		server.runOnServer(s -> WildTest.check(b.isAsleep(), "woke by itself"));
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			bot.player().setHealth(20);
			put(b.position().add(2.4, 0, 0));
		});
		until("wakes from steps and strikes", 400, () -> where(b), () -> bot.player().getHealth() < 20);
		server.runOnServer(s -> away());
		cmd("kill @e[type=livingseasons:bear]", "season set fall 3", "fill -8 -61 -3 -4 -61 3 water", "fill -8 -62 -3 -4 -62 3 dirt");
		Bear f = spawn(WildAnimals.BEAR, 0.5, Y, 0.5);
		until("fishes", 1500, () -> where(f), () -> {
			if (Math.abs(f.getX()) > 9 || Math.abs(f.getZ()) > 9) {
				f.setPos(0.5, Y, 0.5); // strolled away from its pond
				f.getNavigation().stop();
			}
			return f.act() == Bear.FISH;
		});
		cmd("summon salmon -6 -60.5 0", "summon salmon -5 -60.5 1", "summon salmon -6 -60.5 -2");
		until("eats", 3000, () -> where(f), () -> f.act() == Bear.EAT);
		cmd("fill -8 -62 -3 -4 -61 3 grass_block");
	}

	private void deer() {
		cmd("season set fall 3");
		Deer stag = spawn(WildAnimals.DEER, 0.5, Y, 0.5), hind = spawn(WildAnimals.DEER, 3.5, Y, 2.5);
		server.runOnServer(s -> hind.setKind(Deer.HIND));
		until("grazes", 1500, () -> where(stag), () -> stag.act() == Deer.GRAZE);
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(stag.position().add(5, 0, 0));
		});
		Vec3 from = server.computeOnServer(s -> bot.player().position());
		until("both run", 200, () -> where(stag) + ", " + where(hind), () -> stag.distanceToSqr(from) > 144 && hind.distanceToSqr(from) > 100);
		server.runOnServer(s -> away());
		until("calms down", 400, () -> where(stag), () -> stag.getNavigation().isDone() && stag.act() == 0);
		server.runOnServer(s -> {
			stag.act(Deer.ROAR, 80);
		});
		context.waitTicks(40);
		server.runOnServer(s -> WildTest.check(stag.act() == Deer.ROAR, "roar broken off"));
	}

	private void birds() {
		tree(0, 0, "oak");
		for (Songbird.Kind kind : List.of(Songbird.Kind.ROBIN, Songbird.Kind.BULLFINCH, Songbird.Kind.SWALLOW, Songbird.Kind.SPARROW)) {
			Songbird b = spawn(WildAnimals.SONGBIRD, 6.5, Y, 6.5);
			cmd("season set " + (kind == Songbird.Kind.BULLFINCH ? "winter 3" : "summer 3"));
			server.runOnServer(s -> b.setKind(kind.ordinal()));
			until(kind.id + " flies", 1500, () -> where(b), b::isFlying);
			if (kind != Songbird.Kind.SWALLOW) {
				until(kind.id + " lands", 1200, () -> where(b), () -> !b.isFlying() && b.onGround());
				server.runOnServer(s -> {
					bot.player().setGameMode(GameType.SURVIVAL);
					put(b.position().add(1.5, 0, 0));
				});
				until(kind.id + " is shy", 60, () -> where(b), b::isFlying);
			} else {
				context.waitTicks(200);
				server.runOnServer(s -> WildTest.check(b.isFlying() && b.getY() > Y && b.getY() < Y + 60, "swallow " + where(b)));
			}
			server.runOnServer(s -> {
				away();
				WildTest.check(!b.isRemoved() && !b.isInWall(), where(b));
				b.discard();
			});
		}
	}

	private void coats() {
		Deer a = spawn(WildAnimals.DEER, 0.5, Y, 0.5), b = spawn(WildAnimals.DEER, 3.5, Y, 2.5);
		server.runOnServer(s -> {
			for (var type : WildAnimals.all()) {
				WildAnimal one = type.create(level, EntitySpawnReason.EVENT);
				one.setPos(0.5, Y, 0.5);
				var seen = new java.util.HashSet<Integer>();
				for (int i = 0; i < 2000; i++) {
					seen.add(one.anyCoat());
				}
				WildTest.check(seen.size() == one.coats().size() && seen.stream().allMatch(c -> c < one.coats().size()), type + " wears " + seen);
				WildTest.check(!one.getName().getString().contains("entity."), one.getName().getString());
			}
			a.setCoat(1);
			b.setCoat(2);
			var born = new java.util.HashSet<Integer>();
			for (int i = 0; i < 60; i++) {
				born.add(((WildAnimal) a.getBreedOffspring(level, b)).coat());
			}
			WildTest.check(born.equals(java.util.Set.of(1, 2)), "young wear " + born);
			a.setCoat(3);
			var player = bot.player();
			for (int i = 0; i < 3; i++) {
				a.watched(player);
				b.watched(player);
			}
			WildTest.check(net.livingseasons.deeds.Deeds.count(player, "kinds/look") == 2 && net.livingseasons.deeds.Deeds.count(player, "rare_look") == 1, "looks counted wrong");
			WildTest.check(a.getName().getString().equals("White Stag"), a.getName().getString());
			var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
			a.saveWithoutId(out);
			Deer again = WildAnimals.DEER.create(level, EntitySpawnReason.LOAD);
			again.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult()));
			WildTest.check(again.coat() == 3, "coat lost");
		});
	}

	private void owl() {
		cmd("fill -4 -56 -4 4 -56 4 oak_planks", "fill -4 -60 -4 -4 -57 4 oak_planks", "fill 4 -60 -4 4 -57 4 oak_planks", "fill -4 -60 4 4 -57 4 oak_planks", "setblock 0 -60 2 hay_block", "setblock 0 -59 2 hay_block");
		BarnOwl o = spawn(WildAnimals.BARN_OWL, 0.5, Y, -11.5);
		until("sleeps on the hay in the barn", 2500, () -> where(o), () -> !o.isFlying() && o.position().distanceTo(new Vec3(0.5, -58, 2.5)) < 1.2);
		cmd("time set 15000");
		until("goes hunting", 2500, () -> where(o), () -> o.isFlying() && (o.getZ() < -5 || o.getY() > -55));
	}

	private void stork() {
		cmd("fill 0 -60 0 0 -51 0 bricks", "season set spring 3", "gamerule spawn_mobs true");
		server.runOnServer(s -> {
			// On in spring to when they breed.
			WildSpawns.nest(level, new BlockPos(0, -50, 0));
		});
		until("two come", 3000, () -> storks().size() + " storks", () -> storks().stream().filter(k -> !k.isBaby()).count() == 2);
		until("one stands in the nest", 1200, () -> storks().stream().map(Life::where).toList().toString(), () -> storks().stream().anyMatch(Stork::isHome));
		cmd("season set summer 1");
		until("young ones", 3000, () -> storks().stream().map(Life::where).toList().toString(), () -> storks().stream().anyMatch(Stork::isBaby));
		cmd("season set fall 5");
		until("all leave in fall", 2500, () -> storks().stream().map(Life::where).toList().toString(), () -> storks().stream().allMatch(Stork::isBaby));
		cmd("setblock 0 -51 0 air", "gamerule spawn_mobs false");
		until("the nest falls", 60, () -> "", () -> level.getEntitiesOfClass(StorkNest.class, new AABB(BlockPos.ZERO).inflate(200)).isEmpty());
	}

	private List<Stork> storks() {
		return level.getEntitiesOfClass(Stork.class, new AABB(BlockPos.ZERO).inflate(250));
	}

	private void geese() {
		cmd("season set fall 3");
		server.runOnServer(s -> put(new Vec3(0.5, Y, 0.5)));
		context.waitTicks(150);
		server.runOnServer(s -> WildTest.check(WildSpawns.flock(level, s.getPlayerList().getPlayers().getFirst(), true), "no flock"));
		int many = server.computeOnServer(s -> sky().size());
		WildTest.check(many >= 7, "only " + many);
		context.waitTicks(100);
		server.runOnServer(s -> {
			List<WildGoose> all = sky();
			WildTest.check(all.size() == many, "lost some: " + all.size() + " of " + many);
			WildGoose first = all.getFirst();
			WildTest.check(all.stream().allMatch(g -> g.distanceTo(first) < 16), "flock torn apart");
			WildTest.check(first.getZ() > -60, "too slow " + where(first));
		});
		until("they are gone in the south", 900, () -> sky().stream().map(Life::where).toList().toString(), () -> sky().isEmpty());
		cmd("season set summer 3");
		WildGoose g = spawn(WildAnimals.WILD_GOOSE, 0.5, Y, 0.5);
		context.waitTicks(30);
		walker(3.5, 0.5);
		until("goose takes off", 60, () -> where(g), g::isFlying);
		server.runOnServer(s -> away());
		until("goose lands", 900, () -> where(g), () -> !g.isFlying());
	}

	private List<WildGoose> sky() {
		return level.getEntitiesOfClass(WildGoose.class, new AABB(BlockPos.ZERO).inflate(250), WildGoose::isMigrating);
	}
}
