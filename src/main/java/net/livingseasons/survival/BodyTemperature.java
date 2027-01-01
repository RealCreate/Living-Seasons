package net.livingseasons.survival;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.net.BodyTemperaturePayload;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragonarmor.DragonElements;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.world.Climate;
import net.livingseasons.world.SeasonServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Body temperature: every player slowly warms up or cools down toward what their surroundings feel like.
 *
 * Scale: -1 is freezing, 0 is comfortable, 1 is overheating. The surroundings are worked out once a
 * second per player from the biome and season, height, time of day, weather, wind, shade, water,
 * nearby fires and what the player is wearing. Effects then kick in past fixed thresholds.
 */
public final class BodyTemperature {
	private BodyTemperature() {
	}

	public static final AttachmentType<Float> BODY = AttachmentRegistry.create(LivingSeasons.id("body_temperature"),
		b -> b.persistent(Codec.FLOAT).initializer(() -> 0f));

	public static final ResourceKey<DamageType> HYPOTHERMIA = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("hypothermia"));
	public static final ResourceKey<DamageType> HEATSTROKE = ResourceKey.create(Registries.DAMAGE_TYPE, LivingSeasons.id("heatstroke"));

	public static final float CHILLY = 0.35f;
	public static final float COLD = 0.6f;
	public static final float FREEZING = 0.85f;

	/** Latest "how it feels here" per player, kept between the once-a-second updates. */
	private static final Map<UUID, Float> TARGETS = new HashMap<>();

	/** Loads the class so the attachment is registered before any player data is read. */
	public static void init() {
	}

	public static float body(ServerPlayer player) {
		return player.getAttachedOrCreate(BODY);
	}

	public static float target(ServerPlayer player) {
		return TARGETS.getOrDefault(player.getUUID(), 0f);
	}

	public static void clear() {
		TARGETS.clear();
	}

	private static boolean exempt(ServerPlayer player) {
		return player.isCreative() || player.isSpectator() || SeasonsConfig.INSTANCE.cozy() || !SeasonClock.isActive();
	}

	/** Called every server tick for each player in the overworld and other levels. */
	public static void tick(ServerLevel level, ServerPlayer player) {
		if (exempt(player)) {
			if (player.getAttachedOrElse(BODY, 0f) != 0f) {
				player.setAttached(BODY, 0f);
			}
			return;
		}
		float body = body(player);

		// Keep the frost overlay on screen while freezing (vanilla thaws it 2 ticks per tick).
		if (body <= -COLD) {
			int required = player.getTicksRequiredToFreeze();
			float severity = Math.clamp((-body - COLD) / (1f - COLD), 0f, 1f);
			// Stay just short of "fully frozen" so vanilla's own freeze damage never kicks in on top of ours.
			// Only ever raise it, so a blizzard's own freezing still works on top.
			int target = Math.min(required - 1, (int) (required * (0.35f + 0.6f * severity)) + 2);
			if (player.getTicksFrozen() < target) {
				player.setTicksFrozen(target);
			}
		}

		if ((player.tickCount + player.getId()) % 20 != 0) {
			return;
		}

		float target = feelsLike(level, player);
		TARGETS.put(player.getUUID(), target);

		// Move toward it: quicker when the gap is large, about a minute to fully adjust.
		float diff = target - body;
		float step = diff * 0.06f + Math.signum(diff) * 0.004f;
		if (Math.abs(step) > Math.abs(diff)) {
			step = diff;
		}
		body = Math.clamp(body + step, -1f, 1f);
		player.setAttached(BODY, body);

		applyEffects(level, player, body);
		ServerPlayNetworking.send(player, new BodyTemperaturePayload(body, target));
	}

	/** How warm or cold this spot feels right now, -1..1, before the body catches up. */
	public static float feelsLike(ServerLevel level, ServerPlayer player) {
		float feel = alone(level, player);
		return player.getVehicle() instanceof net.livingseasons.dragon.Drake drake ? drake.comfort(feel) : feel;
	}

	private static float alone(ServerLevel level, ServerPlayer player) {
		BlockPos pos = player.blockPosition();
		BlockPos eyes = BlockPos.containing(player.getEyePosition());
		Biome biome = level.getBiome(pos).value();

		float t = Climate.temperature(level, pos);
		boolean dryBiome = !biome.hasPrecipitation();
		if (dryBiome && level.dimension() == Level.OVERWORLD) {
			// Deserts and savannas don't get the snow offset, but still have hot summers and mild winters.
			t += SeasonClock.rawOffset();
		}

		// Biome temperature -> how it feels. Vanilla plains (0.8) are comfortable, snowy biomes (0) cold,
		// deserts (2.0) hot. Beyond 1.2 it flattens out so the hottest biomes aren't instantly deadly.
		float feel = t <= 1.2f ? (t - 0.72f) * 1.15f : 0.55f + (t - 1.2f) * 0.35f;

		// The climate alone never goes past "deadly"; shelter, fire and clothing still have to count.
		feel = Math.clamp(feel, -1.1f, 1.0f);

		if (level.dimension() == Level.NETHER) {
			feel = 0.75f;
		} else if (level.dimension() == Level.END) {
			feel = -0.3f;
		}

		// Open sky above your head (leaves count as shade). Cheaper and steadier than a light check.
		boolean outside = eyes.getY() >= level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eyes.getX(), eyes.getZ());
		boolean night = level.isDarkOutside();
		if (level.dimension() == Level.OVERWORLD) {
			if (night) {
				// Deserts lose their heat fast at night.
				feel -= dryBiome && t > 1.0f ? 0.75f : 0.25f;
			} else if (outside && !level.isRaining()) {
				// Standing in the sun: fierce in a hot summer, gentle otherwise.
				feel += t > 0.9f && SeasonClock.rawOffset() > -0.1f ? 0.22f : 0.1f;
			}
		}

		if (outside && level.isRaining()) {
			Biome.Precipitation precipitation = Climate.precipitation(level, pos);
			if (precipitation == Biome.Precipitation.SNOW) {
				feel -= SeasonServer.isInBlizzard(player) ? 0.5f : 0.25f;
			} else if (precipitation == Biome.Precipitation.RAIN) {
				feel -= 0.15f;
			}
		}
		if (outside && feel < 0.25f) {
			feel -= 0.25f * SeasonClock.windStrength(); // wind chill
		}

		// Under a roof or underground the weather is shut out and the air is milder.
		if (!outside) {
			feel *= pos.getY() < level.getSeaLevel() - 10 ? 0.3f : 0.6f;
		}

		if (player.isInWater()) {
			feel -= 0.4f;
		}
		BlockState below = level.getBlockState(pos.below());
		if (below.is(BlockTags.ICE) || below.is(Blocks.SNOW_BLOCK) || below.is(Blocks.POWDER_SNOW)) {
			feel -= 0.1f;
		}
		if (player.isOnFire()) {
			feel += 0.8f;
		}

		// A fire matters most when it's bitterly cold around it.
		feel += heatSources(level, pos) * (1f + 0.6f * Math.max(0f, -feel));

		// Clothing: leather keeps the cold out but is too warm in the heat, metal armor heats up in the sun.
		int leather = 0;
		int metal = 0;
		for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack stack = player.getItemBySlot(slot);
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.is(Items.LEATHER_HELMET) || stack.is(Items.LEATHER_CHESTPLATE) || stack.is(Items.LEATHER_LEGGINGS) || stack.is(Items.LEATHER_BOOTS)) {
				leather++;
			} else if (!stack.is(Items.TURTLE_HELMET)) {
				metal++;
			}
		}
		if (feel < 0f) {
			feel = Math.min(0f, feel + leather * 0.13f + metal * 0.03f);
		} else {
			feel += leather * 0.06f + (outside && !night ? metal * 0.03f : 0f);
		}

		return DragonElements.feels(player, Math.clamp(feel, -1f, 1f));
	}

	/** Warmth from fires, campfires, lava, furnaces and lights close by. */
	private static float heatSources(ServerLevel level, BlockPos center) {
		float heat = 0f;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int dx = -4; dx <= 4; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -4; dz <= 4; dz++) {
					p.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
					BlockState s = level.getBlockState(p);
					float h = heatOf(s);
					if (h > 0f) {
						float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
						heat += h * Math.max(0f, 1f - dist / 7f);
					}
				}
			}
		}
		return Math.min(heat, 1.6f);
	}

	private static float heatOf(BlockState s) {
		if (s.isAir()) {
			return 0f;
		}
		if (s.is(BlockTags.FIRE)) {
			return 0.8f;
		}
		if (s.is(Blocks.LAVA)) {
			return 1.0f;
		}
		if (s.getBlock() instanceof CampfireBlock) {
			return s.getValue(CampfireBlock.LIT) ? 1.2f : 0f;
		}
		if (s.getBlock() instanceof AbstractFurnaceBlock) {
			return s.getValue(AbstractFurnaceBlock.LIT) ? 0.6f : 0f;
		}
		if (s.is(Blocks.MAGMA_BLOCK)) {
			return 0.3f;
		}
		if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH) || s.is(Blocks.LANTERN) || s.is(Blocks.JACK_O_LANTERN)) {
			return 0.1f;
		}
		return 0f;
	}

	private static void applyEffects(ServerLevel level, ServerPlayer player, float body) {
		boolean survival = SeasonsConfig.INSTANCE.survival();
		float cold = -body;
		float hot = body;

		if (cold >= CHILLY) {
			// Shivering burns food.
			player.causeFoodExhaustion(0.04f + 0.1f * (cold - CHILLY));
		}
		if (cold >= COLD) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, cold >= FREEZING ? 1 : 0, true, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 40, 0, true, false, true));
		}
		if (cold >= FREEZING && survival && player.tickCount % 80 < 20) {
			player.hurtServer(level, player.damageSources().source(HYPOTHERMIA), 1f);
		}

		if (hot >= CHILLY) {
			// Sweating: you get hungry and thirsty.
			player.causeFoodExhaustion(0.05f + 0.15f * (hot - CHILLY));
		}
		if (hot >= COLD) {
			player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, true, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, true, false, true));
		}
		if (hot >= FREEZING) {
			if (player.getRandom().nextInt(6) == 0) {
				player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, true, false, true));
			}
			if (survival && player.tickCount % 80 < 20) {
				player.hurtServer(level, player.damageSources().source(HEATSTROKE), 1f);
			}
		}
	}

	/** Food and drink change how warm you are. */
	public static void onConsumed(ServerPlayer player, ItemStack stack) {
		if (stack.has(DataComponents.FOOD)) {
			Deeds.event(player, "eat", BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), 1);
			if (isHot(stack)) {
				Deeds.add(player, "hot_meal", 1);
			}
		} else if (stack.is(Items.POTION) && player.level().canSeeSky(BlockPos.containing(player.getEyePosition())) && !player.level().isDarkOutside()) {
			Deeds.add(player, "drink", 1);
		}
		if (exempt(player)) {
			return;
		}
		float body = body(player);
		float change = 0f;
		if (stack.is(Items.POTION)) {
			change = body > 0f ? -0.3f : -0.05f; // a cool drink of water
		} else if (stack.is(Items.MELON_SLICE) || stack.is(Items.SWEET_BERRIES) || stack.is(Items.GLOW_BERRIES)) {
			change = body > 0f ? -0.1f : 0f;
		} else if (isHot(stack)) {
			change = body < 0f ? 0.25f : 0.05f; // something hot
		}
		if (change != 0f) {
			player.setAttached(BODY, Math.clamp(body + change, -1f, 1f));
		}
	}

	private static boolean isHot(ItemStack stack) {
		return stack.is(Items.MUSHROOM_STEW) || stack.is(Items.RABBIT_STEW) || stack.is(Items.BEETROOT_SOUP)
			|| stack.is(Items.SUSPICIOUS_STEW) || stack.is(Items.BAKED_POTATO) || stack.is(Items.HONEY_BOTTLE);
	}

	/** A short description for the /season command. */
	public static String describe(float body) {
		if (body <= -FREEZING) {
			return "freezing";
		}
		if (body <= -COLD) {
			return "cold";
		}
		if (body <= -CHILLY) {
			return "chilly";
		}
		if (body >= FREEZING) {
			return "overheating";
		}
		if (body >= COLD) {
			return "hot";
		}
		if (body >= CHILLY) {
			return "warm";
		}
		return "comfortable";
	}
}
