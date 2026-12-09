# No Beacon Particles Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Server-side-only Fabric 26.2 mod `nobeaconparticles` that removes `ambient == true` status-effect swirl particles from the synced `DATA_EFFECT_PARTICLES` list, changing nothing else, working with vanilla clients.

**Architecture:** One narrow Mixin on `net.minecraft.world.entity.LivingEntity.updateSynchronizedMobEffectParticles` using `@WrapOperation` on `Stream.filter(...)`, appending `!MobEffectInstance::isAmbient`, `require = 1`. Pure logic extracted to `AmbientParticleFilters` for unit testing. No Fabric API in the shipped artifact.

**Tech Stack:** Minecraft 26.2 (unobfuscated), Fabric Loader 0.20.1, Fabric Loom `net.fabricmc.fabric-loom` 1.20.0-alpha.36, Java 25, Mixin + MixinExtras 0.5.5 (bundled). Tests: JUnit 5 + `fabric-loader-junit`, Fabric GameTests in a separate `src/gametest` source set (test-only Fabric API; shipped jar stays Fabric-API-free). Gradle wrapper.

**Spec:** `docs/superpowers/specs/2026-12-06-no-beacon-particles-design.md`; evidence `RESEARCH.md`.

## Global Constraints

- Server-only: `"environment": "server"`; `main` entrypoint only; **no** `net.minecraft.client.*`; no `ClientModInitializer`; no `client` array in mixin config; `fabric.mod.json` no `fabric-api`.
- No new packets, registries, blocks, items; no persistence; no gameplay change; `active_effects` NBT byte-identical with/without mod.
- `minecraft`: `~26.2`; `java`: `>=25`; `fabricloader`: `>=0.20.1`; non-remapping Loom; official names.
- Do not modify `ambient`, `visible`, `showIcon`, `MobEffectInstance`, `DATA_EFFECT_AMBIENCE_ID`, effect packets, or `removeEffectParticles`.
  *(Post-delivery addendum: `BeaconBlockEntityMixin` forces `visible=false` on **beacon-applied** `MobEffectInstance` construction, keeping `ambient` + `showIcon`; see design addendum + `RESEARCH.md` §8. `MobEffectInstance` otherwise untouched; `visible` for non-beacon sources untouched.)*
- `require = 1` on the mixin; no silent no-op on version mismatch.
- Version `1.0.0+26.2`; license (MIT); `.gitignore`; `README.md`; `LICENSE`; `CHANGELOG.md`.
- Dedicated-server testing on **port 25589** (not 25565); `~/Projects` + `~/.gradle` on `/mnt/p3`.
- Zero new runtime deps.

## Review Focus

- **Ambient-only entity** → synced list empty; `DATA_EFFECT_AMBIENCE_ID` not left stale-`true`; no errors (owning task 3).
- **Mixed ambient + non-ambient** → only non-ambient synced (task 3).
- **`hideParticles` non-ambient** (`visible=false`) → still hidden, unchanged (task 3).
- **Effect integrity** → `activeEffects`/NBT/`active_effects`, duration, amplifier, `ambient`, `visible`, `showIcon`, HUD unchanged (task 3 + task 4).
- **`activeEffects` empty** (expiry/milk/death/respawn) → `removeEffectParticles`, empty list, no errors, no stale state (task 3 + task 4 matrix).

---

### Task 1: Scaffold Fabric 26.2 project + clean build

**Files:** Create repo from official Fabric 26.2 template; modify `gradle.properties`, `build.gradle`, `settings.gradle`, `src/main/resources/fabric.mod.json`, `src/main/resources/nobeaconparticles.mixins.json`; `.gitignore`, `LICENSE`, `README.md` stub.

