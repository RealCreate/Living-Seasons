package net.livingseasons.end;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Carried anywhere in the bags, it brings a player who falls into the void of the End back to where they last stood. */
class VoidCharmItem extends EndItems.Described {
	/** Where each player in the End last stood on firm ground. */
	private static final Map<UUID, BlockPos> GROUND = new HashMap<>();

	VoidCharmItem(Properties properties) {
		super(properties);
	}

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.dimension() == Level.END && level.getGameTime() % 5 == 0) {
				for (ServerPlayer player : level.players()) {
					if (player.onGround() && !player.isSpectator() && !player.isPassenger()) {
						BlockPos at = player.getOnPos();
						if (level.getBlockState(at).isFaceSturdy(level, at, Direction.UP)) {
							GROUND.put(player.getUUID(), at.above());
						}
					}
				}
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> GROUND.remove(handler.player.getUUID()));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
			!(entity instanceof ServerPlayer player && source.is(DamageTypes.FELL_OUT_OF_WORLD) && player.level().dimension() == Level.END && save(player)));
	}

	/** Whether a charm brought the player back. */
	private static boolean save(ServerPlayer player) {
		BlockPos ground = GROUND.get(player.getUUID());
		ServerLevel level = player.level();
		// Whoever has nowhere to go back to, or a hole where that was, falls.
		if (ground == null || !level.getBlockState(ground.below()).isFaceSturdy(level, ground.below(), Direction.UP) || !level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(ground)))) {
			return false;
		}
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.is(EndItems.VOID_CHARM)) {
				player.stopRiding();
				player.teleportTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5);
				player.setDeltaMovement(Vec3.ZERO);
				player.resetFallDistance();
				player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, true, false, true));
				level.playSound(null, ground, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.6f, 1.5f);
				level.sendParticles(ParticleTypes.REVERSE_PORTAL, ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5, 60, 0.4, 0.8, 0.4, 0.05);
				stack.hurtAndBreak(1, level, player, broken -> level.playSound(null, ground, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1, 0.8f));
				return true;
			}
		}
		return false;
	}
}
