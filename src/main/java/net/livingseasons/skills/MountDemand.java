package net.livingseasons.skills;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * What a proud mount asks of whoever wants to tame or ride it. Read from {@code data/<any>/livingseasons/mount_demands/*.json},
 * so that a mod with dragons, griffins or the like, or a data pack, can say what its animals want:
 * <pre>{"mount": "some_mod:griffin", "riding": 20, "strength": 15, "toughness": 10, "luck": 5}</pre>
 * The mount is an entity type or a #tag of them. A level left out is not asked for.
 */
public record MountDemand(String mount, int riding, int strength, int toughness, int luck) {
	private static final Codec<Integer> LEVEL = Codec.intRange(0, Skill.MAX_LEVEL);
	static final Codec<MountDemand> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("mount").validate(MountDemand::checkName).forGetter(MountDemand::mount),
		LEVEL.optionalFieldOf("riding", 0).forGetter(MountDemand::riding),
		LEVEL.optionalFieldOf("strength", 0).forGetter(MountDemand::strength),
		LEVEL.optionalFieldOf("toughness", 0).forGetter(MountDemand::toughness),
		LEVEL.optionalFieldOf("luck", 0).forGetter(MountDemand::luck)
	).apply(i, MountDemand::new));
	private static final List<Skill> WEAPONS = List.of(Skill.SWORDS, Skill.AXES, Skill.SPEARS, Skill.MACES, Skill.TRIDENTS, Skill.ARCHERY);

	private static List<MountDemand> all = List.of();

	static void init() {
		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(LivingSeasons.id("mount_demands"),
			new SimpleJsonResourceReloadListener<MountDemand>(CODEC, FileToIdConverter.json("livingseasons/mount_demands")) {
				@Override
				protected void apply(Map<Identifier, MountDemand> read, ResourceManager manager, ProfilerFiller profiler) {
					all = List.copyOf(read.values());
				}
			});
	}

	private static com.mojang.serialization.DataResult<String> checkName(String name) {
		return Identifier.tryParse(name.startsWith("#") ? name.substring(1) : name) != null
			? com.mojang.serialization.DataResult.success(name) : com.mojang.serialization.DataResult.error(() -> "Not an entity type or tag: " + name);
	}

	/** What this animal asks for, or null if anyone may ride it. Several that fit add up to the highest of each. */
	public static @Nullable MountDemand of(Entity mount) {
		if (all.isEmpty() || !SkillsConfig.INSTANCE.skills || !SkillsConfig.INSTANCE.mountDemands) {
			return null;
		}
		MountDemand found = null;
		for (MountDemand d : all) {
			if (d.fits(mount)) {
				found = found == null ? d : new MountDemand(d.mount, Math.max(d.riding, found.riding), Math.max(d.strength, found.strength),
					Math.max(d.toughness, found.toughness), Math.max(d.luck, found.luck));
			}
		}
		return found;
	}

	private boolean fits(Entity entity) {
		return mount.startsWith("#")
			? entity.is(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(mount.substring(1))))
			: Identifier.parse(mount).equals(EntityType.getKey(entity.getType()));
	}

	/** Prestige starts a skill again, but nobody forgets how to ride: the best level counts. */
	public boolean metBy(SkillData data) {
		for (Part part : Part.values()) {
			if (part.level(data) < part.need(this)) {
				return false;
			}
		}
		return true;
	}

	/** The weapon skill a player is best with, which is what counts as strength. */
	public static Skill bestWeapon(SkillData data) {
		Skill best = WEAPONS.getFirst();
		for (Skill s : WEAPONS) {
			if (data.bestLevel(s) > data.bestLevel(best)) {
				best = s;
			}
		}
		return best;
	}

	/** The four things a mount can ask for. */
	public enum Part {
		RIDING, STRENGTH, TOUGHNESS, LUCK;

		public int need(MountDemand demand) {
			return switch (this) {
				case RIDING -> demand.riding;
				case STRENGTH -> demand.strength;
				case TOUGHNESS -> demand.toughness;
				case LUCK -> demand.luck;
			};
		}

		public int level(SkillData data) {
			return data.bestLevel(skill(data));
		}

		/** Strength is the weapon you are best with. */
		public Skill skill(SkillData data) {
			return switch (this) {
				case RIDING -> Skill.RIDING;
				case TOUGHNESS -> Skill.TOUGHNESS;
				case LUCK -> Skill.LUCK;
				case STRENGTH -> bestWeapon(data);
			};
		}
	}

	private static final StreamCodec<ByteBuf, MountDemand> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.STRING_UTF8, MountDemand::mount,
		ByteBufCodecs.VAR_INT, MountDemand::riding,
		ByteBufCodecs.VAR_INT, MountDemand::strength,
		ByteBufCodecs.VAR_INT, MountDemand::toughness,
		ByteBufCodecs.VAR_INT, MountDemand::luck,
		MountDemand::new);

	/** Server to client: this animal turned you away. Your own levels are known there already. */
	public record Refused(Component name, MountDemand demand) implements CustomPacketPayload {
		public static final Type<Refused> TYPE = new Type<>(LivingSeasons.id("mount_refused"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Refused> CODEC = StreamCodec.composite(
			ComponentSerialization.STREAM_CODEC, Refused::name, STREAM_CODEC, Refused::demand, Refused::new);

		@Override
		public Type<Refused> type() {
			return TYPE;
		}
	}
}
