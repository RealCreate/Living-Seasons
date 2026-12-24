package net.livingseasons.dragonarmor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

/**
 * What has been grafted onto a piece of armor. It sits on the item beside its runes and its name. The armor underneath stays
 * what it was, so a diamond piece can still become netherite and keeps its scales.
 *
 * @param scales level of the scales, 0 to 3
 * @param wings  whether dragon wings grow from it (chestplates only)
 * @param shards level of the shards on the wings, 0 to 3
 */
public record DragonGear(int scales, boolean wings, int shards) {
	public static final int MAX = 3;
	public static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	public static final DragonGear NONE = new DragonGear(0, false, 0);
	public static final Codec<DragonGear> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(0, MAX).fieldOf("scales").forGetter(DragonGear::scales),
		Codec.BOOL.optionalFieldOf("wings", false).forGetter(DragonGear::wings),
		Codec.intRange(0, MAX).optionalFieldOf("shards", 0).forGetter(DragonGear::shards)
	).apply(i, DragonGear::new));
	public static final StreamCodec<ByteBuf, DragonGear> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, DragonGear::scales, ByteBufCodecs.BOOL, DragonGear::wings, ByteBufCodecs.VAR_INT, DragonGear::shards, DragonGear::new);

	public static DragonGear of(ItemStack stack) {
		return stack.getOrDefault(DragonArmor.GEAR, NONE);
	}

	/** The tier of a piece of armor: 1 to 3 for scales of the Ender Dragon, 4 with all seven kinds, 5 with those of the elder dragon. */
	public static int tier(ItemStack stack) {
		DragonEssence essence = DragonEssence.of(stack);
		return essence.elder() ? 5 : essence.whole() ? 4 : of(stack).scales();
	}

	/** Where a piece of armor is worn, or null if scales can't go on this item. Wings of their own, such as the elytra, take none. */
	public static @Nullable EquipmentSlot slot(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		return equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR && stack.getCount() == 1 && stack.has(DataComponents.MAX_DAMAGE)
			&& (!stack.has(DataComponents.GLIDER) || of(stack).wings()) ? equippable.slot() : null;
	}
}
