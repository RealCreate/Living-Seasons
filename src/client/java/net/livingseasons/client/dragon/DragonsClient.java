package net.livingseasons.client.dragon;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.livingseasons.LivingSeasons;
import net.livingseasons.client.skills.SkillsClient;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.DragonSoul;
import net.livingseasons.dragon.Dragons;
import net.livingseasons.dragon.Elder;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.dragon.Species;
import net.livingseasons.dragon.WakingEggBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** The looks of dragons, the key for their breath, and the hint on the dragon egg. */
public final class DragonsClient {
	private DragonsClient() {
	}

	@SuppressWarnings("unchecked")
	public static void init() {
		ModelLayerRegistry.registerModelLayer(DragonModel.LAYER, DragonModel::create);
		ModelLayerRegistry.registerModelLayer(SaddleLayer.LAYER, SaddleLayer::create);
		ModelLayerRegistry.registerModelLayer(ElderModel.LAYER, ElderModel::create);
		var renderers = (WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER;
		EntityRenderers.register(renderers, Dragons.DRAGON, DragonRenderer::new);
		EntityRenderers.register(renderers, Elder.DRAGON, ElderRenderer::new);
		EntityRenderers.register(renderers, Elder.BOLT, NoopRenderer::new);
		for (Species species : Species.values()) {
			ModelLayerRegistry.registerModelLayer(DrakeModel.layer(species), () -> DrakeModel.create(species));
			EntityRenderers.register(renderers, species.type(), context -> new DrakeRenderer(context, species));
		}
		KeyMapping breath = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.dragon_breath", InputConstants.KEY_R, SkillsClient.CATEGORY));
		KeyMapping bolts = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.livingseasons.dragon_bolts", InputConstants.KEY_G, SkillsClient.CATEGORY));
		BreathParticle.init();
		ClientTickEvents.END_CLIENT_TICK.register(DragonTouch::tick);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, LivingSeasons.id("dragon_card"), DragonTouch::draw);
		BlockColorRegistry.register(List.<BlockTintSource>of(state -> 0xff000000 | state.getValue(WakingEggBlock.KIND).color), Dragons.EGG);
		Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, LivingSeasons.id("dragon"), EggColor.CODEC);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (breath.consumeClick()) {
				if (client.player != null && client.player.getVehicle() instanceof Dragon) {
					ClientPlayNetworking.send(new Dragons.Breathe());
				}
			}
			while (bolts.consumeClick()) {
				if (client.player != null && client.player.getVehicle() instanceof ElderDragon) {
					ClientPlayNetworking.send(new Dragons.Shoot());
				}
			}
		});
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (stack.is(Items.DRAGON_EGG)) {
				lines.add(Component.translatable("livingseasons.dragon.egg.tip").withStyle(ChatFormatting.GRAY));
			}
		});
	}

	/** The glow of the dragon in an egg. */
	public record EggColor() implements ItemTintSource {
		static final MapCodec<EggColor> CODEC = MapCodec.unit(new EggColor());

		@Override
		public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
			DragonSoul soul = stack.get(Dragons.SOUL);
			return 0xff000000 | (soul == null ? DragonKind.VOID : soul.kind()).color;
		}

		@Override
		public MapCodec<EggColor> type() {
			return CODEC;
		}
	}
}
