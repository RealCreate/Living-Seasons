package net.livingseasons.work;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragon.ElderDragon;
import net.livingseasons.dragon.MorselItem;
import net.livingseasons.people.HomeVillages;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.VillagerConfig;
import net.livingseasons.wishes.VillageDragons;
import net.livingseasons.work.TradePayloads.RoostAsk;
import net.livingseasons.work.TradePayloads.RoostPage;
import net.livingseasons.work.Works.Post;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** A place where dragons stay, and those who look after them. Whatever is done to a dragon here, it only ever obeys its owner. */
final class Roost {
	/** What someone chose for a dragon to eat, or nothing for plain meat, which never changes what it is. */
	private static final AttachmentType<DragonKind> DIET = AttachmentRegistry.<DragonKind>create(LivingSeasons.id("dragon_diet"), b -> b.persistent(DragonKind.CODEC));
	/** When a keeper fed it last, in game time. */
	private static final AttachmentType<Long> FED = AttachmentRegistry.<Long>create(LivingSeasons.id("dragon_fed"), b -> b.persistent(Codec.LONG));
	/** Ten meals a day for one that grows, and food as fast as they can bring it for one that is hurt. */
	private static final int MEALS = 2400, SOON = 200;
	private static final int MOST = 8;
	/** How far from the post the dragon that guards the village is looked after. */
	private static final int GUARD = 64;

