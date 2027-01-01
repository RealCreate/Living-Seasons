package net.livingseasons.storage;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** A scroll for one recipe, written at the ledger and read by a craft pipe. Sneak and use it to wipe it clean. */
public final class ScrollItem extends Item {
	ScrollItem(Properties properties) {
		super(properties);
	}

	@Override
	public Component getName(ItemStack stack) {
		Pattern pattern = stack.get(Vaults.PATTERN);
		return pattern == null ? super.getName(stack) : Component.translatable("livingseasons.storage.scroll.of", pattern.result().toStack().getHoverName());
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!player.isSecondaryUseActive() || !stack.has(Vaults.PATTERN)) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer) {
			ItemStack clean = stack.copy();
			clean.remove(Vaults.PATTERN);
			player.setItemInHand(hand, clean);
		}
		return InteractionResult.SUCCESS;
	}

	@SuppressWarnings("deprecation")
	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Pattern pattern = stack.get(Vaults.PATTERN);
		if (pattern == null) {
			lines.accept(Component.translatable("livingseasons.storage.scroll.empty").withStyle(ChatFormatting.GRAY));
			return;
		}
		lines.accept(Component.translatable(pattern.smelt() ? "livingseasons.storage.scroll.smelt" : "livingseasons.storage.scroll.craft", pattern.count()).withStyle(ChatFormatting.GOLD));
		pattern.needs().forEach((what, n) -> lines.accept(Component.literal(n + " × ").append(what.toStack().getHoverName()).withStyle(ChatFormatting.GRAY)));
	}
}
