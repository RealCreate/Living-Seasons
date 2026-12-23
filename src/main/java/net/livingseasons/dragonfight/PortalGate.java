package net.livingseasons.dragonfight;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.MountDemand;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The End portal: anyone may fill its frames, but the last eye settles only for someone skilled enough. */
public final class PortalGate {
	private static final int FRAMES = 12;

	/** The levels a portal asks for, 0 for one it does not ask for. */
	public record Demand(int strength, int toughness, int exploration, int enchanting) implements CustomPacketPayload {
		public static final Type<Demand> TYPE = new Type<>(LivingSeasons.id("portal_refused"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Demand> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Demand::strength,
			ByteBufCodecs.VAR_INT, Demand::toughness,
			ByteBufCodecs.VAR_INT, Demand::exploration,
			ByteBufCodecs.VAR_INT, Demand::enchanting,
			Demand::new);

		/** Prestige starts a skill again, but the best level it ever had counts. */
		public boolean metBy(SkillData data) {
			return data.bestLevel(MountDemand.bestWeapon(data)) >= strength && data.bestLevel(Skill.TOUGHNESS) >= toughness
				&& data.bestLevel(Skill.EXPLORATION) >= exploration && data.bestLevel(Skill.ENCHANTING) >= enchanting;
		}

		@Override
		public Type<Demand> type() {
			return TYPE;
		}
	}

	private PortalGate() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Demand.TYPE, Demand.CODEC);
	}

	public static Demand demand() {
		DragonFightConfig c = DragonFightConfig.INSTANCE;
		return new Demand(c.portalStrength, c.portalToughness, c.portalExploration, c.portalEnchanting);
	}

	/**
	 * A player is about to put an eye into an empty frame. Whoever is not skilled enough sees from the first eye on what the
	 * portal asks for, but only the last eye is refused.
	 */
	public static boolean mayPlace(ServerPlayer player, BlockPos pos) {
		if (!DragonFightConfig.INSTANCE.portalAsksForSkills || !SkillsConfig.INSTANCE.skills || player.isCreative()) {
			return true;
		}
		Demand demand = demand();
		if (demand.metBy(Skills.data(player))) {
			return true;
		}
		ServerPlayNetworking.send(player, demand);
		ServerLevel level = player.level();
		if (!isLast(level, pos)) {
			return true;
		}
		player.sendSystemMessage(Component.translatable("livingseasons.portal.refused").withStyle(ChatFormatting.LIGHT_PURPLE), true);
		level.playSound(null, pos, SoundEvents.ENDER_EYE_DEATH, SoundSource.BLOCKS, 1f, 0.6f);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 25, 0.15, 0.1, 0.15, 0.05);
		return false;
	}

	/** Whether all other frames of this portal have their eye. */
	private static boolean isLast(ServerLevel level, BlockPos pos) {
		int filled = 0;
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 0, 4))) {
			BlockState state = level.getBlockState(p);
			if (state.is(Blocks.END_PORTAL_FRAME) && state.getValue(EndPortalFrameBlock.HAS_EYE)) {
				filled++;
			}
		}
		return filled >= FRAMES - 1;
	}
}
