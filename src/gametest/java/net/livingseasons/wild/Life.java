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
		scene("moose", this::moose);
		scene("hare", this::hare);
		scene("snowy", this::snowy);
		scene("penguins", this::penguins);
		scene("seals", this::seals);
		scene("puffins", this::puffins);
		scene("crocodile", this::crocodile);
		scene("otter", this::otter);
		scene("beaver", this::beaver);
		scene("ducks", this::ducks);
		scene("swans", this::swans);
		scene("heron", this::heron);
		scene("kingfisher", this::kingfisher);
		scene("whale", this::whale);
		scene("orcas", this::orcas);
		scene("shark", this::shark);
		scene("rays", this::rays);
		scene("jellyfish", this::jellyfish);
		scene("seahorses", this::seahorses);
		scene("stranded", this::stranded);
		scene("elephant", this::elephant);
		scene("giraffes", this::giraffes);
		scene("zebras", this::zebras);
		scene("lions", this::lions);
		scene("rhino", this::rhino);
		scene("flamingos", this::flamingos);
		scene("toucan", this::toucan);
		scene("peacock", this::peacock);
		scene("eagle", this::eagle);
		scene("woodpecker", this::woodpecker);
		scene("badger", this::badger);
		scene("raccoon", this::raccoon);
		scene("lynx", this::lynx);
		scene("boar", this::boar);
		WildTest.check(failed.isEmpty(), "failed: " + failed);
	}

	private void scene(String name, Runnable test) {
		if (!name.matches(WildTest.SCENES)) {
			return;
		}
		cmd("kill @e[type=!player]", "fill -15 -60 -15 16 -45 16 air", "fill -15 -61 -15 16 -61 16 grass_block", "gamerule spawn_mobs false", "season set summer 3", "time set 5000", "weather clear");
		server.runOnServer(s -> away());
		context.waitTicks(5);
		cmd("kill @e[type=item]"); // what the last ones left behind
		context.waitTicks(25);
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
			if (a instanceof PlainsAnimal p) {
				p.eager = true;
			}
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

	private String where(WildAnimal a) {
		ServerPlayer b = bot.player();
		return String.format("player at %.1f %.1f %.1f %s health %.0f, ", b.getX(), b.getY(), b.getZ(), b.gameMode(), b.getHealth()) + String.format("at %.1f %.1f %.1f act %d ground %s flies %s%s", a.getX(), a.getY(), a.getZ(), a.act(), a.onGround(), a.isFlying(), a.isRemoved() ? " gone" : "");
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

	private void moose() {
		cmd("season set fall 3", "fill 6 -61 -4 12 -61 4 water", "fill 6 -62 -4 12 -62 4 dirt");
		Moose m = spawn(WildAnimals.MOOSE, 0.5, Y, 0.5);
		until("grazes", 1500, () -> where(m), () -> m.act() == Moose.GRAZE);
		server.runOnServer(s -> {
			m.setPos(0.5, Y, 0.5);
			bot.player().setGameMode(GameType.SURVIVAL);
			bot.player().setHealth(20);
			put(new Vec3(0.5, Y, 4.5));
		});
		until("warns", 400, () -> where(m), () -> {
			put(m.position().add(0, 0, 4));
			return m.act() == Moose.THREAT;
		});
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "no warning"));
		until("and then charges", 400, () -> where(m) + " target " + m.getTarget(), () -> bot.player().getHealth() < 20);
		server.runOnServer(s -> away());
		until("lets it be", 400, () -> where(m), () -> m.getTarget() == null);
		context.waitTicks(10);
		server.runOnServer(s -> m.act(Moose.CALL, 80));
		context.waitTicks(30);
		server.runOnServer(s -> WildTest.check(m.act() == Moose.CALL, "call broken off"));
		cmd("season set summer 3");
		until("wades into the pond", 9000, () -> where(m), () -> {
			if (Math.abs(m.getX()) > 14 || Math.abs(m.getZ()) > 14) {
				m.setPos(0.5, Y, 0.5);
				m.getNavigation().stop();
			}
			return m.isInWater();
		});
		cmd("fill 6 -61 -4 12 -61 4 grass_block");
	}

	private void hare() {
		ArcticHare h = spawn(WildAnimals.ARCTIC_HARE, 0.5, Y, 0.5);
		until("stands up", 2500, () -> where(h), () -> h.act() == ArcticHare.UP);
		walker(h.getX() + 4, h.getZ());
		Vec3 from = server.computeOnServer(s -> bot.player().position());
		int[] ticks = {0};
		until("runs", 200, () -> where(h), () -> {
			ticks[0]++;
			return h.distanceToSqr(from) > 11 * 11;
		});
		server.runOnServer(s -> away());
	}

	private void snowy() {
		cmd("season set winter 3");
		SnowyOwl o = spawn(WildAnimals.SNOWY_OWL, 0.5, Y, 0.5);
		until("flies by day", 1500, () -> where(o), o::isFlying);
		until("lands", 1200, () -> where(o), () -> !o.isFlying() && o.onGround());
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(o.position().add(3, 0, 0));
		});
		until("is shy", 60, () -> where(o), o::isFlying);
		server.runOnServer(s -> away());
	}

	/** A sea next to snow and ice. */
	private void sea() {
		cmd("season set winter 3", "fill -15 -64 -15 -1 -64 15 stone", "fill -15 -63 -15 -1 -61 15 water", "fill -15 -60 -15 -1 -60 15 air", "fill 0 -61 -15 16 -61 15 snow_block");
		for (int[] w : new int[][]{{-16, -16, -16, 16}, {-16, -16, 16, -16}, {-16, 16, 16, 16}, {17, -16, 17, 16}}) {
			cmd("fill %d -63 %d %d -57 %d barrier".formatted(w[0], w[1], w[2], w[3]));
		}
	}

	private void land() {
		cmd("fill -16 -63 -16 17 -57 16 air", "fill -16 -64 -16 17 -64 16 bedrock", "fill -16 -63 -16 17 -62 16 dirt", "fill -16 -61 -16 17 -61 16 grass_block");
	}

	private void penguins() {
		sea();
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, base, taken, blocked) -> {
			if (e instanceof WildSwimmer) {
				WildTest.log("  hurt by " + source.getMsgId() + " " + taken + " at " + e.position() + " in " + e.getInBlockState() + ", eyes in " + level.getBlockState(BlockPos.containing(e.getEyePosition())) + ", " + where((WildAnimal) e));
			}
		});
		Penguin a = spawn(WildAnimals.PENGUIN, 12.5, Y, 0.5), b = spawn(WildAnimals.PENGUIN, 10.5, Y, 2.5);
		server.runOnServer(s -> {
			a.setCoat(0);
			b.setCoat(3);
			WildTest.check(a.getBbHeight() > b.getBbHeight() * 1.6, "all are the same size");
			WildTest.check(!a.canMate(b), "kinds mix");
			a.toSea(0);
		});
		boolean[] slid = {false}, went = {false, false};
		until("goes into the sea, and the other follows", 1500, () -> where(a) + " " + a.trip() + " " + went[0] + ", " + where(b) + " " + b.trip() + " " + went[1], () -> {
			went[0] |= a.isDiving();
			went[1] |= b.isDiving();
			slid[0] |= a.act() == Penguin.SLIDE || b.act() == Penguin.SLIDE;
			return went[0] && went[1];
		});
		WildTest.check(slid[0], "none slid on the way");
		double[] deep = {0}, way = {0};
		Vec3[] was = {null};
		cmd("summon cod -8 -62 0", "summon cod -6 -62 4", "summon cod -9 -62 -5");
		until("comes home", 3500, () -> where(a) + " " + a.trip() + " deepest " + deep[0], () -> {
			deep[0] = Math.min(deep[0], a.getY() - Y);
			if (was[0] != null && a.isInWater()) {
				way[0] += was[0].distanceTo(a.position());
			}
			was[0] = a.position();
			return !a.isInWater() && a.onGround() && a.getX() > -0.2;
		});
		WildTest.log("  swam %.0f blocks, %.1f deep, %d fish left".formatted(way[0], deep[0], server.computeOnServer(s -> level.getEntitiesOfClass(net.minecraft.world.entity.animal.fish.AbstractFish.class, new AABB(BlockPos.ZERO).inflate(100)).size())));
		WildTest.check(deep[0] < -1.5 && way[0] > 40, "hardly swam");
		until("so does the other", 3500, () -> where(b), () -> !b.isInWater() && b.onGround());
		server.runOnServer(s -> WildTest.check(a.getHealth() == a.getMaxHealth() && b.getHealth() == b.getMaxHealth(), "hurt"));
		land();
	}

	private void seals() {
		sea();
		Seal a = spawn(WildAnimals.SEAL, 6.5, Y, 0.5);
		until("does something", 1500, () -> where(a), () -> a.act() != 0);
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(a.position().add(5, 0, 0));
		});
		context.waitTicks(60);
		server.runOnServer(s -> WildTest.check(!a.isInWater(), "flees from one who stands still"));
		until("flees into the sea from one who runs", 500, () -> where(a), () -> {
			bot.player().setSprinting(true);
			return a.isDiving();
		});
		server.runOnServer(s -> {
			bot.player().setSprinting(false);
			away();
		});
		until("comes back", 3500, () -> where(a), () -> !a.isInWater() && a.onGround());
		land();
	}

	private void puffins() {
		sea();
		Puffin a = spawn(WildAnimals.PUFFIN, 9.5, Y, 0.5);
		until("flies out", 2500, () -> where(a), a::isFlying);
		until("lands on the sea", 900, () -> where(a), () -> a.isInWater() && !a.isFlying());
		until("dives", 400, () -> where(a), () -> a.isDiving() && a.getY() < -61.8);
		until("brings fish home", 3000, () -> where(a), () -> a.hasFish() && !a.isInWater() && !a.isFlying() && a.onGround());
		until("hands it over", 1200, () -> where(a), () -> !a.hasFish());
		land();
	}

	/** A lake beside grass, with a shallow edge. */
	private void lake() {
		sea();
		cmd("season set summer 3", "fill 0 -61 -15 16 -61 15 grass_block", "fill -3 -62 -15 -1 -62 15 dirt");
	}

	private void crocodile() {
		lake();
		Crocodile c = spawn(WildAnimals.CROCODILE, 8.5, Y, 0.5);
		until("basks", 1500, () -> where(c), () -> c.act() == Crocodile.GAPE);
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			bot.player().setHealth(20);
			put(c.position().add(4.6, 0, 0));
		});
		until("hisses", 60, () -> where(c), () -> c.act() == Crocodile.HISS);
		context.waitTicks(60);
		server.runOnServer(s -> {
			WildTest.check(bot.player().getHealth() == 20, "bites from far away");
			put(c.position().add(2.4, 0, 0));
		});
		until("bites", 200, () -> where(c), () -> bot.player().getHealth() < 20);
		server.runOnServer(s -> {
			bot.player().setHealth(20);
			c.setPersistenceRequired();
			put(c.position().add(2.4, 0, 0));
		});
		context.waitTicks(200);
		server.runOnServer(s -> {
			WildTest.check(bot.player().getHealth() == 20, "bites the one who fed it");
			away();
			c.discard();
		});
		Crocodile w = spawn(WildAnimals.CROCODILE, -7.5, -61.5, -8.5);
		context.waitTicks(60);
		server.runOnServer(s -> WildTest.check(w.isDiving() && w.getY() > -62.6, "does not float: " + where(w)));
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			bot.player().setHealth(20);
		});
		until("stalks and bites a swimmer", 900, () -> where(w), () -> {
			if (w.distanceToSqr(-8, -61.5, 4) > 1) {
				put(new Vec3(-8, -61.5, 4));
			}
			return bot.player().getHealth() < 20;
		});
		server.runOnServer(s -> away());
		until("comes ashore", 4000, () -> where(w) + " " + w.trip(), () -> !w.isInWater() && w.onGround() && w.getX() > -0.4);
		land();
	}

	private void otter() {
		lake();
		Otter o = spawn(WildAnimals.OTTER, 6.5, Y, 0.5);
		until("stands up", 1500, () -> where(o), () -> o.act() == Otter.STAND);
		server.runOnServer(s -> put(new Vec3(14.5, Y, -14))); // or the fish leave the world
		cmd("summon cod -8 -62 0", "summon cod -6 -62 4", "summon cod -9 -62 -5");
		server.runOnServer(s -> o.toSea(0));
		until("dives", 900, () -> where(o), o::isDiving);
		until("catches a fish and floats", 2500, () -> where(o) + " fish " + o.hasFish() + " left " + level.getEntitiesOfClass(net.minecraft.world.entity.animal.fish.AbstractFish.class, new AABB(BlockPos.ZERO).inflate(60)).stream().map(Object::toString).toList(), () -> o.hasFish() && o.act() == Otter.FLOAT && o.getY() > -60.7);
		context.waitTicks(40);
		server.runOnServer(s -> WildTest.check(o.getY() > -60.7 && o.getY() < -60.2, "floats too low or high: " + where(o)));
		until("has eaten it", 600, () -> where(o), () -> !o.hasFish());
		until("comes home", 4000, () -> where(o) + " " + o.trip(), () -> !o.isInWater() && o.onGround());
		server.runOnServer(s -> WildTest.check(o.getHealth() == o.getMaxHealth(), "hurt"));
		land();
	}

	private void beaver() {
		lake();
		tree(6, 3, "birch");
		Beaver b = spawn(WildAnimals.BEAVER, 4.5, Y, 0.5);
		until("gnaws at the tree", 2500, () -> where(b), () -> b.act() == Beaver.GNAW);
		until("has a stick", 600, () -> where(b), b::hasStick);
		until("takes it into the water", 1500, () -> where(b), () -> b.isDiving() && b.hasStick());
		context.waitTicks(40);
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			bot.player().setSprinting(true);
			WildTest.check(level.getBlockState(new BlockPos(6, Y, 3)).is(Blocks.BIRCH_LOG), "the tree is gone");
		});
		until("slaps the water", 400, () -> where(b), () -> {
			bot.player().setSprinting(true);
			put(new Vec3(1.5, Y, Math.clamp(b.getZ(), -14, 14)));
			if (b.getX() < -6) {
				b.setPos(-4.5, b.getY(), b.getZ());
			}
			return b.act() == Beaver.SLAP;
		});
		server.runOnServer(s -> {
			bot.player().setSprinting(false);
			away();
		});
		until("comes home", 4500, () -> where(b) + " " + b.trip(), () -> !b.isInWater() && b.onGround());
		land();
	}

	private void ducks() {
		lake();
		Duck hen = spawn(WildAnimals.DUCK, -7.5, -60.3, 0.5), small = spawn(WildAnimals.DUCK, -6.5, -60.3, 1.5);
		server.runOnServer(s -> {
			hen.setKind(Duck.HEN);
			small.setAge(-20000);
		});
		context.waitTicks(40);
		server.runOnServer(s -> WildTest.check(hen.getY() > -60.45 && hen.getY() < -60, "does not lie on the water: " + where(hen)));
		boolean[] did = new boolean[4];
		double[] way = {0};
		Vec3[] was = {null};
		until("swims, tips over and preens", 3000, () -> where(hen) + " " + java.util.Arrays.toString(did) + way[0], () -> {
			did[hen.act()] = true;
			way[0] += was[0] == null || hen.isFlying() ? 0 : was[0].distanceTo(hen.position());
			was[0] = hen.position();
			return did[1] && did[2] && way[0] > 8;
		});
		until("the duckling is with her", 900, () -> where(hen) + ", " + where(small), () -> hen.distanceToSqr(small) < 4 && hen.isInWater() && small.isInWater());
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(hen.position().add(-3, 0, 0));
		});
		until("flies up", 60, () -> where(hen), hen::isFlying);
		server.runOnServer(s -> away());
		until("lands", 900, () -> where(hen), () -> !hen.isFlying());
		server.runOnServer(s -> WildTest.check(!small.isFlying() && small.getHealth() == small.getMaxHealth(), "the duckling " + where(small)));
		land();
	}

	private void swans() {
		lake();
		Swan a = spawn(WildAnimals.SWAN, -7.5, -60.3, 0.5), small = spawn(WildAnimals.SWAN, -6.5, -60.3, 1.5);
		server.runOnServer(s -> small.setAge(-20000));
		until("dips its neck", 3000, () -> where(a), () -> a.act() == Swan.DIP);
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(a.position().add(5, 0, 0));
		});
		until("raises its wings at who comes close", 200, () -> where(a), () -> a.act() == Swan.PROUD && !a.isFlying());
		server.runOnServer(s -> away());
		until("goes ashore or flies", 6000, () -> where(a), () -> a.isFlying());
		land();
	}

	private void heron() {
		lake();
		Heron h = spawn(WildAnimals.HERON, 9.5, Y, 0.5);
		until("wades in shallow water", 3500, () -> where(h), () -> h.isInWater() && !h.isFlying() && h.onGround());
		until("strikes", 4000, () -> where(h), () -> h.act() == Heron.STRIKE);
		until("has a fish", 4000, () -> where(h), h::hasFish);
		until("swallows it", 200, () -> where(h), () -> !h.hasFish());
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			put(h.position().add(4, 1, 0));
		});
		until("flies off", 60, () -> where(h), h::isFlying);
		server.runOnServer(s -> away());
		until("lands", 1200, () -> where(h), () -> !h.isFlying());
		land();
	}

	private void kingfisher() {
		lake();
		tree(2, 0, "oak");
		Kingfisher k = spawn(WildAnimals.KINGFISHER, 2.5, -51.9, 0.5);
		until("dives", 3000, () -> where(k), k::isInWater);
		until("is back on a branch", 400, () -> where(k), () -> !k.isInWater() && !k.isFlying() && k.onGround());
		until("brings a fish", 6000, () -> where(k), () -> k.hasFish() && !k.isFlying() && k.onGround() && k.act() == Kingfisher.BEAT);
		until("eats it", 200, () -> where(k), () -> !k.hasFish());
		server.runOnServer(s -> WildTest.check(k.getHealth() == k.getMaxHealth(), "hurt"));
		land();
	}

	/** A piece of the sea, 20 blocks deep, with sand and some grass at the bottom. */
	private void tank() {
		cmd("fill -41 -61 -41 41 -61 41 sand");
		for (int y = -60; y <= -41; y += 4) {
			cmd("fill -41 %d -41 41 %d 41 glass hollow".formatted(y, y + 3), "fill -40 %d -40 40 %d 40 water".formatted(y, y + 3));
		}
		cmd("fill -3 -60 -3 3 -60 3 seagrass", "fill -2 -60 -2 2 -60 2 water");
		context.waitTicks(20);
		server.runOnServer(s -> {
			SeaAnimal.Water w = SeaAnimal.water(level, 5, 5);
			WildTest.check(w != null && w.bottom() == -60 && Math.abs(w.surface() + 40.1) < 0.1, "the tank is " + w);
		});
	}

	private void drain() {
		cmd("kill @e[type=!player]");
		for (int y = -60; y <= -41; y += 4) {
			cmd("fill -41 %d -41 41 %d 41 air".formatted(y, y + 3));
		}
		cmd("fill -41 -61 -41 41 -61 41 grass_block");
	}

	private <T extends WildAnimal> T swim(EntityType<T> type, double x, double y, double z) {
		T a = spawn(type, x, y, z);
		server.runOnServer(s -> a.setPersistenceRequired());
		return a;
	}

	private void whale() {
		tank();
		for (EntityType<Whale> type : List.of(WildAnimals.HUMPBACK_WHALE, WildAnimals.SPERM_WHALE, WildAnimals.BLUE_WHALE)) {
			Whale w = swim(type, 0, -53, 0), calf = swim(type, 4, -52, 0);
			server.runOnServer(s -> calf.setAge(-20000));
			Vec3[] was = {w.position(), w.position()};
			double[] far = {0, 0};
			until("swims about", 900, () -> where(w) + " " + far[0], () -> {
				double step = was[0].distanceTo(w.position());
				far[0] += step;
				far[1] = Math.max(far[1], step);
				was[0] = w.position();
				return far[0] > 40;
			});
			server.runOnServer(s -> {
				WildTest.check(far[1] < 0.5, "jumps: " + far[1]);
				WildTest.check(calf.distanceTo(w) < 16, "the calf is far: " + where(calf) + where(w));
				w.breatheIn(1);
			});
			until("blows", 900, () -> where(w) + w.stage(), () -> w.act() == Whale.BLOW);
			server.runOnServer(s -> WildTest.check(w.getY() > -43.5 && w.getY() < -41.3, "blows at " + where(w)));
			until("lifts its tail", 600, () -> where(w) + w.stage(), () -> w.act() == Whale.FLUKE);
			until("is down again", 400, () -> where(w) + w.stage(), () -> w.getY() < -50 && w.stage() == Whale.Stage.SWIM);
			if (type == WildAnimals.HUMPBACK_WHALE) {
				server.runOnServer(s -> w.leapIn(1));
				double[] high = {-99};
				until("leaps", 900, () -> where(w) + w.stage(), () -> w.act() == Whale.BREACH);
				until("falls back", 200, () -> where(w) + w.stage(), () -> {
					high[0] = Math.max(high[0], w.getY() + 40);
					return w.stage() != Whale.Stage.AIR;
				});
				WildTest.log("  its leap is " + high[0] + " high");
				server.runOnServer(s -> WildTest.check(high[0] > 2.5 && high[0] < 8 && w.isInWater(), "leaps " + high[0] + where(w)));
				context.waitTicks(200);
			}
			server.runOnServer(s -> {
				WildTest.check(w.getHealth() == w.getMaxHealth() && calf.getHealth() == calf.getMaxHealth(), "hurt");
				w.discard();
				calf.discard();
			});
		}
		drain();
	}

	private void orcas() {
		tank();
		Whale a = swim(WildAnimals.ORCA, 0, -52, 0), b = swim(WildAnimals.ORCA, 4, -52, 2), c = swim(WildAnimals.ORCA, -4, -52, 2);
		server.runOnServer(s -> c.setAge(-20000));
		context.waitTicks(600);
		server.runOnServer(s -> {
			WildTest.check(b.isFollowing() && c.isFollowing() && a.distanceTo(b) < 16 && a.distanceTo(c) < 16, "no pod: " + where(a) + where(b) + where(c));
			a.leapIn(1);
		});
		boolean[] both = new boolean[2];
		until("leap together", 1200, () -> where(a) + a.stage() + where(b) + b.stage(), () -> {
			both[0] |= a.act() == Whale.BREACH;
			both[1] |= b.act() == Whale.BREACH;
			return both[0] && both[1];
		});
		until("looks out of the water", 9000, () -> where(a) + a.stage(), () -> {
			if (a.stage() == Whale.Stage.SWIM && a.tickCount % 200 == 0) {
				a.breatheIn(1);
			}
			return a.stage() == Whale.Stage.SPY && a.getY() > -41.6;
		});
		feed(a, "salmon", () -> a.act() == Whale.LUNGE);
		server.runOnServer(s -> WildTest.check(a.getHealth() == a.getMaxHealth() && b.getHealth() == b.getMaxHealth(), "hurt"));
		drain();
	}

	/** Fish that nobody is near go by themselves, so new ones come. */
	private void feed(SeaAnimal a, String fish, BooleanSupplier done) {
		server.runOnServer(s -> a.hungry());
		int[] n = {0};
		until("eats a fish", 2000, () -> where(a), () -> {
			if (n[0]++ % 50 == 0) {
				Vec3 at = a.position().add(a.forward().scale(7));
				var one = (fish.equals("cod") ? net.minecraft.world.entity.EntityTypes.COD : net.minecraft.world.entity.EntityTypes.SALMON).create(level, EntitySpawnReason.EVENT);
				one.snapTo(Math.clamp(at.x, -38, 38), Math.clamp(at.y, -58, -44), Math.clamp(at.z, -38, 38), 0, 0);
				level.addFreshEntity(one);
				put(new Vec3(41.5, -40, 0.5));
			}
			return done.getAsBoolean();
		});
		server.runOnServer(s -> away());
	}

	private void swimmer(float health, double x, double y, double z) {
		server.runOnServer(s -> {
			bot.player().setGameMode(GameType.SURVIVAL);
			bot.player().setHealth(health);
			bot.player().removeAllEffects();
			bot.player().setAirSupply(300);
			put(new Vec3(x, y, z));
		});
	}

	private void shark() {
		tank();
		Shark w = swim(WildAnimals.GREAT_WHITE_SHARK, 6, -50, 0), r = swim(WildAnimals.REEF_SHARK, -6, -50, 0), big = swim(WildAnimals.WHALE_SHARK, 0, -52, 12);
		for (int i = 0; i < 20; i++) {
			swimmer(20, 0, -50, 0);
			context.waitTicks(10);
		}
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "bites someone who is well"));
		int[] left = {0};
		until("comes for one who is hurt", 1500, () -> where(w) + " " + bot.player().position(), () -> {
			if (w.act() != Shark.BITE) {
				bot.player().setHealth(8);
				bot.player().setAirSupply(300);
				if (left[0]++ % 20 == 0) {
					put(new Vec3(0, -50, 0));
				}
			}
			return w.act() == Shark.BITE && bot.player().getHealth() < 8;
		});
		server.runOnServer(s -> {
			away();
			w.discard();
		});
		swimmer(6, big.getX() + 5, -50, big.getZ());
		context.waitTicks(100);
		server.runOnServer(s -> {
			WildTest.check(bot.player().getHealth() >= 6, "a harmless one bites");
			r.hurtServer(level, level.damageSources().playerAttack(bot.player()), 1);
			away();
		});
		feed(r, "cod", () -> r.act() == Shark.BITE);
		drain();
	}

	private void rays() {
		tank();
		Ray m = swim(WildAnimals.MANTA_RAY, 0, -50, 0), e = swim(WildAnimals.EAGLE_RAY, 6, -50, 0), q = swim(WildAnimals.STINGRAY, -6, -59, 0);
		until("turns a somersault", 4000, () -> where(m), () -> m.act() == Ray.LOOP);
		double[] high = {-99, 99};
		double start = m.getY();
		until("and swims on", 120, () -> where(m), () -> {
			high[0] = Math.max(high[0], m.getY());
			return m.act() != Ray.LOOP;
		});
		server.runOnServer(s -> WildTest.check(high[0] - start > 2 && Math.abs(m.getY() - start) < 1.2, "the loop goes from " + start + " to " + high[0] + " and " + m.getY()));
		until("hides in the sand", 3000, () -> where(q), () -> q.act() == Ray.HIDE);
		context.waitTicks(30);
		server.runOnServer(s -> WildTest.check(q.getY() < -59.9, "floats: " + where(q)));
		swimmer(20, q.getX(), q.getY(), q.getZ());
		until("stings who steps on it", 60, () -> where(q), () -> bot.player().getHealth() < 20 && bot.player().hasEffect(net.minecraft.world.effect.MobEffects.POISON));
		until("and is off", 100, () -> where(q), () -> q.act() != Ray.HIDE && q.distanceTo(bot.player()) > 3);
		server.runOnServer(s -> {
			away();
			WildTest.check(m.getHealth() == m.getMaxHealth() && e.getHealth() == e.getMaxHealth(), "hurt");
		});
		drain();
	}

	private void jellyfish() {
		tank();
		Jellyfish moon = swim(WildAnimals.MOON_JELLYFISH, 0, -50, 0), night = swim(WildAnimals.NIGHT_LIGHT_JELLYFISH, 4, -56, 0), lion = swim(WildAnimals.LIONS_MANE_JELLYFISH, -6, -50, 0);
		context.waitTicks(200);
		swimmer(20, moon.getX(), moon.getY(), moon.getZ());
		context.waitTicks(30);
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20 && !bot.player().hasEffect(net.minecraft.world.effect.MobEffects.POISON), "the moon jellyfish stings"));
		swimmer(20, lion.getX(), lion.getY(), lion.getZ());
		until("stings", 60, () -> where(lion), () -> bot.player().hasEffect(net.minecraft.world.effect.MobEffects.POISON));
		server.runOnServer(s -> away());
		cmd("time set 15000");
		until("comes up at night", 4000, () -> where(night), () -> night.getY() > -45);
		server.runOnServer(s -> WildTest.check(moon.isInWater() && lion.isInWater() && moon.getHealth() == moon.getMaxHealth(), where(moon) + where(lion)));
		drain();
	}

	private void seahorses() {
		tank();
		Seahorse a = swim(WildAnimals.SEAHORSE, 5, -59, 0), b = swim(WildAnimals.SEAHORSE, 5, -59, 3);
		until("holds on to the grass", 2500, () -> where(a), () -> a.act() == Seahorse.HOLD && Seahorse.isPlant(level.getBlockState(a.blockPosition())));
		until("two dance", 4000, () -> where(a) + where(b), () -> a.act() == Seahorse.DANCE && b.act() == Seahorse.DANCE);
		context.waitTicks(100);
		server.runOnServer(s -> WildTest.check(a.distanceTo(b) < 1.6, "far apart " + a.distanceTo(b)));
		drain();
	}

	private void stranded() {
		cmd("fill -4 -63 -4 4 -61 4 water");
		Shark r = swim(WildAnimals.REEF_SHARK, 9.5, Y, 0.5);
		until("gets back into the water", 1200, () -> where(r), r::isInWater);
		cmd("fill -4 -63 -4 4 -62 4 dirt", "fill -4 -61 -4 4 -61 4 grass_block");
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
		until("one stands in the nest", 1200, () -> storks().stream().map(this::where).toList().toString(), () -> storks().stream().anyMatch(Stork::isHome));
		cmd("season set summer 1");
		until("young ones", 3000, () -> storks().stream().map(this::where).toList().toString(), () -> storks().stream().anyMatch(Stork::isBaby));
		cmd("season set fall 5");
		until("all leave in fall", 2500, () -> storks().stream().map(this::where).toList().toString(), () -> storks().stream().allMatch(Stork::isBaby));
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
		until("they are gone in the south", 900, () -> sky().stream().map(this::where).toList().toString(), () -> sky().isEmpty());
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

	/** Keeps one on the small piece of land that the scene is about. */
	private static void stay(WildAnimal a, double far) {
		if (Math.abs(a.getX()) > far || Math.abs(a.getZ()) > far) {
			a.setPos(0.5, Y, 0.5);
			a.getNavigation().stop();
		}
	}

	/** A player who stands next to one of them, wherever it is. */
	private void beside(WildAnimal a, double far) {
		put(a.position().add(far, 0, 0));
	}

	private void hunted() {
		if (!level.getServer().isSameThread()) {
			server.runOnServer(s -> hunted());
			return;
		}
		bot.player().setGameMode(GameType.SURVIVAL);
		bot.player().setHealth(20);
		bot.player().getInventory().clearContent(); // it gets food as a reward, and that makes friends
	}

	private void elephant() {
		cmd("fill 7 -61 -4 12 -61 4 water", "fill 7 -62 -4 12 -62 4 dirt");
		Elephant e = spawn(WildAnimals.ELEPHANT, 0.5, Y, 0.5);
		server.runOnServer(s -> e.eager = false);
		until("eats", 3000, () -> where(e), () -> e.act() == Elephant.EAT);
		server.runOnServer(s -> e.eager = true);
		until("showers itself", 3000, () -> where(e), () -> {
			stay(e, 16);
			return e.act() == Elephant.SPRAY;
		});
		server.runOnServer(s -> {
			hunted();
			beside(e, -3.5);
			bot.player().igniteForSeconds(20);
		});
		until("puts out a fire", 100, () -> where(e) + " fire " + bot.player().getRemainingFireTicks(), () -> !bot.player().isOnFire());
		server.runOnServer(s -> {
			away();
			e.getNavigation().stop();
		});
		context.waitTicks(40);
		Elephant calf = spawn(WildAnimals.ELEPHANT, 0.5, Y, 0.5);
		server.runOnServer(s -> {
			calf.setAge(-24000);
			e.setPos(3.5, Y, 0.5);
			hunted();
			beside(e, -5);
		});
		until("warns whoever is at the calf", 500, () -> where(e), () -> {
			calf.setPos(e.getX() + 2.5, e.getY(), e.getZ() + 2);
			beside(e, -5);
			return e.act() == Elephant.THREAT;
		});
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "no warning"));
		until("and then charges", 300, () -> where(e) + " target " + e.getTarget(), () -> bot.player().getHealth() < 20);
		server.runOnServer(s -> away());
		until("lets it be", 400, () -> where(e), () -> e.getTarget() == null);
		cmd("fill 7 -61 -4 12 -61 4 grass_block");
	}

	private void giraffes() {
		cmd("fill -3 -55 -3 3 -54 3 acacia_leaves[persistent=true]", "fill 0 -60 0 0 -55 0 acacia_log", "fill 8 -61 -4 12 -61 4 water", "fill 8 -62 -4 12 -62 4 dirt");
		Giraffe g = spawn(WildAnimals.GIRAFFE, 5.5, Y, 5.5);
		until("eats from the tree", 3000, () -> where(g), () -> {
			if (Math.abs(g.getX()) > 15 || Math.abs(g.getZ()) > 15) {
				g.setPos(5.5, Y, 5.5);
				g.getNavigation().stop();
			}
			return g.act() == Giraffe.BROWSE;
		});
		server.runOnServer(s -> {
			WildTest.log("  browses at " + where(g));
			WildTest.check(!g.isInWall(), "stands in the tree");
		});
		until("drinks", 4000, () -> where(g), () -> {
			if (Math.abs(g.getX()) > 15 || Math.abs(g.getZ()) > 15) {
				g.setPos(5.5, Y, 5.5);
				g.getNavigation().stop();
			}
			return g.act() == Giraffe.DRINK;
		});
		server.runOnServer(s -> WildTest.log("  drinks at " + where(g)));
		cmd("fill 8 -61 -4 12 -61 4 grass_block", "fill -3 -60 -3 3 -54 3 air");
		Giraffe h = spawn(WildAnimals.GIRAFFE, -5.5, Y, -5.5);
		server.runOnServer(s -> {
			g.stopAct();
			g.setPos(-1.5, Y, -5.5);
		});
		until("two bulls measure their strength", 3000, () -> where(g) + ", " + where(h), () -> {
			stay(g, 12);
			stay(h, 12);
			return g.act() >= Giraffe.SPAR_LEFT && h.act() >= Giraffe.SPAR_LEFT;
		});
		context.waitTicks(60);
		server.runOnServer(s -> {
			WildTest.check(g.act() >= Giraffe.SPAR_LEFT && h.act() >= Giraffe.SPAR_LEFT && g.act() != h.act(), "fight broken off");
			WildTest.log("  they are " + g.distanceTo(h) + " apart");
			g.hurtServer(level, level.damageSources().playerAttack(bot.player()), 1);
		});
		Vec3 from = server.computeOnServer(s -> g.position());
		until("both run", 200, () -> where(g) + ", " + where(h), () -> g.getNavigation().isInProgress() && h.getNavigation().isInProgress() && g.distanceToSqr(from) > 6 * 6);
	}

	private void zebras() {
		List<Zebra> herd = List.of(spawn(WildAnimals.ZEBRA, 0.5, Y, 0.5), spawn(WildAnimals.ZEBRA, 3.5, Y, 2.5), spawn(WildAnimals.ZEBRA, -2.5, Y, 3.5));
		until("they graze", 1500, () -> where(herd.getFirst()), () -> herd.stream().filter(z -> z.act() == Zebra.GRAZE).count() > 1);
		server.runOnServer(s -> {
			hunted();
			beside(herd.getFirst(), 3);
		});
		Vec3 from = server.computeOnServer(s -> bot.player().position());
		until("all run", 200, () -> where(herd.get(0)) + ", " + where(herd.get(1)) + ", " + where(herd.get(2)), () -> herd.stream().allMatch(z -> z.distanceToSqr(from) > 9 * 9));
		server.runOnServer(s -> away());
		until("calm down", 500, () -> where(herd.getFirst()), () -> herd.stream().noneMatch(PlainsAnimal::isAfraid));
		Zebra z = herd.getFirst();
		server.runOnServer(s -> {
			hunted();
			beside(z, 1.6);
			z.hurtServer(level, level.damageSources().playerAttack(bot.player()), 1);
			WildTest.check(z.act() == Zebra.KICK, "does not kick");
		});
		until("kicks", 40, () -> where(z) + " health " + bot.player().getHealth(), () -> bot.player().getHealth() < 20);
		server.runOnServer(s -> away());
	}

	private void lions() {
		cmd("time set 5000");
		Lion l = spawn(WildAnimals.LION, 0.5, Y, 0.5);
		server.runOnServer(s -> l.setKind(Lion.FEMALE));
		until("lies down by day", 2500, () -> where(l), () -> l.act() == Lion.LIE || l.act() == Lion.SLEEP);
		server.runOnServer(s -> {
			hunted();
			beside(l, 4);
		});
		until("growls first", 60, () -> where(l), () -> l.act() == Lion.ROAR);
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "no warning"));
		until("and then bites", 300, () -> where(l), () -> bot.player().getHealth() < 20);
		server.runOnServer(s -> {
			away();
			l.discard();
		});
		int[] got = {0, 0};
		for (int i = 0; i < 6; i++) {
			cmd("kill @e[type=!player]");
			context.waitTicks(3);
			Lion h = spawn(WildAnimals.LION, -9.5, Y, 0.5);
			Zebra z = spawn(WildAnimals.ZEBRA, 6.5, Y, 0.5);
			server.runOnServer(s -> {
				h.setKind(Lion.FEMALE);
				h.hungry();
			});
			if (i == 0) {
				until("creeps up", 300, () -> where(h), () -> h.act() == Lion.STALK && h.getX() > -7);
			}
			int[] end = {0};
			for (int t = 0; t < 700 && end[0] == 0; t += 2) {
				context.waitTicks(2);
				server.runOnServer(s -> {
					if (h.act() == Lion.POUNCE) {
						end[0] = 1;
					} else if (!h.isHunting() && h.distanceToSqr(-9.5, Y, 0.5) > 9) {
						end[0] = 2;
					}
				});
			}
			context.waitTicks(30);
			server.runOnServer(s -> {
				got[0] += end[0] == 1 ? 1 : 0;
				got[1] += z.isAlive() ? 0 : 1;
				WildTest.log("  hunt " + (end[0] == 1 ? "leapt" : end[0] == 2 ? "gave up" : "went on") + ", zebra " + (z.isAlive() ? "lives" : "caught") + ", " + where(h));
			});
		}
		WildTest.check(got[0] > 1, "hardly ever leaps");
		cmd("kill @e[type=!player]");
		Lion t = spawn(WildAnimals.LION, 0.5, Y, 0.5);
		Zebra own = spawn(WildAnimals.ZEBRA, 5.5, Y, 0.5);
		server.runOnServer(s -> {
			own.setPersistenceRequired();
			t.setKind(Lion.FEMALE);
			t.hungry();
		});
		for (int i = 0; i < 10; i++) {
			context.waitTicks(20);
			server.runOnServer(s -> WildTest.check(!t.isHunting(), "hunts a tame zebra"));
		}
	}

	private void rhino() {
		Rhino r = spawn(WildAnimals.RHINO, 0.5, Y, 0.5);
		until("grazes", 1500, () -> where(r), () -> r.act() == Rhino.GRAZE);
		server.runOnServer(s -> {
			hunted();
			bot.player().setShiftKeyDown(true);
			beside(r, 7);
		});
		for (int i = 0; i < 6; i++) {
			context.waitTicks(20);
			server.runOnServer(s -> {
				beside(r, 7);
				WildTest.check(r.act() != Rhino.PAW && r.getTarget() == null, "saw someone on tiptoe");
			});
		}
		server.runOnServer(s -> bot.player().setShiftKeyDown(false));
		until("scrapes the ground", 200, () -> where(r), () -> {
			beside(r, 7);
			return r.act() == Rhino.PAW;
		});
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "no warning"));
		until("and then charges", 200, () -> where(r), () -> bot.player().getHealth() < 20);
		until("has enough", 60, () -> where(r), () -> r.getTarget() == null);
		server.runOnServer(s -> away());
	}

	private void flamingos() {
		cmd("fill -15 -61 -15 16 -61 16 water", "fill -15 -62 -15 16 -62 16 dirt", "fill -16 -61 -16 17 -61 -16 stone");
		List<Flamingo> all = new java.util.ArrayList<>();
		for (int i = 0; i < 6; i++) {
			all.add(spawn(WildAnimals.FLAMINGO, i % 3 * 2 - 2, Y - 1, i / 3 * 2));
		}
		until("sieves the water", 1500, () -> where(all.getFirst()), () -> all.stream().anyMatch(f -> f.act() == Flamingo.FEED));
		until("stands on one leg", 4000, () -> where(all.getFirst()), () -> all.stream().anyMatch(f -> f.act() == Flamingo.ONE));
		until("they dance", 2000, () -> where(all.getFirst()), () -> {
			all.forEach(f -> stay(f, 12));
			return all.getFirst().act() == Flamingo.HIGH || all.stream().filter(f -> !f.isFlying()).count() > 4 && all.getFirst().dance();
		});
		until("and march", 150, () -> where(all.getFirst()), () -> all.stream().filter(f -> f.getNavigation().isInProgress()).count() > 3);
		until("and salute", 400, () -> where(all.getFirst()), () -> all.stream().filter(f -> f.act() == Flamingo.SALUTE).count() > 3);
		server.runOnServer(s -> {
			hunted();
			beside(all.getFirst(), 3);
		});
		until("all fly up", 100, () -> where(all.getFirst()), () -> all.stream().filter(Flamingo::isFlying).count() > 3);
		server.runOnServer(s -> away());
		until("and land in the water", 1500, () -> where(all.get(0)) + ", " + where(all.get(1)), () -> all.stream().filter(f -> !f.isFlying() && f.isInWater()).count() > 3);
		cmd("fill -15 -61 -15 16 -61 16 grass_block");
	}

	private void toucan() {
		tree(-5, 0, "jungle");
		tree(6, 1, "jungle");
		Toucan t = spawn(WildAnimals.TOUCAN, -4.5, -52, 0.5);
		server.runOnServer(s -> {
			hunted();
			put(t.position().add(2, 0, 0));
		});
		until("is shy", 60, () -> where(t), t::isFlying);
		server.runOnServer(s -> away());
		until("throws a berry", 4000, () -> where(t), () -> t.act() == Toucan.TOSS);
		until("calls", 6000, () -> where(t), () -> t.act() == Toucan.CALL);
		until("flies", 2000, () -> where(t), t::isFlying);
		until("lands", 600, () -> where(t), () -> !t.isFlying() && t.onGround());
		server.runOnServer(s -> {
			hunted();
			put(t.position().add(2, 0, 0));
		});
		until("is shy", 60, () -> where(t), t::isFlying);
		server.runOnServer(s -> away());
	}

	private void peacock() {
		tree(5, 5, "jungle");
		cmd("season set spring 3");
		Peafowl p = spawn(WildAnimals.PEACOCK, 0.5, Y, 0.5), hen = spawn(WildAnimals.PEACOCK, 3.5, Y, 0.5);
		server.runOnServer(s -> hen.setKind(Peafowl.HEN));
		until("opens his wheel", 4000, () -> where(p), () -> p.act() == Peafowl.FAN);
		until("and trembles", 300, () -> where(p), () -> p.act() == Peafowl.RATTLE);
		until("closes it", 1500, () -> where(p), () -> p.act() != Peafowl.RATTLE && p.act() != Peafowl.FAN);
		cmd("time set 14000");
		until("sleeps in the tree", 3000, () -> where(p), () -> {
			stay(p, 13);
			stay(hen, 13);
			return p.getY() > -53 && p.onGround();
		});
		cmd("time set 2000");
		until("comes down in the morning", 1500, () -> where(p), () -> hen.getY() < -59.5 && hen.onGround() && p.getY() < -59.5 && p.onGround());
		server.runOnServer(s -> {
			p.setPos(0.5, Y, 0.5);
			p.setPersistenceRequired();
			p.stopAct();
		});
		cmd("summon creeper 9 -60 0 {NoAI:1b}");
		until("screams at a creeper", 200, () -> where(p), () -> p.act() == Peafowl.CALL);
		cmd("kill @e[type=creeper]");
		server.runOnServer(s -> {
			hunted();
			beside(hen, 2);
		});
		until("is shy", 100, () -> where(hen), hen::isFlying);
		server.runOnServer(s -> away());
	}

	private void eagle() {
		lake();
		tree(10, 0, "spruce");
		Eagle e = spawn(WildAnimals.EAGLE, 10.5, -51.9, 0.5);
		server.runOnServer(s -> e.soar(level));
		double[] high = {-99};
		until("circles high up", 600, () -> where(e), () -> {
			high[0] = Math.max(high[0], e.getY());
			return high[0] > -43;
		});
		until("comes to rest", 3000, () -> where(e), () -> !e.isFlying() && e.onGround());
		boolean[] wet = {false};
		for (int i = 0; i < 20 && !wet[0]; i++) {
			server.runOnServer(s -> {
				e.setKind(0); // it may have caught one already
				e.setPos(10.5, -40, 0.5);
				e.setFlying(true);
				wet[0] = e.hunt(level);
			});
			context.waitTicks(1);
		}
		WildTest.check(wet[0], "sees no fish");
		until("dives", 60, () -> where(e), () -> e.act() == Eagle.DIVE && e.getDeltaMovement().y < -0.15);
		until("has a fish", 200, () -> where(e), e::hasFish);
		server.runOnServer(s -> WildTest.check(!e.isUnderWater(), "under water"));
		until("eats it on a perch", 1500, () -> where(e), () -> e.act() == Eagle.EAT && !e.isFlying() && e.onGround());
		until("has eaten", 300, () -> where(e), () -> !e.hasFish());
		server.runOnServer(s -> WildTest.check(e.getHealth() == e.getMaxHealth(), "hurt"));
		land();
		server.runOnServer(s -> {
			e.discard();
			hunted();
		});
		Eagle b = spawn(WildAnimals.EAGLE, 0.5, Y, 0.5);
		server.runOnServer(s -> {
			bot.player().setShiftKeyDown(true);
			beside(b, 4);
		});
		until("warns someone on tiptoe", 400, () -> where(b), () -> {
			if (!b.isFlying()) {
				beside(b, 4);
			}
			return b.act() == Eagle.SPREAD;
		});
		server.runOnServer(s -> {
			bot.player().setShiftKeyDown(false);
			beside(b, 3);
		});
		until("flies away", 60, () -> where(b), b::isFlying);
		server.runOnServer(s -> away());
	}

	private void woodpecker() {
		tree(-5, 0, "oak");
		tree(5, 3, "spruce");
		Woodpecker w = spawn(WildAnimals.WOODPECKER, 0.5, Y, 0.5);
		until("holds on to a trunk", 3000, () -> where(w), () -> home(w) && w.isClimbing());
		server.runOnServer(s -> WildTest.log("  " + where(w)));
		until("hops up or hammers", 1000, () -> where(w), () -> w.act() == Woodpecker.HOP || w.act() == Woodpecker.DRUM);
		until("drums", 9000, () -> where(w), () -> {
			if (w.isClimbing() && w.act() == 0) {
				w.drum(level);
			}
			return w.act() == Woodpecker.DRUM;
		});
		double[] y = {server.computeOnServer(s -> w.getY())};
		for (int i = 0; i < 10; i++) {
			context.waitTicks(10);
			server.runOnServer(s -> WildTest.check(!w.isClimbing() || w.getY() > y[0] - 0.05, "slides down"));
		}
		until("is on a trunk again", 3000, () -> where(w), () -> home(w) && w.isClimbing());
		cmd("fill -15 -60 -15 16 -45 16 air");
		until("leaves when the tree is gone", 20, () -> where(w), () -> !w.isClimbing());
		until("sits on the ground", 1500, () -> where(w), () -> home(w) && !w.isFlying() && w.onGround());
		tree(-5, 0, "oak");
		tree(5, 3, "spruce");
		until("finds the new one", 4000, () -> where(w), () -> home(w) && w.isClimbing());
		server.runOnServer(s -> {
			hunted();
			beside(w, 2);
		});
		until("is shy", 60, () -> where(w), w::isFlying);
		server.runOnServer(s -> {
			WildTest.check(w.getHealth() == w.getMaxHealth(), "hurt");
			away();
		});
	}

	/** Brings back a bird that went too far away from the trees. */
	private static boolean home(WildBird b) {
		if (!b.isFlying() && !b.isClimbing() && (Math.abs(b.getX()) > 12 || Math.abs(b.getZ()) > 12)) {
			b.setPos(0.5, Y, 0.5);
			b.lost((ServerLevel) b.level());
		}
		return true;
	}

	private int lying(net.minecraft.world.item.Item... what) {
		return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(-20, Y - 2, -20, 20, Y + 8, 20), i -> what.length == 0 || i.getItem().is(what[0])).size();
	}

	private void badger() {
		Badger b = spawn(WildAnimals.BADGER, 0.5, Y, 0.5);
		until("sleeps by day", 1500, () -> where(b), () -> b.act() == Badger.SLEEP);
		cmd("time set 14000");
		until("wakes up at night", 1000, () -> where(b), () -> b.act() != Badger.SLEEP);
		cmd("kill @e[type=item]");
		server.runOnServer(s -> put(new Vec3(0, Y, 18)));
		until("finds something", 9000, () -> where(b), () -> {
			b.luck();
			stay(b, 13);
			return lying() > 0;
		});
		cmd("kill @e[type=item]");
		server.runOnServer(s -> {
			hunted();
			beside(b, 2);
		});
		until("growls first", 300, () -> where(b), () -> {
			beside(b, 2);
			return b.act() == Badger.GROWL;
		});
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "no warning"));
		until("and then bites", 300, () -> where(b), () -> bot.player().getHealth() < 20);
		until("once", 40, () -> where(b), () -> b.getTarget() == null);
		server.runOnServer(s -> away());
	}

	private void raccoon() {
		lake();
		Raccoon r = spawn(WildAnimals.RACCOON, 4.5, Y, 0.5);
		until("washes its dinner", 4000, () -> where(r), () -> {
			stay(r, 13);
			return r.act() == Raccoon.WASH;
		});
		server.runOnServer(s -> WildTest.log("  " + where(r)));
		until("and eats it", 200, () -> where(r), () -> r.act() == Raccoon.EAT);
		until("is done", 300, () -> where(r), () -> r.act() == 0);
		server.runOnServer(s -> {
			r.setPos(8.5, Y, 0.5);
			var left = new net.minecraft.world.entity.item.ItemEntity(level, 10.5, Y, 2.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 3));
			level.addFreshEntity(left); // nobody threw this
		});
		for (int i = 0; i < 20; i++) {
			context.waitTicks(20);
			server.runOnServer(s -> {
				if (r.distanceToSqr(10.5, Y, 2.5) > 64) {
					r.setPos(8.5, Y, 0.5);
				}
				WildTest.check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(-20, Y - 2, -20, 20, Y + 8, 20)).stream().mapToInt(x -> x.getItem().getCount()).sum() == 3, "takes what nobody threw");
			});
		}
		server.runOnServer(s -> level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(-20, Y - 2, -20, 20, Y + 8, 20)).forEach(i -> i.setThrower(bot.player())));
		until("takes a snack", 2000, () -> where(r), () -> {
			if (r.distanceToSqr(10.5, Y, 2.5) > 64) {
				r.setPos(8.5, Y, 0.5);
			}
			return r.act() == Raccoon.EAT && level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(-20, Y - 2, -20, 20, Y + 8, 20)).stream().mapToInt(x -> x.getItem().getCount()).sum() == 2;
		});
		cmd("kill @e[type=item]");
		until("is done", 300, () -> where(r), () -> r.act() == 0);
		server.runOnServer(s -> {
			hunted();
			beside(r, 2);
		});
		double[] x = {server.computeOnServer(s -> r.getX())};
		until("runs away", 200, () -> where(r), () -> r.distanceToSqr(bot.player()) > 49);
		server.runOnServer(s -> away());
		land();
	}

	private void lynx() {
		Lynx l = spawn(WildAnimals.LYNX, 0.5, Y, 0.5);
		until("sits", 3000, () -> where(l), () -> l.act() == Lynx.SIT);
		until("washes or yawns", 6000, () -> where(l), () -> {
			stay(l, 13);
			return l.act() == Lynx.WASH || l.act() == Lynx.YAWN;
		});
		server.runOnServer(s -> {
			hunted();
			beside(l, 5);
		});
		until("runs from a player", 200, () -> where(l), () -> l.distanceToSqr(bot.player()) > 10 * 10);
		server.runOnServer(s -> {
			WildTest.check(bot.player().getHealth() == 20, "bites");
			away();
		});
		int[] got = {0, 0};
		double[] high = {0};
		for (int i = 0; i < 6; i++) {
			cmd("kill @e[type=!player]");
			context.waitTicks(3);
			Lynx h = spawn(WildAnimals.LYNX, -9.5, Y, 0.5);
			ArcticHare z = spawn(WildAnimals.ARCTIC_HARE, 6.5, Y, 0.5);
			server.runOnServer(s -> h.hungry());
			if (i == 0) {
				until("creeps up", 400, () -> where(h), () -> h.act() == Lynx.STALK && h.getX() > -8);
			}
			int[] end = {0};
			for (int t = 0; t < 1000 && end[0] == 0; t += 2) {
				context.waitTicks(2);
				server.runOnServer(s -> {
					if (h.act() == Lynx.POUNCE) {
						end[0] = 1;
					} else if (h.isHungry() && Math.abs(h.getX()) > 40) {
						end[0] = 2;
					}
				});
			}
			for (int t = 0; t < 30; t++) {
				context.waitTicks(1);
				server.runOnServer(s -> high[0] = Math.max(high[0], h.getY() - Y));
			}
			server.runOnServer(s -> {
				got[0] += end[0] == 1 ? 1 : 0;
				got[1] += z.isAlive() ? 0 : 1;
				WildTest.log("  hunt " + (end[0] == 1 ? "leapt" : "went on") + ", hare " + (z.isAlive() ? "lives" : "caught") + String.format(", %.1f apart, ", h.distanceTo(z)) + where(h));
			});
		}
		WildTest.log(String.format("  leapt %.2f high", high[0]));
		WildTest.check(got[0] > 1 && high[0] > 0.8, "hardly ever leaps");
		cmd("kill @e[type=!player]");
		cmd("fill 4 -60 -3 10 -60 3 oak_fence", "fill 5 -60 -2 9 -60 2 air", "summon rabbit 7 -60 0");
		Lynx t = spawn(WildAnimals.LYNX, 0.5, Y, 0.5);
		for (int i = 0; i < 15; i++) {
			context.waitTicks(20);
			server.runOnServer(s -> {
				t.hungry();
				WildTest.check(!t.isHunting(), "hunts a rabbit in a pen");
			});
		}
	}

	private void boar() {
		lake();
		Boar b = spawn(WildAnimals.BOAR, 6.5, Y, 0.5);
		server.runOnServer(s -> {
			b.setKind(Boar.MALE);
			b.eager = false; // or it bathes all day
		});
		until("roots", 1500, () -> where(b), () -> b.act() == Boar.ROOT);
		b.eager = true;
		until("takes a bath", 4000, () -> where(b), () -> {
			stay(b, 13);
			return b.act() == Boar.WALLOW;
		});
		cmd("kill @e[type=item]");
		b.eager = false;
		server.runOnServer(s -> put(new Vec3(0, Y, 18)));
		until("finds a mushroom", 12000, () -> where(b), () -> {
			b.luck();
			stay(b, 13);
			if (b.isFree()) {
				b.root();
			}
			return lying() > 0;
		});
		cmd("kill @e[type=item]");
		server.runOnServer(s -> {
			hunted();
			beside(b, 3);
		});
		until("warns", 400, () -> where(b), () -> {
			beside(b, 3);
			return b.act() == Boar.THREAT;
		});
		server.runOnServer(s -> WildTest.check(bot.player().getHealth() == 20, "no warning"));
		until("and then charges", 200, () -> where(b), () -> bot.player().getHealth() < 20);
		until("once", 60, () -> where(b), () -> b.getTarget() == null);
		server.runOnServer(s -> away());
		land();
	}
}
