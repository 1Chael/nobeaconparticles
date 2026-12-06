package nobeaconparticles;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Predicate;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AmbientParticleFiltersTest {

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static MobEffectInstance effect(boolean ambient, boolean visible) {
		return new MobEffectInstance(MobEffects.SPEED, 100, 0, ambient, visible);
	}

	private static final Predicate<MobEffectInstance> ALWAYS_TRUE = e -> true;
	private static final Predicate<MobEffectInstance> ALWAYS_FALSE = e -> false;

	@Test
	void ambientEffectIsRejected() {
		Predicate<MobEffectInstance> filter = AmbientParticleFilters.excludingAmbient(ALWAYS_TRUE);
		assertFalse(filter.test(effect(true, true)), "ambient effect must not produce particles");
	}

	@Test
	void nonAmbientEffectIsKept() {
		Predicate<MobEffectInstance> filter = AmbientParticleFilters.excludingAmbient(ALWAYS_TRUE);
		assertTrue(filter.test(effect(false, true)), "non-ambient effect must still produce particles");
	}

	@Test
	void vanillaPredicateIsPreserved() {
		// An effect rejected by vanilla (e.g. hideParticles) stays rejected; we only ever narrow.
		Predicate<MobEffectInstance> filter = AmbientParticleFilters.excludingAmbient(ALWAYS_FALSE);
		assertFalse(filter.test(effect(false, true)));
		assertFalse(filter.test(effect(true, true)));
	}

	@Test
	void vanillaPredicateAndNotAmbientAreCombined() {
		Predicate<MobEffectInstance> vanilla = MobEffectInstance::isVisible;
		Predicate<MobEffectInstance> filter = AmbientParticleFilters.excludingAmbient(vanilla);
		// visible + non-ambient -> kept (vanilla kept it, we don't remove it)
		assertTrue(filter.test(effect(false, true)));
		// visible + ambient -> dropped (vanilla kept it, we remove it)
		assertFalse(filter.test(effect(true, true)));
		// hidden + non-ambient -> dropped (vanilla already dropped it)
		assertFalse(filter.test(effect(false, false)));
		// hidden + ambient -> dropped
		assertFalse(filter.test(effect(true, false)));
	}

	@Test
	void effectIsNotMutated() {
		MobEffectInstance effect = effect(true, true);
		Predicate<MobEffectInstance> filter = AmbientParticleFilters.excludingAmbient(ALWAYS_TRUE);
		filter.test(effect);
		assertTrue(effect.isAmbient(), "filter must not mutate the effect");
		assertTrue(effect.isVisible(), "filter must not mutate the effect");
	}
}
