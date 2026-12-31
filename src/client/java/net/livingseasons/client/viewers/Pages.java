package net.livingseasons.client.viewers;

import net.livingseasons.bosses.BossPowers;
import net.livingseasons.bosses.BossKind;
import net.livingseasons.bosses.BossItems;
import net.livingseasons.LivingSeasons;
import net.livingseasons.backpack.Backpacks;
import net.livingseasons.backpack.PackScales;
import net.livingseasons.backpack.PackTier;
import net.livingseasons.backpack.PackWork;
import net.livingseasons.carts.CartLook;
import net.livingseasons.carts.CartTier;
import net.livingseasons.carts.Carts;
import net.livingseasons.ships.ShipLook;
import net.livingseasons.ships.ShipTier;
import net.livingseasons.ships.Ships;
import net.livingseasons.carving.Carving;
import net.livingseasons.carving.RuneConfig;
import net.livingseasons.carving.RuneMill;
import net.livingseasons.carving.Runes;
import net.livingseasons.carving.Salvage;
import net.livingseasons.dragon.DragonKind;
import net.livingseasons.dragonarmor.DragonArmor;
import net.livingseasons.dragonarmor.DragonConfig;
import net.livingseasons.dragonarmor.DragonEssence;
import net.livingseasons.dragonarmor.DragonGear;
import net.livingseasons.dragonarmor.DragonTools;
import net.livingseasons.dragonarmor.Tempering;
import net.livingseasons.dragonarmor.Work;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.SkillData;
import net.livingseasons.skills.SkillsConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ItemLike;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Everything the mod makes in its own ways, for item viewers such as JEI and REI: what the dragon forge, the rune table, the rune mill,
 * the workshops of a cart and a ship and the one of a backpack do. Plain crafting recipes are not here, the viewers find those by themselves. Nothing in this class
 * knows either viewer, so it is the one place to add something new.
 */
public final class Pages {
	/** A tab in the viewer. */
	public enum Kind {
		DRAGON_FORGE(DragonArmor.FORGE, DragonArmor.FORGE),
		RUNE_TABLE(Items.ENCHANTING_TABLE, Items.ENCHANTING_TABLE),
		RUNE_MILL(RuneMill.BLOCK, RuneMill.BLOCK),
		ENCHANTED_BOOK(Items.ENCHANTED_BOOK, null),
		CART_WORKSHOP(Carts.ITEM, Carts.ITEM),
		SHIP_WORKSHOP(Ships.ITEM, Ships.ITEM),
		BACKPACK(Backpacks.ITEMS.get(PackTier.TRAVELER), null);

		public final ItemLike icon;
		/** Where it is done, or null if that is nowhere in particular. */
		public final @Nullable ItemLike station;

		Kind(ItemLike icon, @Nullable ItemLike station) {
			this.icon = icon;
			this.station = station;
		}

		public Identifier id() {
			return LivingSeasons.id(name().toLowerCase(Locale.ROOT));
		}

		public Component title() {
			return Component.translatable("livingseasons.viewer." + name().toLowerCase(Locale.ROOT));
		}
	}

	/**
	 * One place on a page.
	 *
	 * @param any    what can lie there. Places with equally many things change together
	 * @param listed whether the viewer finds the page when a player looks up what is in this place
	 */
	public record Place(List<ItemStack> any, boolean listed) {
		static Place of(ItemLike item, int count) {
			return new Place(List.of(new ItemStack(item, count)), true);
		}

		Place unlisted() {
			return new Place(any, false);
		}
	}

	/** What is on a page: things that go in, things that come out, and lines of text below. */
	public record Content(List<Place> in, List<Place> out, List<Component> lines) {
	}

	/** A page. Its content is made anew whenever it is shown, because a server tells its prices only after the viewers have started. */
	public record Page(Kind kind, Identifier id, Supplier<Content> source) {
		public Content content() {
			return source.get();
		}
	}

	/** The size of every page, without the frame of the viewer. */
	public static final int WIDTH = 168;
	public static final int LINES = 5;
	public static final int LINE = 10;
	public static final int HEIGHT = 24 + LINES * LINE;

