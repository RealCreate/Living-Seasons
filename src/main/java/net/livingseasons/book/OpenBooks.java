package net.livingseasons.book;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.livingseasons.LivingSeasons;
import net.livingseasons.config.SeasonsConfig;
import net.livingseasons.runes.RuneKind;
import net.livingseasons.runes.Runestones;
import net.livingseasons.skills.Skill;
import net.livingseasons.skills.Skills;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderSet;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** What the book behind the B key needs from the server: our recipes with the ones a player has discovered, and the way to travel with it. */
public final class OpenBooks {
	/** Exploration opens the map of the book for travel. Another skill would do as well: only this line decides. */
	public static final Skill TRAVEL_SKILL = Skill.EXPLORATION;

	private OpenBooks() {
	}

	/**
	 * A recipe of ours.
	 *
	 * @param known whether the player has discovered it
	 * @param grid  what lies in the grid, row by row
	 * @param width of the grid
	 * @param hint  what the player has to find to discover it, or empty
	 */
	public record Entry(Identifier id, boolean known, ItemStack result, int width, List<Optional<Ingredient>> grid, ItemStack hint) {
		static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, Entry::id, ByteBufCodecs.BOOL, Entry::known, ItemStack.OPTIONAL_STREAM_CODEC, Entry::result, ByteBufCodecs.VAR_INT, Entry::width,
			Ingredient.OPTIONAL_CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list(9)), Entry::grid, ItemStack.OPTIONAL_STREAM_CODEC, Entry::hint, Entry::new);
	}

	/** Client to server: the player opened the book. */
	public record Ask() implements CustomPacketPayload {
		public static final Type<Ask> TYPE = new Type<>(LivingSeasons.id("ask_book"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

		@Override
		public Type<Ask> type() {
			return TYPE;
		}
	}

	/**
	 * Server to client: what is in it. The runestones come as {@link net.livingseasons.runes.RunePayloads.OpenMap}.
	 *
	 * @param places every dimension the player has been to, and where they were last
	 */
	public record Contents(int travelLevel, int waypointLevel, float waypointPrice, List<GlobalPos> places, List<Entry> recipes) implements CustomPacketPayload {
		public static final Type<Contents> TYPE = new Type<>(LivingSeasons.id("book"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Contents> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Contents::travelLevel, ByteBufCodecs.VAR_INT, Contents::waypointLevel, ByteBufCodecs.FLOAT, Contents::waypointPrice,
			GlobalPos.STREAM_CODEC.apply(ByteBufCodecs.list()), Contents::places, Entry.CODEC.apply(ByteBufCodecs.list()), Contents::recipes, Contents::new);

		@Override
		public Type<Contents> type() {
			return TYPE;
		}
	}

	public static void init() {
		Waypoints.init();
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Contents.TYPE, Contents.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			ServerPlayNetworking.send(player, new Contents(SeasonsConfig.INSTANCE.bookTravelLevel, SeasonsConfig.INSTANCE.waypointTravelLevel,
				SeasonsConfig.INSTANCE.runestoneCost * RuneKind.WAYPOINT_PRICE, Explored.places(player), recipes(player)));
			Runestones.openBook(player);
		});
	}

	/** Whether the skill of a player is high enough to travel with the book. */
	public static boolean mayTravel(Player player) {
		return player.isCreative() || Skills.data(player).bestLevel(TRAVEL_SKILL) >= SeasonsConfig.INSTANCE.bookTravelLevel;
	}

	/** The same for places that the player marked, where no stone stands. */
	public static boolean mayTravelAnywhere(Player player) {
		return player.isCreative() || Skills.data(player).bestLevel(TRAVEL_SKILL) >= SeasonsConfig.INSTANCE.waypointTravelLevel;
	}

	private static List<Entry> recipes(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		List<Entry> out = new ArrayList<>();
		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			Identifier id = holder.id().identifier();
			if (!id.getNamespace().equals(LivingSeasons.MOD_ID) || !(holder.value() instanceof CraftingRecipe recipe) || recipe.isSpecial()) {
				continue;
			}
			List<Optional<Ingredient>> grid;
			int width;
			if (recipe instanceof ShapedRecipe shaped) {
				grid = shaped.getIngredients();
				width = shaped.getWidth();
			} else {
				grid = recipe.placementInfo().ingredients().stream().map(Optional::of).toList();
				width = grid.size() <= 4 ? Math.min(2, grid.size()) : 3;
			}
			out.add(new Entry(id, player.getRecipeBook().contains(holder.id()), recipe.assemble(CraftingInput.EMPTY), width, grid, hint(server, id)));
		}
		out.sort(Comparator.comparing(entry -> entry.id().getPath()));
		return out;
	}

	/** The item that unlocks a recipe when a player gets it. */
	private static ItemStack hint(MinecraftServer server, Identifier recipe) {
		AdvancementHolder unlock = server.getAdvancements().get(recipe.withPrefix("recipes/"));
		if (unlock != null) {
			for (var criterion : unlock.value().criteria().values()) {
				if (criterion.triggerInstance() instanceof InventoryChangeTrigger.TriggerInstance got) {
					for (var wanted : got.items()) {
						var items = wanted.items().map(HolderSet::stream).stream().flatMap(s -> s).findFirst();
						if (items.isPresent()) {
							return new ItemStack(items.get());
						}
					}
				}
			}
		}
		return ItemStack.EMPTY;
	}
}
