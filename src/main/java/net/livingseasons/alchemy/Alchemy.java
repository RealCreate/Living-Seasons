package net.livingseasons.alchemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Perk;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.SkillsConfig;
import net.livingseasons.skills.Trial;
import net.livingseasons.skills.Upgrade;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Alchemy skill. A brewing stand remembers who put its ingredients in by hand, and how many of them are left. Each of
 * those brews is that player's work: it gives XP and uses their perks. Whatever a hopper brings in belongs to nobody, so a
 * brewing machine runs exactly as it does without this mod.
 */
public final class Alchemy {
	/** @param left how many of the ingredients in the stand were put in by hand */
	private record Work(UUID brewer, int left) {
		static final Codec<Work> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("brewer").forGetter(Work::brewer),
			Codec.INT.fieldOf("left").forGetter(Work::left)
		).apply(i, Work::new));
	}

	private static final AttachmentType<Work> WORK = AttachmentRegistry.createPersistent(LivingSeasons.id("brewer"), Work.CODEC);

	private static final int INGREDIENT = 3;
	/** What {@link Trial.Event#distance} says about a brew. */
	private static final int BASE = 0;
	private static final int NEW_EFFECT = 1;
	private static final int IMPROVED = 2;

	private Alchemy() {
	}

	public static void init() {
		// Loads the class, which registers the attachment before any world is read.
	}

	/**
	 * The best Alchemy level this player ever reached, for things that ask for one. A prestige never locks anything again,
	 * and with skills turned off nothing is locked.
	 */
	public static int level(Player player) {
		return SkillsConfig.INSTANCE.skills ? Skills.data(player).bestLevel(Skill.ALCHEMY) : Skill.MAX_LEVEL;
	}

	/** Who put the ingredient in that the stand uses next. Null for one that a hopper brought, or if that player is not online. */
	public static @Nullable ServerPlayer brewer(BrewingStandBlockEntity stand) {
		Work work = stand.getAttached(WORK);
		if (work == null || work.left <= 0 || stand.getItem(INGREDIENT).isEmpty() || !(stand.getLevel() instanceof ServerLevel level)) {
			return null;
		}
		return level.getServer().getPlayerList().getPlayer(work.brewer);
	}

	/** A player clicked in the stand's window. What was added to the ingredients is theirs. */
	public static void clicked(ServerPlayer player, BrewingStandBlockEntity stand, ItemStack before) {
		ItemStack now = stand.getItem(INGREDIENT);
		boolean same = ItemStack.isSameItemSameComponents(before, now);
		int added = now.getCount() - (same ? before.getCount() : 0);
		Work work = stand.getAttached(WORK);
		int left = work == null || !same ? 0 : work.left;
		if (added > 0) {
			stand.setAttached(WORK, new Work(player.getUUID(), Math.min(now.getCount(), left + added)));
		} else if (work != null && (added < 0 || !same)) {
			keep(stand, work, Math.min(now.getCount(), left));
		}
	}

	private static void keep(BrewingStandBlockEntity stand, Work work, int left) {
		if (left > 0) {
			stand.setAttached(WORK, new Work(work.brewer, left));
		} else {
			stand.removeAttached(WORK);
		}
	}

	/** Quick Boil: how long this brew takes. */
	public static double brewTime(BrewingStandBlockEntity stand, double ticks) {
		ServerPlayer player = skilled(stand);
		return player != null && Skills.data(player).has(Perk.QUICK_BOIL) ? ticks / 2 : ticks;
	}

	private static @Nullable ServerPlayer skilled(BrewingStandBlockEntity stand) {
		return SkillsConfig.INSTANCE.skills ? brewer(stand) : null;
	}

	/** The stand as it was just before a brew. */
	public static List<ItemStack> look(BrewingStandBlockEntity stand) {
		List<ItemStack> items = new ArrayList<>();
		for (int slot = 0; slot <= INGREDIENT; slot++) {
			items.add(stand.getItem(slot).copy());
		}
		return items;
	}

	/** A brew is done. */
	public static void brewed(ServerLevel level, BlockPos pos, BrewingStandBlockEntity stand, List<ItemStack> before, @Nullable ServerPlayer player) {
		Work work = stand.getAttached(WORK);
		boolean saved = false;
		if (player != null) {
			SkillData data = Skills.data(player);
			int xp = 0;
			ItemStack spare = ItemStack.EMPTY;
			for (int slot = 0; slot < INGREDIENT; slot++) {
				ItemStack now = stand.getItem(slot);
				if (!ItemStack.matches(before.get(slot), now)) {
					xp += bottle(player, before.get(slot), now);
					if (hasEffects(now)) {
						spare = now;
					}
				}
			}
			Skills.addXp(player, Skill.ALCHEMY, xp);
			if (!spare.isEmpty() && level.getRandom().nextFloat() < data.value(Upgrade.SPARE_BOTTLE)) {
				Block.popResource(level, pos.above(), spare.copy());
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0);
			}
			if (data.has(Perk.FRUGAL_BREWER) && level.getRandom().nextFloat() < 0.3f) {
				stand.setItem(INGREDIENT, before.get(INGREDIENT));
				saved = true;
			}
		}
		if (work != null && !saved) {
			keep(stand, work, work.left - 1);
		}
	}

	/** Counts one bottle toward the trial and returns the XP it is worth. */
	private static int bottle(ServerPlayer player, ItemStack before, ItemStack now) {
		if (!before.is(now.getItem())) {
			boolean lingering = now.is(Items.LINGERING_POTION);
			event(player, lingering ? "lingering" : "splash", BASE);
			return lingering ? 20 : 6;
		}
		String was = potion(before);
		String is = potion(now);
		String kind = base(is);
		if (!is.equals(kind) && kind.equals(base(was))) {
			event(player, kind, IMPROVED);
			return 10;
		}
		if (!hasEffects(now)) {
			event(player, kind, BASE);
			return kind.equals("awkward") ? 4 : 1;
		}
		event(player, kind, NEW_EFFECT);
		return hasEffects(before) ? 14 : 12;
	}

	private static void event(ServerPlayer player, String key, int what) {
		if (what == NEW_EFFECT) {
			Deeds.event(player, "brew", key, 1);
		}
		Skills.trialEvent(player, Skill.ALCHEMY, Trial.Kind.BREW, key, 1, what);
	}

	private static String potion(ItemStack stack) {
		PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
		return contents.potion().map(p -> BuiltInRegistries.POTION.getKey(p.value()).getPath()).orElse("");
	}

	/** The potion without the longer or stronger version. */
	private static String base(String potion) {
		return potion.startsWith("long_") ? potion.substring(5) : potion.startsWith("strong_") ? potion.substring(7) : potion;
	}

	private static boolean hasEffects(ItemStack stack) {
		return stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects().iterator().hasNext();
	}

	/**
	 * A player drank a potion: its good effects last longer, and the bottle may stay full.
	 *
	 * @param used   the potion as it was
	 * @param result what is left in the hand
	 */
	public static ItemStack drank(ServerPlayer player, ItemStack used, ItemStack result) {
		if (!SkillsConfig.INSTANCE.skills || !used.is(Items.POTION) || !hasEffects(used)) {
			return result;
		}
		SkillData data = Skills.data(player);
		float longer = data.power(Skill.ALCHEMY) * SkillsConfig.INSTANCE.potionTimeAtMax;
		if (longer > 0) {
			float scale = used.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1f) * (1 + longer);
			for (MobEffectInstance effect : used.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).getAllEffects()) {
				MobEffect kind = effect.getEffect().value();
				if (kind.getCategory() != MobEffectCategory.HARMFUL && !kind.isInstantaneous()) {
					player.addEffect(effect.withScaledDuration(scale));
				}
			}
		}
		float heal = data.value(Upgrade.VIGOR);
		if (heal > 0) {
			player.heal(heal);
		}
		if (used.getCount() == 1 && !player.hasInfiniteMaterials() && data.has(Perk.BOTTOMLESS_FLASK) && player.getRandom().nextFloat() < 0.25f) {
			player.level().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.8f, 1.2f);
			return used;
		}
		return result;
	}

	/** Iron Stomach: harmful effects wear off in half the time. */
	public static MobEffectInstance suffer(Player player, MobEffectInstance effect) {
		return SkillsConfig.INSTANCE.skills && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL
			&& !effect.getEffect().value().isInstantaneous() && Skills.data(player).has(Perk.IRON_STOMACH) ? effect.withScaledDuration(0.5f) : effect;
	}
}
