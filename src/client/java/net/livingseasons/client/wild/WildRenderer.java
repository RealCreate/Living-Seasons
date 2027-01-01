package net.livingseasons.client.wild;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livingseasons.LivingSeasons;
import net.livingseasons.season.Season;
import net.livingseasons.season.SeasonClock;
import net.livingseasons.wild.ArcticHare;
import net.livingseasons.wild.Badger;
import net.livingseasons.wild.BarnOwl;
import net.livingseasons.wild.Bear;
import net.livingseasons.wild.Beaver;
import net.livingseasons.wild.Boar;
import net.livingseasons.wild.Crocodile;
import net.livingseasons.wild.Deer;
import net.livingseasons.wild.Duck;
import net.livingseasons.wild.Eagle;
import net.livingseasons.wild.Elephant;
import net.livingseasons.wild.Flamingo;
import net.livingseasons.wild.Giraffe;
import net.livingseasons.wild.Hedgehog;
import net.livingseasons.wild.Heron;
import net.livingseasons.wild.Jellyfish;
import net.livingseasons.wild.Kingfisher;
import net.livingseasons.wild.Lion;
import net.livingseasons.wild.Lynx;
import net.livingseasons.wild.Moose;
import net.livingseasons.wild.Motion;
import net.livingseasons.wild.Otter;
import net.livingseasons.wild.Peafowl;
import net.livingseasons.wild.PlainsAnimal;
import net.livingseasons.wild.Raccoon;
import net.livingseasons.wild.Ray;
import net.livingseasons.wild.Rhino;
import net.livingseasons.wild.SeaAnimal;
import net.livingseasons.wild.Seahorse;
import net.livingseasons.wild.Seal;
import net.livingseasons.wild.Shark;
import net.livingseasons.wild.SnowyOwl;
import net.livingseasons.wild.Songbird;
import net.livingseasons.wild.Squirrel;
import net.livingseasons.wild.Stork;
import net.livingseasons.wild.Swan;
import net.livingseasons.wild.Toucan;
import net.livingseasons.wild.Whale;
import net.livingseasons.wild.WildAnimal;
import net.livingseasons.wild.WildAnimals;
import net.livingseasons.wild.WildGoose;
import net.livingseasons.wild.Woodpecker;
import net.livingseasons.wild.Zebra;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

/** Draws all of our animals. Each has several coats, some another one for winter, and no two are quite the same size. */
final class WildRenderer<T extends WildAnimal> extends MobRenderer<T, WildState, Rig> {
	/** How large a young one is that has no shape of its own. */
	private static final float YOUNG = 0.5f;

	/** Those whose young have a shape of their own, in its real size. */
	private static final Set<EntityType<?>> OWN_YOUNG = Set.of(WildAnimals.DEER, WildAnimals.MOOSE, WildAnimals.PENGUIN, WildAnimals.CROCODILE, WildAnimals.DUCK, WildAnimals.SWAN,
		WildAnimals.ELEPHANT, WildAnimals.GIRAFFE, WildAnimals.ZEBRA, WildAnimals.LION, WildAnimals.RHINO, WildAnimals.BADGER, WildAnimals.LYNX, WildAnimals.BOAR);

	private final List<Rig> rigs;
	private final Identifier[][] skins;
	private final ToIntFunction<T> shape, skin;
	private final boolean fawns;

	private WildRenderer(EntityRendererProvider.Context context, List<Rig> rigs, Identifier[][] skins, float shadow, boolean fawns, ToIntFunction<T> shape, ToIntFunction<T> skin) {
		super(context, rigs.getFirst(), shadow);
		this.rigs = rigs;
		this.skins = skins;
		this.shape = shape;
		this.skin = skin;
		this.fawns = fawns;
	}

