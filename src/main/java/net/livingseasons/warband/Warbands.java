package net.livingseasons.warband;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.compat.Compat;
import net.livingseasons.danger.Danger;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.story.Stories;
import net.livingseasons.together.Owed;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Decides when an army marches, and on whom. */
public final class Warbands {
	/** The game time of the next army for a player. */
	private static final AttachmentType<Long> NEXT = AttachmentRegistry.<Long>create(LivingSeasons.id("next_army"), b -> b.persistent(Codec.LONG).copyOnDeath());
	/** The chapter in which a player learns to beat an army. After it they come by themselves. */
	private static final int DRUMS = 5;
	/** Without the quest line they come from this day on. */
	private static final int FIRST_DAY = 10;
	private static final int APART = 200;

	private static final List<Warband> MARCHING = new ArrayList<>();
	/** When the quest line may send another one after a defeat. */
	private static final Map<UUID, Long> AGAIN = new HashMap<>();

	private Warbands() {
	}

	public static void init() {
		Owed.register("army", Warband::pay);
		FabricDefaultAttributeRegistry.register(Marauder.TYPE, Marauder.attributes());
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (Warband army : List.copyOf(MARCHING)) {
				army.tick();
				if (army.isOver()) {
					MARCHING.remove(army);
				}
			}
			if (BandConfig.INSTANCE.armies && server.getTickCount() % 100 == 0) {
				server.getPlayerList().getPlayers().forEach(Warbands::maybe);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			MARCHING.clear();
			AGAIN.clear();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !(source.getEntity() instanceof Marauder)
			|| !(entity instanceof AbstractVillager && !net.livingseasons.work.Work.isOnWatch(entity) || entity instanceof Marauder || entity instanceof Animal && !(entity instanceof OwnableEntity pet && pet.getOwnerReference() != null)));
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(Commands.literal("army").requires(Compat.operators())
			.then(Commands.literal("call").executes(c -> call(c.getSource(), false)).then(Commands.literal("warlord").executes(c -> call(c.getSource(), true))))
			.then(Commands.literal("stop").executes(c -> {
				int n = MARCHING.size();
				MARCHING.forEach(Warband::leave);
				return n;
			}))
			.then(Commands.literal("on").executes(c -> toggle(c.getSource(), true)))
			.then(Commands.literal("off").executes(c -> toggle(c.getSource(), false)))));
	}

	private static int toggle(CommandSourceStack source, boolean on) {
		BandConfig.INSTANCE.armies = on;
		BandConfig.INSTANCE.save();
		if (!on) {
			MARCHING.forEach(Warband::leave);
		}
		source.sendSuccess(() -> Component.translatable(on ? "livingseasons.army.on" : "livingseasons.army.off"), true);
		return 1;
	}

	private static int call(CommandSourceStack source, boolean warlord) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (of(player) != null) {
			source.sendFailure(Component.translatable("livingseasons.army.already"));
			return 0;
		}
		march(player, false, warlord);
		return 1;
	}

	/** The army that marches on this player, or near them. */
	public static @Nullable Warband of(ServerPlayer player) {
		for (Warband army : MARCHING) {
			if (!army.isOver() && (army.player().equals(player.getUUID()) || army.level() == player.level() && army.goal().closerThan(player.position(), APART))) {
				return army;
			}
		}
		return null;
	}

	private static Warband march(ServerPlayer player, boolean story, boolean warlord) {
		Town town = Towns.at(player.level(), player.blockPosition());
		Clan clan = SeasonClock.isActive() ? Clan.of(SeasonClock.season()) : Clan.values()[player.getRandom().nextInt(4)];
		Warband army = new Warband(player, town != null && (story || Villages.standing(player, town).atLeast(Standing.FRIEND)) ? town : null, clan, story, warlord);
		MARCHING.add(army);
		// Friends who are here fight in this one. Without this each of them would bring another army right after it.
		for (ServerPlayer friend : player.level().getPlayers(p -> p.position().closerThan(player.position(), APART) && p.hasAttached(NEXT))) {
			later(friend, player.level().getGameTime());
		}
		return army;
	}

	/** Whether a player is somewhere an army can get to, and wide awake. */
	private static boolean isReady(ServerPlayer player) {
		ServerLevel level = player.level();
		return level.dimension() == Level.OVERWORLD && level.getDifficulty() != Difficulty.PEACEFUL && player.isAlive() && player.gameMode.isSurvival() && !player.isFallFlying()
			&& player.getY() > level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ()) - 8 && level.getRaidAt(player.blockPosition()) == null
			&& net.minecraft.util.Util.getMillis() - player.getLastActionTime() < 60000 && of(player) == null;
	}

	private static void maybe(ServerPlayer player) {
		if (!player.gameMode.isSurvival()) {
			return;
		}
		boolean ready = BandConfig.INSTANCE.story ? Stories.chaptersDone(player) >= DRUMS : player.level().getServer().overworld().getOverworldClockTime() >= FIRST_DAY * 24000L;
		if (!ready) {
			return;
		}
		long now = player.level().getGameTime();
		Long next = player.getAttached(NEXT);
		if (next == null || next > now + 3L * BandConfig.INSTANCE.armyDays * 24000) {
			later(player, now);
		} else if (now >= next && isReady(player)) {
			later(player, now);
			march(player, false, false);
		}
	}

	private static void later(ServerPlayer player, long now) {
		player.setAttached(NEXT, now + (long) (BandConfig.INSTANCE.armyDays * 24000L * (0.7 + 0.6 * player.getRandom().nextDouble())));
	}

	/** The quest line waits for an army. The first one comes to a village, the warlord to anyone far enough out. */
	public static void forStory(ServerPlayer player, int danger) {
		long now = player.level().getGameTime();
		if (!isReady(player) || AGAIN.getOrDefault(player.getUUID(), 0L) > now) {
			return;
		}
		boolean warlord = danger > 0;
		if (warlord ? Danger.on() && Danger.level(player.level(), player.blockPosition()) < danger : Towns.at(player.level(), player.blockPosition()) == null) {
			return;
		}
		AGAIN.put(player.getUUID(), now + 9600);
		march(player, true, warlord);
	}
}
