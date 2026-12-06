package nobeaconparticles.mixin;

import java.util.function.Predicate;
import java.util.stream.Stream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import nobeaconparticles.AmbientParticleFilters;

/**
 * Suppresses ambient status-effect swirl particles.
 *
 * <p>Narrows vanilla's own particle filter inside
 * {@code LivingEntity.updateSynchronizedMobEffectParticles()} so effects with
 * {@code isAmbient() == true} are not added to the synced
 * {@code DATA_EFFECT_PARTICLES} list. Everything else — effect map,
 * {@code MobEffectInstance}, {@code DATA_EFFECT_AMBIENCE_ID}, effect packets,
 * {@code hideParticles} handling, non-ambient particles — is untouched.
 * Composes with other mods ({@code @WrapOperation}); {@code require = 1} makes
 * a version mismatch fail loudly at startup.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

	@WrapOperation(
			method = "updateSynchronizedMobEffectParticles",
			at = @At(
					value = "INVOKE",
					target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;"),
			require = 1)
	private Stream<MobEffectInstance> nobeaconparticles$excludeAmbient(
			Stream<MobEffectInstance> stream,
			Predicate<MobEffectInstance> vanillaPredicate,
			Operation<Stream<MobEffectInstance>> original) {
		return original.call(stream, AmbientParticleFilters.excludingAmbient(vanillaPredicate));
	}
}
