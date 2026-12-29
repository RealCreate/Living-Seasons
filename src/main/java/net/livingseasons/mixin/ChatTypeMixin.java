package net.livingseasons.mixin;

import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Whoever writes in the chat has a bold name. That there is a colon instead of brackets is in data/minecraft/chat_type. */
@Mixin(ChatType.class)
public abstract class ChatTypeMixin {
	@ModifyArg(method = {
		"bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/ChatType$Bound;",
		"bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/commands/CommandSourceStack;)Lnet/minecraft/network/chat/ChatType$Bound;"},
		at = @At(value = "INVOKE", target = "Lnet/minecraft/network/chat/ChatType;bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/HolderGetter$Provider;Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/ChatType$Bound;"),
		index = 2)
	private static Component livingseasons$bold(Component name) {
		return name.copy().withStyle(s -> s.withBold(true));
	}
}
