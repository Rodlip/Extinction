package dev.extinction.client.strike;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

import static dev.extinction.client.strike.ClientStrike.smooth;

/** Third-person body animation of whoever is casting. Runs for armor layers too, so gear follows. */
public final class StrikePose {
	public static void apply(HumanoidModel<?> m, AvatarRenderState state) {
		ClientGleep.pose(m, state);
		ClientClash.pose(m, state);
		ClientRace.pose(m, state);
		ClientBlade.carry(m, state);
		ClientCombo.pose(m, state);
		ClientStrike s = ClientStrikes.byCaster(state.id);
		if (s == null) return;
		float t = s.age + Mth.frac(state.ageInTicks);
		float gather = smooth(t / 14) * (1 - smooth((t - 14) / 16)), raise = smooth((t - 16) / 26) * (1 - smooth((t - 148) / 9)),
			burst = smooth((t - 62) / 4) * (1 - smooth((t - 150) / 8)), throwDown = smooth((t - 149) / 9) * (1 - smooth((t - 186) / 22)),
			kneel = smooth((t - 186) / 14) * (1 - smooth((t - 206) / 12)), air = Math.min(1, ClientStrike.lift(t) / 2.4F);
		float tremble = (burst * 0.035F + raise * 0.012F) * Mth.sin(t * 2.7F);
		boolean right = state.mainArm == HumanoidArm.RIGHT;
		ModelPart staff = right ? m.rightArm : m.leftArm, off = right ? m.leftArm : m.rightArm;
		float side = right ? 1 : -1, all = Math.max(Math.max(gather, raise), Math.max(throwDown, Math.max(kneel, burst)));

		m.root().y -= ClientStrike.lift(t) * 16;
		m.root().xRot += -0.16F * raise + 0.22F * throwDown;
		m.root().y += 5 * kneel;

		blend(staff, all, gather * -0.9F + raise * -2.95F + throwDown * -1.65F + kneel * -0.9F + tremble, side * (gather * -0.5F), side * (raise * 0.12F + tremble));
		blend(off, all, gather * -0.9F + raise * Mth.lerp(burst, -0.35F, -1.5F) + throwDown * 0.5F + kneel * -0.2F, side * gather * 0.5F, side * (raise * Mth.lerp(burst, -0.7F, -1.35F) - throwDown * 0.6F - tremble));
		m.head.xRot = Mth.lerp(all, m.head.xRot, gather * 0.6F - raise * 0.75F + throwDown * 0.3F + kneel * 0.7F);
		m.head.yRot *= 1 - all;
		if (air > 0.02F) {
			float sway = Mth.sin(t * 0.13F) * 0.08F;
			m.rightLeg.xRot = Mth.lerp(air, m.rightLeg.xRot, 0.34F + sway - throwDown * 0.5F);
			m.leftLeg.xRot = Mth.lerp(air, m.leftLeg.xRot, 0.06F - sway + throwDown * 0.35F);
			m.rightLeg.zRot = 0.07F * air;
			m.leftLeg.zRot = -0.07F * air;
		}
		if (kneel > 0) {
			m.rightLeg.xRot -= 1.1F * kneel;
			m.leftLeg.xRot += 0.7F * kneel;
		}
	}

	private static void blend(ModelPart p, float k, float x, float y, float z) {
		p.xRot = Mth.lerp(k, p.xRot, x);
		p.yRot = Mth.lerp(k, p.yRot, y);
		p.zRot = Mth.lerp(k, p.zRot, z);
	}
}
