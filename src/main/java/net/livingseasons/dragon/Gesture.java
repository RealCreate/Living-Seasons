package net.livingseasons.dragon;

import net.minecraft.util.RandomSource;

/** The small things that a dragon does when nothing happens. They are only for the eye; DragonModel draws them. */
public final class Gesture {
	public static final int NONE = 0;
	/** Tilts its head to one side and looks at you. */
	public static final int TILT = 1;
	public static final int YAWN = 2;
	/** Shakes itself from the head to the tail. */
	public static final int SHAKE = 3;
	/** Goes down in front and stretches its wings. */
	public static final int STRETCH = 4;
	/** Lifts its folded wings and lays them down again. */
	public static final int SHUFFLE = 5;
	/** Looks around, far to one side and then to the other. */
	public static final int LOOK = 6;
	/** Sniffs at the ground. */
	public static final int SNIFF = 7;
	public static final int WAG = 8;
	/** Its owner is back: it lifts its head, tilts it and wags its tail. */
	public static final int GREET = 9;

	private static final int[] TICKS = {1, 46, 50, 26, 70, 24, 110, 80, 50, 60};
	/** How often it does each of the first eight. */
	private static final int[] OFTEN = {0, 5, 2, 2, 2, 3, 3, 3, 3};

	private Gesture() {
	}

	public static int ticks(int gesture) {
		return TICKS[gesture];
	}

	static int random(RandomSource random) {
		int left = random.nextInt(23);
		int what = 0;
		while (left >= OFTEN[what]) {
			left -= OFTEN[what++];
		}
		return what;
	}

	/** Whether it can do this as it stands or lies now. */
	static boolean fits(int gesture, Dragon dragon) {
		if (dragon.isFlying() || dragon.isBreathing() || dragon.gait > 0.15f || dragon.resting() == Dragon.ASLEEP || dragon.isAsleepForGood()) {
			return false;
		}
		boolean free = !dragon.isVehicle() && !dragon.isPassenger();
		return switch (gesture) {
			case STRETCH, SNIFF, SHAKE -> free && dragon.resting() == Dragon.UP;
			case LOOK, YAWN, GREET -> free;
			default -> true;
		};
	}
}