	static void init() {
		sea();
		warm();
		woods();
		register(WildAnimals.DEER, Moves::deer, 0.6f, a -> a.isBaby() ? 3 : !a.isStag() ? 2 : a.grown() < 0.35f ? 1 : 0, a -> a.coat() * 2 + (isWinter() ? 1 : 0),
			looks("stag", Deer.COATS, "_winter"), looks("buck", Deer.COATS, "_winter"), looks("hind", Deer.COATS, "_winter"), looks("fawn", Deer.COATS, "_winter"));
		register(WildAnimals.BEAR, Moves::bear, 0.9f, a -> 0, a -> a.coat() * 2 + (a.act() == Bear.SLEEP ? 1 : 0), looks("bear", Bear.COATS, "_asleep"));
		register(WildAnimals.SQUIRREL, Moves::squirrel, 0.2f, a -> 0, a -> a.coat() * 2 + (isWinter() ? 1 : 0), looks("squirrel", Squirrel.COATS, "_winter"));
		register(WildAnimals.HEDGEHOG, Moves::hedgehog, 0.22f, a -> 0, WildAnimal::coat, looks("hedgehog", Hedgehog.COATS, null));
		register(WildAnimals.SONGBIRD, Moves::songbird, 0.13f, WildAnimal::kind, WildAnimal::coat, Arrays.stream(Songbird.Kind.values()).map(k -> k.female ? k.id + " " + k.id + "_female" : k.id).toArray(String[]::new));
		register(WildAnimals.WILD_GOOSE, Moves::goose, 0.32f, a -> 0, WildAnimal::coat, looks("goose", WildGoose.COATS, null));
		register(WildAnimals.BARN_OWL, Moves::owl, 0.22f, a -> 0, WildAnimal::coat, looks("barn_owl", BarnOwl.COATS, null));
		register(WildAnimals.STORK, Moves::stork, 0.32f, a -> 0, WildAnimal::coat, looks("stork", Stork.COATS, null));
		register(WildAnimals.MOOSE, Moves::moose, 0.9f, a -> a.isBaby() ? 2 : a.kind(), WildAnimal::coat, looks("moose", Moose.COATS, null), looks("moose_cow", Moose.COATS, null), looks("moose_calf", Moose.COATS, null));
		register(WildAnimals.PENGUIN, Moves::penguin, 0.3f, a -> a.isBaby() ? 4 : a.coat(), a -> 0, "emperor", "king", "adelie", "rockhopper", "penguin_chick");
		register(WildAnimals.SEAL, Moves::seal, 0.6f, a -> 0, a -> a.isBaby() ? 4 : a.coat(), looks("seal", Seal.COATS, null) + " seal_pup");
		register(WildAnimals.PUFFIN, Moves::puffin, 0.18f, a -> 0, a -> isWinter() ? 1 : 0, "puffin puffin_winter");
		register(WildAnimals.ARCTIC_HARE, Moves::hare, 0.28f, a -> 0, a -> a.coat() * 2 + (a.isWhite(isWinter()) ? 1 : 0), looks("arctic_hare", ArcticHare.COATS, "_winter"));
		register(WildAnimals.CROCODILE, RiverMoves::crocodile, 0.8f, a -> a.isBaby() ? 1 : 0, WildAnimal::coat, looks("crocodile", Crocodile.COATS, null), looks("crocodile_young", Crocodile.COATS, null));
		register(WildAnimals.OTTER, RiverMoves::otter, 0.35f, a -> 0, a -> a.isBaby() ? 3 : a.coat(), looks("otter", Otter.COATS, null) + " otter_pup");
		register(WildAnimals.BEAVER, RiverMoves::beaver, 0.4f, a -> 0, WildAnimal::coat, looks("beaver", Beaver.COATS, null));
		register(WildAnimals.DUCK, RiverMoves::duck, 0.25f, a -> a.isBaby() ? 2 : a.coat() == 1 && a.kind() == Duck.DRAKE ? 1 : 0, a -> a.isBaby() ? a.coat() : a.kind() == Duck.DRAKE ? a.coat() == 2 ? 1 : 0 : 2 + a.coat(),
			"duck duck_teal duck_hen duck_mandarin_hen duck_teal_hen", "mandarin", looks("duckling", Duck.COATS, null));
		register(WildAnimals.SWAN, RiverMoves::swan, 0.45f, a -> a.isBaby() ? 1 : 0, a -> a.isBaby() ? a.coat() == 1 ? 1 : 0 : a.coat(), looks("swan", Swan.COATS, null), "cygnet cygnet_black");
		register(WildAnimals.HERON, RiverMoves::heron, 0.32f, a -> 0, WildAnimal::coat, looks("heron", Heron.COATS, null));
		register(WildAnimals.KINGFISHER, RiverMoves::kingfisher, 0.14f, a -> 0, WildAnimal::coat, looks("kingfisher", Kingfisher.COATS, null));
		register(WildAnimals.SNOWY_OWL, Moves::snowyOwl, 0.26f, a -> 0, WildAnimal::coat, looks("snowy_owl", SnowyOwl.COATS, null));
	}

