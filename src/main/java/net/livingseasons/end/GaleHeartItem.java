package net.livingseasons.end;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Works like a gale vent that one carries around. */
class GaleHeartItem extends EndItems.Described {
	private static final int COOLDOWN = 160;

	GaleHeartItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player.isPassenger()) {
			return InteractionResult.PASS;
		}
		ItemStack stack = player.getItemInHand(hand);
		GaleVentBlock.lift(player, 1.9);
		if (level instanceof ServerLevel server) {
			server.sendParticles(ParticleTypes.GUST, player.getX(), player.getY() + 0.3, player.getZ(), 3, 0.5, 0.1, 0.5, 0);
		}
		player.getCooldowns().addCooldown(stack, COOLDOWN);
		return InteractionResult.SUCCESS;
	}
}
