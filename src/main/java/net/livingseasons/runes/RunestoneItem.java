package net.livingseasons.runes;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/** A runestone in the hand. It says what its kind is good for. */
public class RunestoneItem extends BlockItem {
	private final RuneKind kind;

	public RunestoneItem(RunestoneBlock block, Properties properties) {
		super(block, properties);
		this.kind = block.kind;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		super.appendHoverText(stack, context, display, lines, flag);
		lines.accept(Component.translatable("livingseasons.runes.reach." + kind.id).withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.runes.price." + kind.id).withStyle(ChatFormatting.GRAY));
	}
}
