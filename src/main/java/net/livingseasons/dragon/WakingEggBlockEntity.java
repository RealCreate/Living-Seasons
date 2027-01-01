package net.livingseasons.dragon;

import net.livingseasons.config.SeasonsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Counts the warm time of a waking egg, and keeps the dragon that went back into it. */
public class WakingEggBlockEntity extends BlockEntity {
	private int warm;
	private @Nullable DragonSoul soul;

	public WakingEggBlockEntity(BlockPos pos, BlockState state) {
		super(Dragons.EGG_ENTITY, pos, state);
	}

	void setSoul(DragonSoul soul) {
		this.soul = soul;
		setChanged();
	}

	/** How long it has to lie warm. A dragon that only comes back takes a quarter of that. */
	private int needed() {
		int ticks = Math.max(0, SeasonsConfig.INSTANCE.dragonHatchMinutes) * 1200;
		return soul == null ? ticks : ticks / 4;
	}

	static void tick(Level level, BlockPos pos, BlockState state, WakingEggBlockEntity egg) {
		if (level.getGameTime() % 20 != 0 || !(level instanceof ServerLevel server)) {
			return;
		}
		int cracks = state.getValue(WakingEggBlock.CRACKS);
		if (cracks == WakingEggBlock.READY) {
			if (level.getGameTime() % 60 == 0) {
				server.playSound(null, pos, SoundEvents.WARDEN_HEARTBEAT, SoundSource.BLOCKS, 1, 1.5f);
				server.sendParticles(new DustParticleOptions(state.getValue(WakingEggBlock.KIND).color, 1.2f), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 14, 0.4, 0.4, 0.4, 0);
			}
			return;
		}
		if (!WakingEggBlock.isWarm(level, pos)) {
			return;
		}
		egg.warm += 20;
		egg.setChanged();
		int now = egg.warm >= egg.needed() ? WakingEggBlock.READY : (int) (4L * egg.warm / egg.needed());
		if (now > cracks) {
			level.setBlockAndUpdate(pos, state.setValue(WakingEggBlock.CRACKS, now));
			server.playSound(null, pos, SoundEvents.SNIFFER_EGG_CRACK, SoundSource.BLOCKS, 1, 0.7f);
		}
	}

	/** Someone puts a hand on it: it hatches if it is ready, and otherwise tells how it is. */
	void touch(ServerPlayer player) {
		if (soul != null && !soul.owner().equals(player.getUUID())) {
			player.sendSystemMessage(Component.translatable("livingseasons.dragon.egg.not_yours", soul.ownerName()), true);
			return;
		}
		if (getBlockState().getValue(WakingEggBlock.CRACKS) == WakingEggBlock.READY || player.isCreative()) {
			hatch(player);
			return;
		}
		int minutes = Math.max(1, (needed() - warm + 1199) / 1200);
		player.sendSystemMessage(Component.translatable(WakingEggBlock.isWarm(player.level(), worldPosition) ? "livingseasons.dragon.egg.waking" : "livingseasons.dragon.egg.cold", minutes), true);
	}

	private void hatch(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos pos = worldPosition;
		Vec3 at = Vec3.atBottomCenterOf(pos);
		float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - at.z, player.getX() - at.x)) - 90;
		Species species = soul == null ? null : soul.wild().map(w -> Species.byName(w.split("/")[0])).orElse(null);
		Dragon dragon = Dragon.make(species == null ? Dragons.DRAGON : species.type(), level, at, yaw);
		if (dragon == null) {
			return;
		}
		DragonSoul back = soul;
		if (back != null) {
			dragon.take(back);
			dragon.setHealth(dragon.getMaxHealth());
			// A large dragon needs more room than its egg.
			Vec3 room = net.livingseasons.runes.Runestones.roomNear(level, pos, dragon);
			dragon.snapTo(room == null ? at.add(0, 0.1, 0) : room, yaw, 0);
		}
		level.removeBlock(pos, false);
		dragon.tame(player);
		if (!level.addFreshEntity(dragon)) {
			// Better the egg again than nothing.
			level.setBlockAndUpdate(pos, getBlockState());
			if (back != null && level.getBlockEntity(pos) instanceof WakingEggBlockEntity egg) {
				egg.setSoul(back);
			}
			return;
		}
		level.playSound(null, pos, SoundEvents.SNIFFER_EGG_HATCH, SoundSource.BLOCKS, 1.5f, 0.8f);
		level.playSound(null, pos, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.NEUTRAL, 0.6f, 1.9f);
		level.sendParticles(new DustParticleOptions(dragon.kind().color, 1.8f), at.x, at.y + 0.6, at.z, 70, 0.6, 0.6, 0.6, 0);
		level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.6, at.z, 30, 0.2, 0.2, 0.2, 0.1);
		if (back == null) {
			net.livingseasons.deeds.Deeds.add(player, "dragon_hatched", 1);
		}
		player.sendSystemMessage(back == null ? Component.translatable("livingseasons.dragon.egg.hatched")
			: Component.translatable("livingseasons.dragon.egg.back", dragon.getDisplayName()), false);
	}

	/** What you get when you break it: the plain egg, or the one with your dragon in it. */
	ItemStack item() {
		return soul == null ? new ItemStack(Items.DRAGON_EGG) : Dragons.egg(soul);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		warm = input.getIntOr("warm", 0);
		soul = input.read("soul", DragonSoul.CODEC).orElse(null);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt("warm", warm);
		output.storeNullable("soul", DragonSoul.CODEC, soul);
	}
}
