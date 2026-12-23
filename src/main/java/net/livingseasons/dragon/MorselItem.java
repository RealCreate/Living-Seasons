package net.livingseasons.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/** Rare dragon food. One draws a growing dragon to its kind as much as eight ordinary meals, and five turn a grown one. */
public class MorselItem extends Item {
	public final DragonKind kind;

	MorselItem(DragonKind kind, Properties properties) {
		super(properties);
		this.kind = kind;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("livingseasons.dragon.morsel.tip", kind.title()).withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.dragon.morsel.tip_grown", Dragon.TURNING).withStyle(ChatFormatting.DARK_GRAY));
	}
}