	private Pages() {
	}

	/** In the middle between what goes in and what comes out: where the arrow stands. */
	static int arrow(Content content) {
		int from = content.in().size() * 18;
		int to = WIDTH - content.out().size() * 18;
		return (from + to - 23) / 2;
	}

	public static List<Page> all(HolderLookup.Provider registries) {
		List<Page> out = new ArrayList<>();
		forge(out);
		if (RuneConfig.INSTANCE.runes) {
			runes(out, registries);
		}
		mill(out);
		carts(out);
		ships(out);
		backpacks(out);
		return out;
	}

	private static void add(List<Page> out, Kind kind, String name, Supplier<Content> source) {
		out.add(new Page(kind, LivingSeasons.id(kind.name().toLowerCase(Locale.ROOT) + "/" + name), source));
	}

	private static Component text(String key, Object... args) {
		return Component.translatable("livingseasons.viewer." + key, args);
	}

	private static Component roman(int level) {
		return Component.translatable("enchantment.level." + level);
	}

	/** Every item that passes, as the game has it. */
	private static List<ItemStack> items(Predicate<ItemStack> which) {
		return BuiltInRegistries.ITEM.stream().map(ItemStack::new).filter(s -> !s.isEmpty() && which.test(s)).toList();
	}

	/** What a skill has to be for a step, and the experience levels it takes. Null if it asks for neither. */
	private static @Nullable Component price(Skill skill, int level, int prestige, int xp) {
		boolean asks = SkillsConfig.INSTANCE.skills && (level > 1 || prestige > 0);
		if (!asks) {
			return xp > 0 ? text("levels", xp) : null;
		}
		Component needs = prestige > 0 ? text("prestige", skill.displayName, prestige) : text("skill", skill.displayName, level);
		return xp > 0 ? text("needs.levels", needs, xp) : text("needs", needs);
	}

	private static List<Component> lines(@Nullable Component... lines) {
		List<Component> out = new ArrayList<>();
		for (Component line : lines) {
			if (line != null) {
				out.add(line);
			}
		}
		return out;
	}

	// --- The dragon forge ---

	private static void forge(List<Page> out) {
		for (int i = 1; i <= DragonGear.MAX; i++) {
			int level = i;
			add(out, Kind.DRAGON_FORGE, "scales_" + i, () -> graft(Work.SCALES, null, level, DragonConfig.INSTANCE.scales[level - 1], null));
		}
		for (DragonKind kind : DragonKind.values()) {
			add(out, Kind.DRAGON_FORGE, kind.getSerializedName() + "_scales", () -> {
				DragonConfig.Step[] steps = DragonConfig.INSTANCE.elements;
				DragonConfig.Step last = steps[steps.length - 1];
				return graft(Work.ELEMENT, kind, 1, steps[0], SkillsConfig.INSTANCE.skills ? text("further_scales", last.parts(), last.glue(), Skill.DRAGONCRAFT.displayName, last.level())
					: text("further_scales.free", last.parts(), last.glue()));
			});
		}
		add(out, Kind.DRAGON_FORGE, "elder_armor", () -> graft(Work.ELDER, null, 1, DragonConfig.INSTANCE.elder, text("elder_armor")));
		add(out, Kind.DRAGON_FORGE, "wings", () -> graft(Work.WINGS, null, 1, DragonConfig.INSTANCE.wings, text("wings")));
		for (int i = 1; i <= DragonGear.MAX; i++) {
			int level = i;
			add(out, Kind.DRAGON_FORGE, "wing_shards_" + i, () -> graft(Work.SHARDS, null, level, DragonConfig.INSTANCE.shards[level - 1], null));
		}
		for (EquipmentSlot slot : DragonGear.SLOTS) {
			for (int step : new int[]{1, 5, 10, 15, 20}) {
				add(out, Kind.DRAGON_FORGE, "step_" + step + "_" + slot.getName(), () -> temper(slot, step));
			}
		}
		add(out, Kind.RUNE_MILL, "battle_scrap", Pages::battleScrap);
		mill(out, Work.SPLIT, null, DragonArmor.SCALE, DragonArmor.SHARD);
		for (DragonKind kind : DragonKind.values()) {
			mill(out, Work.SPLIT, kind, DragonArmor.SCALES.get(kind), DragonArmor.SHARDS.get(kind));
			mill(out, Work.GRIND, kind, DragonArmor.SHARDS.get(kind), DragonArmor.DUSTS.get(kind));
			for (int i = 1; i <= DragonEssence.MAX; i++) {
				int level = i;
				add(out, Kind.DRAGON_FORGE, kind.getSerializedName() + "_dust_" + i, () -> graft(Work.INFUSE, kind, level, DragonConfig.INSTANCE.dust[level - 1],
					level == 1 && SkillsConfig.INSTANCE.skills ? text("second_dust", Skill.DRAGONCRAFT.displayName, DragonConfig.INSTANCE.fusionLevel) : null));
			}
		}
		add(out, Kind.DRAGON_FORGE, "elder_tools", () -> onto(DragonTools::fits, Work.ELDER, null, 1, DragonConfig.INSTANCE.elder, text("elder_tools")));
	}

