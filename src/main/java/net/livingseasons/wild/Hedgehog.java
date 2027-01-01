package net.livingseasons.wild;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Hedgehogs come out in the evening and eat what harms the crops, so that those grow a little faster around them. Scared ones
 * close up into a ball of spines. They sleep by day and through the winter.
 */
public class Hedgehog extends WildAnimal {
	public static final int CURL = 1, SLEEP = 2;
	private static final Gait GAIT = new Gait(0.55f, 0.46f, 1.6f, 0.3f);

	public static final List<String> COATS = List.of("brown", "blond", "dark", "white");

	public Hedgehog(EntityType<? extends Hedgehog> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.16);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{55, 26, 16, 3};
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(3, new BreedGoal(this, 0.7));
		goalSelector.addGoal(4, new TemptGoal(this, 0.9, this::isFood, false));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.72, 0.001f) {
			{
				setInterval(50);
			}
		});
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.SWEET_BERRIES) || stack.is(Items.BEETROOT);
	}

	public boolean isCurled() {
		return act() != 0;
	}

	private boolean isBedtime(ServerLevel level) {
		if (SeasonClock.isActive() && SeasonClock.season() == Season.WINTER) {
			return true;
		}
		long time = Math.floorMod(level.getOverworldClockTime(), 24000L);
		return time > 1500 && time < 10500;
	}

	@Override
	protected void live(ServerLevel level) {
		if (act() == 0 && !isInWater() && (tickCount + getId()) % 5 == 0 && scare(level) != null) {
			curl(level);
		} else if (act() == CURL && actLeft() < 10 && scare(level) != null) {
			act(CURL, 60);
		}
		if (tickCount % 40 == 0) {
			boolean bed = isBedtime(level);
			if (act() == 0 && bed && calm <= 0 && onGround() && !isInLove() && getNavigation().isDone()) {
				act(SLEEP, 0);
			} else if (act() == SLEEP && !bed) {
				stopAct();
			}
		}
		if (act() == 0 && (tickCount + getId()) % 100 == 0) {
			guard(level);
		}
	}

	/** Someone it curls up from. */
	private @Nullable LivingEntity scare(ServerLevel level) {
		Player player = level.getNearestPlayer(getX(), getY(), getZ(), 5, EntitySelector.NO_CREATIVE_OR_SPECTATOR);
		if (player != null && !(!isWild() && isFood(player.getMainHandItem())) && (WildAnimals.isLoud(player) || !player.isDiscrete() && isWild() && distanceToSqr(player) < 2.2 * 2.2)) {
			return player;
		}
		return level.getEntitiesOfClass(Monster.class, around(4, 2), LivingEntity::isAlive).stream().findFirst().orElse(null);
	}

	private void curl(ServerLevel level) {
		getNavigation().stop();
		act(CURL, 80 + random.nextInt(40));
		calm = 200;
		say(WildSounds.HEDGEHOG_HUFF);
		Deeds.near(level, blockPosition(), 8, "wild/curl");
	}

	/** Eats the slugs of one plant nearby. */
	private void guard(ServerLevel level) {
		for (int i = 0; i < 12; i++) {
			BlockPos p = blockPosition().offset(random.nextInt(9) - 4, random.nextInt(3) - 1, random.nextInt(9) - 4);
			BlockState state = level.getBlockState(p);
			if (state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)) {
				state.randomTick(level, p, random);
				if (level.getBlockState(p) != state) {
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 0);
					Deeds.near(level, p, 32, "wild/guarded");
				}
				return;
			}
		}
	}

	@Override
	protected float actPace(int act) {
		return act == CURL ? 0.1f : 0.04f;
	}

	@Override
	protected boolean isImmobile() {
		return super.isImmobile() || isCurled();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (isCurled() && source.getDirectEntity() instanceof LivingEntity biter && source.isDirect()) {
			biter.hurtServer(level, damageSources().thorns(this), 1);
			damage *= 0.3f;
		}
		return super.hurtServer(level, source, damage);
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		if (act() != CURL && !isInWater()) {
			curl(level);
		}
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return isCurled() ? null : WildSounds.HEDGEHOG_SNUFFLE;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 200;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return WildSounds.HEDGEHOG_HUFF;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return WildSounds.HEDGEHOG_HUFF;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
	}
}
