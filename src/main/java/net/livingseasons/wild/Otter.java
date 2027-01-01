package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Otters run along the bank in leaps, stand up to look around, play under water, and eat their fish while they float on their backs. */
public class Otter extends WildSwimmer {
	public static final int STAND = 1, FLOAT = 2, FISH = 1;
	private static final Gait GAIT = new Gait(0.8f, 0.62f, 3.4f, 0.44f);
	public static final List<String> COATS = List.of("brown", "dark", "silver");

	public Otter(EntityType<? extends Otter> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 10).add(Attributes.MOVEMENT_SPEED, 0.18).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{30, 50, 20} : new int[]{60, 20, 20};
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected Component getTypeName() {
		return isBaby() ? Component.translatable("entity.livingseasons.otter.young") : super.getTypeName();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(1, new PanicGoal(this, 1.7));
		goalSelector.addGoal(3, new BreedGoal(this, 0.9));
		goalSelector.addGoal(4, new TemptGoal(this, 1.1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.4));
		goalSelector.addGoal(6, new Stroll(1.4, 120));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	@Override
	protected double swimPace() {
		return 0.2;
	}

	@Override
	protected float beatsPerTick() {
		return 0.064f;
	}

	@Override
	public boolean hasFish() {
		return kind() == FISH;
	}

	@Override
	protected void caught() {
		setKind(FISH);
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.COD) || stack.is(Items.SALMON);
	}

	@Override
	protected boolean ownWay(ServerLevel level) {
		if (act() != FLOAT) {
			if (!hasFish() && random.nextInt(360) != 0 || !level.getBlockState(new BlockPos(getBlockX(), top(level, getBlockX(), getBlockZ()), getBlockZ())).isAir()) {
				return false;
			}
			act(FLOAT, 160 + random.nextInt(200));
			if (hasFish()) {
				Deeds.near(level, blockPosition(), 24, "wild/otter_float");
			}
		}
		drift(level, 0.3);
		setYRot(getYRot() + 0.35f);
		yBodyRot = yHeadRot = getYRot();
		if (hasFish() && actLeft() % 30 == 0) {
			playSound(SoundEvents.FOX_EAT, 0.3f, 1.4f);
		}
		return true;
	}

	@Override
	protected void actEnded(int act) {
		if (act == FLOAT && hasFish()) {
			setKind(0);
		}
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (!isOnLand()) {
			return;
		}
		if (hasFish()) {
			setKind(0);
		}
		if (tickCount % 10 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 8, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && distanceToSqr(near) < Mth.square(near.isDiscrete() ? 2 : WildAnimals.isLoud(near) ? 8 : 4)) {
				toSea(0);
			}
		}
		if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		} else if (isIdle() && random.nextInt(70) == 0) {
			act(STAND, 50 + random.nextInt(80));
			calm = 40 + random.nextInt(80);
			if (random.nextInt(3) == 0) {
				say(WildSounds.OTTER_CALL);
			}
		}
	}

	@Override
	protected float actPace(int act) {
		return act == FLOAT ? 0.07f : 0.12f;
	}

	@Override
	public float getVoicePitch() {
		return (isBaby() ? 1.5f : 1) + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.OTTER_CALL;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.OTTER_CALL;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
