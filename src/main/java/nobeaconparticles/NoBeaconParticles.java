package nobeaconparticles;

import net.fabricmc.api.ModInitializer;

/**
 * Server-side-only entry point. All behaviour lives in the
 * {@code nobeaconparticles.mixin} Mixin; this class intentionally does nothing
 * and references no client classes.
 */
public final class NoBeaconParticles implements ModInitializer {

	public static final String MOD_ID = "nobeaconparticles";

	@Override
	public void onInitialize() {
		// Mixin applies the only behaviour; nothing to register.
	}
}
