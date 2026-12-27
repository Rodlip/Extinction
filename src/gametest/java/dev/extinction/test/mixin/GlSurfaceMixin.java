package dev.extinction.test.mixin;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Test runs only: presenting blocks forever while the display sleeps, and screenshots do not need it. */
@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlSurface")
abstract class GlSurfaceMixin {
	@Redirect(method = "present", at = @At(value = "INVOKE", target = "Lorg/lwjgl/sdl/SDLVideo;SDL_GL_SwapWindow(J)Z"))
	private boolean extinction$flushInstead(long window) {
		GL11.glFlush();
		return true;
	}
}
