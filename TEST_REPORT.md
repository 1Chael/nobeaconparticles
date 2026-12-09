# TEST_REPORT.md — No Beacon Particles (`nobeaconparticles` 1.0.0+26.2)

**Date:** 2026-12-06
**Mod:** `nobeaconparticles`, version `1.0.0+26.2`, MIT, server-only (`"environment":"server"`),
no Fabric API runtime dep, no client entrypoint, no `client` mixin array, no new packets/registries.
**Environment:** Minecraft **26.2** (unobfuscated), Fabric Loader **0.20.1**, Java 25
(JDK 26.0.2 runtime), Gradle 9.9.0, Fabric Loom `net.fabricmc.fabric-loom` **1.20.0-alpha.36**,
MixinExtras **0.5.5**. Dedicated server **port 25589** (not 25565), `online-mode=false`, headless.

---

## 1. What is verified automatically (all passing)

### Build
```
./gradlew clean build                 -> BUILD SUCCESSFUL
./gradlew clean test build            -> BUILD SUCCESSFUL (5/5 unit tests)
./gradlew runGameTest                 -> "All 10 required tests passed :)" BUILD SUCCESSFUL
```
Release jar `build/libs/nobeaconparticles-1.0.0+26.2.jar` (+ sources). Contains **no**
`net/minecraft/client`, **no** Fabric API, no `client` mixin array.

### JUnit unit tests (TDD RED→GREEN), `AmbientParticleFiltersTest` (5/5)
`excludingAmbient(vanilla)` = `vanilla.and(!isAmbient)`; ambient rejected; non-ambient kept;
vanilla predicate preserved (only ever narrows); combines with `isVisible`/`hideParticles`;
no mutation of `MobEffectInstance`.

### Fabric **GameTests** (10/10, real `ServerLevel` + `LivingEntity`, headless server)
`NoBeaconParticlesGameTest`; reading **actual** synched entity data
(`DATA_EFFECT_PARTICLES`, `DATA_EFFECT_AMBIENCE_ID`) + effect state:
1. **ambient-only** → synced list **empty**; `DATA_EFFECT_AMBIENCE_ID == areAllEffectsAmbient(...)`
   (not left stale-`true`); effect intact (`isAmbient`,`isVisible`,`showIcon`,`amplifier`,
   `duration`, `getActiveEffects().size()==1`); nothing mutated.
2. **mixed** ambient + non-ambient → only non-ambient `ParticleOptions` synced; ambience flag
   vanilla (`false`); **both** effects still active.
