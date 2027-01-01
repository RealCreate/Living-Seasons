package net.livingseasons.client.dragon;

import net.livingseasons.dragon.Dragon;
import net.livingseasons.dragon.DragonKind;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/** Everything about a dragon that its drawing depends on. */
public class DragonRenderState extends LivingEntityRenderState {
	DragonKind kind = DragonKind.VOID;
	float size = 1;
	/** 1 for a hatchling, with its large head and short wings, and 0 for a grown one. */
	float childish;
	/** 0 on the ground, 1 in the air. */
	float air;
	/** Wing beats so far, and how hard they are. */
	float wing;
	float beat;
	/** Its steps, see Dragon. */
	float stride;
	float gait;
	float haste;
	float ahead;
	float pitch;
	float roll;
	float jaw;
	/** How it rests, how low it holds its neck for a rider, and how far its eyes are closed. */
	float haunch;
	float lie;
	float doze;
	float carry;
	float lids;
	/** The ground that it stands on, see Dragon. */
	float slope;
	float lean;
	float sink;
	/** How high it has risen on its hind legs to stamp. */
	float rear;
	net.livingseasons.dragon.Build build = net.livingseasons.dragon.Build.HATCHED;
	final float[] stand = new float[4];
	/** The ground under its neck and under its tail. */
	final float[] before = new float[9];
	final float[] behind = new float[16];
	int gesture;
	float gestureAt;
	float gestureSide = 1;
	/** Whether the camera is in the eyes of its rider. */
	boolean ridden;
	/** The one that is drawn. */
	Dragon dragon;
	boolean saddled;
	/** The saddle made for dragons that it wears, or null, and the color of its cloth. */
	net.livingseasons.dragon.DragonSaddle.@org.jspecify.annotations.Nullable Look look;
	int cloth;
}
