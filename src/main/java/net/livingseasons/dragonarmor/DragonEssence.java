package net.livingseasons.dragonarmor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the dragons that players raise have given to a piece of gear. On armor these are scales, one of each kind at most, and
 * above them the scales of the elder dragon. On tools and weapons it is the dust of each kind, from I to III, and above all
 * seven of them the scales of the elder dragon as well.
 *
 * @param packed two bits for each kind of dragon, in the order of {@link DragonKind}
 * @param elder  whether it has the scales of the elder dragon
 */
public record DragonEssence(int packed, boolean elder) {
	/** How far the dust of one kind goes on a tool. */
	public static final int MAX = 3;
	public static final DragonEssence NONE = new DragonEssence(0, false);
	public static final Codec<DragonEssence> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(DragonKind.CODEC, Codec.intRange(1, MAX)).optionalFieldOf("kinds", Map.of()).forGetter(DragonEssence::levels),
		Codec.BOOL.optionalFieldOf("elder", false).forGetter(DragonEssence::elder)
	).apply(i, DragonEssence::from));
	public static final StreamCodec<ByteBuf, DragonEssence> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, DragonEssence::packed, ByteBufCodecs.BOOL, DragonEssence::elder, DragonEssence::new);

	private static DragonEssence from(Map<DragonKind, Integer> levels, boolean elder) {
		DragonEssence e = new DragonEssence(0, elder);
		for (var entry : levels.entrySet()) {
			e = e.with(entry.getKey(), entry.getValue());
		}
		return e;
	}

	private Map<DragonKind, Integer> levels() {
		Map<DragonKind, Integer> out = new LinkedHashMap<>();
		kinds().forEach(k -> out.put(k, level(k)));
		return out;
	}

	public static DragonEssence of(ItemStack stack) {
		return stack.getOrDefault(DragonArmor.ESSENCE, NONE);
	}

	public int level(DragonKind kind) {
		return packed >> kind.ordinal() * 2 & 3;
	}

	public boolean has(DragonKind kind) {
		return level(kind) > 0;
	}

	public DragonEssence with(DragonKind kind, int level) {
		int at = kind.ordinal() * 2;
		return new DragonEssence(packed & ~(3 << at) | (level & 3) << at, elder);
	}

	public List<DragonKind> kinds() {
		List<DragonKind> out = new ArrayList<>();
		for (DragonKind kind : DragonKind.values()) {
			if (has(kind)) {
				out.add(kind);
			}
		}
		return out;
	}

	public int size() {
		int n = 0;
		for (int rest = packed; rest != 0; rest >>= 2) {
			n += (rest & 3) != 0 ? 1 : 0;
		}
		return n;
	}

	/** All seven kinds. */
	public boolean whole() {
		return size() == DragonKind.values().length;
	}

	/** All seven kinds as far as they go on a tool. */
	public boolean mastered() {
		for (DragonKind kind : DragonKind.values()) {
			if (level(kind) < MAX) {
				return false;
			}
		}
		return true;
	}

	public boolean isEmpty() {
		return packed == 0 && !elder;
	}

	/** The two kinds that are forged together on a tool, or null if it does not have exactly two. */
	public @Nullable String fusion() {
		List<DragonKind> kinds = kinds();
		return kinds.size() == 2 ? kinds.get(0).getSerializedName() + "_" + kinds.get(1).getSerializedName() : null;
	}

	// --- What someone wears ---

	/** On how many pieces of armor someone wears scales of this kind. */
	public static int worn(LivingEntity entity, DragonKind kind) {
		int n = 0;
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			n += of(entity.getItemBySlot(slot)).has(kind) ? 1 : 0;
		}
		return n;
	}

	/** On how many pieces of armor someone wears the scales of the elder dragon. */
	public static int elders(LivingEntity entity) {
		int n = 0;
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			n += of(entity.getItemBySlot(slot)).elder() ? 1 : 0;
		}
		return n;
	}
}