	/** Splitting and grinding: one material becomes another. */
	private static void mill(List<Page> out, Work work, @Nullable DragonKind kind, Item from, Item to) {
		String of = kind == null ? "dragon" : kind.getSerializedName();
		add(out, Kind.DRAGON_FORGE, work.name().toLowerCase(Locale.ROOT) + "_" + of, () -> {
			DragonConfig c = DragonConfig.INSTANCE;
			boolean grind = work == Work.GRIND;
			return new Content(List.of(Place.of(from, 1)), List.of(Place.of(to, grind ? c.dustPerShard : c.shardsPerScale)),
				lines(Component.translatable("livingseasons.dragon_forge.do." + (grind ? "grind" : "split")), price(Skill.DRAGONCRAFT, grind ? c.grindLevel : c.splitLevel, 0, 0)));
		});
	}

	/** A step of netherite armor. There are more of them than pages, so these stand for all. */
	private static Content temper(EquipmentSlot slot, int step) {
		List<ItemStack> before = new ArrayList<>(), after = new ArrayList<>();
		for (ItemStack gear : items(s -> Tempering.netherite(s) && DragonGear.slot(s) == slot)) {
			if (step > 1) {
				gear.set(Tempering.STEPS, step - 1);
			}
			before.add(gear);
			ItemStack done = gear.copy();
			DragonArmor.apply(done, Work.TEMPER, null);
			after.add(done);
		}
		List<Place> in = new ArrayList<>();
		in.add(new Place(before, true));
		Tempering.cost(step, slot, DragonConfig.INSTANCE.stepCost).forEach(c -> in.add(Place.of(c.item(), c.count())));
		return new Content(in, List.of(new Place(after, false)), lines(Component.translatable("livingseasons.dragon_forge.do.temper", step), text("levels", Tempering.xp(step)), text("temper")));
	}

	private static Content battleScrap() {
		List<ItemStack> won = items(Tempering::netherite);
		won.forEach(s -> s.set(Tempering.WON, net.minecraft.util.Unit.INSTANCE));
		int most = Tempering.back(won.getFirst(), 1, 1, 1).getFirst().count();
		return new Content(List.of(new Place(won, true)), List.of(Place.of(DragonArmor.BATTLE_SCRAP, most)), lines(text("battle_scrap"), text("battle_scrap.worn"), text("mill.worn")));
	}

	private static Content graft(Work work, @Nullable DragonKind kind, int level, DragonConfig.Step step, @Nullable Component more) {
		Predicate<ItemStack> fits = work == Work.INFUSE ? DragonTools::fits
			: work == Work.WINGS || work == Work.SHARDS ? s -> DragonGear.slot(s) == EquipmentSlot.CHEST : s -> DragonGear.slot(s) != null;
		return onto(fits, work, kind, level, step, more);
	}

