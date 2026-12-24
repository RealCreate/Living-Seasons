package net.livingseasons.carts;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** A cage to put down, or to put around an animal at once. */
public class CageItem extends Item {
	public CageItem(Properties properties) {
		super(properties);
	}

	private static @Nullable Cage place(ServerLevel level, ItemStack stack, Vec3 spot, float yaw) {
		Cage cage = Carts.CAGE.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (cage == null) {
			return null;
		}
		cage.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		cage.snapTo(spot.x, spot.y, spot.z, yaw, 0);
		return cage;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		if (!(context.getLevel() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		Player player = context.getPlayer();
		Cage cage = place(level, context.getItemInHand(), context.getClickLocation(), context.getRotation());
		if (cage == null) {
			return InteractionResult.FAIL;
		}
		if (!level.noCollision(cage, cage.getBoundingBox().deflate(0.01))) {
			if (player != null) {
				Cart.say(player, "no_place_cage");
			}
			return InteractionResult.FAIL;
		}
		level.addFreshEntity(cage);
		context.getItemInHand().consume(1, player);
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		if (!(target instanceof Mob mob) || mob.isPassenger()) {
			return InteractionResult.PASS;
		}
		if (!(player.level() instanceof ServerLevel level)) {
			return InteractionResult.SUCCESS;
		}
		String no = Cage.fits(mob) ? Cargo.refusal(player, mob) : "too_big";
		Cage cage = no == null ? place(level, stack, mob.position(), mob.yBodyRot) : null;
		if (cage == null) {
			Cart.say(player, no == null ? "no_place_cage" : no);
			return InteractionResult.FAIL;
		}
		boolean led = mob.getLeashHolder() == player;
		level.addFreshEntity(cage);
		cage.shutIn(mob);
		if (led && !player.isCreative()) {
			Cart.giveLead(player, cage);
		}
		stack.consume(1, player);
		return InteractionResult.SUCCESS;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		for (String line : new String[]{"catch", "cart", "dragon"}) {
			lines.accept(Component.translatable("livingseasons.cage.tip." + line).withStyle(ChatFormatting.GRAY));
		}
	}
}
