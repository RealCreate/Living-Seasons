package net.livingseasons.client.mixin;

import net.livingseasons.client.people.PeopleClient;
import net.livingseasons.people.Mayors;
import net.livingseasons.people.People;
import net.livingseasons.people.Person;
import net.livingseasons.work.Work;
import net.livingseasons.work.Worker;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Villagers who are someone look like it, and show their name to whoever looks at them. */
@Mixin(VillagerRenderer.class)
public abstract class VillagerRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/npc/villager/Villager;Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;F)V", at = @At("TAIL"))
	private void livingseasons$person(Villager villager, VillagerRenderState state, float partial, CallbackInfo ci) {
		// Nothing of a trader who is on the road, not even the hat.
		Person person = villager.hasAttached(net.livingseasons.work.Errands.AWAY) ? null : People.of(villager);
		int arms = person == null || villager.isBaby() ? 0 : Work.arms(villager);
		ItemStackRenderState held = null;
		if (arms > 0) {
			held = new ItemStackRenderState();
			Minecraft.getInstance().getItemModelResolver().updateForLiving(held, villager.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, villager);
			state.heldItem.clear();
		}
		state.setData(PeopleClient.SHOWN, person == null ? null : new PeopleClient.Shown(person, villager.getAttachedOrElse(Mayors.OFFICE, 0),
			PeopleClient.metal(villager.getItemBySlot(EquipmentSlot.HEAD)), PeopleClient.metal(villager.getItemBySlot(EquipmentSlot.CHEST)), villager.getSwingAnimation(partial), arms, held));
		Minecraft client = Minecraft.getInstance();
		if (person != null && state.nameTag == null && !villager.isInvisible() && !client.gui.hud.isHidden() && client.crosshairPickEntity == villager) {
			state.nameTag = livingseasons$title(villager, person);
			state.nameTagAttachment = villager.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0, villager.getYRot(partial));
		}
	}

	@Unique
	private static Component livingseasons$title(Villager villager, Person person) {
		int office = villager.getAttachedOrElse(Mayors.OFFICE, 0);
		Worker worker = villager.getAttached(Work.WORKER);
		return office == Mayors.MAYOR ? Component.translatable("livingseasons.mayor.title", person.fullName()).withStyle(ChatFormatting.GOLD)
			: office == Mayors.PARTNER ? Component.translatable("livingseasons.mayor." + (person.woman() ? "wife" : "husband"), person.fullName())
			: worker != null ? Component.translatable("livingseasons.work.title", person.fullName(), Component.translatable(worker.job().key())) : Component.literal(person.fullName());
	}

	@Inject(method = "getTextureLocation(Lnet/minecraft/client/renderer/entity/state/VillagerRenderState;)Lnet/minecraft/resources/Identifier;", at = @At("HEAD"), cancellable = true)
	private void livingseasons$skin(VillagerRenderState state, CallbackInfoReturnable<Identifier> cir) {
		PeopleClient.Shown shown = state.getData(PeopleClient.SHOWN);
		if (shown != null) {
			cir.setReturnValue(PeopleClient.skin(shown.person(), state.isBaby));
		}
	}
}
