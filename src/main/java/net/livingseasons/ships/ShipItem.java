package net.livingseasons.ships;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** A ship to put on the water. It keeps its level and its looks. */
public class ShipItem extends Item {
	/** How it may lie, seen from the player. A long one lies along the shore if it can. */
	private static final float[] LONG = {90, -90, 60, -60, 30, -30, 0};
	private static final float[] SHORT = {0, 90, -90};

	public ShipItem(Properties properties) {
		super(properties);
	}

	public static ShipLook look(ItemStack stack) {
		return stack.getOrDefault(Ships.LOOK, ShipLook.DEFAULT);
	}

	@Override
	public Component getName(ItemStack stack) {
		return look(stack).tier().title();
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
		if (hit.getType() == HitResult.Type.MISS) {
			return InteractionResult.PASS;
		}
		if (!level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
			Ship.say(player, "needs_water");
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel server)) {
			return InteractionResult.SUCCESS;
		}
		Ship ship = Ships.SHIP.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (ship == null) {
			return InteractionResult.FAIL;
		}
		ship.setLook(look(stack));
		ship.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		ship.setCrew(Crew.of(player));
		if (!place(ship, player, hit.getLocation())) {
			Ship.say(player, "no_place");
			return InteractionResult.FAIL;
		}
		server.addFreshEntity(ship);
		level.gameEvent(player, GameEvent.ENTITY_PLACE, ship.position());
		stack.consume(1, player);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** Looks for room, from where the player clicked on outward. */
	private static boolean place(Ship ship, Player player, Vec3 click) {
		ShipTier tier = ship.tier();
		Vec3 out = Vec3.directionFromRotation(0, player.getYRot());
		for (double more = 0; more <= tier.length / 2 + 2; more += 0.75) {
			Vec3 at = click.add(out.scale(more)).add(0, -tier.draft, 0);
			for (float turn : tier == ShipTier.ROWBOAT ? SHORT : LONG) {
				float yaw = Mth.wrapDegrees(player.getYRot() + turn);
				ship.snapTo(at.x, at.y, at.z, yaw, 0);
				if (ship.launches(at, yaw) && ship.level().noCollision(ship, ship.getBoundingBox().deflate(0.05))) {
					return true;
				}
			}
		}
		return false;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		ShipTier tier = look(stack).tier();
		lines.accept(Component.translatable("livingseasons.cart.tip.level", tier.level(), tier.slots).withStyle(ChatFormatting.GOLD));
		for (String line : new String[]{"place", "open", "animals"}) {
			lines.accept(Component.translatable("livingseasons.ship.tip." + line).withStyle(ChatFormatting.GRAY));
		}
	}
}
