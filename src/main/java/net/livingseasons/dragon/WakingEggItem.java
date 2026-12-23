package net.livingseasons.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/** The egg with a fallen dragon in it. */
public class WakingEggItem extends BlockItem {
	WakingEggItem(Block block, Properties properties) {
		super(block, properties);
	}

	@Override
	public Component getName(ItemStack stack) {
		DragonSoul soul = stack.get(Dragons.SOUL);
		return soul == null ? super.getName(stack) : Component.translatable("livingseasons.dragon.egg.of", soul.title());
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		DragonSoul soul = stack.get(Dragons.SOUL);
		if (soul != null) {
			lines.accept(soul.kind().title());
			lines.accept(Component.translatable("livingseasons.dragon.egg.owner", soul.ownerName()).withStyle(ChatFormatting.GRAY));
		}
		lines.accept(Component.translatable("livingseasons.dragon.egg.tip").withStyle(ChatFormatting.GRAY));
	}
}