	private static void warm() {
		register(WildAnimals.ELEPHANT, WarmMoves::elephant, 1.5f, a -> a.isBaby() ? 2 : a.kind(), WildAnimal::coat, looks("elephant", Elephant.COATS, null), looks("elephant_cow", Elephant.COATS, null), looks("elephant_calf", Elephant.COATS, null));
		register(WildAnimals.GIRAFFE, WarmMoves::giraffe, 0.9f, a -> a.isBaby() ? 1 : 0, WildAnimal::coat, looks("giraffe", Giraffe.COATS, null), looks("giraffe_calf", Giraffe.COATS, null));
		register(WildAnimals.ZEBRA, WarmMoves::zebra, 0.7f, a -> a.isBaby() ? 1 : 0, WildAnimal::coat, looks("zebra", Zebra.COATS, null), looks("zebra_foal", Zebra.COATS, null));
		register(WildAnimals.LION, WarmMoves::lion, 0.7f, a -> a.isBaby() ? 2 : a.kind(), WildAnimal::coat, looks("lion", Lion.COATS, null), looks("lioness", Lion.COATS, null), looks("lion_cub", Lion.COATS, null));
		register(WildAnimals.RHINO, WarmMoves::rhino, 1.1f, a -> a.isBaby() ? 1 : 0, WildAnimal::coat, looks("rhino", Rhino.COATS, null), looks("rhino_calf", Rhino.COATS, null));
		register(WildAnimals.FLAMINGO, WarmMoves::flamingo, 0.3f, a -> 0, WildAnimal::coat, looks("flamingo", Flamingo.COATS, null));
		register(WildAnimals.TOUCAN, WarmMoves::toucan, 0.16f, a -> 0, WildAnimal::coat, looks("toucan", Toucan.COATS, null));
		register(WildAnimals.PEACOCK, WarmMoves::peacock, 0.35f, a -> a.isCock() ? 0 : 1, WildAnimal::coat, looks("peacock", Peafowl.COATS, null), looks("peahen", Peafowl.COATS, null));
	}

	private static void woods() {
		register(WildAnimals.EAGLE, WoodMoves::eagle, 0.35f, a -> 0, WildAnimal::coat, looks("eagle", Eagle.COATS, null));
		register(WildAnimals.WOODPECKER, WoodMoves::woodpecker, 0.13f, a -> 0, WildAnimal::coat, looks("woodpecker", Woodpecker.COATS, null));
		register(WildAnimals.BADGER, WoodMoves::badger, 0.45f, a -> a.isBaby() ? 1 : 0, WildAnimal::coat, looks("badger", Badger.COATS, null), looks("badger_cub", Badger.COATS, null));
		register(WildAnimals.RACCOON, WoodMoves::raccoon, 0.35f, a -> 0, WildAnimal::coat, looks("raccoon", Raccoon.COATS, null));
		register(WildAnimals.LYNX, WoodMoves::lynx, 0.45f, a -> a.isBaby() ? 1 : 0, WildAnimal::coat, looks("lynx", Lynx.COATS, null), looks("lynx_kitten", Lynx.COATS, null));
		register(WildAnimals.BOAR, WoodMoves::boar, 0.65f, a -> a.isBaby() ? 2 : a.kind(), WildAnimal::coat, looks("boar", Boar.COATS, null), looks("boar_sow", Boar.COATS, null), looks("boarlet", Boar.COATS, null));
	}

