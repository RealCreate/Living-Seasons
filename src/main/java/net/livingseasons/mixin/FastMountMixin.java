package net.livingseasons.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.livingseasons.dragon.Dragon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A server puts back whatever moved more than 10 blocks since its last tick. A racing dragon does that as soon as two or
 * three of its moves arrive at once, so dragons may move 30.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class FastMountMixin {
	@Shadow
	public ServerPlayer player;

	@ModifyExpressionValue(method = "handleMoveVehicle", at = @At(value = "CONSTANT", args = "doubleValue=100.0"))
	private double livingseasons$dragonsAreFast(double limit) {
		return player.getRootVehicle() instanceof Dragon ? 900 : limit;
	}
}
