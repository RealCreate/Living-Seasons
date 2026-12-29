package net.livingseasons.backpack;

import net.livingseasons.dragon.DragonKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** A backpack in the hand. Using it puts it on. */
final class BackpackItem extends Item {
	final PackTier tier;

	BackpackItem(PackTier tier, Properties properties) {
		super(properties);
		this.tier = tier;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer server) {
			Backpacks.putOn(server, hand);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	@Override
	public void onDestroyed(ItemEntity entity) {
		ItemContainerContents in = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		if (in != null) {
			ItemUtils.onContainerDestroyed(entity, in.nonEmptyItemCopyStream());
		}
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		long full = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count();
		lines.accept(Component.translatable("livingseasons.backpack.tip.slots", full, tier.slots).withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.backpack.tip.guard", Math.round(tier.guard * 100), Math.round(tier.guard * 200)).withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.backpack.about." + tier.id, Math.round(tier.speed() * 100)).withStyle(ChatFormatting.GOLD));
		MutableComponent row = Component.empty();
		for (DragonKind kind : stack.getOrDefault(Backpacks.SCALES, PackScales.NONE).kinds()) {
			row.append(row.getSiblings().isEmpty() ? "" : " ").append(Component.translatable("livingseasons.essence.kind." + kind.getSerializedName()).withColor(kind.color));
		}
		if (!row.getSiblings().isEmpty()) {
			lines.accept(row);
		}
		lines.accept(Component.translatable("livingseasons.backpack.tip.wear").withStyle(ChatFormatting.DARK_GRAY));
	}
}
