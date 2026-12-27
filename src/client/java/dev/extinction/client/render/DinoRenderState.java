package dev.extinction.client.render;

import dev.extinction.entity.Anim;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class DinoRenderState extends LivingEntityRenderState {
	public Anim anim = Anim.NONE;
	public float animTicks;
	public boolean airborne;
	public boolean resting;
	public boolean saddled;
	public int phase = 1;
	/** Shots bounce off: drawn with the wither's armor. */
	public boolean hardened;
	/** Sitting on something: legs and hips stay put, the rest still animates. */
	public boolean riding;
	/** The Red Giant, while he is still in the Omega Rex's saddle. */
	public @org.jspecify.annotations.Nullable DinoRenderState rider;
}
