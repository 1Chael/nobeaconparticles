package nobeaconparticles;

import java.util.function.Predicate;

import net.minecraft.world.effect.MobEffectInstance;

/**
 * Pure logic for suppressing particle output of ambient status effects.
 *
 * <p>The vanilla particle filter (which excludes effects with
 * {@code hideParticles}, i.e. {@code !isVisible()}) is preserved; we only ever
 * <em>narrow</em> it further by also rejecting effects with
 * {@code isAmbient() == true}. Nothing here mutates the effect.
 */
public final class AmbientParticleFilters {

	private AmbientParticleFilters() {
	}

	/**
	 * Returns a predicate that keeps exactly what {@code vanilla} would keep,
	 * minus effects whose {@link MobEffectInstance#isAmbient()} is {@code true}.
	 */
	public static Predicate<MobEffectInstance> excludingAmbient(Predicate<MobEffectInstance> vanilla) {
		return vanilla.and(effect -> !effect.isAmbient());
	}
}
