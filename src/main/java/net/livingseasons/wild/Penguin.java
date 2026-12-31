package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Four kinds of penguins, in colonies on ice and snow. They waddle, lie down and slide when it is far, and fly through the water. */
public class Penguin extends WildSwimmer {
	public static final int CALL = 1, FLAP = 2, PREEN = 3, SLIDE = 4;
	private static final Gait GAIT = new Gait(0.55f, 0.56f);
	public static final List<String> COATS = List.of("emperor", "king", "adelie", "rockhopper");
	private static final float[] SIZE = {1, 0.86f, 0.66f, 0.56f};

	public Penguin(EntityType<? extends Penguin> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.16).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{30, 25, 25, 20};
	}

	@Override
	protected Component getTypeName() {
		return Component.translatable("entity.livingseasons.penguin." + coatName());
	}

	@Override
	public EntityDimensions getDefaultDimensions(Pose pose) {
		return super.getDefaultDimensions(pose).scale(SIZE[Math.clamp(coat(), 0, 3)]);
	}

	@Override
	public void setCoat(int coat) {
		super.setCoat(coat);
		refreshDimensions();
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (isCoat(data)) {
			refreshDimensions();
		}
	}

	/** Kinds do not mix. */
	@Override
	public boolean canMate(Animal other) {
		return super.canMate(other) && other instanceof Penguin p && p.coat() == coat();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(1, new PanicGoal(this, 1.7));
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
		goalSelector.addGoal(6, new Stroll(0.9, 160));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double swimPace() {
		return 0.2;
	}

	@Override
	protected float beatsPerTick() {
		return 0.075f;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.COD) || stack.is(Items.SALMON);
	}

	private boolean isSmooth() {
		BlockState at = level().getBlockState(blockPosition()), on = level().getBlockState(blockPosition().below());
		return at.is(net.minecraft.world.level.block.Blocks.SNOW) || on.is(BlockTags.SNOW) || on.is(BlockTags.ICE);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (isInWater()) {
			return;
		}
		if (act() == SLIDE) {
			getNavigation().setSpeedModifier(2.6);
			if (getNavigation().isDone() || !isSmooth()) {
				stopAct();
			} else if (tickCount % 3 == 0) {
				level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY() + 0.1, getZ(), 1, 0.15, 0, 0.15, 0.01);
			}
			return;
		}
		if (!getNavigation().isDone()) {
			if (act() != 0) {
				stopAct();
			}
			var path = getNavigation().getPath();
			if (path != null && path.getNodeCount() - path.getNextNodeIndex() >= 5 && onGround() && isSmooth() && random.nextInt(14) == 0) {
				act(SLIDE, 0);
				playSound(SoundEvents.POLAR_BEAR_STEP, 0.6f, 0.8f);
				Deeds.near(level, blockPosition(), 16, "wild/slide");
			}
		} else if (isOnLand() && isIdle() && random.nextInt(130) == 0) {
			int what = 1 + random.nextInt(3);
			act(what, what == PREEN ? 70 : 44);
			calm = 40 + random.nextInt(120);
			if (what == CALL) {
				call();
			}
		}
	}

	private void call() {
		say(coat() < 2 && !isBaby() ? WildSounds.PENGUIN_TRUMPET : coat() == 3 ? WildSounds.ROCKHOPPER_CALL : WildSounds.PENGUIN_CALL);
	}

	@Override
	protected void actEnded(int act) {
		if (act == SLIDE) {
			getNavigation().setSpeedModifier(0.9);
		}
	}

	@Override
	protected float actPace(int act) {
		return 0.12f;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.7f : coat() == 1 ? 1.12f : 1) + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.PENGUIN_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.PENGUIN_CALL;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.POLAR_BEAR_STEP, 0.08f, 0.8f);
	}
}