	private static void sea() {
		register(WildAnimals.HUMPBACK_WHALE, SeaMoves::whale, 0, a -> 0, WildAnimal::coat, looks("humpback", Whale.HUMPBACK, null));
		register(WildAnimals.BLUE_WHALE, SeaMoves::whale, 0, a -> 0, WildAnimal::coat, looks("blue_whale", Whale.BLUE, null));
		register(WildAnimals.SPERM_WHALE, SeaMoves::whale, 0, a -> 0, WildAnimal::coat, looks("sperm_whale", Whale.SPERM, null));
		register(WildAnimals.ORCA, SeaMoves::whale, 0, a -> a.isBaby() ? Whale.COW : a.kind(), WildAnimal::coat, looks("orca", Whale.ORCA, null), looks("orca_cow", Whale.ORCA, null));
		register(WildAnimals.GREAT_WHITE_SHARK, SeaMoves::shark, 0, a -> 0, WildAnimal::coat, looks("great_white", Shark.GREAT_WHITE, null));
		register(WildAnimals.HAMMERHEAD_SHARK, SeaMoves::shark, 0, a -> 0, WildAnimal::coat, looks("hammerhead", Shark.HAMMERHEAD, null));
		register(WildAnimals.REEF_SHARK, SeaMoves::shark, 0, a -> 0, WildAnimal::coat, looks("reef_shark", Shark.REEF, null));
		register(WildAnimals.WHALE_SHARK, SeaMoves::shark, 0, a -> 0, WildAnimal::coat, looks("whale_shark", Shark.WHALE_SHARK, null));
		register(WildAnimals.MANTA_RAY, SeaMoves::ray, 0, a -> 0, WildAnimal::coat, looks("manta", Ray.MANTA, null));
		register(WildAnimals.EAGLE_RAY, SeaMoves::ray, 0, a -> 0, WildAnimal::coat, looks("eagle_ray", Ray.EAGLE, null));
		register(WildAnimals.STINGRAY, SeaMoves::stingray, 0.4f, a -> 0, WildAnimal::coat, looks("stingray", Ray.STINGRAY, null));
		register(WildAnimals.MOON_JELLYFISH, SeaMoves::jellyfish, 0, a -> 0, WildAnimal::coat, looks("moon_jelly", Jellyfish.MOON, null));
		register(WildAnimals.LIONS_MANE_JELLYFISH, SeaMoves::jellyfish, 0, a -> 0, WildAnimal::coat, looks("lion_jelly", Jellyfish.LION, null));
		register(WildAnimals.NIGHT_LIGHT_JELLYFISH, SeaMoves::jellyfish, 0, a -> 0, WildAnimal::coat, looks("sting_jelly", Jellyfish.NIGHT, null));
		register(WildAnimals.SEAHORSE, SeaMoves::seahorse, 0, a -> 0, WildAnimal::coat, looks("seahorse", Seahorse.COATS, null));
	}

	/** The skins of a shape: every coat, and after each the same one in its other state. */
	private static String looks(String shape, List<String> coats, @Nullable String state) {
		List<String> names = new ArrayList<>();
		for (int i = 0; i < coats.size(); i++) {
			String name = i == 0 ? shape : shape + "_" + coats.get(i);
			names.add(name);
			if (state != null) {
				names.add(name + state);
			}
		}
		return String.join(" ", names);
	}

	/** Each entry is one shape with the names of its skins, and the first of those is also the name of the shape. */
	@SuppressWarnings("unchecked")
	private static <T extends WildAnimal> void register(EntityType<T> type, Moves.Pose pose, float shadow, ToIntFunction<T> shape, ToIntFunction<T> skin, String... shapes) {
		EntityRenderers.register((WritableRegistry<EntityRendererProvider<?>>) BuiltInClientRegistries.ENTITY_RENDERER, type, context -> {
			List<Rig> rigs = new ArrayList<>();
			Identifier[][] skins = new Identifier[shapes.length][];
			for (int i = 0; i < shapes.length; i++) {
				String[] names = shapes[i].split(" ");
				rigs.add(new Rig(names[0], pose));
				skins[i] = Arrays.stream(names).map(n -> LivingSeasons.id("textures/entity/wild/" + n + ".png")).toArray(Identifier[]::new);
			}
			return new WildRenderer<>(context, rigs, skins, shadow, OWN_YOUNG.contains(type), shape, skin);
		});
	}

	private static boolean isWinter() {
		return SeasonClock.isActive() && (SeasonClock.season() == Season.WINTER || SeasonClock.season() == Season.FALL && SeasonClock.seasonProgress() > 0.85f);
	}

	@Override
	public WildState createRenderState() {
		return new WildState();
	}

	@Override
	public Identifier getTextureLocation(WildState state) {
		Identifier[] own = skins[state.shape];
		return own[Math.min(state.skin, own.length - 1)];
	}

