package net.livingseasons.wild;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowParentGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** Bigger than a rabbit and much faster. It stands up on its hind legs to see who comes, and turns white when snow falls. */
public class ArcticHare extends WildAnimal {
	public static final int UP = 1, WASH = 2;
	private static final Gait GAIT = new Gait(1.7f, 0.62f, 7f, 0.4f);
	public static final List<String> COATS = List.of("brown", "blue");

	public ArcticHare(EntityType<? extends ArcticHare> type, Level level) {
		super(type, level);
	}

	static AttributeSupplier.Builder attributes() {
		return createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	public List<String> coats() {
		return COATS;
	}

	@Override
	protected int[] odds(Holder<Biome> land) {
		return new int[]{60, 40};
	}

	/** White where snow lies all year, and elsewhere in winter. */
	public boolean isWhite(boolean winter) {
		return winter || level().getBiome(blockPosition()).value().getBaseTemperature() < 0.15f;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 1.9));
		goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, p -> isWild() && WildAnimals.isLoud(p), 13, 1.6, 1.9, EntitySelector.NO_CREATIVE_OR_SPECTATOR));
		goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Player.class, p -> isWild() && !p.isDiscrete(), 7, 1.6, 1.9, EntitySelector.NO_CREATIVE_OR_SPECTATOR));
		goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Wolf.class, 10, 1.6, 1.9));
		goalSelector.addGoal(2, new AvoidEntityGoal<>(this, Fox.class, 10, 1.6, 1.9));
		goalSelector.addGoal(3, new BreedGoal(this, 0.8));
		goalSelector.addGoal(4, new TemptGoal(this, 0.8, this::isFood, false));
		goalSelector.addGoal(5, new FollowParentGoal(this, 0.9));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.75) {
			{
				setInterval(90);
			}

			@Override
			public boolean canUse() {
				return act() == 0 && super.canUse();
			}
		});
	}

	@Override
	protected Gait gait() {
		return GAIT;
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.CARROT) || stack.is(Items.SWEET_BERRIES);
	}

	@Override
	protected void live(ServerLevel level) {
		if (act() != 0 && !getNavigation().isDone()) {
			stopAct();
		}
		if (!isIdle()) {
			return;
		}
		if (tickCount % 10 == 0 && level.getNearestPlayer(this, 18) != null && random.nextInt(4) == 0) {
			act(UP, 60 + random.nextInt(60)); // who is that?
			calm = 100;
		} else if (random.nextInt(140) == 0) {
			act(random.nextBoolean() ? UP : WASH, 60 + random.nextInt(70));
			calm = 60 + random.nextInt(120);
		}
	}

	@Override
	protected void frightened(ServerLevel level, @Nullable Entity by) {
		stopAct();
		calm = 120;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RABBIT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RABBIT_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.RABBIT_JUMP, 0.12f, 0.8f);
	}
}
