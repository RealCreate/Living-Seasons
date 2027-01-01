package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Seals rest on the ice and on cold beaches, bend like a banana, scratch, bark, and hurry into the sea when someone comes running. */
public class Seal extends WildSwimmer {
	public static final int BOW = 1, BARK = 2, SCRATCH = 3, SLEEP = 4;
	private static final Gait GAIT = new Gait(0.9f, 0.72f);
	public static final List<String> COATS = List.of("gray", "dark", "sandy", "silver");

	public Seal(EntityType<? extends Seal> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 18).add(Attributes.MOVEMENT_SPEED, 0.17).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return isCold(land) ? new int[]{35, 20, 10, 35} : new int[]{35, 25, 32, 8};
	}

	@Override
	protected Component getTypeName() {
		return isBaby() ? Component.translatable("entity.livingseasons.seal.young") : super.getTypeName();
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(1, new PanicGoal(this, 1.6));
		goalSelector.addGoal(3, new BreedGoal(this, 0.8));
		goalSelector.addGoal(4, new TemptGoal(this, 1, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 1.1));
		goalSelector.addGoal(6, new Stroll(0.8, 400));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	protected double swimPace() {
		return 0.22;
	}

	@Override
	protected float beatsPerTick() {
		return 0.055f;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.COD) || stack.is(Items.SALMON);
	}

	@Override
	protected void live(ServerLevel level) {
		super.live(level);
		if (!isOnLand()) {
			return;
		}
		if (tickCount % 10 == 0 && isWild()) {
			Player near = level.getNearestPlayer(getX(), getY(), getZ(), 9, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
			if (near != null && WildAnimals.isLoud(near)) {
				if (act() == SLEEP) {
					stopAct();
				}
				toSea(random.nextInt(20));
			}
		}
		if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		} else if (isIdle() && random.nextInt(110) == 0) {
			int what = level.isDarkOutside() || random.nextInt(4) == 0 ? SLEEP : 1 + random.nextInt(3);
			act(what, what == SLEEP ? 400 + random.nextInt(400) : what == BARK ? 40 : 70 + random.nextInt(50));
			calm = 60 + random.nextInt(140);
			if (what == BARK) {
				say(isBaby() ? WildSounds.SEAL_WAIL : WildSounds.SEAL_BARK);
			}
		}
	}

	@Override
	protected float actPace(int act) {
		return act == BARK ? 0.16f : 0.06f;
	}

	@Override
	public float getVoicePitch() {
		return 1 + (random.nextFloat() - 0.5f) * 0.14f;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return isBaby() ? WildSounds.SEAL_WAIL : WildSounds.SEAL_BARK;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return getHurtSound(damageSources().generic());
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.POLAR_BEAR_STEP, 0.2f, 0.7f);
	}
}
