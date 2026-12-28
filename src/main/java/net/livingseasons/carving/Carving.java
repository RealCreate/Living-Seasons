package net.livingseasons.carving;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.Skills;
import net.livingseasons.skills.Trial;
import net.livingseasons.skills.Upgrade;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Rune carving, which takes the place of random enchanting: find runes, pick one at a rune table (the enchanting table)
 * and carve it into your gear, one step at a time from I up to XX.
 */
public final class Carving {
	/** The enchantment that a rune stands for. */
	public static final DataComponentType<Holder<Enchantment>> RUNE = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, LivingSeasons.id("rune"),
		DataComponentType.<Holder<Enchantment>>builder().persistent(Enchantment.CODEC).networkSynchronized(Enchantment.STREAM_CODEC).build());
	public static final RuneItem SIMPLE = item("rune", p -> new RuneItem(false, p));
	public static final RuneItem GREATER = item("greater_rune", p -> new RuneItem(true, p.rarity(Rarity.RARE)));
	public static final Item DUST = item("rune_dust", Item::new);
	public static final Item GREATER_DUST = item("greater_rune_dust", p -> new Item(p.rarity(Rarity.RARE)));

	private static final int REACH = 8;

	private Carving() {
	}

	private static <T extends Item> T item(String name, Function<Item.Properties, T> make) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, LivingSeasons.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, make.apply(new Item.Properties().setId(key)));
	}

	public static void init() {
		RuneConfig.load();
		PayloadTypeRegistry.clientboundPlay().register(CarvingPayloads.Open.TYPE, CarvingPayloads.Open.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CarvingPayloads.Done.TYPE, CarvingPayloads.Done.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CarvingPayloads.Carve.TYPE, CarvingPayloads.Carve.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(CarvingPayloads.Carve.TYPE, (payload, context) -> {
			if (payload.scrape()) {
				scrape(context.player(), payload);
			} else {
				carve(context.player(), payload);
			}
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!RuneConfig.INSTANCE.runes || !level.getBlockState(hit.getBlockPos()).is(Blocks.ENCHANTING_TABLE)
				|| player.isSpectator() || player.isSecondaryUseActive() && !player.getItemInHand(hand).isEmpty()) {
				return InteractionResult.PASS;
			}
			if (player instanceof ServerPlayer sp && ServerPlayNetworking.canSend(sp, CarvingPayloads.Open.TYPE)) {
				ServerPlayNetworking.send(sp, new CarvingPayloads.Open(hit.getBlockPos(), RuneConfig.INSTANCE.dustPerRune, RuneConfig.INSTANCE.steps));
			}
			return InteractionResult.SUCCESS;
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> {
			for (RuneItem item : new RuneItem[]{SIMPLE, GREATER}) {
				output.getContext().holders().lookupOrThrow(Registries.ENCHANTMENT).listElements().filter(e -> !Runes.isCurse(e)).forEach(e -> output.accept(stack(e, item.greater, 1)));
			}
			output.accept(DUST);
			output.accept(GREATER_DUST);
		});
		RuneDrops.init();
		FireOpal.init();
	}

	public static ItemStack stack(Holder<Enchantment> rune, boolean greater, int count) {
		ItemStack stack = new ItemStack(greater ? GREATER : SIMPLE, count);
		stack.set(RUNE, rune);
		return stack;
	}

	public static Predicate<ItemStack> isRune(Holder<Enchantment> rune, boolean greater) {
		return s -> s.is(greater ? GREATER : SIMPLE) && rune.equals(s.get(RUNE));
	}

	public static Item dust(boolean greater) {
		return greater ? GREATER_DUST : DUST;
	}

	// --- Carving ---

	/** The gear in a slot, if the player may work on it at this table. */
	private static @Nullable ItemStack gear(ServerPlayer player, CarvingPayloads.Carve ask) {
		BlockPos table = ask.table();
		Inventory inventory = player.getInventory();
		if (!RuneConfig.INSTANCE.runes || !player.isAlive() || player.isSpectator() || ask.slot() < 0 || ask.slot() >= inventory.getContainerSize()
			|| player.distanceToSqr(table.getX() + 0.5, table.getY() + 0.5, table.getZ() + 0.5) > REACH * REACH
			|| !player.level().getBlockState(table).is(Blocks.ENCHANTING_TABLE)) {
			return null;
		}
		ItemStack stack = inventory.getItem(ask.slot());
		return Runes.carvable(stack) && EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(ask.rune()) == ask.level() ? stack : null;
	}

	/** Carves the next step if everything it takes is there. */
	private static void carve(ServerPlayer player, CarvingPayloads.Carve ask) {
		ItemStack gear = gear(player, ask);
		Holder<Enchantment> rune = ask.rune();
		int next = ask.level() + 1;
		if (gear == null || next > Runes.top(rune) || !Runes.fits(rune, gear)) {
			return;
		}
		ItemEnchantments on = EnchantmentHelper.getEnchantmentsForCrafting(gear);
		SkillData data = Skills.data(player);
		RuneConfig.Step step = RuneConfig.INSTANCE.steps.get(Runes.step(rune, next) - 1);
		if (!Runes.compatible(rune, on) || ask.level() == 0 && Runes.used(gear) >= Runes.slots(gear, data) || !player.isCreative() && !Runes.unlocked(data, step)) {
			return;
		}
		if (!player.isCreative()) {
			Inventory inventory = player.getInventory();
			Predicate<ItemStack> runes = isRune(rune, step.greater());
			Predicate<ItemStack> dust = s -> s.is(dust(step.greater()));
			// Only plain material: a renamed or otherwise special item is not taken.
			Predicate<ItemStack> material = s -> s.is(step.item()) && s.getComponentsPatch().isEmpty();
			Runes.Price price = Runes.price(step, RuneConfig.INSTANCE.dustPerRune, data, Runes.count(inventory, runes));
			if (ask.level() == 0 && price.runes() == 0 && Runes.fromChambers(rune) || Runes.count(inventory, dust) < price.dust() || Runes.count(inventory, material) < price.amount() || player.experienceLevel < price.xp()) {
				return;
			}
			boolean keeps = player.getRandom().nextFloat() < data.value(Upgrade.STEADY_HAND);
			if (keeps) {
				player.sendSystemMessage(Component.literal("Steady hand: your runes are still good.").withStyle(ChatFormatting.AQUA));
			} else {
				take(inventory, runes, price.runes());
				take(inventory, dust, price.dust());
			}
			take(inventory, material, price.amount());
			player.giveExperienceLevels(-price.xp());
		}
		EnchantmentHelper.updateEnchantments(gear, e -> e.set(rune, next));
		player.getInventory().setChanged();
		player.inventoryMenu.broadcastChanges();

		int worth = Runes.step(rune, next);
		Skills.addXp(player, Skill.ENCHANTING, carvingXp(worth));
		String key = rune.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		Skills.trialEvent(player, Skill.ENCHANTING, Trial.Kind.CARVE, key, worth, step.greater() ? 1 : 0);
		Deeds.event(player, "rune", key, 1);
		Deeds.max(player, "max/rune", next);
		show(player, ask.table(), worth);
		if (ServerPlayNetworking.canSend(player, CarvingPayloads.Done.TYPE)) {
			ServerPlayNetworking.send(player, new CarvingPayloads.Done(next));
		}
	}

	/** Enchanting XP for a step. */
	static int carvingXp(int step) {
		return step <= 5 ? 60 * step : 400 * (step - 5);
	}

	private static void show(ServerPlayer player, BlockPos table, int worth) {
		ServerLevel level = player.level();
		double x = table.getX() + 0.5;
		double y = table.getY() + 1.1;
		double z = table.getZ() + 0.5;
		level.sendParticles(ParticleTypes.ENCHANT, x, y + 1, z, 30 + worth * 6, 0.4, 0.3, 0.4, 0.6);
		if (worth > 5) {
			level.sendParticles(ParticleTypes.END_ROD, x, y, z, worth, 0.2, 0.3, 0.2, 0.05);
		}
		level.playSound(null, table, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1f, 1.1f - worth * 0.02f);
		level.playSound(null, table, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.7f, 0.8f);
	}

	/** Takes a rune off again to free its slot. Nothing comes back. */
	private static void scrape(ServerPlayer player, CarvingPayloads.Carve ask) {
		ItemStack gear = gear(player, ask);
		if (gear == null || ask.level() == 0 || Runes.isCurse(ask.rune())) {
			return;
		}
		EnchantmentHelper.updateEnchantments(gear, e -> e.set(ask.rune(), 0));
		player.getInventory().setChanged();
		player.inventoryMenu.broadcastChanges();
		player.level().playSound(null, ask.table(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.7f, 1.2f);
	}

	private static void take(Inventory inventory, Predicate<ItemStack> what, int n) {
		for (int i = 0; i < inventory.getContainerSize() && n > 0; i++) {
			ItemStack s = inventory.getItem(i);
			if (what.test(s)) {
				int taken = Math.min(n, s.getCount());
				s.shrink(taken);
				n -= taken;
			}
		}
	}

	// --- Books ---

	/** Runes in an enchanted book: more for a higher level. */
	public static List<ItemStack> fromBook(ItemStack book) {
		List<ItemStack> out = new ArrayList<>();
		for (var e : EnchantmentHelper.getEnchantmentsForCrafting(book).entrySet()) {
			if (!Runes.isCurse(e.getKey())) {
				out.add(stack(e.getKey(), false, Math.min(5, (e.getIntValue() + 1) / 2)));
			}
		}
		return out;
	}
}
