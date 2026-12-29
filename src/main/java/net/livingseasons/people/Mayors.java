package net.livingseasons.people;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every village has a mayor, a woman or a man, best one with a partner at their side. Whoever wants to live there asks them. The
 * office changes nothing about how the game treats a villager.
 */
public final class Mayors {
	/** 1 for a mayor and 2 for their partner. */
	public static final AttachmentType<Integer> OFFICE = AttachmentRegistry.<Integer>create(LivingSeasons.id("office"), b -> b
		.persistent(Codec.INT).syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
	public static final int MAYOR = 1, PARTNER = 2;

	private record Office(String town, UUID mayor, String name) {
		static final Codec<Office> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("town").forGetter(Office::town),
			UUIDUtil.CODEC.fieldOf("mayor").forGetter(Office::mayor),
			Codec.STRING.fieldOf("name").forGetter(Office::name)
		).apply(i, Office::new));
	}

	private static final AttachmentType<Map<String, Office>> BOOK = AttachmentRegistry.create(LivingSeasons.id("mayors"), b -> b.persistent(
		Office.CODEC.listOf().xmap(list -> {
			Map<String, Office> out = new LinkedHashMap<>();
			list.forEach(o -> out.put(o.town(), o));
			return out;
		}, map -> List.copyOf(map.values()))).initializer(LinkedHashMap::new));

	private Mayors() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 60 == 31) {
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					Town town = player.isAlive() ? Towns.at(player.level(), player.blockPosition()) : null;
					if (town != null && !book(server).containsKey(town.id())) {
						elect(player.level(), town);
					}
				}
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> leave(entity));
	}

	private static Map<String, Office> book(MinecraftServer server) {
		return server.overworld().getAttachedOrCreate(BOOK);
	}

	/** Someone dies or moves away. If it was the mayor, the village finds a new one. */
	static void leave(Entity entity) {
		if (!(entity instanceof Villager villager) || !villager.hasAttached(OFFICE) || !(villager.level() instanceof ServerLevel level)) {
			return;
		}
		boolean mayor = villager.getAttachedOrThrow(OFFICE) == MAYOR;
		villager.removeAttached(OFFICE);
		if (mayor) {
			MinecraftServer server = level.getServer();
			Map<String, Office> book = book(server);
			book.values().removeIf(o -> o.mayor().equals(villager.getUUID()));
			server.overworld().setAttached(BOOK, book);
			Person person = People.of(villager);
			if (person != null && person.partner().isPresent() && level.getEntity(person.partner().get()) instanceof Villager partner) {
				partner.removeAttached(OFFICE);
			}
		}
	}

	private static void elect(ServerLevel level, Town town) {
		BoundingBox land = Towns.land(level, town);
		if (land == null) {
			return;
		}
		// Those in the middle of the village first, and couples before all others.
		List<Villager> all = level.getEntitiesOfClass(Villager.class, AABB.of(land).inflate(10, 24, 10), v -> v.isAlive() && !v.isBaby() && People.of(v) != null
			&& !v.getVillagerData().profession().is(VillagerProfession.NITWIT) && Towns.at(level, v.blockPosition()) instanceof Town t && t.id().equals(town.id()));
		Villager mayor = all.stream().min(Comparator.<Villager>comparingInt(v -> partner(level, v) == null ? 1 : 0).thenComparingDouble(v -> v.blockPosition().distSqr(town.center()))).orElse(null);
		if (mayor == null) {
			return;
		}
		Villager partner = partner(level, mayor);
		// Of the two nobody can say who is better, so the village decides by itself.
		if (partner != null && (town.id().hashCode() & 1) == (People.of(mayor).woman() ? 0 : 1)) {
			Villager other = mayor;
			mayor = partner;
			partner = other;
		}
		mayor.setAttached(OFFICE, MAYOR);
		if (partner != null) {
			partner.setAttached(OFFICE, PARTNER);
		}
		Map<String, Office> book = book(level.getServer());
		book.put(town.id(), new Office(town.id(), mayor.getUUID(), People.of(mayor).fullName()));
		level.getServer().overworld().setAttached(BOOK, book);
	}

	private static @Nullable Villager partner(ServerLevel level, Villager villager) {
		Person person = People.of(villager);
		return person.partner().isPresent() && level.getEntity(person.partner().get()) instanceof Villager v && v.isAlive() ? v : null;
	}

	/** The name of a village's mayor, or empty while it has none. */
	static String name(MinecraftServer server, Town town) {
		Office office = book(server).get(town.id());
		return office == null ? "" : office.name();
	}

	static @Nullable Villager of(ServerLevel level, Town town) {
		Office office = book(level.getServer()).get(town.id());
		return office != null && level.getEntity(office.mayor()) instanceof Villager v && v.isAlive() ? v : null;
	}

	public static boolean isMayor(Entity entity) {
		return entity.getAttachedOrElse(OFFICE, 0) == MAYOR;
	}
}