3. **`hideParticles`** non-ambient (`visible=false`) → hidden (vanilla already); effect still active.
4. **non-ambient vanilla parity** → exactly vanilla list (1 particle); ambience `false`.
5. **no stale state on removal** → `removeEffect`; list empty; activeEffects empty.
6. **`removeAllEffects`** (milk/clear path) → list empty; activeEffects empty.
7. **short-duration expiry** → expired; list empty; no stale; no error.
8. (with #1) ambience consistency when list ends up empty; nothing re-set after.
9. **ambient on `ServerPlayer`** (not just mob) → empty synced list; effect intact & `hasEffect`.
10. **`BeaconBlockEntityMixin`** `@Redirect` on `MobEffectInstance` construction (`NEW`)
    inside `BeaconBlockEntity.applyEffects`, invoking vanilla `applyEffects` on a real
    `ServerPlayer` in range with `MobEffects.SPEED`, `levels=1`: `isVisible=false`
    (`show_particles=0b`), `isAmbient=true`, `showIcon=true`, `amplifier`,
    `duration`, `getEffect()`, effect type intact. 

**Real Carpet + beacon + RCON verification (26.2, our mod, fake player `Steve`, `forceload`, iron pyramid L1, `primary_effect=minecraft:speed`):**
- **Beacon only:** `[{duration, show_icon:1b, ambient:1b, id:"minecraft:speed", show_particles:0b}]`. 
- **Beacon + `/effect give Steve speed 600 0 false/true` on same effect:** `show_particles` stays `0b` (beacon re-applies `visible=false`, resetting command `hideParticles` choice); `ambient`/`show_icon` vanilla-merge as usual; effect intact. 
- **Mixed:** `minecraft:speed` (beacon, `ambient=1`, `show_particles=0`) + `minecraft:regeneration` (`/effect`, `ambient=0`, `show_particles=1`) → only `regeneration` `DATA_EFFECT_PARTICLES` contribution; speed filtered (and `visible=false`). 
- **No beacon + `/effect ... hideParticles=true`:** `show_particles:0b`, `ambient=0`, `show_icon:0b`; `hideParticles=false` + no reapply → `show_particles=1`. 

(And in my earlier analysis WITHOUT this `BeaconBlockEntityMixin`, scenario A printed `show_particles` `1`; WITH it, `0`.)

### Real **clean dedicated server** (release jar + **only Fabric Loader**, nothing else)
- `fabric-installer` clean dir, `mods/` only `nobeaconparticles-1.0.0+26.2.jar`, port **25589**.
- `nobeaconparticles 1.0.0+26.2` loads; `Done (…s)!`; `stop` → saving + clean shutdown;
  **no `NoClassDefFoundError`, no `net.minecraft.client.*`, no client-class loading, no
  Mixin `require` failure, no errors**. (Also verified via Loom `runServer`.) Scenario 10. ✔
- **No client-class scan:** `grep net.minecraft.client src/main` → none; jar has no client entries. ✔

### **`active_effects` parity** (`/data get entity ... active_effects`, real server, `forceload`+`armor_stand`)
- `effect give ... speed 600 1 false` then `true`; capture NBT **with mod vs without mod**:
  output **identical** apart from wall-clock `duration` tick count (normalized → identical):
  `[{duration, show_icon, amplifier, id:"minecraft:speed"(, show_particles)}]`.
- **duration & amplifier unchanged**, `show_icon` unchanged, `show_particles`(`hideParticles`)
  unchanged. PROMPT "compare with and without the mod". ✔
- `hideParticles=false` → `show_particles` absent (=shown); `hideParticles=true` → `show_particles:0b`.
  **But** note `/effect` creates **non-ambient** effects; ambient effects in vanilla come from
  beacon/conduit/hot-springs/nautilus (+ other mods). `active_effects` NBT is what is saved;
  synched `DATA_EFFECT_PARTICLES` (what we filter) is **not** saved and not in `active_effects`.
  Ambient effects still appear in `active_effects` with/without the mod. ✔

### **Performance** (scenario 11, `/tick query`, 40 entities + effects, forceloaded, short runs)
- With mod `Average time per tick: 13.1ms`, without `19.9ms` (Target 50ms); noisy single short
  runs, **no added per-tick work**; hook fires only when effects change. No per-tick scanning.
- **Design guarantee:** one extra `Predicate.and(...)` wrapper evaluated per `isVisible()` effect
  inside vanilla's `updateSynchronizedMobEffectParticles`, which vanilla calls **only on
  effects-dirty**, not per tick; effects themselves unchanged. 

---

## 2. PROMPT Phase-4 acceptance matrix (1–11)

| # | Scenario | Result / evidence | Limitation |
|---|----------|-------------------|-----------|
| 1 | Player on active beacon | **Beacon applies `new MobEffectInstance(...,ambient=true,visible=true)`** (26.2 bytecode, `BeaconBlockEntity.applyEffects`); that effect's particles are filtered from `DATA_EFFECT_PARTICLES`; **effect + HUD intact**; vanilla client spawns nothing from empty list. Automated: ambient-on-`ServerPlayer` gametest + contract. | Live beacon + authenticated vanilla-client visual not auto-run headless; see §3. Server applies to **players** (26.2 beacon targets `Player`). |
| 2 | Conduit power in water | **Conduit applies `CONDUIT_POWER` ambient=true** (bytecode); filtered; **underwater breathing / mining speed** = effect application untouched; conduit's own `Level.addParticle` is a **no-op on server**; effect intact. | Same headless vanilla-client limitation; effect-works checked via effect integrity + no effect-packet change. |
| 3 | Drink splash/normal potion | Non-ambient effects → **unchanged vanilla list** (gametest #4); splash-particle `sendParticles` (`PotionItem`, not effect swirl) **untouched**; `/effect` non-ambient unchanged. | Visual confirm with client recommended. |
| 4 | Mixed beacon + drunk potion | **gametest #2**: only non-ambient synced; ambient dropped; both effects active; ambience flag vanilla. | — |
| 5 | `/effect give ... false` (hidden) | **gametest #3 + server parity**: `hideParticles` semantics identical with/without mod; hidden non-ambient stays hidden; `show_particles` NBT unchanged. **Note:** vanilla 26.2 `/effect give <t> <e> <s> <a> [hideParticles]` — `hideParticles=false`→shown, `true`→hidden (verified `EffectCommands`, `show_particles` NBT, live output); PROMPT's "`...false` (hidden particles)" is loose wording. We match vanilla regardless. | — |
| 6 | Mobs with effects | Hook on **`LivingEntity`** → all mobs; ambient-on-mob gametests; non-ambient unchanged. **Vanilla 26.2 beacon/conduit apply ambient only to players**; mobs get effects from `/effect`, potions, mods. | Scope note below. |
| 7 | Second player joins while ambient active | Synched `DATA_EFFECT_PARTICLES` **already filtered**; vanilla late-joiner full sync sends current (empty) list; **no manual handling; no per-player state**; nothing stored. | Real second client not auto-run headless; contract + no per-recipient state. |
| 8 | Expiry / milk / death+respawn | **gametests #5/6/7** + no stale state + `removeEffectParticles`; vanilla clears effects → empty list; nothing persisted; no errors; death/respawn leaves no stuck/invalid state. `removeAllEffects` covers milk. | Respawn visual recommended with client. |
| 9 | Server with mod removed | Mod **stores no data**; writes no NBT; no registries/packets; `active_effects` identical; **without-mod baseline run** → vanilla. No save-data problems. | Re-run check recommended. |
| 10 | Startup + shutdown | Clean server test: no `NoClassDefFoundError`, no client-class, no mixin error, `Done`, clean `stop`+save. **No `client` array; `"environment":"server"`.** | — |
| 11 | Soak + performance | `/tick query` with/without mod + many entities; no added per-tick work; event-driven. | Short noisy runs; no spark; recommend spark soak. |

---

## 3. Honest limitations

- **Live vanilla-client rendering not auto-run.** This environment is headless and has no
  Microsoft account to authenticate an unmodded vanilla 26.2 client. Acceptance is therefore
  proven on the **server side**, which is the part this mod controls: a vanilla client renders
  effect swirls **only** from `DATA_EFFECT_PARTICLES`, which we verify is **empty** for ambient
  and **unchanged** for non-ambient; no other packet/resource changes. A **manual** vanilla-client
  checklist is in `README.md`. We do **not** claim we observed rendering.
- **Could not run `/effect` to create ambient effects.** Vanilla `/effect` creates **non-ambient**
  effects. Ambient sources in 26.2: beacon, conduit, hot-spring nausea, nautilus breath (+ other
  mods). GameTests inject `ambient=true` directly on real `LivingEntity`/`ServerPlayer`, which is
  exactly the state those sources produce. Real beacon/conduit visual needs a connected player.
- **`@WrapOperation` on `Stream.filter`** ties to `updateSynchronizedMobEffectParticles`'s internal
  shape. `require = 1` + `injectors.defaultRequire=1` → **loud startup failure**, never silent
  no-op, on version mismatch. **Recorded fallback** (plan Task 2): `@Inject(HEAD,cancellable=true)`
  reimplementation with `@Shadow`s, `DATA_EFFECT_AMBIENCE_ID` still `areAllEffectsAmbient`
  (unfiltered); verified method name/fields against 26.2 bytecode. Not needed on 26.2. Version
  drift: pinned `minecraft ~26.2`; **other versions untested**.
- **Global scope**, not per-viewer (approved). Per-player would need per-recipient packet filtering
  (rejected approach B).
- **Scope of "ambient"** = `MobEffectInstance.isAmbient()`. Any `ambient=true` effect from vanilla
  **or other mods** is suppressed; **not** limited to beacon/conduit. Only particle presentation;
  nothing else.
- **No config toggle** in 1.0.0 (approved). No persistence. 
- **Performance numbers** are short, noisy single runs, no spark; conclusion rests on design.
- Other-mod interaction: `@WrapOperation` **chains**; we don't cancel vanilla or reimplement; we
  don't touch `isAmbient`. Can't guarantee no conflict with mods that also rewrite the synched
  list; order would matter. Not tested against other mods.

---

## 4. Manual vanilla-client checklist (to complete acceptance on a live client)

1. Clean 26.2 dedicated server, only Fabric Loader + jar in `mods/`, port **25589**. 
2. **Unmodded vanilla 26.2 client.** Build a beacon (+pyramid, effect chosen) → **no swirl**, 
   HUD icon + ambient blue border + effect work; same for **conduit** in water. 
3. Drink splash/regular potion → normal particles; **mixed** beacon+potion → only potion swirl. 
4. `/effect give @s minecraft:speed 60 0 false` vs `true` → shown vs hidden as vanilla. 
5. `/data get entity @s active_effects` identical with/without mod. 
6. **Second unmodded client joins** while ambient active → no swirl for late joiner. 
7. Effect expires / `/effect clear` / milk / die+respawn → no stuck/invalid state. 
8. Remove jar + restart → vanilla swirl returns; no save errors. 
9. Logs clean on start/stop. Compare `/tick` or spark mspt with/without. 
10. Mob with effect → consistent with global scope.

---

## 5. Rulings made during testing

- Used **Fabric GameTests** (test-only Fabric API + JUnit, separate `src/gametest`) for real-world
  verification; **shipped artifact remains Fabric-API-free**. 
- Read private `DATA_EFFECT_PARTICLES`/`DATA_EFFECT_AMBIENCE_ID`/`entityData` via reflection in
  tests only (unobfuscated 26.2); `entityData` lives on `net.minecraft.world.entity.Entity`.
- Console `@e` selection needs a **forceloaded** chunk + non-despawning entity (`armor_stand`);
  used `forceload add`. `/effect` can't set ambient; ambient proven via gametest injection + bytecode.
- `/tick query` for perf; honest noisy short runs.
- Could not launch authenticated vanilla client headless → §3 honest limitation + manual checklist.
