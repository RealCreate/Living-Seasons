package net.livingseasons.wild;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/** Recordings of real animals, cut by tools/animals/game_sounds.py. The numbers are how many blocks they carry, the same as in sounds.json. */
public final class WildSounds {
	public static final SoundEvent DEER_ROAR = sound("deer.roar", 80), DEER_BARK = sound("deer.bark", 40);
	public static final SoundEvent BEAR_GROWL = sound("bear.growl", 16), BEAR_ROAR = sound("bear.roar", 32), BEAR_SNORE = sound("bear.snore", 12);
	public static final SoundEvent SQUIRREL_CHATTER = sound("squirrel.chatter", 24), SQUIRREL_EAT = sound("squirrel.eat", 10);
	public static final SoundEvent HEDGEHOG_SNUFFLE = sound("hedgehog.snuffle", 10), HEDGEHOG_HUFF = sound("hedgehog.huff", 12);
	public static final SoundEvent GOOSE_HONK = sound("goose.honk", 90), CANADA_GOOSE_HONK = sound("canada_goose.honk", 90);
	public static final SoundEvent OWL_SCREECH = sound("barn_owl.screech", 48), OWL_CALL = sound("barn_owl.call", 32);
	public static final SoundEvent STORK_CLATTER = sound("stork.clatter", 56);
	public static final SoundEvent MOOSE_CALL = sound("moose.call", 72), MOOSE_GRUNT = sound("moose.grunt", 24);
	public static final SoundEvent PENGUIN_TRUMPET = sound("penguin.trumpet", 40), PENGUIN_CALL = sound("penguin.call", 36), ROCKHOPPER_CALL = sound("rockhopper.call", 36);
	public static final SoundEvent SEAL_BARK = sound("seal.bark", 48), SEAL_WAIL = sound("seal.wail", 24);
	public static final SoundEvent PUFFIN_CALL = sound("puffin.call", 28), SNOWY_OWL_HOOT = sound("snowy_owl.hoot", 64);
	public static final SoundEvent CROCODILE_GROWL = sound("crocodile.growl", 48), CROCODILE_HISS = sound("crocodile.hiss", 20), CROCODILE_CHIRP = sound("crocodile.chirp", 24);
	public static final SoundEvent OTTER_CALL = sound("otter.call", 28), BEAVER_GNAW = sound("beaver.gnaw", 16);
	public static final SoundEvent DUCK_QUACK = sound("duck.quack", 36), DUCK_WHISTLE = sound("duck.whistle", 32), DUCKLING_PEEP = sound("duckling.peep", 16);
	public static final SoundEvent SWAN_TRUMPET = sound("swan.trumpet", 72), SWAN_HISS = sound("swan.hiss", 20), SWAN_WINGS = sound("swan.wings", 32);
	public static final SoundEvent HERON_CROAK = sound("heron.croak", 56), KINGFISHER_CALL = sound("kingfisher.call", 40);
	public static final SoundEvent HUMPBACK_SONG = sound("humpback.song", 96), BLUE_WHALE_SONG = sound("blue_whale.song", 112), SPERM_WHALE_CLICK = sound("sperm_whale.click", 64);
	public static final SoundEvent ORCA_CALL = sound("orca.call", 72), ORCA_BLOW = sound("orca.blow", 40), WHALE_BLOW = sound("whale.blow", 72), WHALE_SPLASH = sound("whale.splash", 72);
	public static final SoundEvent ELEPHANT_TRUMPET = sound("elephant.trumpet", 96), ELEPHANT_RUMBLE = sound("elephant.rumble", 48), ELEPHANT_SPRAY = sound("elephant.spray", 20);
	public static final SoundEvent GIRAFFE_SNORT = sound("giraffe.snort", 20), GIRAFFE_EAT = sound("giraffe.eat", 12), ZEBRA_BARK = sound("zebra.bark", 64), ZEBRA_SNORT = sound("zebra.snort", 24);
	public static final SoundEvent LION_ROAR = sound("lion.roar", 112), LION_GROWL = sound("lion.growl", 20), RHINO_CALL = sound("rhino.call", 28), RHINO_SNORT = sound("rhino.snort", 28);
	public static final SoundEvent FLAMINGO_HONK = sound("flamingo.honk", 40), TOUCAN_CALL = sound("toucan.call", 48), PEACOCK_SCREAM = sound("peacock.scream", 72), PEACOCK_RATTLE = sound("peacock.rattle", 12);
	public static final SoundEvent EAGLE_CALL = sound("eagle.call", 96), WOODPECKER_DRUM = sound("woodpecker.drum", 80), WOODPECKER_TAP = sound("woodpecker.tap", 32), WOODPECKER_CALL = sound("woodpecker.call", 48);
	public static final SoundEvent BADGER_GROWL = sound("badger.growl", 20), BADGER_SNUFFLE = sound("badger.snuffle", 12), BADGER_EAT = sound("badger.eat", 12), RACCOON_CHITTER = sound("raccoon.chitter", 32), RACCOON_HISS = sound("raccoon.hiss", 20);
	public static final SoundEvent LYNX_GROWL = sound("lynx.growl", 32), LYNX_CALL = sound("lynx.call", 48), BOAR_GRUNT = sound("boar.grunt", 28), BOAR_SQUEAL = sound("boar.squeal", 48), BOARLET_SQUEAK = sound("boarlet.squeak", 20);
	public static final SoundEvent LEAVES = sound("leaves", 12);

	private WildSounds() {
	}

	static SoundEvent sound(String name, float range) {
		var id = LivingSeasons.id("wild." + name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createFixedRangeEvent(id, range));
	}

	static void init() {
	}
}
