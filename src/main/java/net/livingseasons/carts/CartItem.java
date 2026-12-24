package net.livingseasons.carts;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** A cart to put down. It keeps its level and its looks. */
public class CartItem extends Item {
	public CartItem(Properties properties) {
		super(properties);
	}

	public static CartLook look(ItemStack stack) {
		return stack.getOrDefault(Carts.LOOK, CartLook.DEFAULT);
	}

	@Override
	public Component getName(ItemStack stack) {
		return look(stack).tier().title();
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		Player player = context.getPlayer();
		Vec3 spot = context.getClickLocation();
		Cart cart = Carts.CART.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (cart == null) {
			return InteractionResult.FAIL;
		}
		ItemStack stack = context.getItemInHand();
		cart.setLook(look(stack));
		cart.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		cart.snapTo(spot.x, spot.y, spot.z, player == null ? 0 : player.getYRot(), 0);
		if (!level.noCollision(cart, cart.getBoundingBox().deflate(0.01))) {
			// On rough ground it stands on the highest block around.
			cart.setPos(spot.x, spot.y + 1, spot.z);
			if (!level.noCollision(cart, cart.getBoundingBox().deflate(0.01))) {
				if (player != null) {
					Cart.say(player, "no_place");
				}
				return InteractionResult.FAIL;
			}
		}
		if (level instanceof ServerLevel server) {
			server.addFreshEntity(cart);
			level.gameEvent(player, GameEvent.ENTITY_PLACE, spot);
			stack.consume(1, player);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		CartTier tier = look(stack).tier();
		lines.accept(Component.translatable("livingseasons.cart.tip.level", tier.level(), tier.slots).withStyle(ChatFormatting.GOLD));
		lines.accept(Component.translatable("livingseasons.cart.tip.harness").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.cart.tip.open").withStyle(ChatFormatting.GRAY));
		lines.accept(Component.translatable("livingseasons.cart.tip.cargo").withStyle(ChatFormatting.GRAY));
	}
}
