package net.livingseasons.danger;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.config.SeasonsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.WeakHashMap;

/** Starts everything that grows with distance, and tells players when they walk into more danger. */
public final class DangerZones {
	/** Seconds in a new place before it is told, so that walking along a border does not repeat it. */
	private static final int SETTLED = 3;

	private static final class Visit {
		int told;
		int seconds;
	}

	private static final Map<ServerPlayer, Visit> VISITS = new WeakHashMap<>();

	private DangerZones() {
	}

	public static void init() {
		MobArmor.init();
		DangerLoot.init();
		ServerEntityEvents.ENTITY_LOAD.register(MobArmor::dress);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Fights.clear();
			VISITS.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0 && Danger.on() && SeasonsConfig.INSTANCE.dangerMessages) {
				server.getPlayerList().getPlayers().forEach(DangerZones::tell);
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
			dispatcher.register(Commands.literal("danger").executes(c -> info(c.getSource()))));
	}

	private static void tell(ServerPlayer player) {
		int now = Danger.level(player.level(), player.blockPosition());
		Visit visit = VISITS.get(player);
		if (visit == null) {
			visit = new Visit();
			visit.told = now;
			VISITS.put(player, visit);
		}
		if (now == visit.told) {
			visit.seconds = 0;
		} else if (++visit.seconds >= SETTLED) {
			boolean up = now > visit.told;
			visit.told = now;
			visit.seconds = 0;
			player.sendOverlayMessage(now == 0 ? Component.literal("Home lands: mobs are as weak as they get").withStyle(ChatFormatting.GREEN)
				: Component.literal("Danger " + Danger.roman(now)).withStyle(color(now), ChatFormatting.BOLD)
					.append(Component.literal(up ? "  Stronger mobs, better loot" : "  Weaker mobs, plainer loot").withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))));
		}
	}

	private static ChatFormatting color(int danger) {
		return switch (Danger.tier(danger)) {
			case 0 -> ChatFormatting.GREEN;
			case 1 -> ChatFormatting.YELLOW;
			case 2 -> ChatFormatting.GOLD;
			case 3 -> ChatFormatting.RED;
			default -> ChatFormatting.DARK_RED;
		};
	}

	private static int info(CommandSourceStack source) {
		if (!Danger.on()) {
			source.sendSuccess(() -> Component.literal("Danger by distance is switched off."), false);
			return 0;
		}
		int danger = Danger.level(source.getLevel(), BlockPos.containing(source.getPosition()));
		source.sendSuccess(() -> Component.literal("Danger " + Danger.roman(danger)).withStyle(color(danger), ChatFormatting.BOLD)
			.append(Component.literal(String.format(java.util.Locale.ROOT, ": in a fight, mobs here take %.1f times as many hits and hit %.1f times as hard as at home.",
				Danger.toughness(danger), Danger.power(danger))).withStyle(s -> s.withColor(ChatFormatting.GRAY).withBold(false))), false);
		return danger;
	}
}
