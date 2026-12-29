package net.livingseasons.people;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.deeds.Deeds;
import net.livingseasons.people.PeoplePayloads.Belongs;
import net.livingseasons.people.PeoplePayloads.Choice;
import net.livingseasons.people.PeoplePayloads.Counter;
import net.livingseasons.people.PeoplePayloads.Page;
import net.livingseasons.people.PeoplePayloads.Say;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.story.Stories;
import net.livingseasons.villagers.Quests;
import net.livingseasons.villagers.Standing;
import net.livingseasons.villagers.Towns;
import net.livingseasons.villagers.Towns.Town;
import net.livingseasons.villagers.Villages;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Talking with villagers. The player picks one of a few things to say, and the villager answers by who they are and how they feel. */
public final class Talks {
	private static final double REACH = 8;
	/** Lines for each kind of answer, see livingseasons.talk in the language file. */
	private static final int CHATS = 3, HELLOS = 2;
	/** Days until someone wishes for something else. */
	private static final int WISH_DAYS = 2;
	/** More talks than this on one day cheer nobody up any more. */
	private static final int ENOUGH = 3;
	private static final Item[] WISHES = {Items.APPLE, Items.BREAD, Items.COOKIE, Items.PUMPKIN_PIE, Items.CAKE, Items.HONEY_BOTTLE, Items.SWEET_BERRIES, Items.BAKED_POTATO, Items.COOKED_SALMON,
		Items.POPPY, Items.CORNFLOWER, Items.OXEYE_DAISY, Items.SUNFLOWER, Items.BOOK, Items.LANTERN, Items.PAINTING, Items.FLOWER_POT, Items.ITEM_FRAME, Items.CLOCK, Items.LEATHER_BOOTS};
	private static final Item[] CHILD_WISHES = {Items.COOKIE, Items.SWEET_BERRIES, Items.SNOWBALL, Items.SLIME_BALL, Items.EGG, Items.APPLE, Items.FEATHER, Items.STICK, Items.MELON_SLICE, Items.DANDELION};

	/** The player has just chosen to trade, even if they still sneak. */
	private static boolean trading;

	private Talks() {
	}

	static void init() {
		PayloadTypeRegistry.clientboundPlay().register(Counter.TYPE, Counter.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Page.TYPE, Page.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Say.TYPE, Say.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Say.TYPE, (payload, context) -> said(context.player(), payload));
	}

	/** The trading screen is open: from there the player can also just talk. */
	public static void atCounter(ServerPlayer player, Villager villager) {
		if (People.of(villager) != null && ServerPlayNetworking.canSend(player, Counter.TYPE)) {
			ServerPlayNetworking.send(player, new Counter(villager.getId()));
		}
	}

	/**
	 * A player clicks on a villager.
	 *
	 * @return whether they talk now, instead of what the game does. Those who have something to trade do that first, unless the player sneaks.
	 */
	public static boolean meet(Player player, Villager villager) {
		if (trading || People.of(villager) == null || !villager.isAlive() || villager.isTrading() || player.isSpectator()) {
			return false;
		}
		if (villager.isSleeping()) {
			if (player instanceof ServerPlayer p && villager.hasAttached(People.RESTS)) {
				p.sendSystemMessage(Component.translatable("livingseasons.talk.rests", People.of(villager).name()), true);
			}
			return false;
		}
		if (!(player instanceof ServerPlayer p)) {
			return player.isSecondaryUseActive() || villager.isBaby();
		}
		if (!p.isSecondaryUseActive() && !villager.isBaby() && !villager.getOffers().isEmpty() && !(Mayors.isMayor(villager) && HomeVillages.of(p) == null) || !ServerPlayNetworking.canSend(p, Page.TYPE)) {
			return false;
		}
		p.awardStat(net.minecraft.stats.Stats.TALKED_TO_VILLAGER);
		greet(p, villager);
		return true;
	}

	private static void greet(ServerPlayer player, Villager villager) {
		Person person = People.of(villager);
		villager.getNavigation().stop();
		BehaviorUtils.lookAtEntity(villager, player);
		boolean angry = isAngry(player, villager);
		villager.playSound(angry ? SoundEvents.VILLAGER_NO : SoundEvents.VILLAGER_AMBIENT, 1, villager.getVoicePitch());
		String kind = angry ? "outlaw" : Mayors.isMayor(villager) ? "mayor" : villager.isBaby() ? "child" : Person.feeling(person.mood()) < 2 ? "sad" : person.trait().getSerializedName();
		open(player, villager, Component.translatable("livingseasons.talk.hello." + kind + "." + (1 + player.getRandom().nextInt(HELLOS)), player.getName(), person.name()));
	}

