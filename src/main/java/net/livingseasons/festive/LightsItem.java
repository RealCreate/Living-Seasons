package net.livingseasons.festive;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** A string of lights. The first click sets one end, the second the other. */
public class LightsItem extends Item {
	/** How long a string is at most, in blocks. */
	public static final int REACH = 24;

	private record Start(ResourceKey<Level> dimension, BlockPos on, Vec3 hook, LightsItem kind) {
	}

	/** Who has set one end and not yet the other. */
	private static final Map<UUID, Start> STARTS = new HashMap<>();

	private final boolean colored;

	public LightsItem(boolean colored, Properties properties) {
		super(properties);
		this.colored = colored;
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		BlockPos on = context.getClickedPos();
		BlockState state = context.getLevel().getBlockState(on);
		if (context.getPlayer() == null || !context.getPlayer().mayUseItemAt(on, context.getClickedFace(), context.getItemInHand())) {
			return InteractionResult.FAIL;
		}
		if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
			return InteractionResult.SUCCESS;
		}
		if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock) {
			say(player, "moves");
			return InteractionResult.FAIL;
		}
		Vec3 hook = context.getClickLocation().add(context.getClickedFace().getUnitVec3().scale(0.04));
		Start start = STARTS.get(player.getUUID());
		if (start == null || start.dimension != level.dimension() || start.kind != this || !level.isLoaded(start.on) || level.getBlockState(start.on).getShape(level, start.on).isEmpty()) {
			STARTS.put(player.getUUID(), new Start(level.dimension(), on, hook, this));
			level.playSound(null, on, SoundEvents.LEAD_TIED, SoundSource.BLOCKS, 0.7f, 1.4f);
			say(player, "start");
			return InteractionResult.SUCCESS;
		}
		double far = start.hook.distanceTo(hook);
		if (far > REACH || far < 0.5) {
			say(player, far < 0.5 ? "short" : "long");
			return InteractionResult.FAIL;
		}
		STARTS.remove(player.getUUID());
		level.addFreshEntity(new LightString(level, start.on, start.hook, hook, colored, true));
		level.addFreshEntity(new LightString(level, on, hook, start.hook, colored, false));
		level.playSound(null, on, SoundEvents.LEAD_TIED, SoundSource.BLOCKS, 1, 1.6f);
		Festive.hung(player, "lights", colored ? "colored" : "warm", on);
		context.getItemInHand().consume(1, player);
		return InteractionResult.SUCCESS;
	}

	private static void say(ServerPlayer player, String what) {
		player.sendOverlayMessage(Component.translatable("livingseasons.festive.say." + what, REACH));
	}

	/** Sparks at the end that is set, for whoever holds the rest. Putting the lights away forgets it. */
	static void tick(ServerPlayer player) {
		Start start = STARTS.get(player.getUUID());
		if (start == null) {
			return;
		}
		if (start.dimension != player.level().dimension() || !player.isHolding(start.kind) || start.hook.distanceTo(player.position()) > REACH * 2) {
			STARTS.remove(player.getUUID());
			return;
		}
		player.level().sendParticles(player, net.minecraft.core.particles.ParticleTypes.WAX_ON, false, false, start.hook.x, start.hook.y, start.hook.z, 2, 0.05, 0.05, 0.05, 0);
	}

	static void forget(UUID player) {
		STARTS.remove(player);
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		lines.accept(Component.translatable("livingseasons.festive.tip.lights", REACH).withStyle(ChatFormatting.GRAY));
	}
}