	/** Something goes onto a piece of gear, which is shown as it was before and as it is after. */
	private static Content onto(Predicate<ItemStack> fits, Work work, @Nullable DragonKind kind, int level, DragonConfig.Step step, @Nullable Component more) {
		List<ItemStack> before = new ArrayList<>();
		List<ItemStack> after = new ArrayList<>();
		for (ItemStack gear : items(fits)) {
			prepare(gear, work, kind, level);
			before.add(gear);
			ItemStack done = gear.copy();
			DragonArmor.apply(done, work, kind);
			after.add(done);
		}
		List<Place> in = new ArrayList<>();
		in.add(new Place(before, true));
		in.add(Place.of(DragonArmor.part(work, kind), step.parts()));
		if (step.glue() > 0) {
			in.add(Place.of(DragonArmor.glue(), step.glue()));
		}
		Component what = switch (work) {
			case ELEMENT -> Component.translatable("livingseasons.dragon_forge.do.element", Component.translatable("livingseasons.essence.kind." + kind.getSerializedName()));
			case INFUSE -> text("dust", new ItemStack(DragonArmor.DUSTS.get(kind)).getHoverName(), roman(level));
			case SCALES, SHARDS -> Component.translatable("livingseasons.dragon_forge.do." + work.name().toLowerCase(Locale.ROOT), roman(level));
			default -> Component.translatable("livingseasons.dragon_forge.do." + work.name().toLowerCase(Locale.ROOT));
		};
		// Gear is not listed as made here: nobody who looks up a helmet wants to see what goes onto it.
		return new Content(in, List.of(new Place(after, false)), lines(what, price(Skill.DRAGONCRAFT, step.level(), 0, step.xp()), more));
	}

	/** Brings a piece of gear to where a step begins. */
	private static void prepare(ItemStack gear, Work work, @Nullable DragonKind kind, int level) {
		if (DragonGear.slot(gear) == null) {
			for (DragonKind each : DragonKind.values()) {
				for (int i = 0; i < (work == Work.ELDER ? DragonEssence.MAX : each == kind ? level - 1 : 0); i++) {
					DragonArmor.apply(gear, Work.INFUSE, each);
				}
			}
			return;
		}
		int scales = switch (work) {
			case SCALES -> level - 1;
			case ELEMENT, ELDER -> DragonGear.MAX;
			default -> 1;
		};
		for (int i = 0; i < scales; i++) {
			DragonArmor.apply(gear, Work.SCALES, null);
		}
		if (work == Work.SHARDS) {
			DragonArmor.apply(gear, Work.WINGS, null);
			for (int i = 1; i < level; i++) {
				DragonArmor.apply(gear, Work.SHARDS, null);
			}
		} else if (work == Work.ELDER) {
			for (DragonKind each : DragonKind.values()) {
				DragonArmor.apply(gear, Work.ELEMENT, each);
			}
		}
	}

	// --- Runes ---

	private static void runes(List<Page> out, HolderLookup.Provider registries) {
		List<Holder.Reference<Enchantment>> all = runes(registries);
		for (Holder.Reference<Enchantment> rune : all) {
			String name = name(rune);
			for (int i = 1; i <= Runes.top(rune); i++) {
				int level = i;
				add(out, Kind.RUNE_TABLE, name + "_" + i, () -> carve(rune, level));
			}
		}
		for (Holder.Reference<Enchantment> rune : all) {
			if (!Runes.isLegendary(rune)) {
				add(out, Kind.ENCHANTED_BOOK, name(rune), () -> open(rune));
			}
		}
	}

	/** Every enchantment that there is a rune of. */
	public static List<Holder.Reference<Enchantment>> runes(HolderLookup.Provider registries) {
		return registries.lookupOrThrow(Registries.ENCHANTMENT).listElements().filter(e -> !Runes.isCurse(e)).toList();
	}

	private static String name(Holder.Reference<Enchantment> rune) {
		Identifier id = rune.key().identifier();
		return id.getNamespace().equals("minecraft") ? id.getPath() : id.getNamespace() + "/" + id.getPath();
	}

