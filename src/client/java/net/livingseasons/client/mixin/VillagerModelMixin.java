package net.livingseasons.client.mixin;

import net.livingseasons.client.people.PeopleClient;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Workers lift their arms and strike with what they hold. */
@Mixin(VillagerModel.class)
public abstract class VillagerModelMixin {
	@Shadow
	@Final
	private ModelPart arms;

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)V", at = @At("TAIL"))
	private void livingseasons$work(VillagerRenderState state, CallbackInfo ci) {
		PeopleClient.Shown shown = state.getData(PeopleClient.SHOWN);
		arms.visible = shown == null || shown.arms() == 0;
		if (shown != null && shown.swing() > 0) {
			arms.xRot -= Mth.sin(shown.swing() * Mth.PI) * 1.1f;
		}
	}
}