- [ ] Generate project from official Fabric template for 26.2 into repo root; pin `minecraft_version=26.2`, `loader_version=0.20.1`, `loom_version=1.20.0-alpha.36`, `fabric_api_version` pinned but **not** added as a runtime dependency.
- [ ] `nobeaconparticles` mod id; `version=1.0.0+26.2`; `"environment":"server"`; `main` entrypoint `nobeaconparticles.NoBeaconParticles`; no `client`; no `fabric-api`; `"minecraft":"~26.2"`, `"java":">=25"`, `"fabricloader":">=0.20.1"`.
- [ ] `nobeaconparticles.mixins.json`: `required`, `package`, `compatibilityLevel`, `mixins` only; no `client`.
- [ ] Ensure `runServer` task exists; `run/` + `eula` handled for headless tests.
- [ ] `./gradlew build` → clean `build/libs/nobeaconparticles-1.0.0+26.2.jar`. Run baseline `./gradlew clean build` before any mixin. Commit.

### Task 2: `AmbientParticleFilters` + `LivingEntityMixin` (TDD)

**Files:** Create `src/main/java/nobeaconparticles/AmbientParticleFilters.java`, `src/main/java/nobeaconparticles/mixin/LivingEntityMixin.java`; `src/main/java/nobeaconparticles/NoBeaconParticles.java`; Test `src/test/java/nobeaconparticles/AmbientParticleFiltersTest.java`. 

**Interfaces:**
- `AmbientParticleFilters.excludingAmbient(Predicate<MobEffectInstance> vanilla) : Predicate<MobEffectInstance>` → `vanilla.and(effect -> !effect.isAmbient())`.
- `LivingEntityMixin` `@WrapOperation(... target="Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;", require=1)`.