	/** One step of a rune. The first shows all the gear that it fits and is found by looking up any of it, the others only the best. */
	private static Content carve(Holder<Enchantment> rune, int level) {
		RuneConfig cfg = RuneConfig.INSTANCE;
		RuneConfig.Step step = cfg.steps.get(Runes.step(rune, level) - 1);
		List<ItemStack> gear = items(s -> Runes.carvable(s) && Runes.fits(rune, s));
		if (level > 1 && !gear.isEmpty()) {
			gear = List.of(gear.stream().filter(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().startsWith("netherite_")).findFirst().orElse(gear.getLast()));
		}
		List<ItemStack> before = new ArrayList<>();
		List<ItemStack> after = new ArrayList<>();
		for (ItemStack each : gear) {
			before.add(carved(each, rune, level - 1));
			after.add(carved(each, rune, level));
		}
		List<Place> in = new ArrayList<>();
		in.add(new Place(before, level == 1));
		if (step.runes() > 0) {
			in.add(new Place(List.of(Carving.stack(rune, step.greater(), step.runes())), true));
		}
		BossKind boss = BossPowers.bossOf(rune);
		if (boss != null) {
			in.add(Place.of(step.item() == Items.AIR ? BossItems.material(boss) : BossItems.heart(boss), step.amount()));
		} else if (step.amount() > 0 && step.item() != Items.AIR) {
			// Iron and gold are in a hundred of these steps, which would bury what else they are for.
			in.add(Place.of(step.item(), step.amount()).unlisted());
		}
		Component dust = boss != null ? text("rune.legendary") : level == 1 && Runes.fromChambers(rune) ? text("rune.real") : text("rune.dust", cfg.dustPerRune, new ItemStack(Carving.dust(step.greater())).getHoverName());
		return new Content(in, List.of(new Place(after, false)), lines(Enchantment.getFullname(rune, level).copy().setStyle(Style.EMPTY), price(Skill.ENCHANTING, step.level(), step.prestige(), step.xp()), dust));
	}

	private static ItemStack carved(ItemStack gear, Holder<Enchantment> rune, int level) {
		ItemStack out = gear.copy();
		if (level > 0) {
			EnchantmentHelper.updateEnchantments(out, e -> e.set(rune, level));
		}
		return out;
	}

	/** What an enchanted book gives to whoever uses it. */
	private static Content open(Holder<Enchantment> rune) {
		List<ItemStack> books = new ArrayList<>();
		List<ItemStack> runes = new ArrayList<>();
		for (int level = 1; level <= rune.value().getMaxLevel(); level++) {
			ItemStack book = carved(new ItemStack(Items.ENCHANTED_BOOK), rune, level);
			books.add(book);
			runes.add(Carving.fromBook(book).getFirst());
		}
		return new Content(List.of(new Place(books, true)), List.of(new Place(runes, true), Place.of(Items.BOOK, 1).unlisted()), lines(text("open_book")));
	}

	// --- The rune mill ---

	/** What each piece of armor gives when it is like new, one page for each grind. */
	private static void mill(List<Page> out) {
		for (ItemStack armor : items(Salvage::fits)) {
			Identifier id = BuiltInRegistries.ITEM.getKey(armor.getItem());
			for (int i = 0; i < RuneConfig.INSTANCE.mill.size(); i++) {
				int which = i;
				if (!Salvage.of(armor, Salvage.Rules.current(), RuneConfig.INSTANCE.mill.get(i)).isEmpty()) {
					add(out, Kind.RUNE_MILL, (id.getNamespace().equals("minecraft") ? "" : id.getNamespace() + "/") + id.getPath() + "_" + i, () -> grind(armor, which));
				}
			}
		}
	}

	private static Content grind(ItemStack armor, int which) {
		RuneConfig.Grind grind = RuneConfig.INSTANCE.mill.get(which);
		List<Place> in = new ArrayList<>();
		in.add(new Place(List.of(armor), true));
		if (grind.asks()) {
			in.add(Place.of(grind.item(), grind.amount()).unlisted());
		}
		// Not listed as a way to make iron: that would bury the others.
		List<Place> made = Salvage.of(armor, Salvage.Rules.current(), grind).stream().map(s -> new Place(List.of(s), false)).toList();
		return new Content(in, made, lines(text("mill", Component.translatable("livingseasons.mill.grind." + which), grind.materials()), text("mill.runes", grind.runes()), text("mill.worn")));
	}

