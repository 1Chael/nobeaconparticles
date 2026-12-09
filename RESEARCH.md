# RESEARCH.md — No Beacon Particles (Fabric, Minecraft 26.2)

Research for building a **server-side-only** Fabric mod that removes ambient
status-effect swirl particles (`ambient == true`, e.g. beacon, conduit, hot-spring
nausea, nautilus breath, and any third-party mod effect applied as ambient) from
what players see, without touching effects, durations, amplifiers, HUD icons,
non-ambient particles, or requiring anything on vanilla clients.

All claims below were verified against **actual Minecraft 26.2 bytecode** (official
unobfuscated `server-26.2.jar` downloaded from Mojang's `piston-data.mojang.com`,
`javap -p -c` inspection), live Fabric metadata endpoints, and current Fabric docs.
Prior-art mods were reviewed for approach and pitfalls; **no code was copied**
(the main comparable mod, "No Beacon Particles" by boyonk913, is
All-Rights-Reserved; our implementation is written from scratch).

---

## 1. Toolchain (Phase 1.1)

| Component | Version for 26.2 | Source |
|---|---|---|
| Minecraft | **26.2** (release 2026-06-16) | `piston-meta.mojang.com/mc/game/version_manifest_v2.json` |
| Java | **Java 25** required by vanilla (`javaRuntime.majorVersion: 25`); `"java": ">=25"` in `fabric.mod.json`. (A Java 26 JDK can build it.) | version JSON + Fabric docs |
| Fabric Loader | **0.20.1** (latest stable) | `meta.fabricmc.net/v2/versions/loader` |
| Fabric Loom | **1.20.0-alpha.36**, plugin id **`net.fabricmc.fabric-loom`** (non-remapping path for non-obfuscated 26.1+; *not* `fabric-loom-remap`) | `maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml` + Fabric Loom docs (Context7 `/websites/fabricmc_net_develop`, `/fabricmc/fabric-loom`) |
| Fabric API | **0.161.1+26.2** exists (latest for 26.2), **but this mod needs no Fabric API** (PROMPT prefers zero dependency). Only `net.fabricmc.api.ModInitializer` from Fabric Loader itself is used. | `maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml` |
| Mappings | **Unobfuscated official names.** MC 26.x ships unobfuscated; no mapping downloads in the version JSON; non-remapping Loom; no `mappings` line; use Mojang names (`net.minecraft.world.entity.LivingEntity`, etc.). | version JSON `downloads` has only `client`/`server`; Fabric docs |
| MixinExtras | **0.5.5**, bundled inside Fabric Loader (`META-INF/jars/mixinextras-fabric-0.5.5.jar`); `com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation` available, no extra dependency. | `fabric-loader-0.20.1.jar` inspection |
| Project template | Generate from the **official Fabric template for 26.2** (`fabricmc.net/develop/template` / `FabricMC/fabric-template-mod`), pin versions to 26.2, drop Fabric API. | Fabric docs |

## 2. How ambient particles reach clients (Phase 1.2)

Verified against 26.2 bytecode; names match the starting hypothesis.

### Effect data model — `net.minecraft.world.effect.MobEffectInstance`

- Fields: `effect`, `duration`, `amplifier`, **`ambient`**, `visible`, `showIcon`, `hiddenEffect`, `blendState`.
- `isAmbient()`, `isVisible()`, `showIcon()`, `getDuration()`, `getAmplifier()`, `getEffect()`.
- **`isVisible()` = the `visible` flag = `/effect give ... <hideParticles>` inverted; `hideParticles=true` → `visible=false` → excluded; `hideParticles=false` → `visible=true`.** `/effect` always applies `ambient=false`. (Vanilla already filters invisible effects out of particles.) *(Verified against `EffectCommands` bytecode + `MobEffectInstance.update`.)*
- `getParticleOptions()` → `effect.value().createParticleOptions(this)` → `net.minecraft.core.particles.ParticleOptions` (`MobEffect.particleFactory`).
- HUD icon (`showIcon`) and effect application are **separate packet paths** from particles.

### Particle sync — `net.minecraft.world.entity.LivingEntity`

Two synched entity-data fields (`SynchedEntityData`, serialized to clients via
`ClientboundSetEntityDataPacket`; late joiners receive current values):

- `DATA_EFFECT_PARTICLES : EntityDataAccessor<List<ParticleOptions>>` (`EntityDataSerializers.PARTICLES`)
- `DATA_EFFECT_AMBIENCE_ID : EntityDataAccessor<Boolean>`