	private static boolean isAngry(ServerPlayer player, Villager villager) {
		Town town = People.town(villager);
		return town != null && !player.isCreative() && Villages.standing(player, town) == Standing.OUTLAW;
	}

	private static void open(ServerPlayer player, Villager villager, Component line) {
		net.livingseasons.work.Work.hold(villager);
		Person person = People.of(villager);
		ServerLevel level = player.level();
		Town town = People.town(villager);
		HomeVillages.Residence lives = HomeVillages.of(player);
		Belongs belongs = lives == null || town == null || !lives.town().equals(town.id()) ? Belongs.NO_MATTER : person.home().equals(lives.town()) ? Belongs.YES : Belongs.NO;
		ServerPlayNetworking.send(player, new Page(villager.getId(), town == null ? "" : town.name(), line, wish(level, villager, person), People.children(level, villager, person),
			!villager.isBaby() && !villager.getOffers().isEmpty(), town != null && Quests.isMaster(villager), belongs));
	}

	private static long period(ServerLevel level) {
		return Villages.today(level.getServer()) / WISH_DAYS;
	}

	/** What someone would like to have now, or nothing if they just got it. */
	private static ItemStack wish(ServerLevel level, Villager villager, Person person) {
		long period = period(level);
		if (person.tale().given() == period) {
			return ItemStack.EMPTY;
		}
		Item[] all = villager.isBaby() ? CHILD_WISHES : WISHES;
		return new ItemStack(all[RandomSource.create(villager.getUUID().getLeastSignificantBits() ^ period * 341873128712L).nextInt(all.length)]);
	}

	private static void said(ServerPlayer player, Say say) {
		if (!player.isAlive() || player.isSpectator() || !(player.level().getEntity(say.villager()) instanceof Villager villager) || !villager.isAlive() || villager.distanceTo(player) > REACH) {
			return;
		}
		Person person = People.of(villager);
		if (person == null || villager.isSleeping() || villager.isTrading() && villager.getTradingPlayer() != player) {
			return;
		}
		if (say.choice() == Choice.OPEN) {
			if (player.hasContainerOpen()) {
				player.closeContainer();
			}
			greet(player, villager);
			return;
		}
		if (villager.isTrading()) {
			return;
		}
		if (isAngry(player, villager)) {
			greet(player, villager);
			return;
		}
		Town town = People.town(villager);
		switch (say.choice()) {
			case CHAT -> {
				talked(player, villager, 4);
				Deeds.event(player, "talk", "any", 1);
				Deeds.event(player, "nature", person.trait().getSerializedName(), 1);
				open(player, villager, chat(player, villager, People.of(villager)));
			}
			case JOKE -> {
				boolean funny = person.trait().humor + player.getRandom().nextInt(4) + (person.mood() >= 40 ? 1 : 0) >= 3;
				talked(player, villager, funny ? 6 : -2);
				Deeds.event(player, "joke", funny ? "good" : "bad", 1);
				villager.playSound(funny ? SoundEvents.VILLAGER_CELEBRATE : SoundEvents.VILLAGER_NO, 1, villager.getVoicePitch());
				open(player, villager, Component.translatable("livingseasons.talk.joke." + (funny ? "good." : "bad.") + (1 + player.getRandom().nextInt(4))));
			}
			case NEWS -> open(player, villager, Stories.hearsay(player));
			case GIVE -> give(player, villager, person, town);
			case TRADE -> {
				if (!villager.isBaby() && !villager.getOffers().isEmpty()) {
					trading = true;
					villager.mobInteract(player, InteractionHand.MAIN_HAND);
					trading = false;
				}
			}
			case QUESTS -> {
				if (town != null && Quests.isMaster(villager)) {
					Quests.open(player, villager, town);
				}
			}
			case LIVE -> {
				if (town != null && Mayors.isMayor(villager)) {
					String answer = HomeVillages.request(player, town);
					if (answer.equals("yes")) {
						villager.playSound(SoundEvents.VILLAGER_CELEBRATE, 1, villager.getVoicePitch());
						Deeds.event(player, "home", "mayor", 1);
					}
					open(player, villager, Component.translatable("livingseasons.talk.mayor." + answer, player.getName(), town.name()));
				}
			}
			case SPLIT -> {
				HomeVillages.Residence lives = HomeVillages.of(player);
				if (town != null && lives != null && person.home().equals(lives.town()) && town.id().equals(lives.town()) && person.partner().isPresent()) {
					String partner = person.partnerName(), answer = Families.split(player, villager, town);
					villager.playSound(SoundEvents.VILLAGER_NO, 1, villager.getVoicePitch());
					open(player, villager, Component.translatable("livingseasons.talk.split." + answer, partner));
				}
			}
			case JOIN, LEAVE -> {
				boolean join = say.choice() == Choice.JOIN;
				HomeVillages.list(player, villager, join);
				open(player, villager, Component.translatable("livingseasons.talk." + (join ? "join" : "leave"), town == null ? "" : town.name()));
			}
			default -> {
			}
		}
	}

