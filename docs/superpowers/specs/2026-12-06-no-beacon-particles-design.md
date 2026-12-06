# Design: No Beacon Particles (server-side Fabric, Minecraft 26.2)

**Status:** approved (approach A + global scope; see conversation 2026-12-06)
**Research/evidence:** `RESEARCH.md`

## Intent and why

Stop ambient status-effect swirl particles (`ambient == true`: beacon, conduit,
hot-spring nausea, nautilus breath, any third-party ambient effect) from being
shown to players on a dedicated server, reducing visual clutter, **without**
changing gameplay and **without** requiring anything on vanilla clients.

## Goals

- Suppress particle presentation of `ambient == true` effects for **everyone** (global).
- Leave untouched: effect application, duration, amplifier, `ambient`, `visible`
  (`hideParticles`), `showIcon`, HUD icon (incl. ambient blue border), effect
  sounds, `DATA_EFFECT_AMBIENCE_ID`, effect packets, non-ambient particles,
  `hideParticles` semantics, `AreaEffectCloud` own particles, beacon beam, all
  other `sendParticles`/`addParticle` output, other mods' particles.
- Server-only; vanilla 26.2 clients connect unchanged; no new packets, registries,
  blocks, items; no persistence; no client entrypoint; no `client` mixin array.
- Minimal runtime cost: no per-tick scanning; only re-filter where vanilla already
  rebuilds (effects-change events).
- No Fabric API dependency.

## Non-goals

- Per-player / per-viewer filtering (would need per-recipient packet work; rejected B).
- Config toggle (skipped for 1.0.0; can add later, server-only, no client).
- Hiding HUD icons, effect sounds, beacon beam, or cloud particles.
- Per-player `/particle` or other explicitly-emitted particles.
- Suppressing non-ambient effects; changing `ambient` itself.

## Constraints

- Fabric 26.2: Loader 0.20.1, Loom `net.fabricmc.fabric-loom` 1.20.0-alpha.36
  (non-remapping), Java 25, unobfuscated official names, `"environment":"server"`,
  `"minecraft": "~26.2"`, `"java": ">=25"`, `"fabricloader": ">=0.20.1"`.
- Mixin target verified in 26.2: `net.minecraft.world.entity.LivingEntity`,
  `private void updateSynchronizedMobEffectParticles()`, `Stream.filter(...)`
  inside it, `MobEffectInstance.isAmbient()`, `isVisible()`, `getParticleOptions()`.
- Server-side only classes; no `net.minecraft.client.*`; no `ClientModInitializer`.

## Chosen approach (A, concrete)

One narrow mixin. **Primary:** `@WrapOperation`
(`com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation`, bundled in
Fabric Loader / MixinExtras 0.5.5) on
`Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;`
inside `updateSynchronizedMobEffectParticles`, combining vanilla predicate with
`effect -> !effect.isAmbient()`; `original.call(stream, combined)`. `require = 1`
so a version mismatch fails loudly at startup, never a silent no-op.
**Fallback** (kept ready; also satisfies "prefer @Inject"): `@Inject(method=
"updateSynchronizedMobEffectParticles", at=@At("HEAD"), cancellable=true,
require=1)` full reimplementation with `@Shadow` `activeEffects`, `entityData`,
`DATA_EFFECT_PARTICLES`, `DATA_EFFECT_AMBIENCE_ID`, `MobEffectInstance`,
`areAllEffectsAmbient`, appending `.filter(e -> !e.isAmbient())`, setting
`DATA_EFFECT_PARTICLES` (filtered) and `DATA_EFFECT_AMBIENCE_ID`
(`areAllEffectsAmbient(activeEffects.values())`, **vanilla, unfiltered**).

### Ambience flag consistency

`DATA_EFFECT_AMBIENCE_ID` is **not** modified; it keeps vanilla
`areAllEffectsAmbient(activeEffects.values())`. When the filtered particle list
is empty, vanilla spawns nothing regardless of the flag; no stale `true`. When
`activeEffects` is empty, vanilla `removeEffectParticles()` clears the list.
Scenario matrix (test #2 + #8 + added checks) verifies list empty + no stale
state + no errors.

### Server-only packaging

`fabric.mod.json`: `schemaVersion 1`, id `nobeaconparticles`, `"environment":
"server"`, entrypoint `main` only (a trivial `ModInitializer`; mixin does the
work; no client class), `"mixins": ["nobeaconparticles.mixins.json"]`, no
`fabric-api` dependency. `nobeaconparticles.mixins.json`: `required`, `package`,
`compatibilityLevel`, `mixins` array only `["LivingEntityMixin"]`, **no `client`
array**, no `injectors` overrides. No access widener. `"java": ">=25"`.

### Testing note (environment)

Dedicated server on **port 25589** (not 25565); unmodded vanilla 26.2 client;
projects `~/Projects`, Gradle home `~/.gradle` on `/mnt/p3` (NTFS).

## What's left to the builder

- Wording of `name`, `description`, `authors`, license choice (MIT recommended;
  own code; no reused snippets), version `1.0.0+26.2`, changelog format.
- Exact template `settings.gradle`/`build.gradle` details from the official 26.2
  template; `runServer` task; `run/` dir; `eula.txt` for headless testing.
- Mixin primary vs fallback confirmation at build time (recorded in TEST_REPORT).