	private Roost() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(RoostPage.TYPE, RoostPage.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RoostAsk.TYPE, RoostAsk.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RoostAsk.TYPE, (payload, context) -> asked(context.player(), payload));
	}

	private static List<Dragon> dragons(ServerLevel level, Post post) {
		return level.getEntitiesOfClass(Dragon.class, new AABB(post.pos()).inflate(post.radius(), 8, post.radius()), d -> d.isAlive() && d.isTame() && d.isOrderedToSit() && !d.isVehicle() && post.covers(d.getX(), d.getZ()))
			.stream().limit(MOST).toList();
	}

	static void look(Site site, Consumer<Chore> found) {
		if (!VillagerConfig.INSTANCE.dragonKeepers) {
			return;
		}
		for (Dragon dragon : dragons(site.level, site.post)) {
			found.accept(new Feed(dragon));
			if (!(dragon instanceof ElderDragon)) {
				found.accept(new Brush(dragon));
			}
		}
		for (Dragon dragon : site.level.getEntitiesOfClass(Dragon.class, new AABB(site.post.pos()).inflate(GUARD, 24, GUARD), d -> d.isAlive() && VillageDragons.isBonded(d) && !d.isWild())) {
			found.accept(new Feed(dragon));
		}
	}

	private static boolean isPlain(ItemStack stack) {
		return (stack.is(ItemTags.MEAT) || stack.is(ItemTags.FISHES)) && Dragon.taste(stack) == null;
	}

	/** What may be given to it. Golden apples and morsels stay for the player. */
	private static Predicate<ItemStack> menu(Dragon dragon) {
		if (dragon instanceof net.livingseasons.dragon.Drake drake) {
			return drake::isFood;
		}
		DragonKind diet = dragon.getAttached(DIET);
		return diet == null ? Roost::isPlain : s -> Dragon.taste(s) == diet && !(s.getItem() instanceof MorselItem) && !s.is(Items.GOLDEN_APPLE) && !s.is(Items.ENCHANTED_GOLDEN_APPLE);
	}

	/** Raw meat first, because the workers want theirs cooked. */
	private static ItemStack meal(Hand hand, Dragon dragon) {
		ItemStack chosen = dragon.hasAttached(DIET) || dragon instanceof net.livingseasons.dragon.Drake ? hand.fetch(menu(dragon)) : ItemStack.EMPTY;
		ItemStack raw = chosen.isEmpty() ? hand.fetch(s -> isPlain(s) && !Goods.MEALS.contains(s.getItem())) : chosen;
		return raw.isEmpty() ? hand.fetch(Roost::isPlain) : raw;
	}

	private abstract static class Care extends Chores.With {
		final Dragon dragon;

		Care(String doing, Dragon dragon, int ticks, int xp, int wear) {
			super(doing, dragon, ticks, xp, wear, null);
			this.dragon = dragon;
			reach = 2.6 + dragon.getBbWidth() / 2;
		}

		@Override
		boolean ready(Hand hand) {
			return dragon.isAlive() && !dragon.isVehicle() && !dragon.isFlying() && (VillageDragons.isBonded(dragon) || dragon.isOrderedToSit() && (hand.chore != this || super.ready(hand)));
		}

		@Override
		boolean stays() {
			return true;
		}

		@Override
		Component doing() {
			return Component.translatable("livingseasons.doing." + (this instanceof Feed ? "feed_dragon" : "brush_dragon"), dragon.getDisplayName());
		}
	}

	private static final class Feed extends Care {
		Feed(Dragon dragon) {
			super("feed_dragon", dragon, 60, 8, 0);
		}

		@Override
		boolean ready(Hand hand) {
			boolean hurt = dragon.getHealth() < dragon.getMaxHealth() - 1, grows = !VillageDragons.isBonded(dragon) && dragon.growth() < dragon.most() && !(dragon instanceof ElderDragon);
			Store store = hand.store();
			return super.ready(hand) && (hurt || grows) && hand.level.getGameTime() - dragon.getAttachedOrElse(FED, -100000L) >= (hurt ? SOON : MEALS) && store != null && (store.hasAny(Roost::isPlain) || store.hasAny(menu(dragon)));
		}

		@Override
		void finish(Hand hand) {
			ItemStack food = meal(hand, dragon);
			if (food.isEmpty()) {
				return;
			}
			float before = dragon.growth();
			boolean hurt = dragon.getHealth() < dragon.getMaxHealth() - 1;
			dragon.setAttached(FED, hand.level.getGameTime());
			if (VillageDragons.isBonded(dragon)) {
				dragon.heal(6 + dragon.getMaxHealth() * 0.05f);
				dragon.playSound(SoundEvents.GENERIC_EAT.value(), 1, 0.9f);
			} else {
				dragon.tended(food);
			}
			hand.level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, food.getItem()), dragon.getX(), dragon.getEyeY(), dragon.getZ(), 10, 0.3, 0.2, 0.3, 0.05);
			Work.smith(hand, "dragon_fed");
			if (hurt && dragon.getHealth() >= dragon.getMaxHealth() - 1) {
				Work.smith(hand, VillageDragons.isBonded(dragon) ? "guard_healed" : "dragon_healed");
			}
			if (before < Dragon.GROWN && dragon.growth() >= Dragon.GROWN) {
				Work.smith(hand, "dragon_raised");
			}
		}
	}

	private static final class Brush extends Care {
		Brush(Dragon dragon) {
			super("brush_dragon", dragon, 160, 20, 4);
		}

		@Override
		boolean ready(Hand hand) {
			return super.ready(hand) && dragon.isLoose() && !hand.fittingTool().isEmpty() && brushes(hand.level.getServer(), hand.town(), dragon);
		}

		@Override
		void during(Hand hand, int tick, int all) {
			if (tick % 20 == 5) {
				hand.level.playSound(null, dragon.blockPosition(), SoundEvents.ARMADILLO_BRUSH, SoundSource.NEUTRAL, 0.8f, 0.8f);
			}
		}

		@Override
		void finish(Hand hand) {
			// As many as the owner would get, whoever holds the brush.
			ItemStack scales = dragon.combed();
			int count = scales.getCount();
			hand.carry(scales);
			hand.level.playSound(null, dragon.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.2f, 0.7f);
			HomeVillages.residents(hand.level.getServer(), hand.town()).forEach(p -> Deeds.event(p, "work", "scales", count));
		}
	}

	private static UUID owner(Dragon dragon) {
		EntityReference<?> owner = dragon.getOwnerReference();
		return owner == null ? null : owner.getUUID();
	}

	/** Scales go to the storehouse, so only those of dragons whose owner lives here are taken. A guest keeps theirs. */
	private static boolean brushes(MinecraftServer server, String town, Dragon dragon) {
		UUID owner = owner(dragon);
		return owner != null && HomeVillages.livesIn(server, town, owner);
	}

	/** Whether a dragon that was told to stay lies at a roost: tells its owner that it is in good hands. */
	static void stays(ServerPlayer player, Dragon dragon) {
		MinecraftServer server = player.level().getServer();
		for (String town : HomeVillages.all(server)) {
			Town at = Towns.get(server, town);
			if (at == null || at.dimension() != player.level().dimension()) {
				continue;
			}
			for (Post post : Works.of(server, town).posts()) {
				if (post.job() == Job.DRAGON_KEEPER && post.covers(dragon.getX(), dragon.getZ()) && Math.abs(post.pos().getY() - dragon.getY()) < 8) {
					player.sendSystemMessage(Component.translatable("livingseasons.roost.stays", dragon.getDisplayName(), at.name()).withStyle(ChatFormatting.GOLD));
					Deeds.event(player, "work", "roost_stay", 1);
					Deeds.max(player, "max/roost", dragons(player.level(), post).size());
					return;
				}
			}
		}
	}

	// --- The page ---

	private static void asked(ServerPlayer player, RoostAsk ask) {
		HomeVillages.Residence lives = HomeVillages.of(player);
		if (lives == null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		Town town = Towns.get(server, lives.town());
		ServerLevel level = town == null ? null : server.getLevel(town.dimension());
		if (level == null) {
			return;
		}
		Works works = Works.of(server, lives.town());
		List<Dragon> all = new ArrayList<>();
		for (Post post : works.posts()) {
			if (post.job() == Job.DRAGON_KEEPER && level.isLoaded(post.pos())) {
				dragons(level, post).stream().filter(d -> !all.contains(d)).forEach(all::add);
			}
		}
		if (ask.dragon() >= 0 && ask.diet() >= -1 && ask.diet() < DragonKind.values().length) {
			for (Dragon dragon : all) {
				if (dragon.getId() == ask.dragon() && dragon.isOwnedBy(player)) {
					if (ask.diet() < 0) {
						dragon.removeAttached(DIET);
					} else {
						dragon.setAttached(DIET, DragonKind.values()[ask.diet()]);
					}
				}
			}
		}
		Store store = Store.of(level, works);
		List<RoostPage.Guest> guests = all.stream().map(d -> new RoostPage.Guest(d.getId(), d.getDisplayName().getString(), d.getOwner() == null ? "" : d.getOwner().getName().getString(), d.kind(), d.growth(),
			Math.round(100 * d.getHealth() / d.getMaxHealth()), d instanceof ElderDragon || !d.isGrown() || !brushes(server, lives.town(), d) ? -1 : (d.molt() + 1199) / 1200,
			d.getAttached(DIET) == null ? -1 : d.getAttached(DIET).ordinal(), d.isOwnedBy(player))).toList();
		Work.send(player, new RoostPage(lives.name(), works.posts().stream().anyMatch(p -> p.job() == Job.DRAGON_KEEPER), Work.workers(level, lives.town()).stream().anyMatch(v -> v.getAttachedOrThrow(Work.WORKER).job() == Job.DRAGON_KEEPER),
			store == null ? 0 : store.count(Roost::isPlain), guests));
	}
}
