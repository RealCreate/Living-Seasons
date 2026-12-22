package net.livingseasons.block;

import net.livingseasons.compat.Compat;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.world.Climate;
import net.livingseasons.world.WaterSim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Fresh lake ice. Walking is fine, but sprinting (or landing hard) cracks it, and fully cracked ice
 * breaks into water and takes its neighbours with it. After enough cold it thickens into normal ice.
 */
public class ThinIceBlock extends IceBlock {
	/** How cracked the ice is, 0 to 3. Same property as vanilla frosted ice, so saved worlds keep it on every version. */
	public static final IntegerProperty AGE = BlockStateProperties.AGE_3;

	public ThinIceBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(AGE);
	}

	/** One more crack, or break into water when it can't take any more. Returns true if it broke. */
	private boolean slightlyMelt(BlockState state, Level level, BlockPos pos) {
		int age = state.getValue(AGE);
		if (age < 3) {
			level.setBlock(pos, state.setValue(AGE, age + 1), 2);
			SoundEvent sound = Compat.iceCrackSound();
			if (sound != null) {
				level.playSound(null, pos, sound, SoundSource.BLOCKS, 1f, 0.9f + level.getRandom().nextFloat() * 0.2f);
			}
			level.levelEvent(2001, pos, Block.getId(state));
			level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(state));
			return false;
		}
		this.melt(state, level, pos);
		if (level instanceof ServerLevel serverLevel) {
			Deeds.near(serverLevel, pos, 1.5, "ice_break");
		}
		return true;
	}

	/** Breaking ice cracks the ice around it. */
	private void propagateMelting(ServerLevel level, BlockPos pos, RandomSource random) {
		BlockPos.MutableBlockPos neighbour = new BlockPos.MutableBlockPos();
		for (Direction direction : Direction.values()) {
			neighbour.setWithOffset(pos, direction);
			BlockState state = level.getBlockState(neighbour);
			if (state.is(this) && !this.slightlyMelt(state, level, neighbour)) {
				level.scheduleTick(neighbour, this, this.getTickDelay(random));
			}
		}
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
		if (Climate.isFreezing(level, pos) && WaterSim.canFreeze(level, pos)) {
			// Heal small cracks, then thicken into real ice.
			if (state.getValue(AGE) > 0) {
				level.setBlock(pos, state.setValue(AGE, state.getValue(AGE) - 1), 2);
			} else if (random.nextInt(6) == 0 && !level.getFluidState(pos.below()).isEmpty()) {
				level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
			}
		} else {
			super.randomTick(state, level, pos, random);
			if (level.getBlockState(pos).is(this) && random.nextInt(3) == 0) {
				this.melt(state, level, pos);
			}
		}
	}

	private int getTickDelay(RandomSource random) {
		return 10 + random.nextInt(15);
	}
}