	@Override
	public void extractRenderState(T a, WildState s, float partial) {
		super.extractRenderState(a, s, partial);
		Motion m = a.motion;
		s.shape = Math.clamp(shape.applyAsInt(a), 0, rigs.size() - 1);
		s.skin = skin.applyAsInt(a);
		s.size = a.size();
		s.time = (a.tickCount + partial) / 20.0 + a.getId() % 97 * 7.31;
		s.step = Mth.lerp(partial, m.stepO, m.step);
		s.stride = Mth.lerp(partial, m.strideO, m.stride);
		s.going = Mth.lerp(partial, m.goingO, m.going);
		s.running = Mth.lerp(partial, m.runningO, m.running);
		s.air = Mth.lerp(partial, m.airO, m.air);
		s.flap = Mth.lerp(partial, m.flapO, m.flap);
		s.power = Mth.lerp(partial, m.powerO, m.power);
		s.climb = Mth.lerp(partial, m.climbO, m.climb);
		s.lean = Mth.lerp(partial, m.leanO, m.lean);
		s.swim = Mth.lerp(partial, m.swimO, m.swim);
		s.fish = a.hasFish();
		s.stick = a instanceof Beaver b && b.hasStick();
		for (int i = 1; i < s.acts.length; i++) {
			s.acts[i] = m.act(i, partial);
			s.since[i] = (m.since[i] + partial) / 20;
		}
		s.trunk = a instanceof Squirrel q && q.isClimbing() ? q.isGoingDown() ? 2 : 1 : 0;
		s.cling = a instanceof Woodpecker && a.isClimbing();
		s.water = a.isInWater();
		s.sea = a instanceof SeaAnimal;
		s.deep = a.getType() == WildAnimals.HUMPBACK_WHALE || a.getType() == WildAnimals.LIONS_MANE_JELLYFISH;
		if (a instanceof Jellyfish j && j.glows() && a.level().isDarkOutside()) {
			s.lightCoords = net.minecraft.util.LightCoordsUtil.FULL_BRIGHT;
		}
		s.falling = !a.onGround() && !a.isFlying() && !a.isInWater();
		s.night = a.level().isDarkOutside();
		s.swing = a.getSwingAnimation(partial);
		if (s.deathTime > 0) {
			s.going = s.air = 0;
		}
	}

	@Override
	public void submit(WildState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		model = rigs.get(state.shape);
		super.submit(state, pose, collector, camera);
	}

	@Override
	protected void setupRotations(WildState s, PoseStack pose, float bodyRot, float scale) {
		super.setupRotations(s, pose, bodyRot, scale);
		if (s.sea) { // its middle is in the middle of its box, and it leans around that
			pose.translate(0, s.boundingBoxHeight / 2, 0);
			pose.rotateDegrees(Axis.ZP, s.lean * s.swim * Mth.RAD_TO_DEG);
			pose.translate(0, -0.75f * rigs.get(s.shape).scale * s.size * (s.isBaby ? YOUNG : 1), 0);
		} else if (s.trunk != 0) { // flat on the bark, nose up or down
			pose.translate(0, 0.2f, -0.24f);
			pose.rotateDegrees(Axis.XP, 90);
			if (s.trunk == 2) {
				pose.rotateDegrees(Axis.YP, 180);
			}
		} else if (s.swim > 0) {
			pose.rotateDegrees(Axis.ZP, s.lean * s.swim * Mth.RAD_TO_DEG);
		} else if (s.air > 0) {
			pose.translate(0, 0.3f, 0);
			pose.rotateDegrees(Axis.ZP, s.lean * s.air * Mth.RAD_TO_DEG);
			pose.translate(0, -0.3f, 0);
		}
	}

	@Override
	protected void scale(WildState state, PoseStack pose) {
		float k = model.scale * state.size * (state.isBaby && !fawns ? YOUNG : 1);
		pose.scale(k, k, k);
	}

	@Override
	protected AABB getBoundingBoxForCulling(T animal, float partial) {
		return super.getBoundingBoxForCulling(animal, partial).inflate(animal instanceof SeaAnimal ? 1 + animal.getBbWidth() * 2.6 : animal instanceof PlainsAnimal || animal instanceof Peafowl ? 2.5 : 1);
	}
}