- [ ] **TDD (superpowers:test-driven-development):** Write `AmbientParticleFiltersTest` first. Bootstrap MC in `@BeforeAll`: `SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();`. Use `MobEffects.SPEED`. Real `MobEffectInstance` with ambient=true/false, visible=true/false. Cases: ambient dropped; non-ambient kept; hidden non-ambient still governed by vanilla predicate (we don't override); vanilla predicate preserved (combined = base AND notAmbient); no effect mutation.
- [ ] Run test → fails (class missing). Implement `AmbientParticleFilters` (pure). Run → passes.
- [ ] Implement `LivingEntityMixin`. `@WrapOperation(method="updateSynchronizedMobEffectParticles", at=@At(value="INVOKE", target="Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;"), require=1)`. `static Stream<MobEffectInstance> ...(Stream<MobEffectInstance> stream, Predicate<MobEffectInstance> predicate, Operation<Stream<MobEffectInstance>> original) { return original.call(stream, AmbientParticleFilters.excludingAmbient(predicate)); }`.
- [ ] `NoBeaconParticles implements ModInitializer` (no-op body; no client refs). Register mixin via JSON only.
- [ ] `./gradlew test build`. Verify **no `net.minecraft.client.*`** references. Record which injection (WrapOperation vs fallback `@Inject(HEAD,cancellable=true)`) was used. Commit.
- [ ] **Fallback recorded:** if `@WrapOperation` target proves brittle, switch to `@Inject(HEAD, cancellable=true, require=1)` reimplementation (shadows `activeEffects`, `entityData`, `DATA_EFFECT_PARTICLES`, `DATA_EFFECT_AMBIENCE_ID`; `areAllEffectsAmbient` unfiltered).

### Task 3: Fabric GameTests (server-side acceptance, headless)

**Files:** Create `src/gametest/java/nobeaconparticles/NoBeaconParticlesGameTest.java`, `src/gametest/resources/fabric.mod.json`; modify `build.gradle` (`fabricApi.configureTests { createSourceSet=true; modId=...; enableGameTests=true; eula=true }`, `testImplementation(fabric-api)`).

- [ ] Spawn `Zombie` (or `LivingEntity`); add `MobEffectInstance(MobEffects.SPEED, duration, amp, ambient, visible, showIcon)`.
- [ ] **ambient-only:** `ambient=true, visible=true` → after tick, `entityData.get(DATA_EFFECT_PARTICLES)` empty; `DATA_EFFECT_AMBIENCE_ID == areAllEffectsAmbient(activeEffects.values())`; effect present with **identical** duration/amplifier/ambient/visible/showIcon; `getEffect(...)` intact. (Read private accessors via `@Shadow`-free reflection in test or a test-only mixin; simplest `java.lang.reflect`.)
- [ ] **mixed:** ambient + non-ambient visible → only non-ambient `ParticleOptions` remain; order preserved.
- [ ] **`hideParticles`:** non-ambient `visible=false` → excluded, unchanged vs vanilla; ambient `visible=false` → excluded; doesn't flip anything.
- [ ] **non-ambient vanilla parity:** capture synched list with mod vs expected vanilla list (`isVisible` filter + `getParticleOptions`); identical for non-ambient-only case.
- [ ] **no stale state / empty:** after removing effect (`removeEffect`, `removeAllEffects`, expiry by ticking duration out, `setEffects...`/milk-equivalent), list empty; `activeEffects` empty; no exception. **`activeEffects` empty → `removeEffectParticles`, no stale `true`.** Re-add ambient → empty again; re-add non-ambient → present.
- [ ] `./gradlew runGameTestServer` (or `build`) green. **Death/respawn** covered in Task 4 smoke.

### Task 4: Real dedicated-server acceptance + `active_effects` parity + TEST_REPORT.md

**Files:** Create `TEST_REPORT.md`; optional `scripts/smoke-server.sh`. Run port **25589**.

- [ ] Start **clean** dedicated server with **only Fabric Loader** + built jar (no Fabric API); `eula=true`; offline mode for test; port 25589. **Startup + shutdown clean; no `NoClassDefFoundError`; no `net.minecraft.client.*`; no `client` mixin; no mixin `require` failure.**
- [ ] Scenario smoke (headless, no auth client): spawn `LivingEntity`, apply effects (non-ambient visible, non-ambient hidden, removal/expiry/milk-equivalent, death+respawn path via `/kill` + respawn-equivalent), read **`active_effects` NBT** (`/data get entity ... active_effects`) **with and without mod → identical**; verify **duration/amplifier unchanged**. 
- [ ] Vanilla-client acceptance (PROMPT matrix 1–11 incl. beacon, conduit, mixed, `/effect ... false`, late-joiner, expiry/milk/respawn, **no swirl + HUD icon + blue-ambient intact**, **no swirl for late joiner**, mod-removed→vanilla, **no `active_effects` change**, **no measurable tick overhead** vs `/tick` or spark): run against an **unmodded vanilla 26.2 client**; if a live authenticated vanilla client can't run in this headless env, **say so explicitly** and map each row to the automated server-side checks + the verified contract (`DATA_EFFECT_PARTICLES` empty + nothing else changed ⇒ vanilla client renders nothing extra). **Report honestly.**
- [ ] Performance: N entities with ambient effects; compare `/tick` mspt with/without mod; report. No per-tick scan added.
- [ ] Write `TEST_REPORT.md` (matrix + results + limitations + **note: other mods' `ambient=true` effects are also suppressed**).

### Task 5: Packaging + docs

- [ ] `README.md`, `LICENSE` (MIT), `CHANGELOG.md` (`1.0.0+26.2`); pin `minecraft ~26.2`; server-only; install = drop jar in server `mods/`; known limitation global scope; note no per-player; note other ambient sources suppressed; no Fabric API.
- [ ] `./gradlew clean build`; verify `build/libs/nobeaconparticles-1.0.0+26.2.jar` contains no `net/minecraft/client`, no Fabric API, loads on clean server with only Fabric Loader (repeat Task 4 smoke). Commit.

---

**Self-review:** spec coverage — approach A (T2), global scope + ambient=any-source (T2/T3/T4), untouched effect data (T3/T4), `hideParticles` (T3), `DATA_EFFECT_AMBIENCE_ID` unmodified + no stale (T3/T4 + Review Focus), `removeEffectParticles` (T3), no-per-tick (design), server-only/no-client/no-Fabric-API/no-new-packets (T1/T2/T4/T5), `require=1` + loud failure (T2), `@Inject` fallback recorded (T2), `active_effects` parity (T4), full matrix + performance (T4), docs/license/changelog (T5). TDD order in T2. Type/name consistency: `updateSynchronizedMobEffectParticles`, `Stream.filter`, `isAmbient`, `excludingAmbient`, `DATA_EFFECT_PARTICLES`, `DATA_EFFECT_AMBIENCE_ID`. Proportional.
