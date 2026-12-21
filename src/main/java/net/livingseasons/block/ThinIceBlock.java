package net.livingseasons.block;

import net.livingseasons.world.Climate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrackingIceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fresh lake ice. Walking is fine, but sprinting (or landing hard) cracks it, and fully cracked ice
 * breaks into water and takes its neighbours with it. After enough cold it thickens into normal ice.
 */
public class ThinIceBlock extends CrackingIceBlock {
	public ThinIceBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (level instanceof ServerLevel serverLevel && entity instanceof LivingEntity && entity.isSprinting()
			&& !serverLevel.getBlockTicks().hasScheduledTick(pos, this)) {
			crack(serverLevel, pos, state);
		}
		super.stepOn(level, pos, state, entity);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
		if (level instanceof ServerLevel serverLevel && fallDistance > 2.5 && !(entity instanceof AbstractBoat)) {
			crack(serverLevel, pos, state);
			crack(serverLevel, pos, serverLevel.getBlockState(pos));
		}
		super.fallOn(level, state, pos, entity, fallDistance);
	}

	private void crack(ServerLevel level, BlockPos pos, BlockState state) {
		if (!state.is(this)) {
			return;
		}
		if (this.slightlyMelt(state, level, pos)) {
			this.propagateMelting(level, pos, level.getRandom());
		} else {
			// Cracks keep spreading for a moment even if you stop.
			level.scheduleTick(pos, this, this.getTickDelay(level.getRandom()));
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(AGE) > 0 && random.nextInt(3) != 0) {
			if (this.slightlyMelt(state, level, pos)) {
				this.propagateMelting(level, pos, random);
			}
		}
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (Climate.isFreezing(level, pos)) {
			// Heal small cracks, then thicken into real ice.
			if (state.getValue(AGE) > 0) {
				level.setBlock(pos, state.setValue(AGE, state.getValue(AGE) - 1), 2);
			} else if (random.nextInt(6) == 0) {
				level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
			}
		} else {
			super.randomTick(state, level, pos, random);
			if (level.getBlockState(pos).is(this) && random.nextInt(3) == 0) {
				this.melt(state, level, pos);
			}
		}
	}

	@Override
	protected int getTickDelay(RandomSource random) {
		return 10 + random.nextInt(15);
	}

	@Override
	protected SoundEvent getCrackingIceSound() {
		return SoundEvents.BRITTLE_ICE_CRACK;
	}

	@Override
	protected void playCrackingIceParticle(BlockState state, Level level, BlockPos pos) {
		level.levelEvent(2001, pos, getId(state));
	}
}
