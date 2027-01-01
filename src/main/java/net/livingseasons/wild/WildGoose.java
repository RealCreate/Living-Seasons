package net.livingseasons.wild;

import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Wild geese graze and swim near water in the warm half of the year. In fall whole flocks cross the sky to the south in a V, and in
 * spring they come back. Those in the sky only pass through and are never saved.
 */
public class WildGoose extends WildBird {
	public static final int GRAZE = 1, HONK = 2;
	private static final Gait GAIT = new Gait(0.75f, 0.62f, 2.6f, 0.32f);
	private static final double PACE = 0.42;

	/** Its place in a V that crosses the sky: how far behind and beside the first one. Null for one that lives here. */
	private @Nullable Vec3 place;
	private Vec3 heading = Vec3.ZERO;
	private double height;

	public static final List<String> COATS = List.of("greylag", "canada", "barnacle", "snow");

	public WildGoose(EntityType<? extends WildGoose> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.2);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{15, 30, 25, 30} : new int[]{42, 32, 16, 10};
	}

	@Override
	protected Component getTypeName() {
		return true ? Component.translatable("entity.livingseasons.wild_goose." + coatName()) : super.getTypeName();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(3, new BreedGoal(this, 0.8));
		goalSelector.addGoal(4, new TemptGoal(this, 0.9, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1));
		goalSelector.addGoal(6, new RandomStrollGoal(this, 0.68, 80) {
			@Override
			public boolean canUse() {
				return !isFlying() && act() == 0 && super.canUse();
			}
		});
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	/** Makes it one of a flock that crosses the sky. */
	void migrate(Vec3 heading, Vec3 place, double height) {
		this.heading = heading;
		this.place = place;
		this.height = height;
		setFlying(true);
		setYRot((float) (Mth.atan2(heading.z, heading.x) * Mth.RAD_TO_DEG) - 90);
		yBodyRot = yHeadRot = getYRot();
	}

	public boolean isMigrating() {
		return place != null;
	}

	@Override
	public boolean shouldBeSaved() {
		return !isMigrating() && super.shouldBeSaved();
	}

	@Override
	protected double gone() {
		return isMigrating() ? 150 : super.gone();
	}

	@Override
	public boolean belongs(Season season) {
		return isMigrating() || season != Season.WINTER && !(season == Season.FALL && SeasonClock.seasonProgress() > 0.25f);
	}

	@Override
	protected void leave(ServerLevel level) {
		if (off == null && !level.isDarkOutside()) {
			departs(level, new Vec3(0, 0, 1));
		}
	}

	@Override
	protected double cruisingPace() {
		return PACE;
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected float beatsPerTick() {
		return 0.135f;
	}

	@Override
	protected float restless() {
		return 0.8f;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.WHEAT_SEEDS) || stack.is(Items.WHEAT);
	}

	@Override
	protected void live(ServerLevel level) {
		if (place != null) {
			sail(level);
			return;
		}
		super.live(level);
		if (off != null || isRemoved()) {
			return;
		}
		if (isFlying()) {
			if (!hasGoal()) {
				land(level);
			}
			return;
		}
		if ((tickCount + getId()) % 5 == 0) {
			Entity scare = scare(level);
			if (scare != null) {
				// The whole gaggle goes up.
				for (WildGoose g : level.getEntitiesOfClass(WildGoose.class, around(12, 6), g -> !g.isFlying() && g.isWild())) {
					g.takeOff(scare.position());
				}
				return;
			}
		}
		if (isInWater()) {
			// Sits on the water like a boat.
			double deep = getFluidHeight(net.minecraft.tags.FluidTags.WATER);
			Vec3 v = getDeltaMovement();
			setDeltaMovement(v.x * 1.03, Math.clamp((deep - 0.18) * 0.3, -0.05, 0.12), v.z * 1.03);
		}
		if (isIdle() && random.nextInt(70) == 0) {
			act(GRAZE, 60 + random.nextInt(100));
			calm = 30;
		} else if (act() == GRAZE && !getNavigation().isDone()) {
			stopAct();
		} else if (random.nextInt(900) == 0) {
			honk();
		}
	}

	private SoundEvent call() {
		return coatName().equals("canada") ? WildSounds.CANADA_GOOSE_HONK : WildSounds.GOOSE_HONK;
	}

	/** Small geese have high voices. */
	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * (coat() > 1 ? 1.22f : 1);
	}

	private void honk() {
		if (act() == 0) {
			act(HONK, 24);
		}
		say(call());
	}

	/** One of many in the sky. All reckon the height from where the first one is, so that they stay together over hills. */
	private void sail(ServerLevel level) {
		if (tickCount % 10 == 0) {
			Vec3 first = position().subtract(place);
			double need = 0;
			for (int i = 0; i <= 5; i++) {
				Vec3 p = first.add(heading.scale(i * 8));
				BlockPos b = BlockPos.containing(p);
				if (WildAnimal.isThere(level, b)) {
					need = Math.max(need, top(level, b.getX(), b.getZ()) + 14);
				}
			}
			height = Math.max(height, need);
		}
		double sway = Mth.sin((tickCount + getId() * 13) * 0.05f) * 0.012;
		double rise = Math.clamp((height + place.y - getY()) * 0.04, -0.1, 0.2);
		noPhysics = true;
		setDeltaMovement(heading.x * PACE + heading.z * sway, rise + sway * 0.5, heading.z * PACE - heading.x * sway);
		setYRot((float) (Mth.atan2(heading.z, heading.x) * Mth.RAD_TO_DEG) - 90);
		yBodyRot = yHeadRot = getYRot();
		if (random.nextInt(260) == 0) {
			say(call());
		}
		if (!level.isPositionEntityTicking(blockPosition().offset((int) (heading.x * 8), 0, (int) (heading.z * 8)))) {
			discard();
		}
	}

	private void takeOff(Vec3 from) {
		Vec3 away = awayFrom(from, position()).add((random.nextFloat() - 0.5) * 0.5, 0, (random.nextFloat() - 0.5) * 0.5).normalize();
		if (random.nextBoolean()) {
			say(call());
		}
		if (isBaby()) {
			Vec3 to = position().add(away.scale(8));
			getNavigation().moveTo(to.x, to.y, to.z, 1.1);
			return;
		}
		land(level(), position().add(away.scale(26 + random.nextInt(10))));
	}

	private void land(Level level) {
		land(level, position().add(random.nextInt(21) - 10, 0, random.nextInt(21) - 10));
	}

	/** Down on the water or the grass near a place. */
	private void land(Level level, Vec3 near) {
		Vec3 best = null;
		for (int i = 0; i < 14; i++) {
			int x = Mth.floor(near.x) + random.nextInt(17) - 8, z = Mth.floor(near.z) + random.nextInt(17) - 8;
			if (!WildAnimal.isThere(level, new BlockPos(x, 0, z))) {
				continue;
			}
			int y = top(level, x, z);
			BlockPos on = new BlockPos(x, y - 1, z);
			boolean water = !level.getFluidState(on).isEmpty();
			if (water || level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) == y) {
				best = new Vec3(x + 0.5, y - (water ? 0.3 : 0), z + 0.5);
				if (water) {
					break;
				}
			}
		}
		flyTo(best == null ? new Vec3(near.x, top(level, Mth.floor(near.x), Mth.floor(near.z)) + 8, near.z) : best, PACE, best != null);
	}

	@Override
	protected void lost(ServerLevel level) {
		land(level);
	}

	private @Nullable Entity scare(ServerLevel level) {
		Player player = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		if (isWild() && player != null && distanceToSqr(player) < Mth.square(player.isDiscrete() ? 2.5 : WildAnimals.isLoud(player) ? 9 : 5)) {
			return player;
		}
		return level.getEntitiesOfClass(Fox.class, around(6, 3)).stream().findFirst().orElse(null);
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (!isMigrating() && !isFlying()) {
			takeOff(by == null ? position().add(1, 0, 0) : by.position());
		}
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return call();
	}

	@Override
	protected SoundEvent getDeathSound() {
		return call();
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
