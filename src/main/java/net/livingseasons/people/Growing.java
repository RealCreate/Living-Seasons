package net.livingseasons.people;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.Growth.Built;
import net.livingseasons.people.Growth.Wants;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.work.BuildPayloads.GrowAsk;
import net.livingseasons.work.BuildPayloads.GrowPage;
import net.livingseasons.work.Work;
import net.livingseasons.worldgen.villages.Blueprint.Model;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The page on which players see how their village grows, draw its border and take the next step. */
public final class Growing {
	/** Who sees the border in the world, and until when. */
	private static final Map<ServerPlayer, Long> SHOWN = new HashMap<>();

	private Growing() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(GrowPage.TYPE, GrowPage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(GrowAsk.TYPE, GrowAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(GrowAsk.TYPE, (payload, context) -> asked(context.player(), payload));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 10 == 0) {
				SHOWN.entrySet().removeIf(e -> e.getKey().isRemoved() || e.getValue() < e.getKey().level().getGameTime());
				SHOWN.keySet().forEach(Growing::sparks);
			}
		});
	}

	private static int mood(MinecraftServer server, String town) {
		List<Villager> people = HomeVillages.people(server, town);
		return (int) Math.round(people.stream().mapToInt(v -> People.of(v).mood()).average().orElse(0));
	}

	private static void asked(ServerPlayer player, GrowAsk ask) {
		MinecraftServer server = player.level().getServer();
		HomeVillages.Residence lives = HomeVillages.of(player);
		Town town = lives == null || !player.isAlive() ? null : Towns.get(server, lives.town());
		Growth growth = town == null ? null : Growth.of(server, town.id());
		ServerLevel level = growth == null ? null : server.getLevel(town.dimension());
		if (level == null) {
			return;
		}
		switch (ask.wish()) {
			case BORDER -> {
				int most = 1000;
				BlockPos c = town.center();
				BoundingBox wish = new BoundingBox(Math.clamp(Math.min(ask.minX(), ask.maxX()), c.getX() - most, c.getX() + most), 0, Math.clamp(Math.min(ask.minZ(), ask.maxZ()), c.getZ() - most, c.getZ() + most),
					Math.clamp(Math.max(ask.minX(), ask.maxX()), c.getX() - most, c.getX() + most), 0, Math.clamp(Math.max(ask.minZ(), ask.maxZ()), c.getZ() - most, c.getZ() + most));
				BoundingBox before = growth.border();
				growth = growth.redraw(server, wish);
				if (!before.equals(growth.border())) {
					Deeds.event(player, "build", "border", 1);
				}
			}
			case UP -> {
				if (page(level, town, growth, false).isReady() || player.isCreative() && growth.wants() != null) {
					growth = growth.up(server);
					celebrate(level, town, growth);
				}
			}
			case SHOW -> {
				SHOWN.put(player, level.getGameTime() + 600);
				return;
			}
			default -> {
			}
		}
		if (ServerPlayNetworking.canSend(player, GrowPage.TYPE)) {
			ServerPlayNetworking.send(player, page(level, town, growth, true));
		}
	}

	private static void celebrate(ServerLevel level, Town town, Growth growth) {
		String step = growth.step().name().toLowerCase(java.util.Locale.ROOT);
		for (ServerPlayer player : HomeVillages.residents(level.getServer(), town.id())) {
			player.sendSystemMessage(Component.translatable("livingseasons.grow.done", town.name(), Component.translatable(growth.step().key())).withStyle(ChatFormatting.GOLD));
			player.playSound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1);
			Deeds.event(player, "grown", step, 1);
		}
		for (Villager v : HomeVillages.people(level.getServer(), town.id())) {
			People.cheer(v, 10);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY(1.2), v.getZ(), 6, 0.4, 0.3, 0.4, 0);
		}
		level.playSound(null, town.center(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 3, 0.9f);
	}

	public static GrowPage page(ServerLevel level, Town town, Growth growth, boolean map) {
		Wants wants = growth.wants();
		Set<Model> has = growth.has(level, town);
		List<BoundingBox> houses = new ArrayList<>(growth.built().stream().map(Built::box).toList());
		int built = houses.size();
		if (map) {
			houses.addAll(Towns.buildings(level, town));
		}
		BoundingBox border = growth.border();
		int size = GrowPage.SIZE, scale = Math.max(1, (Math.max(growth.widest(true), growth.widest(false)) + 48 + size - 1) / size);
		int x = border.getCenter().getX() - size / 2 * scale, z = border.getCenter().getZ() - size / 2 * scale;
		return new GrowPage(town.name(), growth.step(), Towns.homes(level, town), wants == null ? 0 : wants.homes(), mood(level.getServer(), town.id()), wants == null ? 0 : wants.mood(),
			wants == null ? List.of() : wants.models().stream().map(m -> new GrowPage.Need(m, has.contains(m))).toList(), border, growth.least(), growth.widest(true), growth.widest(false),
			houses, built, map ? Work.sites(level.getServer(), town.id()) : List.of(), x, z, scale, map ? land(level, x, z, scale) : new byte[0]);
	}

	/** The land from above, as on a map. Land that isn't loaded stays blank. */
	private static byte[] land(ServerLevel level, int left, int top, int scale) {
		int size = GrowPage.SIZE;
		byte[] out = new byte[size * size];
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int i = 0; i < size; i++) {
			int before = Integer.MIN_VALUE;
			for (int j = 0; j < size; j++) {
				int x = left + i * scale + scale / 2, z = top + j * scale + scale / 2;
				LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
				if (chunk == null) {
					before = Integer.MIN_VALUE;
					continue;
				}
				int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
				BlockState state = chunk.getBlockState(p.set(x, y, z));
				while (state.getMapColor(level, p) == MapColor.NONE && y > level.getMinY()) {
					state = chunk.getBlockState(p.setY(--y));
				}
				MapColor color = state.getFluidState().isEmpty() ? state.getMapColor(level, p) : state.getFluidState().createLegacyBlock().getMapColor(level, p);
				MapColor.Brightness light = before == Integer.MIN_VALUE || Math.abs(y - before) < 1 ? MapColor.Brightness.NORMAL : y > before ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
				out[j * size + i] = color.getPackedId(light);
				before = y;
			}
		}
		return out;
	}

	/** Sparks along the border, where the player is close enough to see them. */
	private static void sparks(ServerPlayer player) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		Growth growth = lives == null ? null : Growth.of(player.level().getServer(), lives.town());
		if (growth == null || growth.dimension() != player.level().dimension()) {
			return;
		}
		BoundingBox b = growth.border();
		for (int i = -48; i <= 48; i += 2) {
			int x = player.getBlockX() + i, z = player.getBlockZ() + i;
			if (x >= b.minX() && x <= b.maxX()) {
				spark(player, x, b.minZ());
				spark(player, x, b.maxZ() + 1);
			}
			if (z >= b.minZ() && z <= b.maxZ()) {
				spark(player, b.minX(), z);
				spark(player, b.maxX() + 1, z);
			}
		}
	}

	private static void spark(ServerPlayer player, int x, int z) {
		if (Math.hypot(player.getX() - x, player.getZ() - z) < 56 && player.level().isLoaded(new BlockPos(x, player.getBlockY(), z))) {
			double y = player.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			for (int up = 0; up < 3; up++) {
				player.level().sendParticles(player, new DustParticleOptions(0xF2C14E, 1.4f), true, true, x, y + 0.4 + up * 0.7, z, 1, 0, 0.1, 0, 0);
			}
		}
	}
}
