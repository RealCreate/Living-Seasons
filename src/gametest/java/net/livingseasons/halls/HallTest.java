package net.livingseasons.halls;

import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.livingseasons.LivingSeasons;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.test.Bot;
import net.livingseasons.test.SmokeTest;
import net.livingseasons.test.TestCompat;
import net.livingseasons.worldgen.WorldSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The halls of the houses. LS_PART: plans, play, relics, photos or bars (only when named). LS_SCENES picks houses by a pattern. */
public class HallTest implements FabricClientGameTest {
	private static final String PART = System.getenv().getOrDefault("LS_PART", ".*");
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", ".*");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		context.runOnClient(client -> client.options.renderDistance().set(8));
		try (TestSingleplayerContext sp = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed(System.getenv().getOrDefault("LS_SEED", "4242"))).create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule send_command_feedback false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamemode spectator @a", "difficulty normal", "time set 4000", "weather clear", "season set spring 3"}) {
				server.runCommand(c);
			}
			if ("plans".matches(PART)) {
				server.runOnServer(s -> plans());
				System.out.println("[Hall] plans passed");
			}
			if ("maps".matches(PART)) {
				server.runOnServer(s -> maps(s));
			}
			if ("relics".matches(PART)) {
				relics(context, server);
			}
			if (PART.equals("bars")) {
				for (House house : House.values()) {
					if (house.id.matches(SCENES)) {
						bars(context, server, find(context, server, house));
					}
				}
			}
			if ("play".matches(PART) || "photos".matches(PART) && !PART.equals(".*")) {
				for (House house : House.values()) {
					if (house.id.matches(SCENES)) {
						Halls.Found hall = find(context, server, house);
						if (PART.equals("photos")) {
							photos(context, server, hall);
						} else {
							play(context, server, hall);
						}
					}
				}
			}
		} finally {
			context.runOnClient(client -> WorldSettings.pick(null));
		}
		System.out.println("[Hall] all passed");
	}

	/** How long the game stands still while a map is drawn, and how often there is a hall to show. */
	private static void maps(net.minecraft.server.MinecraftServer server) {
		for (String tag : new String[]{"halls", "closed_halls"}) {
			long worst = 0, sum = 0;
			int none = 0, n = 24;
			double far = 0;
			for (int i = 0; i < n; i++) {
				BlockPos from = new BlockPos((int) ((1500 + 450 * i) * Math.cos(i * 2.4)), 70, (int) ((1500 + 450 * i) * Math.sin(i * 2.4)));
				long start = System.nanoTime();
				BlockPos at = server.overworld().findNearestMapStructure(net.minecraft.tags.TagKey.create(Registries.STRUCTURE, LivingSeasons.id(tag)), from, 4, true);
				long took = (System.nanoTime() - start) / 1000000;
				worst = Math.max(worst, took);
				sum += took;
				if (at == null) {
					none++;
				} else {
					far += Math.hypot(at.getX() - from.getX(), at.getZ() - from.getZ());
				}
			}
			System.out.println("[Hall] maps to " + tag + ": " + none + " of " + n + " show nothing, " + Math.round(far / Math.max(1, n - none)) + " blocks away, " + sum / n + " ms each, " + worst + " ms at most");
		}
	}

	// --- Every plan can be played ---

	private static void plans() {
		int coffers = 0, guards = 0, all = 0;
		for (House house : House.values()) {
			long start = System.nanoTime();
			for (int size = 0; size <= HallPlan.LARGEST; size++) {
				for (long seed = 1; seed <= 12; seed++) {
					HallPlan plan = new HallPlan(house, size, seed * 7919 + size);
					String name = house.id + " " + size + "/" + seed;
					Set<BlockPos> been = walk(plan, true);
					for (HallPlan.Room room : plan.rooms) {
						boolean in = been.stream().anyMatch(p -> room.inside().isInside(p));
						note(in, name + ": nobody gets into the " + room.kind() + " " + room.index());
					}
					for (BlockPos c : plan.coffers.keySet()) {
						note(been.stream().anyMatch(p -> p.distSqr(c) <= 5), name + ": nobody gets to the coffer at " + c);
						note(plan.blocks.get(c).is(HallBlocks.COFFER), name + ": something stands where the coffer was");
					}
					plan.stones.forEach((room, stones) -> stones.forEach(p -> note(plan.blocks.get(p).is(HallBlocks.DIAL) && been.stream().anyMatch(b -> b.distSqr(p) <= 5), name + ": no dial at " + p)));
					// Closed bars keep everyone out, and the keeper is never behind any.
					Set<BlockPos> closed = walk(plan, false);
					note(house == House.CLOSED ? closed.stream().noneMatch(p -> p.getY() < -20) : closed.stream().anyMatch(p -> plan.keeper().inside().isInside(p)), name + ": the way to the keeper");
					for (Map.Entry<Integer, Integer> e : plan.opens.entrySet()) {
						HallPlan.Room room = plan.rooms.get(e.getValue());
						note(closed.stream().noneMatch(p -> room.inside().isInside(p)), name + ": the bars before the treasure do nothing");
					}
					note(plan.stones.keySet().equals(plan.answers.keySet()) && plan.stones.keySet().equals(plan.opens.keySet()), name + ": a riddle without an end");
					long murals = plan.blocks.entrySet().stream().filter(b -> b.getKey().getY() < -10 && b.getValue().is(HallBlocks.MURAL)).count();
					long dials = plan.rooms.stream().filter(r -> r.kind() == HallPlan.Kind.DIALS).count();
					note(murals == 4 * dials, name + ": " + murals + " murals for " + dials + " riddles with dials");
					coffers += plan.coffers.size();
					guards += (int) plan.rooms.stream().filter(r -> r.kind() == HallPlan.Kind.GUARDS).count();
					all++;
				}
			}
			System.out.println("[Hall] " + house.id + ": " + (System.nanoTime() - start) / 132000000 + " ms for one plan and its check");
		}
		for (Map.Entry<String, Integer> e : WRONG.entrySet()) {
			System.out.println("[Hall] wrong " + e.getValue() + " times, as in " + e.getKey());
		}
		check(WRONG.isEmpty(), "plans that can't be played");
		System.out.println("[Hall] " + all + " plans, " + coffers / (float) all + " coffers and " + guards / (float) all + " rooms of guards in one");
	}

	private static final Map<String, Integer> WRONG = new java.util.TreeMap<>();
	private static final Map<String, String> FIRST = new HashMap<>();

	/** Keeps what is wrong with a plan, once for each kind of mistake. */
	private static void note(boolean ok, String message) {
		if (!ok) {
			String kind = message.substring(message.indexOf(':')).replaceAll("[-0-9]+", "#");
			WRONG.merge(FIRST.computeIfAbsent(kind, k -> message), 1, Integer::sum);
		}
	}

	/** Everywhere that someone on foot gets to from outside. */
	private static Set<BlockPos> walk(HallPlan plan, boolean open) {
		Map<BlockPos, double[]> known = new HashMap<>();
		Set<BlockPos> been = new HashSet<>();
		ArrayDeque<BlockPos> next = new ArrayDeque<>();
		Set<BlockPos> barred = new HashSet<>();
		plan.bars.forEach(b -> barred.addAll(b.blocks()));
		for (int x = -16; x <= 16; x += 32) {
			for (int z = -16; z <= 16; z += 32) {
				next.add(new BlockPos(x, 1, z));
			}
		}
		been.addAll(next);
		while (!next.isEmpty()) {
			BlockPos p = next.poll();
			double h = stand(plan, known, barred, open, p);
			for (Direction d : Direction.Plane.HORIZONTAL) {
				for (int up = 1; up >= -3; up--) {
					BlockPos to = p.relative(d).above(up);
					if (Math.abs(to.getX()) > 200 || Math.abs(to.getZ()) > 200 || to.getY() > -10 && (Math.abs(to.getX()) > 17 || Math.abs(to.getZ()) > 17) || been.contains(to)) {
						continue;
					}
					double at = stand(plan, known, barred, open, to);
					if (Double.isNaN(at) || to.getY() + at - p.getY() - h > 1.2) {
						continue;
					}
					// Room for the head on the way.
					boolean free = true;
					for (int y = Math.min(p.getY(), to.getY()) + 1; y <= Math.max(p.getY(), to.getY()) + 1; y++) {
						free &= shape(plan, known, barred, open, (up > 0 ? p : to).atY(y))[1] <= 0;
					}
					if (free) {
						been.add(to);
						next.add(to);
					}
				}
			}
		}
		return been;
	}

	/** How high above the bottom of a block someone stands in it, or NaN. */
	private static double stand(HallPlan plan, Map<BlockPos, double[]> known, Set<BlockPos> barred, boolean open, BlockPos p) {
		double[] here = shape(plan, known, barred, open, p), head = shape(plan, known, barred, open, p.above()), below = shape(plan, known, barred, open, p.below());
		if (here[1] >= 1 || head[1] > 0) {
			return Double.NaN;
		}
		return here[1] > 0 ? here[1] : below[1] >= 1 ? below[1] - 1 : Double.NaN;
	}

	private static double[] shape(HallPlan plan, Map<BlockPos, double[]> known, Set<BlockPos> barred, boolean open, BlockPos p) {
		return known.computeIfAbsent(p, q -> {
			if (open && barred.contains(q)) {
				return new double[]{0, 0};
			}
			BlockState s = plan.blocks.get(q);
			if (s == null) {
				return new double[]{0, q.getY() <= 0 ? 1 : 0};
			}
			VoxelShape v = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
			return v.isEmpty() ? new double[]{0, 0} : new double[]{v.min(Direction.Axis.Y), v.max(Direction.Axis.Y)};
		});
	}

	// --- In the world ---

	private static Halls.Found find(ClientGameTestContext context, TestServerContext server, House house) {
		long start = System.nanoTime();
		BlockPos at = server.computeOnServer(s -> {
			Holder<Structure> structure = s.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, LivingSeasons.id("hall_" + house.id)));
			BlockPos any = null;
			for (int i = 0; i < (PART.equals("photos") ? 25 : 12); i++) {
				BlockPos from = i == 0 ? BlockPos.ZERO : new BlockPos((int) ((3000 + 150 * i) * Math.cos(i)), 0, (int) ((3000 + 150 * i) * Math.sin(i)));
				Pair<BlockPos, Holder<Structure>> found = s.overworld().getChunkSource().getGenerator().findNearestMapStructure(s.overworld(), HolderSet.direct(structure), from, 8, false);
				if (found != null) {
					String biome = s.overworld().getUncachedBiome(found.getFirst().getX() >> 2, 80, found.getFirst().getZ() >> 2).getRegisteredName();
					any = found.getFirst();
					if (!PART.equals("photos") || biome.matches(NICE[house.ordinal()])) {
						System.out.println("[Hall] in " + biome);
						break;
					}
				}
			}
			return any;
		});
		check(at != null, "no hall of " + house.id + " anywhere");
		System.out.println("[Hall] " + house.id + " at " + at.toShortString() + ", " + Math.round(Math.hypot(at.getX(), at.getZ())) + " from the start, found in " + (System.nanoTime() - start) / 1000000 + " ms");
		server.runCommand("tp @a " + at.getX() + " 200 " + at.getZ());
		TestCompat.waitFor(context, server, s -> s.overworld().getChunkSource().hasChunk(at.getX() >> 4, at.getZ() >> 4) && any(s, at) != null, 20 * 120);
		BoundingBox box = server.computeOnServer(s -> any(s, at).piece().getBoundingBox());
		// All of it, for as long as the test is here.
		server.runCommand("forceload remove all");
		for (int x = box.minX(); x <= box.maxX() + 15; x += 160) {
			for (int z = box.minZ(); z <= box.maxZ() + 15; z += 160) {
				server.runCommand("forceload add " + x + " " + z + " " + Math.min(x + 159, box.maxX()) + " " + Math.min(z + 159, box.maxZ()));
			}
		}
		TestCompat.waitFor(context, server, s -> {
			for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
				for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
					if (s.overworld().getChunkSource().getChunkNow(x, z) == null) {
						return false;
					}
				}
			}
			return true;
		}, 20 * 180);
		Halls.Found hall = server.computeOnServer(s -> any(s, at));
		int[] wrong = server.computeOnServer(s -> {
			int bad = 0, all = 0;
			for (Map.Entry<BlockPos, BlockState> e : hall.plan().blocks.entrySet()) {
				BlockPos p = hall.world(e.getKey());
				BlockState is = s.overworld().getBlockState(p);
				all++;
				if (!is.is(e.getValue().getBlock())) {
					if (bad++ < 12) {
						System.out.println("[Hall] " + e.getKey().toShortString() + " is " + is + " instead of " + e.getValue());
					}
				}
			}
			return new int[]{bad, all};
		});
		System.out.println("[Hall] " + house.id + " size " + hall.plan().size + ", " + hall.plan().rooms.size() + " rooms, " + wrong[0] + " of " + wrong[1] + " blocks are not as planned");
		check(wrong[0] < wrong[1] / 200, "too many wrong blocks");
		return hall;
	}

	private static Halls.Found any(MinecraftServer s, BlockPos at) {
		for (int y = 280; y > -40; y -= 4) {
			Halls.Found hall = Halls.at(s.overworld(), at.atY(y));
			if (hall != null) {
				return hall;
			}
		}
		return null;
	}

	private static Halls.Found again(MinecraftServer s, Halls.Found hall) {
		return Halls.at(s.overworld(), hall.world(hall.plan().keeper().middle()));
	}

	/** Two players go through a hall, and once more a year later. */
	private static void play(ClientGameTestContext context, TestServerContext server, Halls.Found hall) {
		HallPlan plan = hall.plan();
		House house = plan.house;
		server.runCommand("season set " + (house == House.CINDER ? "summer" : "winter") + " 3");
		context.waitTicks(45);
		Bot[] bots = new Bot[2];
		server.runOnServer(s -> {
			for (int i = 0; i < 2; i++) {
				bots[i] = Bot.join(s, "Guest" + i);
			}
		});
		server.runCommand("gamemode survival @a[gamemode=!spectator]");
		server.runCommand("effect give @a resistance infinite 3 true");
		if (house == House.CLOSED) {
			server.runOnServer(s -> {
				BlockPos lid = hall.world(plan.bars.stream().filter(b -> b.room() == -1).findFirst().orElseThrow().blocks().getFirst());
				ServerPlayer p = bots[0].player();
				p.teleportTo(lid.getX() + 0.5, lid.getY() + 1, lid.getZ() + 3.5);
				use(p, lid, new ItemStack(Items.STICK));
				check(!s.overworld().getBlockState(lid).isAir(), "a stick opens the closed gate");
				use(p, lid, new ItemStack(HallItems.FOURFOLD_SEAL));
				check(s.overworld().getBlockState(lid).isAir() && p.getMainHandItem().isEmpty() && Deeds.count(p, "hall_unsealed") == 1, "the seal does not open the gate");
			});
		}
		for (int year = 0; year < 2; year++) {
			boolean second = year == 1;
			for (HallPlan.Room room : plan.rooms) {
				if (room == plan.keeper()) {
					continue;
				}
				server.runOnServer(s -> {
					for (Bot bot : bots) {
						bot.player().setHealth(20);
						stand(bot.player(), hall, room);
					}
				});
				context.waitTicks(8);
				server.runOnServer(s -> {
					List<HallGuard> guards = s.overworld().getEntitiesOfClass(HallGuard.class, AABB.of(hall.inside(room)).inflate(2));
					if (List.of(HallPlan.Kind.GUARDS, HallPlan.Kind.PILLARS, HallPlan.Kind.TRAPS).contains(room.kind())) {
						check(!guards.isEmpty(), "no guards in " + room);
						guards.forEach(g -> check(g.getTarget() != null || g.house() != null, "a guard does nothing"));
					}
					// They fall to a player.
					guards.forEach(g -> g.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(bots[0].player()), 5000));
				});
				if (plan.stones.containsKey(room.index())) {
					riddle(context, server, hall, room, bots[0]);
				}
			}
			server.runOnServer(s -> {
				int stacks = 0;
				for (BlockPos c : plan.coffers.keySet()) {
					for (Bot bot : bots) {
						ServerPlayer p = bot.player();
						BlockPos w = hall.world(c);
						p.teleportTo(w.getX() + 0.5, w.getY() + 1.5, w.getZ() + 0.5);
						p.getInventory().clearContent();
						use(p, w, ItemStack.EMPTY);
						AbstractContainerMenu menu = p.containerMenu;
						check(menu != p.inventoryMenu, "a coffer does not open");
						int got = 0;
						for (int i = 0; i < 27; i++) {
							got += menu.getSlot(i).hasItem() ? 1 : 0;
							p.getInventory().add(menu.getSlot(i).getItem().copy());
							menu.getSlot(i).set(ItemStack.EMPTY);
						}
						check(got > 1, "an empty coffer for " + bot.name);
						stacks += got;
						p.closeContainer();
						use(p, w, ItemStack.EMPTY);
						for (int i = 0; i < 27; i++) {
							check(!p.containerMenu.getSlot(i).hasItem(), "a coffer gives twice");
						}
						p.closeContainer();
					}
				}
				check(Deeds.count(bots[0].player(), "hall_coffer/" + house.id) == plan.coffers.size() * (second ? 2 : 1), "coffers do not count");
				System.out.println("[Hall] " + house.id + ": " + plan.coffers.size() + " coffers, " + stacks / 2 / plan.coffers.size() + " stacks in each. The last: " + bots[0].player().getInventory().getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).map(ItemStack::toString).toList());
			});
			fight(context, server, hall, bots, second);
			if (!second) {
				server.runOnServer(s -> {
					var state = again(s, hall).state();
					check(state.won() && state.ever() && state.since() >= 0, "the win is not kept: " + state);
					// Four seasons later.
					Halls.write(s.overworld(), again(s, hall), new Halls.State(state.filling(), state.since() - 4, state.awake(), state.solved(), state.won(), state.ever()));
					stand(bots[0].player(), hall, plan.rooms.getFirst());
				});
				context.waitTicks(8);
				server.runOnServer(s -> {
					var state = again(s, hall).state();
					check(state.filling() == 1 && !state.won() && state.ever(), "it does not fill again: " + state);
					plan.bars.stream().filter(b -> b.room() >= 0).flatMap(b -> b.blocks().stream()).forEach(b -> check(!s.overworld().getBlockState(hall.world(b)).isAir(), "bars stay open"));
				});
			}
		}
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				bot.leave();
			}
		});
		server.runCommand("kill @e[type=item]");
		System.out.println("[Hall] " + house.id + " played");
	}

	private static void riddle(ClientGameTestContext context, TestServerContext server, Halls.Found hall, HallPlan.Room room, Bot bot) {
		List<BlockPos> stones = hall.plan().stones.get(room.index()).stream().map(hall::world).toList();
		int[] answer = hall.plan().answers.get(room.index());
		BlockPos bar = hall.world(hall.plan().bars.stream().filter(b -> b.room() == hall.plan().opens.get(room.index())).findFirst().orElseThrow().blocks().getFirst());
		server.runOnServer(s -> check(!s.overworld().getBlockState(bar).isAir(), "open before the riddle is solved"));
		if (room.kind() == HallPlan.Kind.DIALS) {
			server.runOnServer(s -> {
				for (int i = 0; i < 4; i++) {
					for (int n = 0; n < 4 && s.overworld().getBlockState(stones.get(i)).getValue(HallBlocks.SIGN) != answer[i]; n++) {
						use(bot.player(), stones.get(i), ItemStack.EMPTY);
					}
				}
			});
		} else {
			server.runOnServer(s -> use(bot.player(), stones.get(0), ItemStack.EMPTY));
			context.waitTicks(10 + 14 * answer.length + 6);
			server.runOnServer(s -> {
				check(s.overworld().getBlockState(stones.get(0)).getValue(HallBlocks.LIT), "the stones do not listen");
				use(bot.player(), stones.get((answer[0] + 1) % 4), ItemStack.EMPTY);
				check(!s.overworld().getBlockState(stones.get(0)).getValue(HallBlocks.LIT), "a wrong stone does nothing");
				use(bot.player(), stones.get(0), ItemStack.EMPTY);
			});
			context.waitTicks(10 + 14 * answer.length + 6);
			server.runOnServer(s -> {
				for (int a : answer) {
					use(bot.player(), stones.get(a), ItemStack.EMPTY);
				}
			});
		}
		context.waitTicks(2);
		server.runOnServer(s -> check(s.overworld().getBlockState(bar).isAir(), "the riddle " + room.kind() + " opens nothing"));
	}

	private static void fight(ClientGameTestContext context, TestServerContext server, Halls.Found hall, Bot[] bots, boolean second) {
		House house = hall.plan().house;
		HallPlan.Room room = hall.plan().keeper();
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				bot.player().getInventory().clearContent();
				bot.player().setHealth(20);
				stand(bot.player(), hall, room);
			}
		});
		context.waitTicks(Keeper.RISING + 15);
		server.runOnServer(s -> check(Halls.keepers(s.overworld(), hall).size() == 1, Halls.keepers(s.overworld(), hall).size() + " keepers"));
		// First they only run around it, and see that it hits them.
		int ticks = 0;
		float[] lost = new float[2];
		Set<Integer> acts = new HashSet<>();
		Vec3 m = Vec3.atBottomCenterOf(hall.world(room.middle()));
		while (ticks < 20 * 240) {
			boolean far = ticks < 400;
			int now = ticks;
			boolean over = server.computeOnServer(s -> {
				List<Keeper> all = Halls.keepers(s.overworld(), hall);
				if (all.isEmpty()) {
					return true;
				}
				Keeper k = all.getFirst();
				acts.add(k.act());
				check(hall.inside(room).isInside(k.blockPosition()), "the keeper is outside of its room");
				for (int i = 0; i < 2; i++) {
					ServerPlayer p = bots[i].player();
					lost[i] += p.getMaxHealth() - p.getHealth();
					p.setHealth(p.getMaxHealth());
					if (far) {
						double a = now * 0.004 + i * 3;
						p.teleportTo(m.x + Math.cos(a) * 8, m.y, m.z + Math.sin(a) * 8);
					} else {
						p.teleportTo(k.getX() + (i == 0 ? 2 : -2), m.y, k.getZ() + 1);
						k.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 40);
					}
				}
				return false;
			});
			if (over) {
				break;
			}
			context.waitTicks(12);
			ticks += 12;
		}
		System.out.printf(Locale.ROOT, "[Hall] the keeper of %s fell after %d seconds, took %.0f and %.0f, did %s%n", house.id, ticks / 20 - 20, lost[0], lost[1], acts);
		check(ticks < 20 * 240, "the keeper of " + house.id + " does not fall");
		check(lost[0] + lost[1] > 0, "the keeper of " + house.id + " hits nobody");
		context.waitTicks(Keeper.DYING + 10);
		server.runOnServer(s -> {
			for (Bot bot : bots) {
				ServerPlayer p = bot.player();
				var bag = p.getInventory();
				check(bag.countItem(HallItems.relic(house)) == (second ? 0 : 1), bag.countItem(HallItems.relic(house)) + " relics of " + house.id);
				if (house != House.CLOSED) {
					check(bag.countItem(HallItems.SEALS.get(house)) == 1 && bag.countItem(BossItems.material(house.beast)) >= 3, "no seal of " + house.id);
				}
				check(Deeds.count(p, "keeper/" + house.id) == (second ? 2 : 1) && Deeds.count(p, "together/keeper") > 0, "deeds");
				if (bot == bots[0]) {
					System.out.println("[Hall] " + bag.getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).map(ItemStack::toString).toList());
				}
			}
			check(s.overworld().getEntitiesOfClass(HallGuard.class, AABB.of(hall.inside(room))).isEmpty(), "guards stay when the keeper has fallen");
		});
	}

	/** The bar of a keeper shows the guards that it calls. The player of this game fights itself, because bots see no bars. */
	private static void bars(ClientGameTestContext context, TestServerContext server, Halls.Found hall) {
		House house = hall.plan().house;
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance infinite 4 true");
		server.runCommand("effect give @a night_vision infinite 0 true");
		server.runOnServer(s -> stand(s.getPlayerList().getPlayers().getFirst(), hall, hall.plan().keeper()));
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> mc.options.guiScale().set(3));
		context.waitTicks(Keeper.RISING + 15);
		int helper = net.livingseasons.bars.Helper.guard(house).ordinal(), called = 0;
		for (int i = 0; i < 200 && called == 0; i++) {
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.setHealth(p.getMaxHealth());
				Keeper k = Halls.keepers(s.overworld(), hall).getFirst();
				k.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 40);
			});
			context.waitTicks(12);
			called = guards(context, helper, false);
		}
		check(called >= 2, "the guards of " + house.id + " have no marks");
		server.runOnServer(s -> {
			s.overworld().getEntitiesOfClass(HallGuard.class, AABB.of(hall.inside(hall.plan().keeper())).inflate(2)).getFirst().discard();
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Halls.keepers(s.overworld(), hall).getFirst().position().add(0, 3, 0));
		});
		context.waitTicks(15);
		check(guards(context, helper, false) == called && guards(context, helper, true) == called - 1, "a fallen guard of " + house.id);
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot(TestScreenshotOptions.of("bars_keeper_" + house.id).withSize(1920, 1080));
		server.runCommand("gamemode spectator @a");
		System.out.println("[Hall] the bar of " + house.id + " shows " + called + " guards");
	}

	private static int guards(ClientGameTestContext context, int helper, boolean alive) {
		return context.computeOnClient(mc -> ((net.livingseasons.client.mixin.BossOverlayAccessor) mc.gui.hud.getBossOverlay()).livingseasons$events().keySet().stream()
			.map(net.livingseasons.client.bars.BossBars::helpers).filter(java.util.Objects::nonNull).flatMap(p -> p.groups().stream()).filter(g -> g.helper() == helper)
			.mapToInt(g -> alive ? g.alive() : g.total()).sum());
	}

	// --- What the keepers leave ---

	private static void relics(ClientGameTestContext context, TestServerContext server) {
		Bot[] bot = new Bot[1];
		BlockPos at = new BlockPos(0, 200, 0);
		server.runCommand("tp @a 0 210 20");
		server.runCommand("forceload add -48 -48 48 48");
		context.waitTicks(60);
		server.runOnServer(s -> bot[0] = Bot.join(s, "Finder"));
		server.runCommand("gamemode survival Finder");
		server.runCommand("fill -12 199 -12 12 199 12 stone");
		server.runCommand("fill -4 200 12 4 209 12 stone");
		server.runCommand("setblock 5 200 5 chest");
		server.runCommand("setblock 0 200 3 raw_iron_block");
		server.runCommand("setblock 2 200 3 iron_ore");
		server.runOnServer(s -> {
			ServerPlayer p = bot[0].player();
			// Up a wall of ten blocks.
			p.snapTo(0.5, 200, 0.5, 0, -32);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HallItems.HOOK));
			p.gameMode.useItem(p, s.overworld(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
			check(p.getCooldowns().isOnCooldown(p.getMainHandItem()) && Deeds.count(p, "relic/hook") == 1, "the hook holds nothing");
		});
		context.waitTicks(4);
		server.runOnServer(s -> {
			ServerPlayer p = bot[0].player();
			System.out.println("[Hall] pulled with " + p.getDeltaMovement() + " at " + p.position());
			check(p.getDeltaMovement().y > 0.1 || p.getY() > 201, "the hook does not pull");
			p.teleportTo(0.5, 200, 0.5);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HallItems.HAMMER));
			p.gameMode.destroyBlock(new BlockPos(2, 200, 3));
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer p = bot[0].player();
			check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(at).inflate(8), i -> i.getItem().is(Items.IRON_INGOT)).size() + p.getInventory().countItem(Items.IRON_INGOT) > 0, "the hammer does not smelt");
			var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			zombie.snapTo(6, 200, 0);
			level.addFreshEntity(zombie);
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HallItems.LANTERN));
			p.gameMode.useItem(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND);
			check(zombie.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "the lantern shows no monster");
			check(level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new AABB(at).inflate(12)).size() == 1, "the lantern shows no chest");
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HallItems.HORN));
			p.gameMode.useItem(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND);
			check(zombie.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS), "the horn freezes nothing");
		});
		context.waitTicks(210);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer p = bot[0].player();
			check(level.getEntitiesOfClass(net.minecraft.world.entity.Display.BlockDisplay.class, new AABB(at).inflate(12)).isEmpty(), "the light of the lantern stays");
			p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HallItems.KEY));
			WayDoor.open(p, s.getLevel(net.minecraft.world.level.Level.NETHER), new Vec3(8, 150, 8), 0, "Somewhere");
		});
		context.waitTicks(WayDoor.OPENS + 3);
		server.runOnServer(s -> {
			WayDoor door = s.overworld().getEntitiesOfClass(WayDoor.class, new AABB(at).inflate(12)).getFirst();
			bot[0].player().teleportTo(door.getX(), door.getY(), door.getZ());
		});
		context.waitTicks(8);
		server.runOnServer(s -> {
			check(bot[0].player().level().dimension() == net.minecraft.world.level.Level.NETHER, "the door leads nowhere");
			bot[0].leave();
			// A map to the closest hall.
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			for (var item : List.of(HallItems.CHART, HallItems.FOURFOLD_SEAL)) {
				p.getInventory().clearContent();
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
				long start = System.nanoTime();
				p.gameMode.useItem(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND);
				System.out.println("[Hall] " + item + " looked for " + (System.nanoTime() - start) / 1000000 + " ms at " + p.position() + ", " + p.getInventory().getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).toList());
				check(p.getInventory().countItem(Items.FILLED_MAP) == 1 && p.getInventory().countItem(item) == (item == HallItems.CHART ? 0 : 1), "no map from " + item);
			}
			p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
		});
		System.out.println("[Hall] relics passed");
	}

	// --- Pictures ---

	private static void photos(ClientGameTestContext context, TestServerContext server, Halls.Found hall) {
		HallPlan plan = hall.plan();
		House house = plan.house;
		context.runOnClient(client -> hide(client));
		server.runCommand("season set " + new String[]{"spring", "summer", "fall", "winter", "fall"}[house.ordinal()] + " 5");
		server.runCommand("time set " + new int[]{2500, 11800, 12700, 5500, 13000}[house.ordinal()]);
		server.runCommand("effect give @a night_vision infinite 0 true");
		Vec3 top = Vec3.atBottomCenterOf(hall.world(new BlockPos(0, 1, 0)));
		for (int i = 0; i < 2; i++) {
int from = i;
			look(server, server.computeOnServer(s -> outside(s, top, from)), top.add(0, 5, 0));
			context.waitTicks(i == 0 ? 160 : 60);
			shot(context, "hall_" + house.id + "_gate" + i);
		}
		server.runCommand("effect clear @a night_vision");
		Set<HallPlan.Kind> seen = new HashSet<>();
		Bot[] bot = new Bot[1];
		server.runOnServer(s -> bot[0] = Bot.join(s, "Guest"));
		server.runCommand("gamemode survival Guest");
		server.runCommand("effect give Guest resistance infinite 4 true");
		for (HallPlan.Room room : plan.rooms) {
			if (!seen.add(room.kind()) || room == plan.keeper()) {
				continue;
			}
			Vec3 m = Vec3.atBottomCenterOf(hall.world(room.middle()));
			if (room.kind() == HallPlan.Kind.GUARDS) {
				server.runOnServer(s -> stand(bot[0].player(), hall, room));
				context.waitTicks(10);
			}
			look(server, server.computeOnServer(s -> best(s, hall, room)), m.add(0, 1, 0));
			context.waitTicks(50);
			shot(context, "hall_" + house.id + "_" + room.kind().name().toLowerCase(Locale.ROOT));
		}
		server.runCommand("kill @e[type=livingseasons:hall_guard]");
		HallPlan.Room room = plan.keeper();
		Vec3 m = Vec3.atBottomCenterOf(hall.world(room.middle()));
		server.runOnServer(s -> stand(bot[0].player(), hall, room));
		look(server, m.add(12, 7, 12), m.add(-2, 2, -2));
		context.waitTicks(Keeper.RISING + 5);
		shot(context, "hall_" + house.id + "_keeper0");
		int[][] acts = {{Keeper.SMASH, 17}, {Keeper.OWN, house == House.THORN ? 27 : house == House.CINDER ? 14 : house == House.FROST ? 38 : 66}, {Keeper.STUN, 20}};
		for (int i = 0; i < acts.length; i++) {
			int[] act = acts[i];
			server.runOnServer(s -> {
				Keeper k = Halls.keepers(s.overworld(), hall).getFirst();
				k.snapTo(m.x, m.y, m.z, -90, 0);
				bot[0].player().setHealth(20);
				bot[0].player().teleportTo(m.x + 6, m.y, m.z);
				k.begin(act[0]);
			});
			context.waitTicks(act[1] - 4);
			Vec3 k = server.computeOnServer(s -> Halls.keepers(s.overworld(), hall).getFirst().position());
			look(server, k.add(6.5, 2.4, 4.5), k.add(0.6, 2, 0));
			context.waitTicks(4);
			shot(context, "hall_" + house.id + "_keeper" + (i + 1));
		}
		server.runOnServer(s -> bot[0].leave());
		context.waitTicks(5);
		server.runCommand("kill @e[type=!player]");
	}

	/** Where each looks its best. */
	private static final String[] NICE = {".*:(forest|flower_forest|birch_forest|cherry_grove|.*maple.*)", ".*(badlands|desert|savanna)", ".*(swamp|dark_forest|pale_garden)", ".*(ice_spikes|snowy_plains|snowy_slopes|grove)", ".*(plains|meadow|savanna)"};

	/** The place in a room from which one sees the most of it. */
	private static Vec3 best(MinecraftServer s, Halls.Found hall, HallPlan.Room room) {
		ServerLevel level = s.overworld();
		Vec3 m = Vec3.atBottomCenterOf(hall.world(room.middle())), best = m;
		int most = -1;
		double d = room.half() - 0.7;
		for (double y = 2.6; y < Math.min(room.high() - 1, 6); y += 1) {
			for (int a = 0; a < 16; a++) {
				double x = Math.clamp(Math.cos(a * Math.PI / 8) * d * 1.4, -d, d), z = Math.clamp(Math.sin(a * Math.PI / 8) * d * 1.4, -d, d);
				Vec3 at = m.add(x, y, z);
				if (!level.getBlockState(BlockPos.containing(at)).isAir()) {
					continue;
				}
				int free = 0;
				for (double tx = -d; tx <= d; tx += 1.5) {
					for (double tz = -d; tz <= d; tz += 1.5) {
						free += level.clip(new net.minecraft.world.level.ClipContext(at, m.add(tx, 0.6, tz), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, s.getPlayerList().getPlayers().getFirst())).getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 1 : 0;
					}
				}
				if (free > most) {
					most = free;
					best = at;
				}
			}
		}
		return best;
	}

	/** From where one sees the entrance best, once from high up and once from the ground. */
	private static Vec3 outside(MinecraftServer s, Vec3 top, int low) {
		Vec3 best = top.add(20, 14, 20);
		int most = -1;
		for (int r = low == 0 ? 20 : 15; r < (low == 0 ? 30 : 24); r += 3) {
			for (int y = low == 0 ? 11 : 3; y < (low == 0 ? 20 : 7); y += 3) {
				for (int a = 0; a < 24; a++) {
					Vec3 at = top.add(r * Math.cos(a * Math.PI / 12 + 0.1), y, r * Math.sin(a * Math.PI / 12 + 0.1));
					if (!s.overworld().getBlockState(BlockPos.containing(at)).isAir()) {
						continue;
					}
					int free = 0;
					for (int ty = 1; ty < 16; ty += 2) {
						for (int t = -7; t <= 7; t += 2) {
							Vec3 to = top.add(-Math.sin(a * Math.PI / 12) * t, ty, Math.cos(a * Math.PI / 12) * t);
							var hit = s.overworld().clip(new net.minecraft.world.level.ClipContext(at, to, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, s.getPlayerList().getPlayers().getFirst()));
							Vec3 end = hit.getLocation();
							free += Math.hypot(end.x - top.x, end.z - top.z) < 10.5 || hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 1 : 0;
						}
					}
					if (free > most) {
						most = free;
						best = at;
					}
				}
			}
		}
		return best;
	}

	private static boolean hidden;

	private static void hide(net.minecraft.client.Minecraft client) {
		if (!hidden) {
			client.gui.hud.toggle();
			hidden = true;
		}
	}

	private static void stand(ServerPlayer p, Halls.Found hall, HallPlan.Room room) {
		// Somewhere free, a few steps into the room.
		ServerLevel level = p.level().getServer().overworld();
		BlockPos m = hall.world(room.middle());
		int most = room.half() - (room.kind() == HallPlan.Kind.KEEPER ? 5 : 2);
		for (int r = Math.min(3, most); r <= most; r++) {
			for (Direction d : Direction.Plane.HORIZONTAL) {
				for (int s = -r; s <= r; s++) {
					BlockPos at = m.relative(d, r).relative(d.getClockWise(), s);
					if (level.noCollision(p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(at))) && !level.getBlockState(at.below()).isAir()) {
						p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
						return;
					}
				}
			}
		}
		throw new AssertionError("no room in " + room);
	}

	private static void use(ServerPlayer p, BlockPos pos, ItemStack stack) {
		p.setItemInHand(InteractionHand.MAIN_HAND, stack);
		p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	private static void look(TestServerContext server, Vec3 from, Vec3 at) {
		Vec3 d = at.subtract(from);
		server.runCommand(String.format(Locale.ROOT, "execute as @a[gamemode=spectator] run tp @s %.2f %.2f %.2f %.2f %.2f", from.x, from.y - 1.62, from.z, Math.toDegrees(Math.atan2(-d.x, d.z)), Math.toDegrees(-Math.atan2(d.y, Math.hypot(d.x, d.z)))));
	}

	private static void shot(ClientGameTestContext context, String name) {
		TestCompat.clearToasts(context);
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(true));
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1600, 900));
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}
}
