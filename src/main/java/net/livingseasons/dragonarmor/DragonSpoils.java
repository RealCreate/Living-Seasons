package net.livingseasons.dragonarmor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.dragonfight.DragonFights;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Where scales, wings and the scroll come from. */
public final class DragonSpoils {
	/**
	 * @param kills dragons this player had a part in
	 * @param dry   how many of the last ones in a row gave no wings
	 */
	private record Slain(int kills, int dry) {
		static final Codec<Slain> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("kills").forGetter(Slain::kills), Codec.INT.fieldOf("dry").forGetter(Slain::dry)).apply(i, Slain::new));
	}

	private static final AttachmentType<Slain> SLAIN = AttachmentRegistry.<Slain>create(LivingSeasons.id("dragons_slain"), b -> b.persistent(Slain.CODEC).copyOnDeath());
	private static final Map<EnderDragon, Set<UUID>> FIGHTERS = new WeakHashMap<>();

	private DragonSpoils() {
	}

	static void init() {
		rewardFighters();
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (table.unwrapKey().filter(k -> k.identifier().getPath().equals("chests/end_city_treasure")).isPresent() && context.getRandom().nextFloat() < DragonConfig.INSTANCE.scrollChance) {
				drops.add(new ItemStack(DragonArmor.SCROLL));
			}
			if (!DragonConfig.INSTANCE.elytraInWorld && table.unwrapKey().filter(k -> !k.identifier().getPath().startsWith("blocks/") && !k.identifier().getPath().startsWith("entities/")).isPresent()) {
				drops.removeIf(stack -> stack.is(Items.ELYTRA)); // chests of other mods too
			}
		});
	}

	/** What hangs in the frame of an end ship, or of any other building, when the land is made: no elytra, but what teaches you to make better wings. */
	public static void frame(ItemFrame frame) {
		if (!DragonConfig.INSTANCE.elytraInWorld && frame.getItem().is(Items.ELYTRA)) {
			frame.setItem(new ItemStack(DragonArmor.SCROLL), false);
		}
	}

	/** Pays everyone who hurt a dragon outside our dragon fight. The fight pays for its own dragon, see {@link DragonFights#onKilled}. */
	private static void rewardFighters() {
		// Wild dragons of the seven kinds leave some of their own.
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Dragon dragon && !(dragon instanceof ElderDragon) && (dragon.isWild() || dragon instanceof net.livingseasons.dragon.Drake drake && drake.isFree()) && dragon.level() instanceof ServerLevel level && source.getEntity() instanceof ServerPlayer) {
				dragon.spawnAtLocation(level, new ItemStack(DragonArmor.SCALES.get(dragon.kind()), 2 + level.getRandom().nextInt(3)));
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
			if (entity instanceof EnderDragon dragon && source.getEntity() instanceof ServerPlayer player) {
				FIGHTERS.computeIfAbsent(dragon, d -> new HashSet<>()).add(player.getUUID());
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof EnderDragon dragon && dragon.level() instanceof ServerLevel level && !DragonFights.owns(dragon)) {
				Set<UUID> fighters = FIGHTERS.computeIfAbsent(dragon, d -> new HashSet<>());
				if (source.getEntity() instanceof ServerPlayer player) {
					fighters.add(player.getUUID());
				}
				FIGHTERS.remove(dragon);
				for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
					if (fighters.contains(player.getUUID())) {
						reward(player, 1f);
					}
				}
			}
		});
	}

	/**
	 * Gives a player their own share of a defeated dragon. Call it once per dragon for everyone who took part.
	 *
	 * @param factor 1 for an ordinary dragon, more for a stronger one: that many times the scales
	 */
	public static void reward(ServerPlayer player, float factor) {
		DragonConfig c = DragonConfig.INSTANCE;
		RandomSource random = player.getRandom();
		Slain before = player.getAttachedOrElse(SLAIN, new Slain(0, 0));
		int scales = Math.round(factor * (before.kills == 0 ? c.scalesFirstDragon : c.scalesMin + random.nextInt(c.scalesMax - c.scalesMin + 1)));
		boolean never = before.dry == before.kills;
		boolean wings = never && c.wingsFromFirstDragon || random.nextFloat() < c.wingsChance || before.dry + 1 >= c.wingsAtLatest;
		player.setAttached(SLAIN, new Slain(before.kills + 1, wings ? 0 : before.dry + 1));
		for (int left = scales; left > 0; left -= 64) {
			player.getInventory().placeItemBackInInventory(new ItemStack(DragonArmor.SCALE, Math.min(64, left)), Prediction.SERVER_ONLY);
		}
		player.sendSystemMessage(Component.translatable("livingseasons.dragon_armor.spoils", scales).withStyle(ChatFormatting.LIGHT_PURPLE));
		if (wings) {
			player.getInventory().placeItemBackInInventory(new ItemStack(DragonArmor.WINGS), Prediction.SERVER_ONLY);
			player.sendSystemMessage(Component.translatable("livingseasons.dragon_armor.spoils.wings").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
		}
		if (!Dragoncraft.knows(Skills.data(player))) {
			player.sendSystemMessage(Component.translatable("livingseasons.dragoncraft.hint").withStyle(ChatFormatting.GRAY));
		}
		Dragoncraft.xp(player, Math.round(400 * factor), true);
		Dragoncraft.event(player, Trial.Kind.DRAGON, "ender_dragon", 1);
	}

	/** Scales of the elder dragon for someone who beat it. */
	public static void rewardElder(ServerPlayer player) {
		int scales = DragonConfig.INSTANCE.elderScalesForWin;
		if (scales > 0) {
			player.getInventory().placeItemBackInInventory(new ItemStack(DragonArmor.ELDER_SCALE, Math.min(64, scales)), Prediction.SERVER_ONLY);
			player.sendSystemMessage(Component.translatable("livingseasons.dragon_armor.spoils.elder", scales).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
	}

	/** The scale of a living dragon: its own kind for one that a player raised. */
	private static Item own(LivingEntity dragon) {
		return dragon instanceof ElderDragon ? DragonArmor.ELDER_SCALE : dragon instanceof Dragon d ? DragonArmor.SCALES.get(d.kind()) : DragonArmor.SCALE;
	}

	/** The scales that a dragon loses when it has just grown up. */
	public static void molt(Dragon dragon) {
		if (dragon.level() instanceof ServerLevel level) {
			dragon.spawnAtLocation(level, new ItemStack(own(dragon), 3));
		}
	}

	/** Ticks until a dragon has loose scales again after it was brushed. */
	public static int moltTicks(Dragon dragon) {
		return 1200 * (dragon instanceof ElderDragon ? DragonConfig.INSTANCE.minutesPerElderBrush : DragonConfig.INSTANCE.minutesPerBrush);
	}

	/** The scales that a brush takes off a dragon. */
	public static ItemStack loose(Dragon dragon) {
		return new ItemStack(own(dragon), dragon instanceof ElderDragon ? DragonConfig.INSTANCE.elderScalesPerBrush : 1 + dragon.getRandom().nextInt(2) + (dragon.growth() >= 2 ? 1 : 0));
	}

	/** Takes the loose scales off a dragon. A larger one has more of them. */
	public static void brush(ServerPlayer player, Dragon dragon) {
		ServerLevel level = player.level();
		player.getInventory().placeItemBackInInventory(loose(dragon), Prediction.SERVER_ONLY);
		Dragoncraft.xp(player, dragon instanceof ElderDragon ? 200 : 40, true);
		Deeds.event(player, "dragon_brush", dragon instanceof ElderDragon ? "elder" : dragon instanceof net.livingseasons.dragon.Drake drake ? drake.species().id : dragon.kind().getSerializedName(), 1);
		level.playSound(null, dragon.blockPosition(), SoundEvents.ARMADILLO_BRUSH, SoundSource.NEUTRAL, 1f, 0.7f);
		level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.2f, 0.7f);
	}

	/** Lets a living dragon lose a scale, but rarely. Call it once a tick while a grown dragon is in the air. */
	public static void shed(LivingEntity dragon) {
		if (dragon.level() instanceof ServerLevel level && level.getRandom().nextFloat() < 1f / (1200f * DragonConfig.INSTANCE.minutesPerShedScale)) {
			dragon.spawnAtLocation(level, new ItemStack(own(dragon)));
			level.sendParticles(ParticleTypes.END_ROD, dragon.getX(), dragon.getY(), dragon.getZ(), 12, 0.3, 0.3, 0.3, 0.03);
			level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.5f, 0.6f);
		}
	}
}
