package dev.extinction.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla stops max health at 1024, less than one boss facing two players needs. */
@Mixin(RangedAttribute.class)
public interface RangedAttributeAccessor {
	@Accessor("maxValue")
	double extinction$getMaxValue();

	@Mutable
	@Accessor("maxValue")
	void extinction$setMaxValue(double value);
}
