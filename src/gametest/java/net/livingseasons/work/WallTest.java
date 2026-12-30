package net.livingseasons.work;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.client.people.WallScreen;
import net.livingseasons.people.Growth;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.people.Mayors;
import net.livingseasons.people.People;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.villagers.Villages;
import net.livingseasons.warband.Marauder;
import net.livingseasons.warband.Warbands;
import net.livingseasons.work.Ring.Gate;
import net.livingseasons.work.Ring.Kind;
import net.livingseasons.work.WallPayloads.WallAsk;
import net.livingseasons.worldgen.villages.Blueprint.Stuff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** The wall of a home village: how it is built, its gates, those who defend it, an army before it, and how it moves with the border. LS_KIND picks one, LS_PART=look only builds it, LS_PART=move only moves it, LS_PART=players has more than one player. */
public class WallTest implements FabricClientGameTest {
	private Town town;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		String part = System.getenv().getOrDefault("LS_PART", "all");
		Kind kind = Kind.valueOf(System.getenv().getOrDefault("LS_KIND", "STONE"));
		net.livingseasons.worldgen.villages.VillageStructure.only(System.getenv().getOrDefault("LS_SIZE", "VILLAGE"));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			world = sp;
			for (String c : new String[] {"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "time set 2000", "weather clear", "season set summer", "difficulty normal",
				"gamemode spectator @p"}) {
				server.runCommand(c);
			}
			if (System.getenv("LS_BIG") != null) {
				context.getInput().resizeWindow(1280, 720);
			}
			arrive(context, server);
			Map<BlockPos, BlockState> before = on(server, p -> land(p.level()));
			begin(context, server, kind);
			if (part.equals("move")) {
				rest(server);
				whole(server, kind);
				move(context, server, kind);
				gone(context, server, before);
				log("All done");
				return;
			}
			if (!part.equals("look") && !part.equals("siege") && !part.equals("players")) {
				byHand(context, server);
			}
			rest(server);
			whole(server, kind);
			if (!part.equals("siege") && !part.equals("players")) {
				look(context, server);
			}
			if (part.equals("look")) {
				page(context, "wall_page_2");
				return;
			}
			gates(context, server);
			if (part.equals("players")) {
				players(context, server);
				log("All done");
				return;
			}
			defenders(context, server);
			if (!part.equals("quiet")) {
				siege(context, server);
			}
			if (part.equals("siege")) {
				return;
			}
			move(context, server, kind);
			gone(context, server, before);
		}
		log("All done");
	}

	private void arrive(ClientGameTestContext context, TestServerContext server) {
		String biome = System.getenv().getOrDefault("LS_BIOME", "minecraft:plains");
		BlockPos village = on(server, p -> {
			var found = p.level().findClosestBiome3d(b -> b.is(net.minecraft.resources.Identifier.parse(biome)), new BlockPos(0, 80, 0), 6400, 64, 64);
			BlockPos from = found == null ? p.blockPosition() : found.getFirst(), any = null;
			for (int i = 0; i < 16; i++) {
				BlockPos at = p.level().findNearestMapStructure(StructureTags.VILLAGE, from.offset((i % 4 - 1) * 500, 0, (i / 4 - 1) * 500), 12, false);
				any = any == null ? at : any;
				if (at != null && p.level().getBiome(at.atY(100)).is(net.minecraft.resources.Identifier.parse(biome))) {
					return at;
				}
			}
			return any;
		});
		check(village != null, "There must be a village");
		server.runCommand("tp @p " + village.getX() + " 140 " + village.getZ());
		context.runOnClient(mc -> mc.options.renderDistance().set(12));
		context.waitTicks(300);
		for (int i = 0; i < 40 && town == null; i++) {
			town = on(server, p -> Towns.at(p.level(), p.level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, village.offset(3, 0, 3))));
			context.waitTicks(20);
		}
		check(town != null, "This must be a village");
		check(on(server, p -> {
			Villages.founder(p, town, 950);
			return HomeVillages.request(p, town);
		}).equals("yes"), "Moved in");
		context.waitTicks(100);
		server.runCommand("gamemode creative @p");
		on(server, p -> {
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			return 0;
		});
		log("Village " + town.center() + " " + growth(server).step() + " " + growth(server).border());
	}

	private Growth growth(TestServerContext server) {
		return on(server, p -> Growth.of(p.level().getServer(), town.id()));
	}

	private Rampart wall(ServerPlayer p) {
		return Rampart.of(p.level().getServer(), town.id());
	}

	/** Every block around the border, to see later whether all is as it was. */
	private Map<BlockPos, BlockState> land(ServerLevel level) {
		Map<BlockPos, BlockState> out = new HashMap<>();
		BoundingBox b = Growth.of(level.getServer(), town.id()).border();
		for (int x = b.minX() - 10; x <= b.maxX() + 10; x++) {
			for (int z = b.minZ() - 10; z <= b.maxZ() + 10; z++) {
				if (x > b.minX() + 10 && x < b.maxX() - 10 && z > b.minZ() + 10 && z < b.maxZ() - 10) {
					continue;
				}
				int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				for (int y = top - 28; y < top + 4; y++) {
					BlockPos pos = new BlockPos(x, y, z);
					out.put(pos, level.getBlockState(pos));
				}
			}
		}
		return out;
	}

	private void page(ClientGameTestContext context, String name) {
		context.runOnClient(mc -> ClientPlayNetworking.send(new WallAsk(WallAsk.Wish.OPEN)));
		context.waitTicks(12);
		check(context.computeOnClient(mc -> ClientCompat.screen(mc) instanceof WallScreen), "The page of the wall");
		context.getInput().setCursorPos(3, 3);
		context.waitTicks(3);
		shot(context, name, false);
	}

	private void ask(ClientGameTestContext context, WallAsk ask) {
		context.runOnClient(mc -> ClientPlayNetworking.send(ask));
		context.waitTicks(12);
	}

	private void begin(ClientGameTestContext context, TestServerContext server, Kind kind) {
		page(context, "wall_page_0");
		long from = System.nanoTime();
		ask(context, new WallAsk(WallAsk.Wish.BUILD, kind.ordinal()));
		log("Planned in " + (System.nanoTime() - from) / 1000000 + " ms");
		check(on(server, p -> wall(p) != null && wall(p).ring != null), "A wall is begun");
		log(on(server, p -> {
			Ring r = wall(p).ring;
			StringBuilder sb = new StringBuilder(r.kind + " in " + r.style + ", " + r.pieces.size() + " pieces, gates ");
			r.gates.forEach(g -> sb.append(Ring.SIDES[g.side()]).append(g.at()).append(" uneven ").append(Ring.uneven(r.ground, r.border, g)).append(", "));
			for (Stuff s : Stuff.values()) {
				sb.append(s).append(' ').append(Walls.lacks(wall(p), s)).append(' ');
			}
			return sb.append("for ").append((r.border.getXSpan() + r.border.getZSpan()) * 2).append(" blocks").toString();
		}));
		on(server, p -> {
			long t = System.nanoTime();
			Ring r = wall(p).ring;
			int[] ground = Ring.measure(p.level(), r.border, kind, List.of());
			long u = System.nanoTime();
			new Ring(kind, r.style, r.border, r.gates, ground, Ring.ways(p.level(), r.border, kind, r.gates, List.of())).all();
			long v = System.nanoTime();
			net.livingseasons.worldgen.roads.RoadTrips.crossings(p.level(), r.border);
			log("Looking at the land " + (u - t) / 1000000 + " ms, drawing it " + (v - u) / 1000000 + " ms, roads " + (System.nanoTime() - v) / 1000000 + " ms");
			return 0;
		});
		page(context, "wall_page_1");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
	}

	/** Three builders with all the material there is. */
	private void byHand(ClientGameTestContext context, TestServerContext server) {
		VillagerConfig.INSTANCE.workSpeed = Float.parseFloat(System.getenv().getOrDefault("LS_SPEED", "4"));
		on(server, p -> {
			List<Villager> free = HomeVillages.people(p.level().getServer(), town.id()).stream().filter(v -> !v.isBaby() && !Mayors.isMayor(v)).toList();
			for (int i = 0; i < 3; i++) {
				Villager v = free.get(i);
				v.setAttached(Work.WORKER, new Worker(Job.BUILDER, Map.of(Job.BUILDER, i == 0 ? 9000 : 0), false, -1));
				v.setAttached(Work.TOOL, new ItemStack(Items.IRON_AXE));
				v.stopSleeping();
			}
			for (Stuff s : Stuff.values()) {
				wall(p).give(s, Walls.lacks(wall(p), s) + 50);
			}
			return 0;
		});
		int done = 0;
		for (int i = 0; i < 12 && done < 6; i++) {
			context.waitTicks(200);
			done = on(server, p -> wall(p).done.size());
			int n = done;
			log(on(server, p -> n + " pieces. " + Work.workers(p.level(), town.id()).stream().map(v -> People.of(v).name() + " at " + v.blockPosition().toShortString() + " " + Work.doing(v).getString()).toList()));
			if (i == 1) {
				see(context, server, on(server, p -> wall(p).ring.gates.getFirst()), 14, 12, -20, "wall_builders");
			}
		}
		check(done >= 6, "Builders put it up piece by piece, not " + done);
	}

	/** All the rest at once. */
	private void rest(TestServerContext server) {
		for (int i = 0; ; i++) {
			int n = i;
			Boolean more = on(server, p -> {
				Rampart w = wall(p);
				if (n >= w.ring.pieces.size()) {
					return false;
				}
				if (!w.done.contains(n)) {
					check(Walls.isLoaded(p.level(), w.ring, n), "Everything is loaded");
					Walls.clear(p.level(), w, n);
					Walls.todo(p.level(), w, n).stream().filter(t -> !(t.state().getBlock() instanceof GateBlock)).forEach(t -> Walls.put(p.level(), w, t));
					Walls.settle(p.level(), w.ring, n);
					Walls.finished(p.level(), w, n, null);
				}
				return true;
			});
			if (!more) {
				break;
			}
		}
	}

	private void whole(TestServerContext server, Kind kind) {
		on(server, p -> {
			Rampart w = wall(p);
			check(w.isWhole(), "It stands");
			Map<String, Integer> left = new TreeMap<>();
			for (int i = 0; i < w.ring.pieces.size(); i++) {
				for (Ring.Part t : Walls.todo(p.level(), w, i)) {
					left.merge(w.ring.pieces.get(i).type() + " " + t.state().getBlock().getDescriptionId() + " where " + p.level().getBlockState(t.pos()).getBlock().getDescriptionId(), 1, Integer::sum);
				}
			}
			log("Holes: " + left);
			check(left.values().stream().mapToInt(i -> i).sum() < 6, "No holes");
			// Along the top: nothing in the way, something to stand on, and never a step too high.
			int bad = 0, blocked = 0, steps = 0;
			for (int side = 0; side < 4 && kind != Kind.FENCE; side++) {
				Vec3 last = null;
				for (int s = 0; s < w.ring.length(side); s++) {
					Vec3 at = w.ring.walk(side, s);
					if (at == null) {
						last = null;
						continue;
					}
					BlockPos feet = BlockPos.containing(at);
					blocked += p.level().getBlockState(feet).getCollisionShape(p.level(), feet).isEmpty() && p.level().getBlockState(feet.above()).getCollisionShape(p.level(), feet.above()).isEmpty() ? 0 : 1;
					bad += p.level().getBlockState(BlockPos.containing(at.x, at.y - 0.1, at.z)).isAir() ? 1 : 0;
					steps += last != null && Math.abs(last.y - at.y) > 1.01 ? 1 : 0;
					last = at;
				}
			}
			log("The walk: " + blocked + " blocked, " + bad + " without a floor, " + steps + " steps too high");
			check(blocked + bad + steps < 8, "One can walk along the wall");
			return 0;
		});
	}

	/** From a place before (or behind, if out is negative) a gate and to its side, looking at it. */
	private void see(ClientGameTestContext context, TestServerContext server, Gate gate, double out, double up, double aside, String name) {
		on(server, p -> {
			Ring r = wall(p).ring;
			Vec3 middle = r.before(gate, 2), from = r.before(gate, out);
			Direction to = Ring.SIDES[gate.side()].getClockWise();
			from = from.add(to.getStepX() * aside, up, to.getStepZ() * aside);
			// Never inside a hill or a tree.
			from = new Vec3(from.x, Math.max(from.y, p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) from.x, (int) from.z) + 1), from.z);
			Vec3 at = middle.add(0, 2, 0).subtract(from.add(0, p.getEyeHeight(), 0));
			p.getAbilities().flying = true;
			p.onUpdateAbilities();
			p.teleportTo(p.level(), from.x, from.y, from.z, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-at.x, at.z)), (float) -Math.toDegrees(Math.atan2(at.y, Math.hypot(at.x, at.z))), true);
			return 0;
		});
		context.waitTicks(20);
		drawn(context);
		context.waitTicks(10);
		shot(context, name, true);
	}

	/** Waits until the land is drawn, but not forever: while people build there is always something new. */
	private boolean first = true;

	private void drawn(ClientGameTestContext context) {
		// The land has to arrive first: what is not there yet counts as drawn.
		context.waitTicks(System.getenv("LS_BIG") == null ? 5 : first ? 300 : 80);
		first = false;
		for (int i = 0; i < 40; i++) {
			if (context.computeOnClient(mc -> mc.levelRenderer.hasRenderedAllSections())) {
				return;
			}
			context.waitTicks(5);
		}
	}

	private void look(ClientGameTestContext context, TestServerContext server) {
		List<Gate> gates = on(server, p -> wall(p).ring.gates);
		for (int i = 0; i < Math.min(3, gates.size()); i++) {
			see(context, server, gates.get(i), 20, 5, 9, "wall_gate_" + i);
			see(context, server, gates.get(i), -17, 6, -8, "wall_inside_" + i);
		}
		see(context, server, gates.getFirst(), 45, 30, 30, "wall_far");
		BoundingBox b = on(server, p -> wall(p).ring.border);
		int[][] corners = {{b.minX() - 24, b.minZ() - 24, -45}, {b.maxX() + 24, b.minZ() - 24, 45}, {b.maxX() + 24, b.maxZ() + 24, 135}, {b.minX() - 24, b.maxZ() + 24, -135}};
		for (int i = 0; i < 4; i++) {
			int[] c = corners[i];
			on(server, p -> {
				p.teleportTo(p.level(), c[0], p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, c[0], c[1]) + 14, c[1], java.util.Set.of(), c[2], 22, true);
				return 0;
			});
			context.waitTicks(20);
			drawn(context);
			shot(context, "wall_corner_" + i, true);
		}
	}

	private boolean isOpen(TestServerContext server, int gate) {
		return on(server, p -> {
			List<BlockPos> panes = wall(p).ring.panes(wall(p).ring.gates.get(gate));
			long open = panes.stream().filter(at -> p.level().getBlockState(at).getBlock() instanceof GateBlock && p.level().getBlockState(at).getValue(GateBlock.OPEN)).count();
			check(open == 0 || open == panes.size(), "All of a gate moves at once: " + open + " of " + panes.size());
			return open > 0;
		});
	}

	private void stand(TestServerContext server, int gate, double out) {
		on(server, p -> {
			Vec3 at = wall(p).ring.before(wall(p).ring.gates.get(gate), out);
			p.teleportTo(p.level(), at.x, at.y, at.z, java.util.Set.of(), 0, 0, true);
			return 0;
		});
	}

	/** Waits a while for a gate to be open or shut. A busy computer needs longer. */
	private void until(ClientGameTestContext context, TestServerContext server, boolean open, String what) {
		int t = 0;
		while (isOpen(server, 0) != open && t < 600) {
			context.waitTicks(10);
			t += 10;
		}
		log(what + " after " + t);
		check(t < 600, what + ": " + on(server, p -> p.level().getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(wall(p).ring.panes(wall(p).ring.gates.getFirst()).getFirst()).inflate(14), e -> true).stream().map(e -> e.getType().toShortString()).toList()));
	}

	private void gates(ClientGameTestContext context, TestServerContext server) {
		stand(server, 0, 24);
		until(context, server, true, "Open by day");
		server.runCommand("time set 18000");
		until(context, server, false, "Shut at night");
		see(context, server, on(server, p -> wall(p).ring.gates.getFirst()), 14, 3, 3, "wall_night");
		stand(server, 0, 6);
		until(context, server, true, "Open for a player");
		stand(server, 0, 24);
		until(context, server, false, "Shut behind them");
		server.runCommand("time set 6000");
		until(context, server, true, "Open in the morning");
		Vec3 at = on(server, p -> wall(p).ring.before(wall(p).ring.gates.getFirst(), 8));
		server.runCommand("summon zombie %.1f %.1f %.1f {Tags:[\"wt\"],attributes:[{id:movement_speed,base:0.0}],equipment:{head:{id:iron_helmet}}}".formatted(at.x, at.y, at.z));
		until(context, server, false, "Shut before a zombie");
		server.runCommand("kill @e[tag=wt]");
		until(context, server, true, "Open once it is gone");
	}

	private List<Villager> watch(ServerPlayer p) {
		return Work.workers(p.level(), town.id()).stream().filter(v -> v.getAttachedOrThrow(Work.WORKER).job() == Job.DEFENDER).toList();
	}

	private void defenders(ClientGameTestContext context, TestServerContext server) {
		on(server, p -> {
			List<Villager> free = HomeVillages.people(p.level().getServer(), town.id()).stream().filter(v -> !v.isBaby() && !Mayors.isMayor(v)).toList();
			for (int i = 0; i < Math.min(8, free.size()); i++) {
				Villager v = free.get(i);
				v.setAttached(Work.WORKER, new Worker(Job.DEFENDER, Map.of(Job.DEFENDER, 500), false, -1));
				v.setAttached(Work.TOOL, new ItemStack(i % 3 == 2 ? Items.IRON_SWORD : Items.BOW));
			}
			return 0;
		});
		stand(server, 0, 14);
		context.waitTicks(700);
		on(server, p -> {
			for (Villager v : watch(p)) {
				log(People.of(v).name() + " " + v.getMainHandItem().getItem() + " at " + v.position() + " " + Work.doing(v).getString() + (wall(p).ring.isOutside(v.getX(), v.getZ()) ? " OUTSIDE" : ""));
			}
			check(watch(p).stream().anyMatch(v -> !v.getMainHandItem().isEmpty()), "Someone keeps watch");
			return 0;
		});
		see(context, server, on(server, p -> wall(p).ring.gates.getFirst()), 12, 3, 4, "wall_watch");
		// Close by, to see how they hold their bow.
		Integer who = on(server, p -> watch(p).stream().filter(v -> Watch.isBow(v.getMainHandItem())).map(Villager::getId).findFirst().orElse(-1));
		if (who >= 0) {
			on(server, p -> {
				Villager v = (Villager) p.level().getEntity(who);
				double a = Math.toRadians(v.yBodyRot + 30);
				p.teleportTo(p.level(), v.getX() - Math.sin(a) * 2.6, v.getY() + 0.3, v.getZ() + Math.cos(a) * 2.6, java.util.Set.of(), (float) Math.toDegrees(a) + 180, 12, true);
				return 0;
			});
			context.waitTicks(6);
			shot(context, "wall_archer", true);
		}
		page(context, "wall_page_3");
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
	}

	private void siege(ClientGameTestContext context, TestServerContext server) {
		net.livingseasons.band.BandConfig.INSTANCE.armyWarning = 6;
		stand(server, 0, -8);
		server.runCommand("gamemode survival @p");
		server.runCommand("effect give @p resistance infinite 4 true");
		context.waitTicks(20);
		server.runCommand("execute as @p at @s run army call");
		boolean seen = false;
		int broken = -1, outside = 0, open = 0;
		for (int t = 0; t < 1500 && on(server, p -> Warbands.of(p) != null); t++) {
			context.waitTicks(5);
			String now = on(server, p -> {
				Rampart w = wall(p);
				List<Marauder> all = marauders(p);
				long in = all.stream().filter(m -> !w.ring.isOutside(m.position())).count();
				return all.size() + " marauders, " + in + " inside, gates " + w.health + ", defenders " + watch(p).stream().map(v -> Math.round(v.getHealth()) + (Work.isOnWatch(v) ? "" : "-")).toList();
			});
			boolean holds = on(server, p -> wall(p).health.stream().allMatch(h -> h > 0));
			if (holds) {
				String in = on(server, p -> marauders(p).stream().filter(m -> !wall(p).ring.isOutside(m.position())).map(m -> m.rank() + " " + m.position() + ", player " + p.position() + ", gates open " + wall(p).ring.gates.stream().map(g -> wall(p).ring.panes(g).stream().map(b -> { var s = p.level().getBlockState(b); return s.getBlock() instanceof GateBlock ? s.getValue(GateBlock.OPEN) ? "o" : "x" : "-"; }).collect(java.util.stream.Collectors.joining())).toList()).findFirst().orElse(""));
				if (!in.isEmpty() && outside == 0) {
					log("INSIDE: " + in);
				}
				outside = Math.max(outside, on(server, p -> (int) marauders(p).stream().filter(m -> !wall(p).ring.isOutside(m.position())).count()));
			} else if (broken < 0) {
				broken = t * 5;
				log("The gate broke after " + broken + " ticks");
				shot(context, "wall_broken", true);
			}
			String ajar = on(server, p -> {
				Ring r = wall(p).ring;
				for (int i = 0; i < r.gates.size(); i++) {
					Gate g = r.gates.get(i);
					if (r.panes(g).stream().anyMatch(b -> p.level().getBlockState(b).getBlock() instanceof GateBlock && p.level().getBlockState(b).getValue(GateBlock.OPEN)) && marauders(p).stream().anyMatch(m -> r.before(g, 3).distanceTo(m.position()) < 6)) {
						return "gate " + i + " " + p.level().getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(r.panes(g).getFirst()).inflate(12), e -> e instanceof net.minecraft.world.entity.LivingEntity).stream().map(e -> e.getType().toShortString() + " " + e.position()).toList();
					}
				}
				return "";
			});
			open = ajar.isEmpty() ? 0 : open + 1;
			if (open == 1) {
				log("Open before the army: " + ajar);
			}
			check(open < 12, "A gate stays open before the army");
			if (t % 40 == 0) {
				log("After " + t * 5 + ": " + now);
				log("  " + on(server, p -> marauders(p).stream().map(m -> m.rank() + " " + Math.round(m.getHealth()) + " at " + m.blockPosition().toShortString() + (m.getTarget() == null ? "" : " after " + m.getTarget().getType().toShortString() + " " + Math.round(m.distanceTo(m.getTarget())))).toList()));
				log("  " + on(server, p -> watch(p).stream().map(v -> (Watch.isBow(v.getMainHandItem()) ? "bow" : "sword") + " " + v.blockPosition().toShortString() + (v.isAggressive() ? " fights" : "")).toList()));
			}
			if (!seen && on(server, p -> marauders(p).stream().filter(m -> wall(p).ring.gates.stream().anyMatch(g -> wall(p).ring.before(g, 3).distanceTo(m.position()) < 9)).count() >= 3)) {
				seen = true;
				int g = on(server, p -> java.util.stream.IntStream.range(0, wall(p).health.size()).boxed().min(java.util.Comparator.comparingDouble(i -> marauders(p).stream().mapToDouble(m -> m.distanceToSqr(wall(p).ring.before(wall(p).ring.gates.get(i), 3))).min().orElse(9e9))).orElse(0));
				server.runCommand("gamemode creative @p");
				see(context, server, on(server, p -> wall(p).ring.gates.get(g)), 16, 9, 10, "wall_siege");
				see(context, server, on(server, p -> wall(p).ring.gates.get(g)), -10, 8, -6, "wall_siege_inside");
				see(context, server, on(server, p -> wall(p).ring.gates.get(g)), -3, 10, 8, "wall_siege_close");
				stand(server, g, -8);
				server.runCommand("gamemode survival @p");
			}
			if (t % 20 == 19) {
				// The player fights too.
				on(server, p -> {
					marauders(p).stream().min(java.util.Comparator.comparingDouble(m -> m.distanceTo(p))).filter(m -> m.distanceTo(p) < 12).ifPresent(m -> m.hurtServer(p.level(), p.damageSources().playerAttack(p), 14));
					return 0;
				});
			}
		}
		server.runCommand("gamemode creative @p");
		log("Most inside while the gate held: " + outside + ", gate broken after " + broken + ", now " + on(server, p -> wall(p).health));
		check(outside == 0, "Nobody comes in while the gate holds");
		check(on(server, p -> Warbands.of(p) == null), "The army ends");
		check(on(server, p -> watch(p).size()) >= 1, "Defenders live on");
	}

	/** Anna is a stranger, Ben moves in too. */
	private void players(ClientGameTestContext context, TestServerContext server) {
		Bot[] bots = on(server, p -> new Bot[] {Bot.join(p.level().getServer(), "Anna"), Bot.join(p.level().getServer(), "Ben")});
		Bot anna = bots[0], ben = bots[1];
		on(server, p -> {
			for (Bot b : bots) {
				b.player().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				b.player().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 99999, 4));
				Vec3 in = wall(p).ring.before(wall(p).ring.gates.getFirst(), -20);
				b.player().teleportTo(p.level(), in.x, in.y, in.z, java.util.Set.of(), 0, 0, true);
			}
			Villages.founder(ben.player(), town, 950);
			check(HomeVillages.request(ben.player(), town).equals("yes"), "Ben moves in too");
			check(HomeVillages.residents(p.level().getServer(), town.id()).size() == 2, "Two live here");
			return 0;
		});
		// Only who lives here decides about the wall.
		int gates = on(server, p -> wall(p).ring.gates.size());
		BlockPos spot = on(server, p -> BlockPos.containing(wall(p).ring.before(wall(p).ring.gates.getFirst(), 0)));
		on(server, p -> {
			tell(anna, new WallAsk(WallAsk.Wish.DOWN));
			tell(anna, new WallAsk(WallAsk.Wish.GATE, 0, spot.getX(), spot.getZ()));
			tell(anna, new WallAsk(WallAsk.Wish.BUILD, 0));
			return 0;
		});
		context.waitTicks(5);
		check(on(server, p -> wall(p).isWhole() && wall(p).ring.gates.size() == gates), "A stranger changes nothing");
		// The gate opens for both of them while the first player is far from it.
		server.runCommand("time set 18000");
		stand(server, 0, -40);
		until(context, server, false, "Shut at night");
		for (Bot b : bots) {
			put(server, b, 0, 3);
			until(context, server, true, "Open for " + b.name);
			put(server, b, 0, 24);
			until(context, server, false, "Shut behind " + b.name);
		}
		// It breaks: both who live here hear of it, and the stranger does not.
		on(server, p -> {
			for (Bot b : bots) {
				b.told.clear();
			}
			Walls.Siege siege = Walls.siege(p.level(), town, p.level().getRandom());
			check(siege != null, "There is a gate to go to");
			siege.alarm();
			check(siege.strike(99999) && !siege.holds(), "The gate breaks");
			siege.won();
			return 0;
		});
		context.waitTicks(5);
		on(server, p -> {
			log("Anna heard " + anna.told + ", Ben " + ben.told);
			check(anna.told.stream().noneMatch(m -> m.startsWith("Your gate")) && ben.told.stream().anyMatch(m -> m.startsWith("Your gate")), "Those who live here hear of it");
			for (ServerPlayer one : List.of(p, ben.player())) {
				check(net.livingseasons.deeds.Deeds.count(one, "wall/broken") == 1 && net.livingseasons.deeds.Deeds.count(one, "wall/siege") == 1 && net.livingseasons.deeds.Deeds.count(one, "wall/held") == 0, "It counts for " + one.getScoreboardName());
			}
			check(net.livingseasons.deeds.Deeds.count(anna.player(), "wall/siege") == 0, "Not for a stranger");
			return 0;
		});
		// A builder mends it by day.
		server.runCommand("time set 2000");
		on(server, p -> {
			Villager v = HomeVillages.people(p.level().getServer(), town.id()).stream().filter(o -> !o.isBaby() && !Mayors.isMayor(o)).findFirst().orElseThrow();
			v.setAttached(Work.WORKER, new Worker(Job.BUILDER, Map.of(Job.BUILDER, 9000), false, -1));
			v.setAttached(Work.TOOL, new ItemStack(Items.IRON_AXE));
			v.stopSleeping();
			for (Stuff s : Stuff.values()) {
				wall(p).give(s, 500);
			}
			return 0;
		});
		int t = 0;
		while (!on(server, p -> wall(p).health.stream().allMatch(h -> h == Walls.most(wall(p).ring))) && t < 4000) {
			context.waitTicks(20);
			t += 20;
		}
		log("Mended after " + t);
		check(t < 4000, "A builder mends the gate: " + on(server, p -> Work.workers(p.level(), town.id()).stream().map(v -> v.blockPosition().toShortString() + " " + Work.doing(v).getString()).toList()));
		until(context, server, true, "Open by day again");
		List<Integer> gaps = on(server, p -> gaps(p));
		// Ben decides as well, also while the first player has a page open.
		on(server, p -> {
			tell(ben, new WallAsk(WallAsk.Wish.GATE, 0, spot.getX(), spot.getZ()));
			return 0;
		});
		context.waitTicks(5);
		check(on(server, p -> wall(p).ring.gates.size()) == gates - 1, "Ben takes a gate away");
		check(on(server, p -> gaps(p)).equals(gaps), "The rest of the wall stays as it is: " + on(server, p -> gaps(p)) + " gaps after " + gaps);
		on(server, p -> {
			for (Bot b : bots) {
				b.leave();
			}
			return 0;
		});
	}

	private static void tell(Bot bot, WallAsk ask) {
		bot.player().connection.handleCustomPayload(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(ask));
	}

	private void put(TestServerContext server, Bot bot, int gate, double out) {
		on(server, p -> {
			Vec3 at = wall(p).ring.before(wall(p).ring.gates.get(gate), out);
			bot.player().teleportTo(p.level(), at.x, at.y, at.z, java.util.Set.of(), 0, 0, true);
			return 0;
		});
	}

	private static List<Marauder> marauders(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Marauder.class, p.getBoundingBox().inflate(160));
	}

	private List<Integer> gaps(ServerPlayer p) {
		return java.util.stream.IntStream.range(0, 4).mapToObj(wall(p).ring::gaps).toList();
	}

	/** The border moves, and the wall after it. */
	private void move(ClientGameTestContext context, TestServerContext server, Kind kind) {
		server.runCommand("time set 2000");
		BoundingBox b = growth(server).border();
		Growth g = growth(server);
		boolean room = g.border().getXSpan() < g.widest(true);
		int by = room ? 8 : -8;
		List<Integer> gaps = on(server, p -> gaps(p));
		log("Gaps " + gaps);
		log("Moving, from " + b + " widest " + g.widest(true));
		context.runOnClient(mc -> ClientPlayNetworking.send(new net.livingseasons.work.BuildPayloads.GrowAsk(net.livingseasons.work.BuildPayloads.GrowAsk.Wish.BORDER, b.minX(), b.minZ(), b.maxX() + by, b.maxZ())));
		context.waitTicks(15);
		log("Now " + growth(server).border());
		check(!growth(server).border().equals(b), "The border has moved");
		page(context, "wall_page_4");
		ask(context, new WallAsk(WallAsk.Wish.BUILD, kind.ordinal()));
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		check(on(server, p -> !wall(p).old.isEmpty() && !wall(p).isWhole()), "A new one, and the old one goes");
		check(on(server, p -> gaps(p)).equals(gaps), "The old wall is not in the way of the new one: " + on(server, p -> gaps(p)) + " gaps after " + gaps);
		log("It takes " + on(server, p -> java.util.Arrays.stream(Stuff.values()).map(s -> Walls.lacks(wall(p), s)).toList()) + " more");
		rest(server);
		down(server);
		whole(server, kind);
		see(context, server, on(server, p -> wall(p).ring.gates.getFirst()), 24, 14, 14, "wall_moved");
		// Nothing of the new one went with the old one, also a while later.
		whole(server, kind);
		// And the player sees the same.
		Map<BlockPos, BlockState> all = on(server, p -> {
			Map<BlockPos, BlockState> out = new HashMap<>();
			wall(p).ring.all().keySet().forEach(at -> out.put(at, p.level().getBlockState(at)));
			return out;
		});
		Map<String, Integer> other = context.computeOnClient(mc -> {
			Map<String, Integer> out = new TreeMap<>();
			all.forEach((at, is) -> {
				BlockState seen = mc.level.getBlockState(at);
				if (mc.level.isLoaded(at) && seen != is) {
					out.merge(is.getBlock().getDescriptionId() + " seen as " + seen.getBlock().getDescriptionId(), 1, Integer::sum);
				}
			});
			return out;
		});
		log("Seen otherwise: " + other + " of " + all.size());
		check(other.isEmpty(), "The player sees the wall as it is");
	}

	private void down(TestServerContext server) {
		on(server, p -> {
			Rampart w = wall(p);
			while (!w.old.isEmpty()) {
				Walls.remove(p.level(), w, w.old.getFirst(), w.old.getFirst().left().iterator().next());
			}
			return 0;
		});
	}

	/** All of it goes, and the land looks like before. */
	private void gone(ClientGameTestContext context, TestServerContext server, Map<BlockPos, BlockState> before) {
		Gate gate = on(server, p -> wall(p).ring.gates.getFirst());
		see(context, server, gate, 24, 14, 14, "wall_before_down");
		ask(context, new WallAsk(WallAsk.Wish.DOWN));
		context.runOnClient(mc -> ClientCompat.screen(mc).onClose());
		down(server);
		context.waitTicks(60);
		shot(context, "wall_gone", true);
		on(server, p -> {
			Map<String, Integer> now = new HashMap<>();
			before.forEach((pos, was) -> {
				BlockState is = p.level().getBlockState(pos);
				if (is.getBlock() != was.getBlock()) {
					now.merge(was.getBlock().getDescriptionId() + " to " + is.getBlock().getDescriptionId(), 1, Integer::sum);
				}
			});
			now.entrySet().stream().sorted((a, c) -> c.getValue() - a.getValue()).limit(24).forEach(e -> log("Changed: " + e));
			return 0;
		});
	}

	// --- Helpers ---

	private static void shot(ClientGameTestContext context, String name, boolean clean) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		if (clean) {
			context.getInput().pressKey(InputConstants.KEY_F1);
			context.waitTicks(3);
		}
		context.takeScreenshot(name);
		if (clean) {
			context.getInput().pressKey(InputConstants.KEY_F1);
			context.waitTicks(2);
		}
	}

	private static <T> T on(TestServerContext server, Function<ServerPlayer, T> f) {
		return server.computeOnServer(s -> f.apply(s.getPlayerList().getPlayers().getFirst()));
	}

	private static void log(String s) {
		System.out.println("[WallTest] " + s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
