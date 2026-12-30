package net.livingseasons.bosses;

import net.livingseasons.deeds.Deeds;
import net.livingseasons.season.SeasonClock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** The stone in the middle of a season circle. It takes the offering of the season that is now, and calls that season's boss. */
public class SeasonAltarBlock extends Block {
	public SeasonAltarBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player who, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND) {
			return InteractionResult.PASS;
		}
		if (!(level instanceof ServerLevel server) || !(who instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		BossKind kind = BossKind.of(SeasonClock.season());
		Component offering = new ItemStack(BossItems.offering(kind)).getHoverName();
		if (!BossConfig.INSTANCE.seasonBosses || level.getDifficulty() == Difficulty.PEACEFUL) {
			say(player, "sleeps");
		} else if (!server.getEntitiesOfClass(SeasonBoss.class, new AABB(pos).inflate(64)).isEmpty()) {
			say(player, "busy");
		} else if (BossRewards.done(player, kind)) {
			say(player, "done", Bosses.type(kind).getDescription());
		} else if (!stack.is(BossItems.offering(kind))) {
			say(player, "offer." + kind.season.id(), offering);
		} else if (!open(server, pos)) {
			say(player, "room");
		} else {
			SeasonBoss boss = Bosses.type(kind).create(server, EntitySpawnReason.TRIGGERED);
			if (boss == null) {
				return InteractionResult.FAIL;
			}
			stack.consume(1, player);
			boss.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, player.getYRot() + 180, 0);
			boss.setYHeadRot(boss.getYRot());
			boss.yBodyRot = boss.getYRot();
			boss.wake(pos.immutable(), player, BossRewards.wins(player, kind), BossRewards.grown(player));
			server.addFreshEntity(boss);
			server.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 3, 0.5f);
			Deeds.event(player, "offering", kind.id, 1);
		}
		return InteractionResult.SUCCESS;
	}

	private static void say(ServerPlayer player, String key, Object... args) {
		player.sendOverlayMessage(Component.translatable("block.livingseasons.season_altar." + key, args));
	}

	/** Whether there is room above it for something that large. */
	private static boolean open(ServerLevel level, BlockPos pos) {
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, 1, -3), pos.offset(3, 9, 3))) {
			if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		BossKind kind = BossKind.of(SeasonClock.season());
		double a = random.nextDouble() * Mth.TWO_PI;
		level.addParticle(new DustParticleOptions(random.nextBoolean() ? kind.color : kind.second, 1), pos.getX() + 0.5 + 0.6 * Math.cos(a), pos.getY() + 1.1, pos.getZ() + 0.5 + 0.6 * Math.sin(a), 0, 0.05, 0);
	}
}
