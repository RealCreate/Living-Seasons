package net.livingseasons.dragonarmor;

import net.livingseasons.skills.Skills;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** Teaches Dragoncraft to whoever reads it in the End. */
public class DragonScrollItem extends Item {
	public DragonScrollItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer reader) {
			String no = Dragoncraft.knows(Skills.data(reader)) ? "known" : level.dimension() != Level.END ? "not_here" : null;
			if (no != null) {
				reader.sendSystemMessage(Component.translatable("livingseasons.dragoncraft." + no).withStyle(ChatFormatting.LIGHT_PURPLE), true);
				return InteractionResult.CONSUME;
			}
			Dragoncraft.learn(reader);
			player.getItemInHand(hand).consume(1, player);
		}
		return InteractionResult.SUCCESS;
	}
}
