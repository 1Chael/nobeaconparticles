package nobeaconparticles;

import java.lang.reflect.Field;
import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import org.junit.jupiter.api.Assertions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;

/**
 * Headless server acceptance for approach A. Verifies, on a real {@code LivingEntity}
 * in a real world, that ambient effects contribute no synced particles while effect
 * data is byte-for-byte intact, incl. mixed cases, {@code hideParticles}, no stale
 * state, and {@code DATA_EFFECT_AMBIENCE_ID} consistency. Shipped jar unaffected.
 */
public final class NoBeaconParticlesGameTest {

	private static final BlockPos SPAWN = new BlockPos(1, 1, 1);

	// ---- reflection accessors (unobfuscated 26.2; test-only) ----

	@SuppressWarnings("unchecked")
	private static EntityDataAccessor<List<ParticleOptions>> effectParticlesAccessor() throws Exception {
		Field f = LivingEntity.class.getDeclaredField("DATA_EFFECT_PARTICLES");
		f.setAccessible(true);
		return (EntityDataAccessor<List<ParticleOptions>>) f.get(null);
	}

	@SuppressWarnings("unchecked")
	private static EntityDataAccessor<Boolean> effectAmbienceAccessor() throws Exception {
		Field f = LivingEntity.class.getDeclaredField("DATA_EFFECT_AMBIENCE_ID");
		f.setAccessible(true);
		return (EntityDataAccessor<Boolean>) f.get(null);
	}

	private static SynchedEntityData synchedData(LivingEntity e) throws Exception {
		Field f = net.minecraft.world.entity.Entity.class.getDeclaredField("entityData");
		f.setAccessible(true);
		return (SynchedEntityData) f.get(e);
	}

	private static List<ParticleOptions> synchedParticles(LivingEntity e) throws Exception {
		return synchedData(e).get(effectParticlesAccessor());
	}

	private static boolean synchedAmbience(LivingEntity e) throws Exception {
		return synchedData(e).get(effectAmbienceAccessor());
	}

	private static LivingEntity spawnZombie(GameTestHelper helper) {
		return helper.spawn(EntityTypes.ZOMBIE, SPAWN);
	}

	private static MobEffectInstance effect(Holder<MobEffect> effect, int duration, int amp, boolean ambient, boolean visible) {
		return new MobEffectInstance(effect, duration, amp, ambient, visible);
	}

	// ---- tests ----

