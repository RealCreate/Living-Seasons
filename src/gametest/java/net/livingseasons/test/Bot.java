package net.livingseasons.test;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Another player for tests: a real one for the server, with a connection that ends in a list instead of a wire. They
 * join, are saved, leave and come back like everyone, but do only what a test tells them. Use it on the server's thread.
 */
public final class Bot {
	private static final List<Bot> ALL = new ArrayList<>();

	static {
		ServerTickEvents.END_SERVER_TICK.register(server -> tickAll());
	}

	public final String name;
	/** What the server has told them. */
	public final List<String> told = new ArrayList<>();
	private EmbeddedChannel wire;
	private ServerPlayer first;

	private Bot(String name) {
		this.name = name;
	}

	public static Bot join(MinecraftServer server, String name) {
		Bot bot = new Bot(name);
		bot.join(server);
		return bot;
	}

	public void join(MinecraftServer server) {
		GameProfile profile = new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name);
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, cookie.clientInformation());
		ValueInput saved = server.getPlayerList().loadPlayerData(player.nameAndId())
			.map(tag -> (ValueInput) TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag)).orElse(null);
		if (saved != null) {
			ResourceKey<Level> where = saved.read("Dimension", Level.RESOURCE_KEY_CODEC).orElse(Level.OVERWORLD);
			ServerLevel level = server.getLevel(where);
			player.setServerLevel(level);
			player.load(saved);
		}
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		wire = new EmbeddedChannel(connection);
		first = player;
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		if (saved != null) {
			player.loadAndSpawnParentVehicle(saved);
		}
		player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		ALL.add(this);
	}

	/** They are another one after they died. */
	public ServerPlayer player() {
		return first.connection.player;
	}

	public void leave() {
		ALL.remove(this);
		player().connection.onDisconnect(new DisconnectionDetails(Component.literal("bye")));
	}

	public void respawn() {
		player().connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		player().connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
	}

	/** Tells the server that what they ride is here now, as their own game would. */
	public void steer(Vec3 to) {
		Entity mount = player().getRootVehicle();
		Vec3 was = mount.position();
		mount.setPos(to);
		ServerboundMoveVehiclePacket packet = ServerboundMoveVehiclePacket.fromEntity(mount);
		mount.setPos(was);
		player().connection.handleMoveVehicle(packet);
	}

	/** Every tick of the server. */
	private static void tickAll() {
		for (Bot bot : List.copyOf(ALL)) {
			bot.player().connection.tick();
			for (Object packet; (packet = bot.wire.readOutbound()) != null; ) {
				if (packet instanceof ClientboundKeepAlivePacket alive) {
					bot.player().connection.handleKeepAlive(new ServerboundKeepAlivePacket(alive.getId()));
				} else if (packet instanceof ClientboundPlayerPositionPacket moved) {
					bot.player().connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(
						moved.id(), bot.player().getX(), bot.player().getY(), bot.player().getZ(), bot.player().getYRot(), bot.player().getXRot()));
				} else if (packet instanceof ClientboundSystemChatPacket chat) {
					bot.told.add(chat.content().getString());
				}
			}
		}
	}
}
