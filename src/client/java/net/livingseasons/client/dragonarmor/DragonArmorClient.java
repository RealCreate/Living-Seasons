package net.livingseasons.client.dragonarmor;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.livingseasons.client.compat.ClientCompat;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonPayloads;
import net.livingseasons.dragonarmor.DragonTools;
import net.livingseasons.dragonarmor.DragonWings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Dragon armor on the client: its looks, its tooltips, the book of the forge, and the keys that beat the wings. */
public final class DragonArmorClient {
	private static final Map<Entity, WingMotion> MOTION = new WeakHashMap<>();
	private static boolean jumped;
	private static boolean flew;
	private static boolean stood;
	/** Ticks since a take-off, or -1. If jump is still held at the top, the wings open by themselves. */
	private static int takingOff = -1;

	private DragonArmorClient() {
	}

	public static void init() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer.getModel() instanceof HumanoidModel<?>) {
				add(renderer, helper);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(DragonArmorClient::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			MOTION.clear();
			takingOff = -1;
		});
		ClientPlayNetworking.registerGlobalReceiver(DragonPayloads.Open.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) == null) {
				ClientCompat.setScreen(context.client(), new DragonForgeScreen(payload));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(DragonPayloads.Done.TYPE, (payload, context) -> {
			if (ClientCompat.screen(context.client()) instanceof DragonForgeScreen screen) {
				screen.flash(payload.work());
			}
		});
		ClientCompat.registerWingbeats();
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> tooltip(stack, lines));
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void add(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
		helper.register(new DragonArmorLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>>((RenderLayerParent) renderer));
	}

	/** How a player's wings are held in this frame, or null without wings. */
	public static WingMotion.@Nullable Pose pose(Entity entity, float partial) {
		WingMotion motion = MOTION.get(entity);
		return motion == null ? null : motion.at(partial);
	}

	public static void extract(Entity entity, HumanoidRenderState state, float partial) {
		WingMotion.Pose pose = pose(entity, partial);
		state.setData(DragonArmorLayer.WINGS, pose == null ? WingMotion.Pose.STILL : pose);
	}

	/** Flames of this kind of dragon around someone who wears none of its scales. */
	public static void flames(HumanoidModel<?> model, net.livingseasons.dragon.DragonKind kind, com.mojang.blaze3d.vertex.PoseStack stack, net.minecraft.client.renderer.SubmitNodeCollector out, int overlay) {
		DragonArmorLayer.flames(model, net.livingseasons.dragonarmor.DragonEssence.NONE.with(kind, 1), stack, out, overlay);
	}

	// --- Flying ---

	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return;
		}
		if (mc.isPaused()) {
			return;
		}
		fly(mc.player);
		for (AbstractClientPlayer player : mc.level.players()) {
			if (DragonWings.worn(player).wings()) {
				MOTION.computeIfAbsent(player, p -> new WingMotion()).tick(player);
			} else {
				MOTION.remove(player);
			}
		}
	}

	/** Jump while gliding beats the wings. Sneak and jump while looking up takes off from the ground. */
	private static void fly(LocalPlayer player) {
		boolean jump = player.input.keyPresses.jump();
		boolean pressed = jump && !jumped;
		boolean canBeat = DragonWings.worn(player).wings() && !player.isPassenger() && !player.isSpectator() && !player.getAbilities().flying && !player.isInWater()
			&& (DragonWings.state(player).beats() > 0) && ClientPlayNetworking.canSend(DragonPayloads.Beat.TYPE);
		if (pressed && canBeat) {
			float strength = DragonWings.strength(player);
			Vec3 now = player.getDeltaMovement();
			if (flew && player.isFallFlying()) {
				Vec3 look = player.getLookAngle();
				double push = 0.62 * strength;
				// Mostly ahead, and always a little up. The faster already, the less it adds.
				double room = Math.max(0.25, 1 - now.length() / 2.6);
				player.setDeltaMovement(now.add(look.x * push * room, look.y * push * room + 0.34 * strength, look.z * push * room));
				ClientPlayNetworking.send(new DragonPayloads.Beat(false));
			} else if (stood && player.input.keyPresses.shift() && player.getXRot() < -35) {
				player.setDeltaMovement(now.x, 1.25 * strength, now.z);
				ClientPlayNetworking.send(new DragonPayloads.Beat(true));
				takingOff = 0;
			}
		}
		if (takingOff >= 0) {
			takingOff++;
			if (player.isFallFlying() || takingOff > 60 || takingOff > 5 && player.onGround()) {
				takingOff = -1;
			} else if (jump && takingOff > 5 && player.getDeltaMovement().y < 0.3 && player.tryToStartFallFlying()) {
				player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_FALL_FLYING));
				// A last push ahead: whoever takes off looks up, and would fall right back without any speed.
				player.setDeltaMovement(player.getDeltaMovement().add(Vec3.directionFromRotation(0, player.getYRot()).scale(0.7 * DragonWings.strength(player))));
				takingOff = -1;
			}
		}
		jumped = jump;
		flew = player.isFallFlying();
		stood = player.onGround();
	}

	// --- Tooltips ---

	static String roman(int level) {
		return level == 0 ? "" : "I".repeat(level);
	}

	/** What a level of scales does on a piece, such as "livingseasons.dragon_armor.chest.2". */
	static Component perk(EquipmentSlot slot, int level) {
		return Component.translatable("livingseasons.dragon_armor." + slot.getName().toLowerCase(Locale.ROOT) + "." + level);
	}

	private static final Set<Item> ABOUT = about();

	private static Set<Item> about() {
		Set<Item> out = new HashSet<>(List.of(DragonArmor.SCALE, DragonArmor.SHARD, DragonArmor.WINGS, DragonArmor.SCROLL, DragonArmor.ELDER_SCALE, DragonArmor.FORGE.asItem()));
		out.addAll(DragonArmor.SCALES.values());
		out.addAll(DragonArmor.SHARDS.values());
		out.addAll(DragonArmor.DUSTS.values());
		return out;
	}

	static MutableComponent name(DragonKind kind) {
		return Component.translatable("livingseasons.essence.kind." + kind.getSerializedName());
	}

	/** The name of a tool with several dragons in it, or null. */
	static @Nullable Component blend(DragonEssence essence) {
		if (essence.elder()) {
			return Component.translatable("livingseasons.essence.elder.tool");
		}
		return switch (essence.size()) {
			case 0, 1 -> null;
			case 2 -> Component.translatable("livingseasons.essence.fusion." + essence.fusion());
			default -> Component.translatable("livingseasons.essence.many." + essence.size());
		};
	}

	/** What the scales or the dust of other dragons than the Ender Dragon do on this. */
	private static void essence(ItemStack stack, List<Component> lines) {
		DragonEssence essence = DragonEssence.of(stack);
		if (essence.isEmpty()) {
			return;
		}
		int at = Math.min(1, lines.size());
		if (DragonGear.slot(stack) != null) {
			if (essence.elder()) {
				lines.add(at++, Component.translatable("livingseasons.essence.elder").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
				lines.add(at++, Component.literal(" ").append(Component.translatable("livingseasons.essence.elder.1")).withStyle(ChatFormatting.GRAY));
			}
			MutableComponent row = Component.empty();
			for (DragonKind kind : essence.kinds()) {
				row.append(row.getSiblings().isEmpty() ? "" : " ").append(name(kind).withColor(EssenceLook.color(kind)));
			}
			if (!row.getSiblings().isEmpty()) {
				lines.add(at, essence.whole() ? Component.translatable("livingseasons.essence.all").withStyle(ChatFormatting.LIGHT_PURPLE) : row);
			}
			return;
		}
		Component blend = blend(essence);
		if (blend != null) {
			lines.add(at++, blend.copy().withStyle(ChatFormatting.GOLD));
		}
		if (essence.elder()) {
			for (String use : DragonTools.elderUses(stack)) {
				lines.add(at++, Component.literal(" ").append(Component.translatable("livingseasons.essence." + use)).withStyle(ChatFormatting.GRAY));
			}
			return;
		}
		if (essence.size() > 2) {
			// Too many for all that they do. The forge tells it.
			for (DragonKind kind : essence.kinds()) {
				lines.add(at++, Component.literal(" ").append(name(kind)).append(" " + roman(essence.level(kind))).withColor(EssenceLook.color(kind)));
			}
		} else {
			for (DragonKind kind : essence.kinds()) {
				lines.add(at++, Component.translatable(DragonArmor.DUSTS.get(kind).getDescriptionId()).append(" " + roman(essence.level(kind))).withColor(EssenceLook.color(kind)));
				for (String use : DragonTools.uses(stack, kind)) {
					lines.add(at++, Component.literal(" ").append(Component.translatable("livingseasons.essence." + use)).withStyle(ChatFormatting.GRAY));
				}
			}
		}
		if (essence.size() > 1 && DragonTools.isWeapon(stack)) {
			lines.add(at, Component.literal(" ").append(Component.translatable("livingseasons.essence.burst")).withStyle(ChatFormatting.GRAY));
		}
	}

	private static void tooltip(ItemStack stack, List<Component> lines) {
		if (ABOUT.contains(stack.getItem())) {
			lines.add(Component.translatable(stack.getItem().getDescriptionId() + ".about").withStyle(ChatFormatting.GRAY));
		}
		essence(stack, lines);
		DragonGear gear = DragonGear.of(stack);
		EquipmentSlot slot = DragonGear.slot(stack);
		if (gear.scales() == 0 || slot == null) {
			return;
		}
		int at = Math.min(1, lines.size());
		lines.add(at++, Component.translatable("livingseasons.dragon_armor.scales", roman(gear.scales())).withStyle(ChatFormatting.LIGHT_PURPLE));
		for (int i = slot == EquipmentSlot.HEAD ? 1 : gear.scales(); i <= gear.scales(); i++) {
			lines.add(at++, Component.literal(" ").append(perk(slot, i)).withStyle(ChatFormatting.GRAY));
		}
		if (gear.wings()) {
			lines.add(at++, Component.translatable(gear.shards() > 0 ? "livingseasons.dragon_armor.wings.shards" : "livingseasons.dragon_armor.wings", roman(gear.shards())).withStyle(ChatFormatting.LIGHT_PURPLE));
			lines.add(at++, Component.literal(" ").append(Component.translatable("livingseasons.dragon_armor.wings.beat")).withStyle(ChatFormatting.GRAY));
			lines.add(at, Component.literal(" ").append(Component.translatable("livingseasons.dragon_armor.wings.take_off")).withStyle(ChatFormatting.GRAY));
		}
	}
}