	@GameTest
	public void ambientOnlyProducesNoParticlesAndEffectIsIntact(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 600, 1, /*ambient*/ true, /*visible*/ true));
		helper.runAfterDelay(2, () -> {
			try {
				// synced particle list empty
				Assertions.assertTrue(synchedParticles(z).isEmpty(), "ambient-only must sync empty list");
				// ambience flag = vanilla areAllEffectsAmbient(activeEffects); with one ambient visible effect -> true
				Assertions.assertTrue(synchedAmbience(z), "ambience flag must be true for ambient-only");
				// effect itself intact: nothing mutated
				MobEffectInstance inst = z.getEffect(MobEffects.SPEED);
				Assertions.assertNotNull(inst);
				Assertions.assertTrue(inst.isAmbient());
				Assertions.assertTrue(inst.isVisible());
				Assertions.assertTrue(inst.showIcon());
				Assertions.assertEquals(1, inst.getAmplifier());
				Assertions.assertTrue(inst.getDuration() > 0);
				Assertions.assertEquals(1, z.getActiveEffects().size());
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("ambientOnly: " + t);
			}
		});
	}

	@GameTest
	public void mixedKeepsOnlyNonAmbient(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 600, 0, /*ambient*/ true, true));       // ambient -> dropped
		z.addEffect(effect(MobEffects.SLOWNESS, 600, 0, /*ambient*/ false, true));   // non-ambient -> kept
		helper.runAfterDelay(2, () -> {
			try {
				List<ParticleOptions> parts = synchedParticles(z);
				Assertions.assertEquals(1, parts.size(), "only non-ambient particle should sync");
				// ambience flag remains vanilla: not all visible effects are ambient -> false
				Assertions.assertFalse(synchedAmbience(z));
				Assertions.assertEquals(2, z.getActiveEffects().size(), "both effects still active");
				Assertions.assertNotNull(z.getEffect(MobEffects.SPEED));
				Assertions.assertNotNull(z.getEffect(MobEffects.SLOWNESS));
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("mixed: " + t);
			}
		});
	}

	@GameTest
	public void hideParticlesUnchangedForNonAmbient(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 600, 0, /*ambient*/ false, /*visible*/ false)); // hidden non-ambient
		helper.runAfterDelay(2, () -> {
			try {
				Assertions.assertTrue(synchedParticles(z).isEmpty(), "hidden non-ambient already hidden by vanilla");
				Assertions.assertNotNull(z.getEffect(MobEffects.SPEED), "effect still active");
				Assertions.assertFalse(z.getEffect(MobEffects.SPEED).isVisible());
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("hideParticles: " + t);
			}
		});
	}

	@GameTest
	public void nonAmbientVisibleMatchesVanillaList(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 600, 0, /*ambient*/ false, true));
		helper.runAfterDelay(2, () -> {
			try {
				List<ParticleOptions> parts = synchedParticles(z);
				Assertions.assertEquals(1, parts.size(), "non-ambient produces vanilla particle");
				Assertions.assertFalse(synchedAmbience(z));
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("nonAmbient: " + t);
			}
		});
	}

	@GameTest
	public void noStaleStateOnRemovalAndExpiry(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 600, 0, /*ambient*/ true, true));
		helper.runAfterDelay(2, () -> {
			try {
				Assertions.assertTrue(synchedParticles(z).isEmpty());
				z.removeEffect(MobEffects.SPEED); // removal path
			} catch (Throwable t) {
				helper.fail("removal-setup: " + t);
				return;
			}
			helper.runAfterDelay(2, () -> {
				try {
					Assertions.assertTrue(synchedParticles(z).isEmpty(), "no stale particles after removal");
					Assertions.assertTrue(z.getActiveEffects().isEmpty());
					helper.succeed();
				} catch (Throwable t) {
					helper.fail("removal: " + t);
				}
			});
		});
	}

	@GameTest
	public void removeAllEffectsClearsState(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 600, 0, true, true));
		z.addEffect(effect(MobEffects.SLOWNESS, 600, 0, false, true));
		helper.runAfterDelay(2, () -> {
			try {
				z.removeAllEffects(); // milk / clear path
				helper.runAfterDelay(2, () -> {
					try {
						Assertions.assertTrue(synchedParticles(z).isEmpty());
						Assertions.assertTrue(z.getActiveEffects().isEmpty());
						helper.succeed();
					} catch (Throwable t) {
						helper.fail("removeAll: " + t);
					}
				});
			} catch (Throwable t) {
				helper.fail("removeAll-setup: " + t);
			}
		});
	}

	@GameTest
	public void shortDurationExpiryLeavesNoStaleState(GameTestHelper helper) {
		LivingEntity z = spawnZombie(helper);
		z.addEffect(effect(MobEffects.SPEED, 1, 0, /*ambient*/ true, true)); // expires almost immediately
		helper.runAfterDelay(5, () -> {
			try {
				Assertions.assertTrue(synchedParticles(z).isEmpty(), "expired -> empty, no stale");
				Assertions.assertFalse(z.hasEffect(MobEffects.SPEED));
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("expiry: " + t);
			}
		});
	}

	@GameTest
	public void ambientOnServerPlayerProducesNoParticlesButKeepsEffect(GameTestHelper helper) {
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		player.addEffect(effect(MobEffects.SPEED, 600, 0, /*ambient*/ true, true));
		helper.runAfterDelay(2, () -> {
			try {
				Assertions.assertTrue(synchedParticles(player).isEmpty(), "ambient on player -> empty synced list");
				Assertions.assertNotNull(player.getEffect(MobEffects.SPEED));
				Assertions.assertTrue(player.getEffect(MobEffects.SPEED).isAmbient());
				Assertions.assertTrue(player.hasEffect(MobEffects.SPEED));
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("playerAmbient: " + t);
			}
		});
	}

	@GameTest
	public void beaconApplyEffectsSetsShowParticlesFalseKeepsAmbientAndEffect(GameTestHelper helper) {
		// verified target: private static BeaconBlockEntity.applyEffects(Level,BlockPos,int,Holder<MobEffect>,Holder<MobEffect>)
		net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
		net.minecraft.server.level.ServerLevel level = helper.getLevel();
		BlockPos abs = helper.absolutePos(new BlockPos(0, 1, 0));
		player.setPos(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);

		try {
			java.lang.reflect.Method m = net.minecraft.world.level.block.entity.BeaconBlockEntity.class.getDeclaredMethod(
					"applyEffects", net.minecraft.world.level.Level.class, BlockPos.class, int.class,
					net.minecraft.core.Holder.class, net.minecraft.core.Holder.class);
			m.setAccessible(true);
			m.invoke(null, level, abs, 1, MobEffects.SPEED, null);   // primary speed, no secondary
		} catch (Throwable t) {
			helper.fail("beacon applyEffects invoke failed: " + t);
			return;
		}

		helper.runAfterDelay(1, () -> {
			try {
				MobEffectInstance inst = player.getEffect(MobEffects.SPEED);
				Assertions.assertNotNull(inst, "beacon must still apply the effect");
				Assertions.assertFalse(inst.isVisible(), "beacon show_particles must be forced false");
				Assertions.assertTrue(inst.isAmbient(), "beacon ambient must remain true");
				Assertions.assertTrue(inst.showIcon(), "HUD icon must remain");
				Assertions.assertEquals(0, inst.getAmplifier(), "amplifier unchanged");
				Assertions.assertTrue(inst.getDuration() > 0, "duration applied");
				Assertions.assertTrue(inst.is(MobEffects.SPEED), "effect type unchanged");
				helper.succeed();
			} catch (Throwable t) {
				helper.fail("beaconApplyEffects: " + t);
			}
		});
	}
}
