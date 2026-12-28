package net.livingseasons.client.dragon;

import net.minecraft.world.phys.Vec3;

/** What the drawing of the elder dragon needs besides what every dragon does. */
public class ElderState extends DragonRenderState {
	float ring;
	float flare;
	float shimmer;
	float sleep;
	float dash;
	/** Its breath, see ElderDragon. */
	float beamAge;
	float beamFade;
	Vec3 beamAim = Vec3.ZERO;
	double beamLong;
	final int[] colors = new int[3];
}