	/** Company cheers people up, a few times a day. */
	private static void talked(ServerPlayer player, Villager villager, int mood) {
		Person person = People.of(villager);
		long today = Villages.today(player.level().getServer());
		int talks = person.tale().day() == today ? person.tale().talks() : 0;
		People.set(villager, person.remembers(new Person.Tale(today, talks + 1, person.tale().given())).feels(person.mood() + (talks < ENOUGH || mood < 0 ? mood : 0)));
		if (talks < ENOUGH && mood > 0) {
			player.level().sendParticles(ParticleTypes.HEART, villager.getX(), villager.getY(1.1), villager.getZ(), 2, 0.3, 0.2, 0.3, 0);
		}
	}

	private static Component chat(ServerPlayer player, Villager villager, Person person) {
		RandomSource random = player.getRandom();
		ServerLevel level = player.level();
		String n = "." + (1 + random.nextInt(CHATS));
		if (villager.isBaby()) {
			return Component.translatable("livingseasons.talk.chat.child" + n, person.mother(), person.father());
		}
		if (Person.feeling(person.mood()) == 0) {
			return Component.translatable("livingseasons.talk.chat.sad" + n);
		}
		Town town = People.town(villager);
		return switch (random.nextInt(6)) {
			case 0 -> Component.translatable("livingseasons.talk.job." + known(Quests.job(villager)));
			case 1 -> !person.partnerName().isEmpty() ? Component.translatable("livingseasons.talk." + (person.partner().isPresent() ? "partner" : "widow") + n, person.partnerName())
				: Component.translatable("livingseasons.talk.alone" + n);
			case 2 -> SeasonClock.isActive() ? Component.translatable("livingseasons.talk.season." + SeasonClock.season().id() + "." + (1 + random.nextInt(2)))
				: Component.translatable("livingseasons.talk.trait." + person.trait().getSerializedName() + n);
			case 3 -> level.isRaining() ? Component.translatable("livingseasons.talk.rain" + n) : town != null ? Component.translatable("livingseasons.talk.town" + n, town.name())
				: Component.translatable("livingseasons.talk.trait." + person.trait().getSerializedName() + n);
			default -> Component.translatable("livingseasons.talk.trait." + person.trait().getSerializedName() + n);
		};
	}

	/** Other mods have jobs that we know nothing about. */
	private static String known(String job) {
		return List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker", "librarian", "mason", "nitwit", "shepherd", "toolsmith", "weaponsmith").contains(job) ? job : "none";
	}

	private static void give(ServerPlayer player, Villager villager, Person person, @org.jspecify.annotations.Nullable Town town) {
		ServerLevel level = player.level();
		ItemStack wish = wish(level, villager, person);
		if (wish.isEmpty()) {
			open(player, villager, Component.translatable("livingseasons.talk.wish.none"));
			return;
		}
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			// Nobody loses a renamed or otherwise special thing.
			if (stack.is(wish.getItem()) && stack.getComponentsPatch().isEmpty()) {
				stack.shrink(1);
				inventory.setChanged();
				People.set(villager, person.remembers(new Person.Tale(person.tale().day(), person.tale().talks(), period(level))).feels(person.mood() + 20));
				villager.playSound(SoundEvents.VILLAGER_YES, 1, villager.getVoicePitch());
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getY(0.8), villager.getZ(), 10, 0.4, 0.4, 0.4, 0);
				Deeds.event(player, "wish", villager.isBaby() ? "child" : "grown", 1);
				if (town != null) {
					Villages.thank(player, town, 5, "kind");
				}
				open(player, villager, Component.translatable("livingseasons.talk.wish.thanks." + (1 + player.getRandom().nextInt(3)), wish.getHoverName()));
				return;
			}
		}
		open(player, villager, Component.translatable("livingseasons.talk.wish.ask", wish.getHoverName()));
	}
}