	// --- Carts ---

	private static void carts(List<Page> out) {
		for (CartTier tier : CartTier.values()) {
			CartTier next = tier.next();
			if (next != null) {
				add(out, Kind.CART_WORKSHOP, next.name().toLowerCase(Locale.ROOT), () -> {
					List<Place> in = new ArrayList<>();
					in.add(new Place(List.of(cart(tier)), true));
					next.costs.forEach(cost -> in.add(place(cost)));
					return new Content(in, List.of(new Place(List.of(cart(next)), true)), lines(next.title(), text("cart")));
				});
			}
		}
	}

	private static void ships(List<Page> out) {
		for (ShipTier tier : ShipTier.values()) {
			ShipTier next = tier.next();
			if (next != null) {
				add(out, Kind.SHIP_WORKSHOP, next.name().toLowerCase(Locale.ROOT), () -> {
					List<Place> in = new ArrayList<>();
					in.add(new Place(List.of(ship(tier)), true));
					next.costs.forEach(cost -> in.add(place(cost)));
					return new Content(in, List.of(new Place(List.of(ship(next)), true)), lines(next.title(), text("ship")));
				});
			}
		}
	}

	static ItemStack ship(ShipTier tier) {
		ItemStack stack = new ItemStack(Ships.ITEM);
		stack.set(Ships.LOOK, ShipLook.DEFAULT.withTier(tier));
		return stack;
	}

	private static Place place(CartTier.Cost cost) {
		return new Place(cost.tag() == null ? List.of(new ItemStack(cost.item(), cost.count()))
			: items(s -> s.is(cost.tag())).stream().map(s -> s.copyWithCount(cost.count())).toList(), true);
	}

	// --- Backpacks ---

	private static void backpacks(List<Page> out) {
		for (PackTier tier : PackTier.values()) {
			PackTier next = tier.next();
			if (next != null) {
				add(out, Kind.BACKPACK, next.id, () -> backpack(PackWork.up(tier, SkillData.EMPTY), pack(tier, tier.scaled() ? PackScales.ALL : PackScales.NONE),
					pack(next, tier.scaled() ? PackScales.ALL : PackScales.NONE), true, next.title(), next == PackTier.ELDER ? text("backpack.all") : null));
			}
		}
		for (DragonKind kind : DragonKind.values()) {
			add(out, Kind.BACKPACK, kind.getSerializedName() + "_scales", () -> backpack(PackWork.sew(PackScales.NONE, kind, SkillData.EMPTY), pack(PackTier.DRAGONSCALE, PackScales.NONE),
				pack(PackTier.DRAGONSCALE, PackScales.NONE.with(kind)), false, text("backpack.sew", Component.translatable("livingseasons.essence.kind." + kind.getSerializedName())), text("backpack.further")));
		}
	}

	private static Content backpack(PackWork work, ItemStack before, ItemStack after, boolean listed, Component what, @Nullable Component more) {
		List<Place> in = new ArrayList<>();
		in.add(new Place(List.of(before), true));
		work.costs().forEach(cost -> in.add(place(cost)));
		return new Content(in, List.of(new Place(List.of(after), listed)), lines(what, work.level() > 0 ? price(Skill.DRAGONCRAFT, work.level(), 0, work.xp()) : null, more,
			text(work.level() > 0 ? "backpack.forge" : "backpack.how")));
	}

	private static ItemStack pack(PackTier tier, PackScales scales) {
		ItemStack stack = new ItemStack(Backpacks.ITEMS.get(tier));
		if (tier.scaled()) {
			stack.set(Backpacks.SCALES, scales);
		}
		return stack;
	}

	static ItemStack cart(CartTier tier) {
		ItemStack stack = new ItemStack(Carts.ITEM);
		stack.set(Carts.LOOK, CartLook.DEFAULT.withTier(tier));
		return stack;
	}
}
