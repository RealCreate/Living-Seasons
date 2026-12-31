package net.livingseasons.bosses;

import net.livingseasons.LivingSeasons;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Voices that Minecraft does not have. tools/boss/build_voice.py makes them. */
public final class BossSounds {
	/** The calls of the Harvestwing and of its flock. */
	public static final SoundEvent GOBBLE = register("entity.harvestwing.gobble");

	public static final SoundEvent YOUNG = register("entity.young_turkey.gobble");

	private BossSounds() {
	}

	private static SoundEvent register(String name) {
		Identifier id = LivingSeasons.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	static void init() {
	}
}