Server-side producer, `private void updateSynchronizedMobEffectParticles()` (exact 26.2 name; called from
`updateInvisibilityStatus()`, which is called from `updateDirtyEffects()` when `effectsDirty`, which is
set on effect add/remove/update; `updateInvisibilityStatus` short-circuits to `removeEffectParticles()`
when `activeEffects` is empty):

```java
// reconstructed from bytecode
List<ParticleOptions> particles = this.activeEffects.values().stream()
        .filter(MobEffectInstance::isVisible)          // hideParticles=false excluded
        .map(MobEffectInstance::getParticleOptions)
        .toList();
this.entityData.set(DATA_EFFECT_PARTICLES, particles);
this.entityData.set(DATA_EFFECT_AMBIENCE_ID, areAllEffectsAmbient(this.activeEffects.values()));
```

`removeEffectParticles()` → `entityData.set(DATA_EFFECT_PARTICLES, List.of())`.
`areAllEffectsAmbient(collection)` → `true` iff **every `isVisible()` effect `isAmbient()`** (invisible
effects don't count; empty → `true`). In vanilla, ambient only lowers particle rate.

### Client consumption

In `LivingEntity.tickEffects()`, on the **client** branch, vanilla reads `DATA_EFFECT_PARTICLES` and
`DATA_EFFECT_AMBIENCE_ID`, picks a random `ParticleOptions` from the list, and spawns it via
`level.addParticle(...)` at `nextInt((isInvisible?15:4) * (ambient?5:1)) == 0`. **The client spawns
nothing if the list is empty.** No client change is needed: suppressing `DATA_EFFECT_PARTICLES`
server-side fully suppresses swirls on any vanilla client. The `DATA_EFFECT_AMBIENCE_ID` packet and
HUD/effect packets are independent and stay unchanged. "Client infers ambient" concern: the only
client use of ambience is spawn *rate*, which is irrelevant when the list is empty; vanilla clients
remain compatible (no new packets/registries, nothing for vanilla to reject).

### Effect sources in vanilla 26.2 (all funnel through the above)

- **Beacon** (`BeaconBlockEntity.applyEffects`): `new MobEffectInstance(effect, duration, amp, ambient=true, visible=true)`, applied to players in range.
- **Conduit** (`ConduitBlockEntity.applyEffects`): `new MobEffectInstance(CONDUIT_POWER, EFFECT_DURATION, 0, ambient=true, visible=true)`, applied to players in range.
- `/effect`, potions, lingering potions, area-effect clouds, mobs, **other mods**: effects added normally; those applied with `ambient=true` would produce swirls in vanilla → our filter suppresses them too. **Scope-of-ambient decision: filter on `MobEffectInstance.isAmbient()`, not on which source added it.**
- Reported ambient sources in prior art: conduits, hot-spring nausea, nautilus breath. We don't enumerate them; we filter the flag.

## 3. Alternative / additional particle paths in 26.2 (Phase 1.3)

- `Level.addParticle(...)` is a **no-op** (`return;`); server-side callers (e.g. `ConduitBlockEntity` calls
  `level.addParticle`, `LivingEntity` uses it on the client branch only) send nothing.
- `ServerLevel.sendParticles(...)` → `ClientboundLevelParticlesPacket`. Callers in 26.2 are unrelated to
  status-effect swirls (block breaking, poof, `/particle`, potion splashes (`PotionItem` splash-particles,
  which are **not** `ambient` effect swirls), sculk, projectiles, etc.). `LivingEntity`'s only
  `sendParticles` call is block-breaking `BlockParticleOption`. **No server-sent particle packets for
  beacons or conduits; no effect-particle packets outside synced `DATA_EFFECT_PARTICLES`.**
- **Area-effect clouds**: `AreaEffectCloud` has its own cloud particles (its own synced particle type;
  not status-effect swirls, not `ambient`) and *applies* effects to entities inside; applied effects
  route through `updateSynchronizedMobEffectParticles`. Cloud rendering itself is untouched; applied
  ambient effects (if any) are suppressed; vanilla clouds apply non-ambient effects → unaffected.
- Beacon **beam** rendering is client-side block-entity rendering; untouched.
- `removeEffectParticles`, `updateInvisibilityStatus`, `removeAllEffects`, milk, death/respawn, effect
  expiry all funnel back through `updateSynchronizedMobEffectParticles` / `removeEffectParticles`.
  Suppression leaves no stuck state (no data stored by this mod; list simply stays empty; ambience flag
  value with empty list renders nothing).

## 4. Candidate hook points (Phase 1.4)

### A. Mixin into the particle-list builder — **CHOSEN**
Mixin on `LivingEntity.updateSynchronizedMobEffectParticles`, filter `MobEffectInstance::isAmbient` out
of the particle list **before** `.map(getParticleOptions)`, leaving `DATA_EFFECT_AMBIENCE_ID`, the effect
map, `MobEffectInstance`, and all effect packets byte-for-byte untouched.

Two concrete forms, both narrow and mod-friendly; prefer **`@WrapOperation`** (MixinExtras, bundled):

```java
// minimal footprint: combine the vanilla predicate, don't reimplement
@WrapOperation(method = "updateSynchronizedMobEffectParticles",
               at = @At(value = "INVOKE",
                        target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;"))
```
appending `.and(effect -> !effect.isAmbient())`. (Fallback: `@Redirect`; alternative `@Inject(HEAD,
cancellable=true)` full reimplementation with `@Shadow`ed `activeEffects`/`entityData`/
`DATA_EFFECT_PARTICLES`/`DATA_EFFECT_AMBIENCE_ID`. `@WrapOperation` composes with other mods; it does
not cancel vanilla or reimplement logic.)

- **Pros:** simplest; no packet work; non-ambient effects byte-identical; mixed ambient+non-ambient
  keeps non-ambient particles; hidden-particle (`hideParticles`) behavior inherited from vanilla
  `isVisible` filter; works for players *and* mobs (`LivingEntity`); works for vanilla + other mods'
  ambient effects; late joiners and effect re-syncs handled by vanilla synched-data; zero Fabric API;
  no per-tick scanning (only recomputed when effects change, exactly like vanilla); no new
  packets/registries.
- **Cons:** global (everyone); not per-viewer.

### B. Filter the entity-data packet per recipient — rejected
Would require wrapping `SynchedEntityData` packet construction per player (`ClientboundSetEntityDataPacket`
construction / `ServerEntity` sync / late-join full sync + the bundled-packet `ClientboundBundlePacket`
edge case noted in PROMPT), per-player state, much more code and packet-construction cost. Only worth it
for per-viewer opt-out, which is not required. Global scope chosen.

### C. Wrap the ambient flag / `areAllEffectsAmbient` only — rejected
Insufficient: `DATA_EFFECT_PARTICLES` would still sync; the client spawns from the list regardless of
ambience (ambience only changes rate). Verified against `tickEffects` bytecode. Option C is a no-op for
particle suppression.

### D. Filter conduit/beacon particle calls (`Level.addParticle`, `ServerLevel.sendParticles`) — rejected
Conduit's `addParticle` is a no-op on server; beacon sends no particle packets; effect swirls come
solely from synced entity data. Would miss effects from `/effect`, potions, mobs, and other mods.

### E. Client-side suppression — rejected
Violates server-only / vanilla-client requirement.

## 5. Prior art (Phase 1.5)

- **"No Beacon Particles"** (boyonk913, Fabric 1.21.x, Modrinth `YRhAaADn` / CurseForge `1087003`,
  **All Rights Reserved**, no dependencies): "Removes ambient particles created by Beacons & Conduits.
  Server-side OR Client-side... Supports Mods that generate particles through ambient effects." Confirms
  approach A targets the generic ambient mechanism; we reimplement from scratch; license reviewed —
  nothing reused. Pitfall noted: keep effect HUD/icons intact (we don't touch effect packets).
- **"Hidden Beacon HUD And Particles"** (Khazoda, GPLv3, 26.2 Fabric): also strips ambient effect
  particles; separately hides HUD (we do **not** hide HUD). Lists other ambient sources (hot-spring
  nausea, nautilus breath, conduit); reinforces `isAmbient()` filtering. Code not consulted/reused.
- **"Beacon Obscura"** (MIT, server-side-only Fabric/NeoForge 26.2): server-side-only patterns,
  vanilla-client compatibility; beam hiding, not effect particles. Not reused.
- **"Remove Potion Particles"** resource pack: client resource pack removing particle textures; not
  applicable (we are a server mod and don't alter resources). 
- License review: we ship our own code under a permissive license; no copied snippets from ARR/GPL mods.

## 6. Scope decision (Phase 1.6)

- **Global suppression** for every viewer (expected default; simplest; shared synched data can't cheaply
  differ per recipient). Per-viewer would require option B. 
- **Ambient scope:** suppress particles from **any** `LivingEntity` effect with `isAmbient()==true`,
  regardless of source (beacon, conduit, vanilla sources, other mods/plugins). Not limited to
  beacon/conduit. **Non-ambient effects are untouched**, including `hideParticles=false/true` behavior.
- **What is NOT suppressed:** effect application, duration, amplifier, `ambient`, `showIcon`,
  HUD icons, effect sounds, `DATA_EFFECT_AMBIENCE_ID`, `ClientboundUpdateMobEffectPacket`, all other
  particles (potion splashes, clouds, block breaking, `/particle`, other mods' `sendParticles`),
  `AreaEffectCloud` own particles, beacon beam. `visible`/`show_particles` untouched **except**
  `BeaconBlockEntityMixin` forces `visible=false` on **beacon-applied** effects (added on request;
  see §8). 
- **No persistence; no new packets/registries/blocks/items; no Fabric API; no client
  entrypoint; `"environment":"server"`; no `client` mixin array.** No gameplay change **except**
  `visible` flag on beacon-applied effects.

## 7. Chosen hook summary

**Approach A**, concrete injection **`@WrapOperation` on `java.util.stream.Stream.filter(...)` inside
`LivingEntity.updateSynchronizedMobEffectParticles`**, combining vanilla predicate with
`!MobEffectInstance::isAmbient`. One narrow mixin; everything else vanilla. (Fallbacks recorded above.)

---

## 8. Addendum (on request): `BeaconBlockEntityMixin` — stop beacon re-setting `show_particles`

**Conflict with §1-7 "rendered-particles-only / nothing else".** The earlier sections document
approach A, which stops *rendered* ambient particles while leaving `MobEffectInstance` untouched. The
following was added **on explicit user request** ("don't let beacon reapplies show particles / ambient
that showing particles" / "make beacon set show particles false instead true"), and supersedes any
claim above that `visible` is unchanged.

**Problem (verified in live 26.2 + Carpet + beacon + RCON scenario A/B, `minecraft:speed`, L1 iron
pyramid, `primary_effect=minecraft:speed`, player in range):**
- Vanilla `BeaconBlockEntity.applyEffects` every ~4 s does
  `new MobEffectInstance(effect, duration, amp, ambient=true, visible=true)`. 
- Vanilla `MobEffectInstance."<init>"(Holder,IIZZ)V` 5-arg sets `showIcon = visible`. 
- Vanilla `MobEffectInstance.update(other)` `if (other.visible != this.visible) this.visible = other.visible`. 
- Since `other.visible=true`, any re-applying beacon **resets `show_particles` (`visible`) back to
  `1b`**, overwriting e.g. `/effect give ... hideParticles=true`, **on the same effect type**. 
- Without this addendum, `show_particles` reads `1`; with it, `show_particles` reads `0`. 

**Why not just `@ModifyArgs` `args[4]=false`.** The construction uses vanilla's **5-arg** constructor;
`@ModifyArgs` can only rewrite passed args, but `showIcon` is derived inside `this(..., visible, visible)`.
Setting `visible=false` would knock out `showIcon`. Use `@Redirect`. (Confirmed by failing test.) 

**Hook:** `nobeaconparticles.mixin.BeaconBlockEntityMixin`, `@Redirect(method="applyEffects",
at=@At(value="NEW", target="Lnet/minecraft/world/effect/MobEffectInstance;"), require=1)`; rebuild as
```java
new MobEffectInstance(effect, duration, amplifier, ambient, /*visible*/ false, /*showIcon*/ true);
```
`@At(value="NEW")`, not `INVOKE <init>` (Sponge rejects illegal constructor `@Redirect`). Construction
site in `applyEffects` has no other `MobEffectInstance`. `@Redirect` composes; `require=1`. 

**Preserved:** `ambient` passthrough (vanilla `true`, not forced `false`); `showIcon=true`; `duration`,
`amplifier`, `effect`, `getParticleOptions`, `DATA_EFFECT_AMBIENCE_ID`, HUD icon + ambient blue border,
packets, effect application. **Only `visible`/`show_particles` for *beacon-applied* effects is forced
`false`.** 

**Scope note / mixed-effect caveat.** Vanilla tracks one `MobEffectInstance` per effect type.
`visible`, `ambient`, `duration`, `amplifier`, `showIcon`, `hiddenEffect`, `blendState` are *merged*
into any existing instance. Forcing beacon `visible=false` means **a re-applying beacon will reset
`visible` to `false`**, which can affect a *non-ambient* application of the *same* effect type sharing
the instance. Rendered particles for `ambient=true` are removed anyway; for `ambient=false` + `visible`
interactions, vanilla `MobEffectInstance.update()` merge order decides. Non-beacon sources untouched. 

**No conflict resolution of `ambient`.** We do not force `ambient=false`. 
