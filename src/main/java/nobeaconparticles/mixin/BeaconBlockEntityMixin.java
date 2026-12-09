package nobeaconparticles.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Vanilla {@code BeaconBlockEntity.applyEffects} constructs
 * {@code new MobEffectInstance(effect, duration, amplifier, ambient=true, visible=true)}
 * every ~4 s for every player in range. (Vanilla's 5-arg constructor then sets
 * {@code showIcon = visible}.) Because vanilla
 * {@code MobEffectInstance.update(other)} copies {@code other.visible} when it
 * differs, a re-applying beacon resets {@code show_particles} back to {@code true}
 * (e.g. after {@code /effect ... hideParticles}) on the same effect.
 *
 * <p>Rebuild the instance as {@code MobEffectInstance(..., ambient=true,
 * visible=false, showIcon=true)}. Leave {@code ambient} (+ everything else)
 * untouched: HUD icon + ambient blue border, effect application, duration,
 * amplifier, {@code hideParticles} handling for other sources, packets
 * unaffected. Rendered ambient particles are independently removed by
 * {@link LivingEntityMixin}; this additionally stops vanilla {@code show_particles}
 * from being re-set to {@code true} by beacons.
 */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconBlockEntityMixin {

	@Redirect(
			method = "applyEffects",
			at = @At(
					value = "NEW",
					target = "Lnet/minecraft/world/effect/MobEffectInstance;"),
			require = 1)
	private static MobEffectInstance nobeaconparticles$beaconNoShowParticles(
			Holder<MobEffect> effect,
			int duration,
			int amplifier,
			boolean ambient,
			boolean visible) {
		return new MobEffectInstance(effect, duration, amplifier, ambient, /* visible */ false, /* showIcon */ true);
	}
}
