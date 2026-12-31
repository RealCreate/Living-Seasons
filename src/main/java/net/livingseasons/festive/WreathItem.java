package net.livingseasons.festive;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** A wreath to hang on a wall or a door. */
public class WreathItem extends Item {
	private final boolean bow;

	public WreathItem(boolean bow, Properties properties) {
		super(properties);
		this.bow = bow;
	}

	/** Hangs a wreath on the door or wall that someone clicked. Doors that can be opened by hand want a sneak, or they open. */
	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		BlockPos on = context.getClickedPos();
		BlockState state = level.getBlockState(on);
		Direction side = context.getClickedFace();
		Player player = context.getPlayer();
		if (state.getBlock() instanceof DoorBlock) {
			if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
				on = on.above();
			}
			side = closedSide(state, side);
		}
		if (side == null || !Wreath.fits(level, on, side) || player != null && !player.mayUseItemAt(on, side, context.getItemInHand())) {
			return InteractionResult.FAIL;
		}
		if (Festive.wreath(level, on, side) != null) {
			return InteractionResult.FAIL;
		}
		if (level instanceof ServerLevel server) {
			Wreath wreath = new Wreath(server, on, side, bow, false);
			server.addFreshEntity(wreath);
			wreath.playSound(SoundEvents.AZALEA_LEAVES.placeSound().orElseThrow(), 1, 1);
			if (player instanceof ServerPlayer hung) {
				Festive.hung(hung, "wreath", state.getBlock() instanceof DoorBlock ? "door" : "wall", on);
			}
			context.getItemInHand().consume(1, player);
		}
		return InteractionResult.SUCCESS;
	}

	/** Which side of a closed door someone means who clicks it as it stands now, or null for its narrow edges. */
	static @Nullable Direction closedSide(BlockState door, Direction clicked) {
		if (!clicked.getAxis().isHorizontal()) {
			return null;
		}
		Direction side = !door.getValue(DoorBlock.OPEN) ? clicked
			: door.getValue(DoorBlock.HINGE) == net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT ? clicked.getClockWise() : clicked.getCounterClockWise();
		return side.getAxis() == door.getValue(DoorBlock.FACING).getAxis() ? side : null;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("livingseasons.festive.tip.wreath").withStyle(ChatFormatting.GRAY));
	}
}
