package net.livingseasons.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.livingseasons.client.dragon.DragonRenderState;
import net.livingseasons.client.dragon.Sculpture;
import net.livingseasons.skills.Leveling;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.test.DragonTest;
import net.livingseasons.test.SmokeTest;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static net.livingseasons.test.DragonTest.on;

/**
 * No part of a dragon goes into the ground, and its head stays calm while it walks. It draws every tick once more by
 * itself, and asks the world whether the corners of the boxes are inside of a block. LS_WHO picks from dragon, baby and
 * elder, LS_SCENES from walk, hills, ride, down, rest, teeth and poses. LS_SHOTS=1 takes pictures too.
 */
public class DragonGroundTest implements FabricClientGameTest {
	private static final int Y = 191;
	private static final String WHO = System.getenv().getOrDefault("LS_WHO", "dragon|baby|elder");
	private static final String SCENES = System.getenv().getOrDefault("LS_SCENES", "walk|hills|ride|down|rest");
	private static final boolean SHOTS = System.getenv("LS_SHOTS") != null;

	/** What was seen since the last start: how deep each part was, in blocks, and the way of the head. */
	private static final Map<String, Float> deepest = new TreeMap<>();
	private static final List<Float> nose = new ArrayList<>();
	/** How far beside the middle of its body the head is, in blocks. */
	private static final List<Float> aside = new ArrayList<>();
	private static volatile boolean watching;
	private static volatile Vec3 skull = Vec3.ZERO;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (SmokeTest.skip(this)) {
			return;
		}
		List<String> wrong = new ArrayList<>();
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestServerContext server = sp.getServer();
			for (String c : new String[]{"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamerule mob_griefing false",
				"time set 4000", "weather clear", "season set summer", "forceload add -64 -64 64 64", "gamemode creative @p"}) {
				server.runCommand(c);
			}
			context.getInput().resizeWindow(SHOTS ? 1066 : 320, SHOTS ? 600 : 180);
			context.waitTicks(40);
			on(server, p -> {
				SkillData data = SkillData.EMPTY;
				for (Skill s : Skill.values()) {
					data = data.withPassed(s, 4).withXp(s, Leveling.totalXpFor(80));
				}
				Skills.set(p, data);
				return 0;
			});
			server.runCommand("tp @p 0.5 " + (Y + 20) + " 0.5 0 0");
			ClientTickEvents.END_CLIENT_TICK.register(DragonGroundTest::watch);
			ClientTickEvents.END_CLIENT_TICK.register(DragonTest::shoot);
			for (boolean hills : new boolean[]{false, true}) {
				ground(context, server, hills);
				for (String who : WHO.split("\\|")) {
					String name = who + (hills ? "_hills" : "_flat");
					if (!hills && SCENES.contains("teeth")) {
						teeth(context, server, who);
					}
					if (!hills && SCENES.contains("poses")) {
						poses(context, server, who);
					}
					if (SCENES.contains(hills ? "hills" : "walk")) {
						walk(context, server, who, name + "_walk", wrong);
					}
					if (!who.equals("baby") && SCENES.contains("ride")) {
						ride(context, server, who, name + "_ride", 0, wrong);
					}
					if (!who.equals("baby") && SCENES.contains("down")) {
						ride(context, server, who, name + "_down", 80, wrong);
					}
					if (SCENES.contains("rest")) {
						rest(context, server, who, name + "_rest", wrong);
					}
				}
			}
			DragonTest.look = null;
		}
		if (!wrong.isEmpty()) {
			throw new AssertionError(String.join("; ", wrong));
		}
	}

	private static int height(boolean hills, int x, int z) {
		return hills ? Math.round(1.6f * Mth.sin(z / 5f) + 1.2f * Mth.sin(x / 6f + 1)) : 0;
	}

	private static void ground(ClientGameTestContext context, TestServerContext server, boolean hills) {
		on(server, p -> {
			clean(p);
			for (BlockPos b : BlockPos.betweenClosed(-30, Y - 6, -40, 30, Y + 6, 60)) {
				int top = Y - 1 + height(hills, b.getX(), b.getZ());
				p.level().setBlock(b, (b.getY() < top ? Blocks.STONE : b.getY() == top ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
			}
			return 0;
		});
		context.waitTicks(10);
	}

	private static Dragon put(ServerPlayer p, String who, double z) {
		clean(p);
		boolean hills = p.level().getBlockState(new BlockPos(0, Y + height(true, 0, 8) - 1, 8)).is(Blocks.GRASS_BLOCK) && height(true, 0, 8) != 0;
		return DragonLifeTest.make(p, who.equals("elder"), who.equals("baby") ? 0.05f : 1.4f, 0.5, Y + height(hills, 0, Mth.floor(z)) + 1, z);
	}

	/** On its own feet, with an owner beside its way that it looks at. */
	private static void walk(ClientGameTestContext context, TestServerContext server, String who, String name, List<String> wrong) {
		on(server, p -> {
			p.setGameMode(GameType.SPECTATOR);
			p.teleportTo(20, Y + 8, 0);
			put(p, who, -25);
			return 0;
		});
		double far = who.equals("elder") ? 17 : who.equals("baby") ? 4 : 9;
		DragonTest.look = new double[]{60, far, 2.5 + far * 0.12, 0, far * 0.2};
		context.waitTicks(25);
		start();
		for (int i = 0; i < 26; i++) {
			int now = i;
			on(server, p -> {
				Dragon d = dragon(p);
				d.getNavigation().moveTo(0.5, Y, 40, 1.15);
				// Like a dragon that follows its owner, who runs around in front of it.
				d.getLookControl().setLookAt(d.getX() + (now / 6 % 2 == 0 ? 14 : -14), d.getY() + 1, d.getZ() + 25, 10, 40);
				return 0;
			});
			context.waitTicks(5);
			if (SHOTS && i % 6 == 5) {
				DragonTest.clear(context, name + "_" + i);
			}
		}
		stop(name, who, wrong);
	}

	private static void ride(ClientGameTestContext context, TestServerContext server, String who, String name, float down, List<String> wrong) {
		DragonTest.look = null;
		on(server, p -> {
			p.setGameMode(GameType.CREATIVE);
			p.teleportTo(0.5, Y + 6, -25);
			Dragon d = put(p, who, -25);
			p.forceSetRotation(0, false, down, false);
			if (!p.startRiding(d, true, true)) {
				throw new AssertionError("To sit on it");
			}
			return 0;
		});
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.waitTicks(30);
		context.runOnClient(mc -> mc.player.setXRot(down));
		context.waitTicks(20);
		start();
		context.waitTicks(20);
		if (SHOTS) {
			shots(context, name + "_stand");
		}
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(60);
		if (SHOTS) {
			shots(context, name + "_go");
		}
		context.waitTicks(40);
		context.getInput().releaseKey(o -> o.keyUp);
		stop(name, who, wrong);
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		on(server, p -> {
			p.stopRiding();
			return 0;
		});
	}

	/** From the side: asleep, and looking down as with a rider who looks at the ground. */
	private static void poses(ClientGameTestContext context, TestServerContext server, String who) {
		double far = who.equals("elder") ? 15 : who.equals("baby") ? 3.5 : 7;
		for (boolean asleep : new boolean[]{true, false}) {
			on(server, p -> {
				p.setGameMode(GameType.SPECTATOR);
				p.teleportTo(20, Y + 8, 0);
				Dragon d = put(p, who, 4);
				DragonTest.still(d, 0);
				d.snapTo(0.5, Y, 4.5, 0, asleep ? 0 : 60);
				d.setInSittingPose(asleep);
				d.resting = asleep ? 1600 : 0;
				return 0;
			});
			DragonTest.look = new double[]{asleep ? -55 : 75, far, 2.5 + far * 0.22, 0, far * (asleep ? 0.45 : 0.6)};
			context.waitTicks(100);
			DragonTest.clear(context, who + (asleep ? "_asleep" : "_lookdown"));
		}
		DragonTest.look = null;
	}

	/** Its teeth from near, with the mouth closed and open. */
	private static void teeth(ClientGameTestContext context, TestServerContext server, String who) {
		DragonTest.look = null;
		on(server, p -> {
			p.setGameMode(GameType.SPECTATOR);
			p.teleportTo(20, Y + 8, 0);
			DragonTest.still(put(p, who, 4), 0);
			return 0;
		});
		context.waitTicks(40);
		start();
		context.waitTicks(3);
		watching = false;
		double size = who.equals("elder") ? 3 : who.equals("baby") ? 0.5 : 1.1;
		int shot = 0;
		for (double[] from : new double[][]{{1.6, -0.3, 1}, {1.1, 0.1, 2.1}, {0.9, -0.7, 1.4}}) {
			Vec3 to = skull.add(0, -0.1 * size, 0.7 * size), eye = skull.add(from[0] * size, from[1] * size, from[2] * size);
			Vec3 way = to.subtract(eye);
			server.runCommand(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", eye.x, eye.y - 1.62, eye.z, Mth.atan2(-way.x, way.z) * Mth.RAD_TO_DEG, Mth.atan2(-way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG));
			context.waitTicks(8);
			DragonTest.clear(context, who + "_teeth" + shot + "_closed");
			context.runOnClient(mc -> mc.level.getEntitiesOfClass(Dragon.class, mc.player.getBoundingBox().inflate(100)).forEach(d -> d.begin(Gesture.YAWN)));
			context.waitTicks(Gesture.ticks(Gesture.YAWN) / 2);
			DragonTest.clear(context, who + "_teeth" + shot++ + "_open");
			context.waitTicks(Gesture.ticks(Gesture.YAWN) / 2 + 5);
		}
	}

	private static void shots(ClientGameTestContext context, String name) {
		for (CameraType type : new CameraType[]{CameraType.FIRST_PERSON, CameraType.THIRD_PERSON_BACK}) {
			context.runOnClient(mc -> mc.options.setCameraType(type));
			context.waitTicks(1);
			DragonTest.clear(context, name + (type.isFirstPerson() ? "_eyes" : "_back"));
		}
	}

	private static void rest(ClientGameTestContext context, TestServerContext server, String who, String name, List<String> wrong) {
		on(server, p -> {
			p.setGameMode(GameType.SPECTATOR);
			p.teleportTo(20, Y + 8, 0);
			Dragon d = put(p, who, 4);
			DragonTest.still(d, 0);
			d.setNoGravity(false);
			return 0;
		});
		double far = who.equals("elder") ? 17 : who.equals("baby") ? 4 : 9;
		DragonTest.look = new double[]{60, far, 2.5 + far * 0.2, 0, far * 0.2};
		for (int ticks : new int[]{0, 1, 200, 1600}) {
			on(server, p -> {
				// Down on the ground first: without a mind it doesn't fall.
				Dragon d = dragon(p);
				d.snapTo(0.5, Y + height(name.contains("hills"), 0, 4), 4.5, 0, 0);
				d.setInSittingPose(ticks > 0);
				d.resting = ticks;
				return 0;
			});
			context.waitTicks(60);
			start();
			context.waitTicks(10);
			stop(name + ticks, who, wrong);
			if (SHOTS) {
				DragonTest.clear(context, name + ticks);
			}
		}
	}

	// --- Watching ---

	private static void start() {
		deepest.clear();
		nose.clear();
		aside.clear();
		watching = true;
	}

	private static void stop(String name, String who, List<String> wrong) {
		watching = false;
		StringBuilder out = new StringBuilder(name).append(':');
		deepest.forEach((part, deep) -> out.append(String.format(Locale.ROOT, " %s %.2f", part, deep)));
		float most = 0, wide = 0;
		int swings = 0;
		float side = 0, turned = nose.isEmpty() ? 0 : nose.getFirst();
		for (int i = 1; i < nose.size(); i++) {
			most = Math.max(most, Math.abs(nose.get(i) - nose.get(i - 1)));
			for (int k = Math.max(0, i - 20); k < i; k++) {
				wide = Math.max(wide, Math.abs(nose.get(i) - nose.get(k)));
			}
			// A swing back of at least two degrees counts.
			float way = nose.get(i) - turned;
			if (side == 0 || way * side > 0) {
				if (Math.abs(way) > 0.5f || side != 0) {
					side = Math.signum(way);
					turned = nose.get(i);
				}
			} else if (Math.abs(way) > 2) {
				swings++;
				side = Math.signum(way);
				turned = nose.get(i);
			}
		}
		out.append(String.format(Locale.ROOT, " | nose: %.1f degrees a tick, %.0f in a second, %d swings in %d ticks", most, wide, swings, nose.size()));
		float quick = 0;
		for (int i = 1; i < aside.size(); i++) {
			quick = Math.max(quick, Math.abs(aside.get(i) - aside.get(i - 1)) * 20);
		}
		out.append(String.format(Locale.ROOT, ", from %.1f to %.1f blocks aside, %.1f a second", java.util.Collections.min(aside), java.util.Collections.max(aside), quick));
		System.out.println("[DragonGround] " + out);
		// Going round something it turns far, but it must not swing to and fro. Before 1.72.1 it did so 27 to 44 times.
		if (name.endsWith("_walk") && swings > 14) {
			wrong.add(name + ": the head swings " + swings + " times");
		}
		float size = who.equals("elder") ? 3 : who.equals("baby") ? 0.4f : 1.2f;
		for (String part : new String[]{"head", "neck", "body"}) {
			float deep = deepest.getOrDefault(part, 0f);
			if (deep > 0.18f * size) {
				wrong.add(name + ": the " + part + " is " + deep + " in the ground");
			}
		}
	}

	private static String part(String path) {
		return path.contains("beard") || path.contains("whisker") ? "hair" : path.contains("halo") ? "ring" : path.contains("head") ? "head" : path.contains("neck") ? "neck" : path.contains("tail") ? "tail"
			: path.contains("wing") ? "wing" : path.contains("arm") || path.contains("thigh") ? "leg" : "body";
	}

	private static void watch(Minecraft mc) {
		if (!watching || mc.level == null || mc.player == null) {
			return;
		}
		List<Dragon> all = mc.level.getEntitiesOfClass(Dragon.class, mc.player.getBoundingBox().inflate(120), Entity::isAlive);
		if (all.isEmpty()) {
			return;
		}
		Dragon d = all.getFirst();
		measure(mc, d);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void measure(Minecraft mc, Dragon d) {
		LivingEntityRenderer renderer = (LivingEntityRenderer) mc.getEntityRenderDispatcher().getRenderer(d);
		DragonRenderState state = (DragonRenderState) renderer.createRenderState();
		renderer.extractRenderState(d, state, 1);
		renderer.getModel().setupAnim(state);
		PoseStack stack = new PoseStack();
		stack.translate(0, 0, 0);
		stack.rotateDegrees(Axis.YP, 180 - state.bodyRot);
		stack.scale(d.size(), d.size(), d.size());
		stack.scale(-1, -1, 1);
		stack.translate(0, -1.501f, 0);
		renderer.getModel().root().visit(stack, (pose, path, index, cube) -> {
			if (cube instanceof Sculpture skin) {
				Vector3f[] head = skin.bone(pose, "head");
				look(mc, d, state, head[0], head[1]);
				skin.corners(pose, (bone, at) -> deepen(mc, d, bone, at));
				return;
			}
			if (path.endsWith("/head") && index == 0) {
				look(mc, d, state, pose.pose().getTranslation(new Vector3f()), pose.transformNormal(0, 0, -1, new Vector3f()));
			}
			for (var polygon : cube.polygons) {
				for (var corner : polygon.vertices()) {
					deepen(mc, d, path, pose.pose().transformPosition(corner.x() / 16, corner.y() / 16, corner.z() / 16, new Vector3f()));
				}
			}
		});
	}

	private static void deepen(Minecraft mc, Dragon d, String path, Vector3f at) {
		if (!path.contains("lid") && !path.contains("saddle") && !path.contains("sail")) {
			deepest.merge(part(path), depth(mc, d.getX() + at.x, d.getY() + at.y, d.getZ() + at.z), Math::max);
		}
	}

	/** Where the head is, and where it looks. */
	private static void look(Minecraft mc, Dragon d, DragonRenderState state, Vector3f head, Vector3f way) {
		float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG);
		float turn = state.bodyRot * Mth.DEG_TO_RAD;
		skull = d.position().add(head.x, head.y, head.z);
		if (d.isVehicle() && mc.options.getCameraType().isFirstPerson()) {
			// In the eyes of its rider it holds its neck in another way.
			return;
		}
		aside.add(head.x * Mth.cos(turn) + head.z * Mth.sin(turn));
		nose.add(nose.isEmpty() ? yaw : nose.getLast() + Mth.wrapDegrees(yaw - nose.getLast()));
	}

	/** How far a place is below the top of the blocks that it is in. */
	private static float depth(Minecraft mc, double x, double y, double z) {
		BlockPos.MutableBlockPos on = BlockPos.containing(x, y, z).mutable();
		double top = y;
		for (int i = 0; i < 8; i++) {
			BlockState state = mc.level.getBlockState(on);
			VoxelShape shape = state.getCollisionShape(mc.level, on);
			if (shape.isEmpty() || i == 0 && on.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) < y) {
				break;
			}
			top = on.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
			on.move(0, 1, 0);
		}
		return (float) (top - y);
	}

	private static Dragon dragon(ServerPlayer p) {
		return p.level().getEntitiesOfClass(Dragon.class, p.getBoundingBox().inflate(200), Entity::isAlive).getFirst();
	}

	private static void clean(ServerPlayer p) {
		p.stopRiding();
		p.level().getEntitiesOfClass(Entity.class, p.getBoundingBox().inflate(250), e -> e != p).forEach(Entity::discard);
	}
}
