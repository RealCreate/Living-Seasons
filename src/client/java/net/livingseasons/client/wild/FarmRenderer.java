package net.livingseasons.client.wild;

import com.mojang.blaze3d.vertex.PoseStack;
import net.livingseasons.LivingSeasons;
import net.livingseasons.wild.Gait;
import net.livingseasons.wild.Motion;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Draws Minecraft's cows, mooshrooms and chickens in our looks. What they do in between is made up here, for the eyes only. */
final class FarmRenderer extends MobRenderer<AgeableMob, WildState, Rig> {
	static final Gait COW = new Gait(1, 1.06f, 5.5f, 0.46f), CHICKEN = new Gait(0.9f, 0.46f, 5.2f, 0.24f);
	private static final int PAUSE = 90;

	private final Map<String, Rig> rigs = new HashMap<>();
	private final Map<String, Identifier[]> skins = new HashMap<>();

	FarmRenderer(EntityRendererProvider.Context context, float shadow, Moves.Pose pose, Map<String, String[]> looks) {
		super(context, new Rig(shadow < 0.5f ? "chicken" : "cow", pose), shadow);
		looks.forEach((shape, names) -> {
			if (shape.startsWith("chicken") == shadow < 0.5f) {
				rigs.put(shape, new Rig(shape, pose));
				skins.put(shape, Arrays.stream(names).map(n -> LivingSeasons.id("textures/entity/wild/" + shape + n + ".png")).toArray(Identifier[]::new));
			}
		});
	}

	@Override
	public WildState createRenderState() {
		return new FarmState();
	}

	@Override
	public Identifier getTextureLocation(WildState state) {
		Identifier[] own = skins.get(((FarmState) state).look);
		return own[Math.min(state.skin, own.length - 1)];
	}

	@Override
	public void extractRenderState(AgeableMob a, WildState state, float partial) {
		super.extractRenderState(a, state, partial);
		FarmState s = (FarmState) state;
		String look = FarmLooks.shape(a);
		s.chicken = a instanceof Chicken;
		s.look = look != null ? look : s.chicken ? "chicken" : "cow";
		s.skin = FarmLooks.skin(a, s.look);
		Motion m = FarmLooks.motion(a);
		if (m.tick != a.tickCount) { // only those that somebody sees move at all
			if (Math.abs(a.tickCount - m.tick) > 20) {
				m.still = 0;
			}
			m.tick = a.tickCount;
			boolean falls = s.chicken && !a.onGround() && !a.isInWater() && !a.isPassenger() && !a.isVehicle() && a.getY() < a.yo;
			m.tick(a, s.chicken ? CHICKEN : COW, a.isBaby() ? 0.62f : 1, falls ? 0.33f : 0, act(a, m, s.chicken), s.chicken ? 0.14f : 0.07f);
			m.still = m.speed() > 0.05f || falls ? 0 : m.still + 1;
		}
		s.size = 0.97f + Math.floorMod(a.getUUID().hashCode() >>> 11, 7) * 0.01f;
		s.time = (a.tickCount + partial) / 20.0 + a.getId() % 97 * 7.31;
		s.step = Mth.lerp(partial, m.stepO, m.step);
		s.stride = Mth.lerp(partial, m.strideO, m.stride);
		s.going = Mth.lerp(partial, m.goingO, m.going);
		s.running = Mth.lerp(partial, m.runningO, m.running);
		s.air = Mth.lerp(partial, m.airO, m.air);
		s.flap = Mth.lerp(partial, m.flapO, m.flap);
		for (int i = 1; i < s.acts.length; i++) {
			s.acts[i] = m.act(i, partial);
			s.since[i] = (m.since[i] + partial) / 20;
		}
		if (s.deathTime > 0) {
			s.going = s.air = 0;
		}
	}

	/** What it does when it has nothing to do. All players see the same, as it comes from the id of the animal and the time. */
	private static int act(AgeableMob a, Motion m, boolean chicken) {
		if (FarmLooks.calling(a) > a.tickCount) {
			return FarmMoves.CALL;
		}
		if (m.still < 12 || a.isPassenger() || a.isInWater() || a.isDeadOrDying() || Math.abs(a.getY() - a.yo) > 0.01) { // a landing is not always told to the players, so not onGround
			return 0;
		}
		if (chicken && m.still > 60 && !a.isVehicle() && a.level().isDarkOutside()) {
			return FarmMoves.SIT;
		}
		if (Math.abs(Mth.wrapDegrees(a.yHeadRot - a.yBodyRot)) > 25) { // it looks at somebody
			return 0;
		}
		long time = a.level().getGameTime() + Math.floorMod(a.getUUID().hashCode(), PAUSE);
		double chance = Moves.noise(time / PAUSE % 9973, a.getUUID().hashCode() & 1023) * 0.5 + 0.5;
		if (chicken) {
			return chance < 0.3 ? FarmMoves.EAT : chance < 0.48 ? FarmMoves.SCRATCH : chance < 0.6 ? FarmMoves.PREEN : 0;
		}
		return chance < 0.55 && hasGrass(a) ? FarmMoves.EAT : 0;
	}

	private static boolean hasGrass(AgeableMob a) {
		double turn = a.yBodyRot * Mth.DEG_TO_RAD, far = a.getBbWidth() * 1.1;
		BlockPos at = BlockPos.containing(a.getX() - Math.sin(turn) * far, a.getY() + 0.2, a.getZ() + Math.cos(turn) * far);
		BlockState under = a.level().getBlockState(at.below());
		return a.level().getBlockState(at).getCollisionShape(a.level(), at).isEmpty() && (under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.MYCELIUM));
	}

	@Override
	public void submit(WildState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		model = rigs.get(((FarmState) state).look);
		super.submit(state, pose, collector, camera);
	}

	@Override
	protected void scale(WildState state, PoseStack pose) {
		float k = model.scale * state.size;
		pose.scale(k, k, k);
	}

	@Override
	protected AABB getBoundingBoxForCulling(AgeableMob animal, float partial) {
		return super.getBoundingBoxForCulling(animal, partial).inflate(0.6);
	}
}
