package net.livingseasons.end;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** Wakes the Crystal Colossus in the crystal sanctum, as often as players offer it star shards. */
public class StarAltarBlock extends Block {
	/** Whether its first colossus, the one with the treasure, has been woken. */
	public static final BooleanProperty USED = BooleanProperty.create("used");
	private static final int PRICE = 4;

	public StarAltarBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(USED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(USED);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (!(level instanceof ServerLevel server)) {
			return InteractionResult.SUCCESS;
		}
		if (!server.getEntitiesOfClass(CrystalColossus.class, new AABB(pos).inflate(64)).isEmpty()) {
			player.sendOverlayMessage(Component.translatable("block.livingseasons.star_altar.busy"));
		} else if (!stack.is(EndItems.STAR_SHARD) || stack.getCount() < PRICE) {
			player.sendOverlayMessage(Component.translatable("block.livingseasons.star_altar.offer"));
		} else if (CrystalColossus.wake(server, pos, !state.getValue(USED)) != null) {
			stack.consume(PRICE, player);
			server.setBlockAndUpdate(pos, state.setValue(USED, true));
			player.sendOverlayMessage(Component.translatable("block.livingseasons.star_altar.wakes"));
			server.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2, 0.6f);
			server.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 3, pos.getZ() + 0.5, 200, 1, 2, 1, 0.2);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!state.getValue(USED) || random.nextInt(4) == 0) {
			level.addParticle(ParticleTypes.END_ROD, pos.getX() + random.nextDouble(), pos.getY() + 1.1, pos.getZ() + random.nextDouble(), 0, 0.03, 0);
		}
	}
}
