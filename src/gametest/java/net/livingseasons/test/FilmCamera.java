package net.livingseasons.test;

import net.minecraft.client.CameraType;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Films the player from any side, for pictures. The game's own cameras only stand behind or in front of the player. */
public final class FilmCamera {
	public static volatile boolean on;
	public static volatile float yaw;
	public static volatile float pitch;
	public static volatile float distance;
	public static volatile float height = 1;

	private FilmCamera() {
	}

	/** Looks at the player along these angles. A yaw of the player's own looks at their back. */
	static void set(ClientGameTestContext context, float yaw, float pitch, float distance) {
		FilmCamera.yaw = yaw;
		FilmCamera.pitch = pitch;
		FilmCamera.distance = distance;
		on = true;
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
	}

	static void off(ClientGameTestContext context) {
		on = false;
		height = 1;
		context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
	}
}
