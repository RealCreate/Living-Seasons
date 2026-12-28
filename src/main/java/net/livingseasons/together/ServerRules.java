package net.livingseasons.together;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.band.BandConfig;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.net.RulesPayload;
import net.livingseasons.skills.SkillsConfig;
import org.jspecify.annotations.Nullable;

/**
 * On a server its settings count, not those in the files of each player. Without this a book would show the costs and
 * levels of one's own game, and the server would then say no.
 */
public final class ServerRules {
	private static final Gson GSON = new Gson();

	private record All(SeasonsConfig.Rules seasons, SkillsConfig skills, RuneConfig runes, DragonConfig dragons, BandConfig bands) {
		static All now() {
			return new All(SeasonsConfig.INSTANCE.rules(), SkillsConfig.INSTANCE, RuneConfig.INSTANCE, DragonConfig.INSTANCE, BandConfig.INSTANCE);
		}
	}

	/** The player's own settings while they are on a server. */
	private static @Nullable All own;

	private ServerRules() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(RulesPayload.TYPE, RulesPayload.CODEC);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sender.sendPacket(new RulesPayload(GSON.toJson(All.now()))));
	}

	/** In a player's game: the rules of the server that it has just joined. */
	public static void follow(String json) {
		try {
			All theirs = GSON.fromJson(json, All.class);
			if (theirs == null || theirs.seasons == null || theirs.skills == null || theirs.runes == null || theirs.dragons == null || theirs.bands == null) {
				return;
			}
			if (own == null) {
				own = All.now();
			}
			SeasonsConfig.INSTANCE.follow(theirs.seasons);
			use(theirs);
		} catch (RuntimeException e) {
			LivingSeasons.LOGGER.warn("Could not read the settings of the server", e);
		}
	}

	/** In a player's game: back to their own settings. */
	public static void leave() {
		if (own != null) {
			SeasonsConfig.INSTANCE.follow(null);
			use(own);
			own = null;
		}
	}

	private static void use(All all) {
		SkillsConfig.INSTANCE = all.skills;
		RuneConfig.INSTANCE = all.runes;
		DragonConfig.INSTANCE = all.dragons;
		BandConfig.INSTANCE = all.bands;
	}
}
