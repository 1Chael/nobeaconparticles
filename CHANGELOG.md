# Changelog

All notable changes to **No Beacon Particles**. Versioning `1.0.0+26.2`
(semver + Minecraft version). Server-side Fabric, MC 26.2, Java 25, no Fabric API.

## [1.0.0+26.2] — 2026-12-06

### Added
- Server-side-only Fabric mod `nobeaconparticles`.
- Suppress particle output of `MobEffectInstance.isAmbient() == true` effects on all
  `LivingEntity`s by narrowing vanilla's `DATA_EFFECT_PARTICLES` filter inside
  `LivingEntity.updateSynchronizedMobEffectParticles()`.
- Narrow `@WrapOperation` Mixin on `Stream.filter(...)`, `require = 1`,
  `injectors.defaultRequire = 1`; no `client` mixin array; `"environment":"server"`;
  no client entrypoint; no new packets/registries/blocks/items; no Fabric API; no
  persistence; no per-tick scanning; no config (1.0.0).
- **`BeaconBlockEntityMixin`** `@Redirect` on `MobEffectInstance` construction
  (`NEW`) inside `BeaconBlockEntity.applyEffects`: rebuild vanilla's
  `MobEffectInstance(..., ambient=true, visible=true)` as `(ambient=true,
  visible=false, showIcon=true)`. Stops vanilla beacons from re-applying
  `show_particles`=true every ~4 s (overriding e.g. `/effect ... hideParticles`)
  on the same effect. `require = 1`. 

### Guarantees
- `DATA_EFFECT_AMBIENCE_ID`, duration, amplifier, `ambient`, `showIcon`,
  `hideParticles` (non-beacon sources), effect packets, HUD icon, and non-ambient
  particles unchanged; effect application untouched. Empty synced list when only
  ambient effects; no stale state; `removeEffectParticles` preserved.
- `MobEffectInstance`, `activeEffects`/`active_effects`, `visible`/`show_particles`
  **unchanged except beacon-applied `visible` forced `false`.** **Non-beacon
  effects unaffected.** *(Caveat: vanilla `MobEffectInstance.update()` merges
  same-type effects across sources; see TEST_REPORT.)* Rendered no-particles
  already independently enforced. 

### Testing
- JUnit `AmbientParticleFiltersTest` (TDD). Fabric GameTests (10). Real clean
  dedicated server (port 25589, only Fabric Loader): clean start/stop, no
  client-class loading, `active_effects` parity with/without mod, `/tick` perf.
  See `TEST_REPORT.md`.

### Known limitations
- Global scope (not per-viewer); other mods' ambient effects suppressed; pinned
  26.2; `@WrapOperation` target verified on 26.2 (`require=1`, recorded fallback).
