package net.livingseasons.deeds;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.livingseasons.LivingSeasons;
import net.livingseasons.skills.Skill;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import org.jspecify.annotations.Nullable;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Our own advancements, in the order of the book: what to do for each and what you get for it. Read from
 * livingseasons.deeds.json, which tools/advancements/build_advancements.py writes along with the advancement files.
 */
public final class DeedBook {
	public record Chapter(String id, String title, String description, String icon, List<Deed> deeds) {
	}

	/** goals is null for the last deed of a chapter, which asks for all the others. */
	public record Deed(String id, @Nullable String parent, String icon, String frame, String title, String description, List<Reward> reward,
		@Nullable List<Goal> goals) {
	}

	/** Any of the stats has to reach need. It shows in this many steps, which are the criteria name1, name2 and so on. */
	public record Goal(List<String> stats, int need, int steps, String name) {
		int stepsAt(int value) {
			return value >= need ? steps : (int) ((long) value * steps / need);
		}
	}

	/** An item, enchanted or brewed with something, or XP for a skill. */
	public record Reward(@Nullable String item, @Nullable String skill, int amount, @Nullable String with) {
		/** The item for display. On the client it carries no enchantment. */
		public ItemStack icon() {
			Skill s = skill == null ? null : Skill.byId(skill);
			return s != null ? new ItemStack(Items.EXPERIENCE_BOTTLE) : stack(DeedBook.item(Objects.requireNonNull(item)));
		}

		private boolean isPotion(Item type) {
			return with != null && (type == Items.POTION || type == Items.TIPPED_ARROW);
		}

		private ItemStack stack(Item type) {
			var potion = isPotion(type) ? BuiltInRegistries.POTION.get(Identifier.withDefaultNamespace(with)) : Optional.<Holder.Reference<Potion>>empty();
			return potion.isPresent() ? PotionContents.createItemStack(type, potion.get()) : new ItemStack(type);
		}

		public Component text() {
			Skill s = skill == null ? null : Skill.byId(skill);
			if (s != null) {
				return Component.literal(amount + " " + s.displayName + " XP");
			}
			var name = Component.empty();
			if (amount > 1) {
				name.append(amount + "x ");
			}
			ItemStack icon = icon();
			name.append(icon.getHoverName());
			return with == null || isPotion(icon.getItem()) ? name : name.append(" (" + with.replace('_', ' ') + ")");
		}

		/** The real thing, in stacks that the item allows. */
		void give(ServerPlayer player, java.util.function.Consumer<ItemStack> to) {
			Item type = DeedBook.item(Objects.requireNonNull(item));
			for (int left = amount; left > 0; ) {
				ItemStack stack = stack(type);
				if (with != null && !isPotion(type)) {
					var enchantment = player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
						.get(ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(with)));
					if (enchantment.isPresent()) {
						stack.enchant(enchantment.get(), enchantment.get().value().getMaxLevel());
					}
				}
				int n = Math.min(left, stack.getMaxStackSize());
				stack.setCount(n);
				left -= n;
				to.accept(stack);
			}
		}
	}

	public static final List<Chapter> CHAPTERS = load();
	private static final Map<Identifier, Deed> BY_ID = new HashMap<>();

	static {
		for (Chapter c : CHAPTERS) {
			for (Deed d : c.deeds) {
				BY_ID.put(id(c, d), d);
			}
		}
	}

	private DeedBook() {
	}

	private static List<Chapter> load() {
		try (Reader in = new InputStreamReader(Objects.requireNonNull(DeedBook.class.getResourceAsStream("/livingseasons.deeds.json")), StandardCharsets.UTF_8)) {
			return new Gson().fromJson(in, new TypeToken<List<Chapter>>() {
			}.getType());
		} catch (Exception e) {
			LivingSeasons.LOGGER.error("Could not read the advancements", e);
			return List.of();
		}
	}

	public static Identifier root(Chapter chapter) {
		return LivingSeasons.id(chapter.id + "/root");
	}

	public static Identifier id(Chapter chapter, Deed deed) {
		return LivingSeasons.id(chapter.id + "/" + deed.id);
	}

	public static @Nullable Deed byId(Identifier id) {
		return BY_ID.get(id);
	}

	public static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}
}
