package net.livingseasons.danger;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.livingseasons.dragonarmor.Tempering;
import net.minecraft.util.Unit;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * The armor that mobs wear further out. It shows how strong they are but protects from nothing by itself, or a farm that
 * kills with fire or magma would slow down: what makes them tough is in {@link Fights}. It never drops by itself either.
 */
final class MobArmor {
	private static final TagKey<EntityType<?>> WEARS_ARMOR = TagKey.create(Registries.ENTITY_TYPE, LivingSeasons.id("wears_armor_further_out"));
	/** Set once a mob was given its armor, so that it does not get new pieces every time it loads. */
	private static final AttachmentType<Boolean> DRESSED = AttachmentRegistry.<Boolean>create(LivingSeasons.id("dressed"), b -> b.persistent(Codec.BOOL));
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final String[] PIECES = {"helmet", "chestplate", "leggings", "boots"};
	/** No leather: it keeps a skeleton from freezing into a stray, which some farms need. */
	private static final String[] MATERIALS = {"copper", "chainmail", "iron", "diamond", "netherite"};
	/** The danger level from which each material is worn. */
	private static final int[] FROM = {1, 3, 5, 9, 14};
	/** From here on it shines as if enchanted. */
	private static final int SHINES = 11;

	private MobArmor() {
	}

	static void init() {
		// Attachments have to be registered before the first world loads.
	}

	static void dress(Entity entity, ServerLevel level) {
		if (!Danger.on() || !(entity instanceof Mob mob) || !mob.is(WEARS_ARMOR) || mob.hasAttached(DRESSED) || mob.isNoAi() || mob.hasCustomName()) {
			return;
		}
		boolean marked = DragonMarks.mark(mob, level);
		int danger = Danger.level(level, mob.blockPosition());
		mob.setAttached(DRESSED, true);
		RandomSource random = mob.getRandom();
		if (danger == 0 || !marked && random.nextFloat() > 0.25f + 0.05f * danger) {
			return;
		}
		int best = 0;
		while (best + 1 < FROM.length && danger >= FROM[best + 1]) {
			best++;
		}
		// A marked mob wears less near home and always leaves some skin bare, so that the cracks show.
		float chance = marked ? 0.2f + 0.025f * danger : 0.35f + 0.04f * danger;
		int bare = marked ? random.nextInt(SLOTS.length) : -1;
		for (int i = 0; i < SLOTS.length; i++) {
			if (i == bare || !mob.getItemBySlot(SLOTS[i]).isEmpty() || random.nextFloat() > chance) {
				continue;
			}
			int material = best > 0 && random.nextFloat() < 0.3f ? best - 1 : best;
			ItemStack piece = piece(material, i);
			piece.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
			if (danger >= SHINES) {
				piece.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
			}
			if (SLOTS[i] == EquipmentSlot.HEAD) {
				// Nearly worn out: the sun still burns undead that it would burn without a helmet, a moment later.
				piece.setDamageValue(piece.getMaxDamage() - 5);
			}
			mob.setItemSlot(SLOTS[i], piece);
			mob.setDropChance(SLOTS[i], 0f);
		}
	}

	/** Whether this piece is only for show. */
	static boolean ours(ItemStack stack) {
		return !stack.isEmpty() && ItemAttributeModifiers.EMPTY.equals(stack.get(DataComponents.ATTRIBUTE_MODIFIERS));
	}

	private static ItemStack piece(int material, int slot) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(MATERIALS[material] + "_" + PIECES[slot])));
	}

	/** A real, used and enchanted copy of something this mob wears because of us, or nothing. */
	static ItemStack trophy(Mob mob, ServerLevel level, int danger, RandomSource random) {
		List<ItemStack> worn = new ArrayList<>();
		for (EquipmentSlot slot : SLOTS) {
			ItemStack s = mob.getItemBySlot(slot);
			if (ours(s)) {
				worn.add(s);
			}
		}
		if (worn.isEmpty()) {
			return ItemStack.EMPTY;
		}
		Item prize = worn.get(random.nextInt(worn.size())).getItem();
		String id = BuiltInRegistries.ITEM.getKey(prize).getPath();
		float rare = id.startsWith("netherite") ? 0.01f * Danger.worth(danger) : id.startsWith("diamond") ? 0.5f : 1f;
		if (random.nextFloat() > rare) {
			return ItemStack.EMPTY;
		}
		return used(prize, level, danger, random);
	}

	/** A piece from the hoard of a mob with the mark of a dragon: of the best that mobs wear at this level. */
	static ItemStack hoarded(ServerLevel level, int danger, RandomSource random) {
		return used(piece(danger >= FROM[4] ? 4 : 3, random.nextInt(PIECES.length)).getItem(), level, danger, random);
	}

	private static ItemStack used(Item item, ServerLevel level, int danger, RandomSource random) {
		ItemStack prize = EnchantmentHelper.enchantItem(random, new ItemStack(item), Math.min(39, 5 + danger * 3 / 2), level.registryAccess(),
			level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_RANDOM_LOOT));
		prize.setDamageValue((int) (prize.getMaxDamage() * (0.4f + 0.5f * random.nextFloat())));
		if (Tempering.netherite(prize)) {
			prize.set(Tempering.WON, Unit.INSTANCE);
		}
		return prize;
	}
}
