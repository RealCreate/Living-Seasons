package net.livingseasons.chat;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.commands.Commands;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Arrays;
import java.util.Locale;

/** The color of each player's name. They pick it beside the chat or with /namecolor, the server keeps it, and everyone sees it. */
public final class NameColors {
	/** What there is to choose from. Kept by name, so more can be added anywhere. */
	public enum Shade {
		WHITE(0xFFFFFF), SILVER(0xB4BCC8), CREAM(0xF5E2B0), GOLD(0xFFC83C), ORANGE(0xFF9A3C), RED(0xFF5C50), ROSE(0xFF8FA8), PINK(0xFF7AD9),
		PURPLE(0xC07CFF), INDIGO(0x8C94FF), BLUE(0x55A0FF), SKY(0x7FD8FF), TEAL(0x3CD8C0), GREEN(0x5CD860), LIME(0xB4F050), SAND(0xD8AC78);

		public final int color;

		Shade(int color) {
			this.color = color;
		}

		public String id() {
			return name().toLowerCase(Locale.ROOT);
		}

		public Component title() {
			return Component.translatable("livingseasons.name_color." + id());
		}

		static Shade of(String id) {
			return Arrays.stream(values()).filter(s -> s.id().equals(id)).findFirst().orElse(WHITE);
		}
	}

	public static final AttachmentType<Shade> SHADE = AttachmentRegistry.create(LivingSeasons.id("name_color"), b -> b.persistent(Codec.STRING.xmap(Shade::of, Shade::id)).copyOnDeath()
		.syncWith(ByteBufCodecs.stringUtf8(32).map(Shade::of, Shade::id), AttachmentSyncPredicate.all()));

	/** Client to server: I would like this one. */
	public record Choose(Shade shade) implements CustomPacketPayload {
		public static final Type<Choose> TYPE = new Type<>(LivingSeasons.id("name_color"));
		public static final StreamCodec<FriendlyByteBuf, Choose> CODEC = CustomPacketPayload.codec((p, buf) -> buf.writeUtf(p.shade.id(), 32), buf -> new Choose(Shade.of(buf.readUtf(32))));

		@Override
		public Type<Choose> type() {
			return TYPE;
		}
	}

	private NameColors() {
	}

	public static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (payload, context) -> choose(context.player(), payload.shade()));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> {
			var command = Commands.literal("namecolor");
			for (Shade shade : Shade.values()) {
				command.then(Commands.literal(shade.id()).executes(c -> {
					ServerPlayer player = c.getSource().getPlayerOrException();
					choose(player, shade);
					c.getSource().sendSuccess(() -> Component.translatable("livingseasons.name_color.done", player.getDisplayName()), false);
					return 1;
				}));
			}
			dispatcher.register(command);
		});
	}

	/** What a player chose, or white. */
	public static Shade of(Player player) {
		return player.getAttachedOrElse(SHADE, Shade.WHITE);
	}

	private static void choose(ServerPlayer player, Shade shade) {
		if (of(player) == shade) {
			return;
		}
		if (shade == Shade.WHITE) {
			player.removeAttached(SHADE);
		} else {
			player.setAttached(SHADE, shade);
			Deeds.event(player, "name_color", shade.id(), 1);
		}
		// The list of players (Tab) keeps the names that it was sent.
		net.livingseasons.paths.Paths.showTitle(player);
	}
}
