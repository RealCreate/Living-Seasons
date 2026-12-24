package net.livingseasons.dragon;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/** What leads to the elder dragon, and what calls it. */
final class ElderItems {
	private static final Map<DragonKind, Item> MEMORIES = new EnumMap<>(DragonKind.class);
	static final Item CHART = register("elder_chart", Chart::new, new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant());
	static final Item HORN = register("elder_horn", Horn::new, new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant());

	static {
		for (DragonKind kind : DragonKind.values()) {
			MEMORIES.put(kind, register(kind.getSerializedName() + "_memory", p -> new Memory(kind, p), new Item.Properties().rarity(Rarity.RARE).fireResistant()));
		}
	}

	private ElderItems() {
	}

	private static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(properties.setId(key)));
	}

	static Item memory(DragonKind kind) {
		return MEMORIES.get(kind);
	}

	static boolean isMemory(ItemStack stack) {
		return MEMORIES.containsValue(stack.getItem());
	}

	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> MEMORIES.values().forEach(output::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			output.accept(CHART);
			output.accept(HORN);
		});
	}

	/** What one of the seven remembers of the dragon that they all come from. */
	private static final class Memory extends Item {
		private final DragonKind kind;

		Memory(DragonKind kind, Properties properties) {
			super(properties);
			this.kind = kind;
		}

		@Override
		public boolean isFoil(ItemStack stack) {
			return true;
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable("livingseasons.elder.memory." + kind.getSerializedName()).withStyle(ChatFormatting.ITALIC).withColor(kind.color));
			lines.accept(Component.translatable("livingseasons.elder.memory.tip").withStyle(ChatFormatting.GRAY));
		}
	}

	/** Shows the way to the lair, carries whoever stands under it up there, and has the recipe of the potion on its back. */
	private static final class Chart extends Item {
		Chart(Properties properties) {
			super(properties);
		}

		@Override
		public boolean isFoil(ItemStack stack) {
			return true;
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
			lines.accept(Component.translatable(getDescriptionId() + ".tip2").withStyle(ChatFormatting.GRAY));
		}

		@Override
		public InteractionResult use(Level level, Player who, InteractionHand hand) {
			if (!(level instanceof ServerLevel server) || !(who instanceof ServerPlayer player)) {
				return InteractionResult.SUCCESS;
			}
			player.getCooldowns().addCooldown(player.getItemInHand(hand), 30);
			if (!ElderStory.knowsRecipe(player)) {
				ElderStory.learn(player);
			}
			if (level.dimension() != Level.END) {
				player.sendSystemMessage(Component.translatable(getDescriptionId() + ".wrong"), true);
				return InteractionResult.SUCCESS;
			}
			Vec3 lair = Vec3.atBottomCenterOf(ElderLair.center(server));
			Vec3 way = lair.subtract(player.position());
			double far = way.horizontalDistance();
			if (far < ElderLair.RADIUS + 12 && player.getY() < lair.y - 1 && ElderStory.state(server.getServer()).lair()) {
				Vec3 to = ElderLair.arrival(server);
				server.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1, player.getZ(), 120, 0.5, 1, 0.5, 0.3);
				player.stopRiding();
				player.teleportTo(to.x, to.y, to.z);
				player.resetFallDistance();
				server.sendParticles(ParticleTypes.REVERSE_PORTAL, to.x, to.y + 1, to.z, 120, 0.5, 1, 0.5, 0.3);
				server.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 0.5f);
				Deeds.event(player, "elder", "lair", 1);
				return InteractionResult.SUCCESS;
			}
			int turn = Math.floorMod(Math.round((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG + 90) / 45), 8);
			player.sendSystemMessage(Component.translatable(getDescriptionId() + ".way", (int) far, Component.translatable("livingseasons.elder.way." + turn)).withStyle(ChatFormatting.GOLD), true);
			Vec3 step = way.multiply(1, 0, 1).normalize();
			for (int i = 0; i < 36; i++) {
				DragonKind kind = DragonKind.of(i % DragonKind.values().length);
				Vec3 at = player.getEyePosition().add(step.scale(1.2 + i * 0.4)).add(0, -0.35 + 0.15 * Math.sin(i * 0.7), 0);
				server.sendParticles(player, new net.minecraft.core.particles.DustParticleOptions(kind.color, 0.8f), true, true, at.x, at.y, at.z, 2, 0.03, 0.03, 0.03, 0);
			}
			server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.5f, 0.5f);
			return InteractionResult.SUCCESS;
		}
	}

	/** One of its own horns. Whoever has beaten it can call it with this from anywhere. */
	private static final class Horn extends Item {
		Horn(Properties properties) {
			super(properties);
		}

		@Override
		public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
			lines.accept(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
		}

		@Override
		public InteractionResult use(Level level, Player who, InteractionHand hand) {
			if (who instanceof ServerPlayer player) {
				level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 48, 0.55f);
				player.getCooldowns().addCooldown(player.getItemInHand(hand), ElderStory.call(player) ? 200 : 40);
			}
			return InteractionResult.SUCCESS;
		}
	}

	static Block altar(Function<net.minecraft.world.level.block.state.BlockBehaviour.Properties, Block> factory, net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, LivingSeasons.id("elder_altar"));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
	}
}
