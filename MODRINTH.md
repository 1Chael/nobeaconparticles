# No Beacon Particles

**Server-side-only Fabric mod for Minecraft 26.2.** Removes ambient status-effect
swirl particles — from **beacons**, **conduits**, hot-spring nausea, nautilus
breath, and any effect applied with `ambient = true`, **including other mods'**
ambient effects. Nothing else changes except beacon-applied `show_particles`
is forced `false`; `ambient`, `showIcon`, HUD, duration, amplifier, effect
application, sounds, packets are untouched. **Vanilla, unmodded clients connect
and work normally; no client mod is required.**

---

## Summary

`nobeaconparticles` `1.0.0+26.2`. Fabric Loader `>=0.20.1`, Minecraft `~26.2`,
Java `>=25`. **No Fabric API.** No new packets, registries, blocks, or items; no
persistence; no gameplay change; **MIT**.

## What it does

- Stops particle output of `MobEffectInstance.isAmbient() == true` effects on all
  `LivingEntity`s (players + mobs) by narrowing vanilla's own filter in
  `LivingEntity.updateSynchronizedMobEffectParticles()`. 
- **Stops beacons from re-setting `show_particles`.** Vanilla beacons re-apply
  `visible=true` every ~4 s; our `@Redirect` on `BeaconBlockEntity.applyEffects`
  builds `MobEffectInstance(..., ambient=true, visible=false, showIcon=true)`.
  Narrow Mixins, `require = 1`, compose with other mods.

## What it does **not** do

- **No gameplay change.** Rendered ambient particles are removed; one
  effect-data nuance added: **beacon-applied `show_particles` (`visible`)
  forced `false`, `ambient` + `showIcon` + all else preserved.** 
- **No change:** duration, amplifier, `ambient`, `showIcon`, effect application,
  sounds, HUD icons (incl. ambient blue border); effect packets unchanged. 
- **Non-beacon-applied effects are unchanged** incl. non-ambient drunk splash
  potions, `/effect` `hideParticles=false/true`, mobs; **non-ambient effects
  remain.** `/data get entity @s active_effects` for `/effect`-applied
  (non-beacon) effects is identical with/without; **beacon-applied
  `show_particles` reads `0b`.**
- No `/particle`, potion-splash, area-cloud, beacon-beam, block, or other
  particle suppression. **No per-player filtering.** No client injection. No
  Fabric API. No config in 1.0.0. Stores no data.

## Scope & limitations

- **Global** for every viewer; **scope = `MobEffectInstance.isAmbient()`, not
  limited to beacon/conduit**; **other mods' `ambient=true` effects are also
  suppressed** (only their particles; effects unaffected).
- **Pinned `minecraft ~26.2`; other versions untested.** `require=1` makes a
  version mismatch fail loudly; no silent no-op. `@WrapOperation` target verified
  on 26.2. 
- **Server-side mod:** install on the server only. Works with unmodded vanilla
  clients; players need nothing. Singleplayer/LAN unaffected.

## Installation

1. **Fabric Loader 0.20.1+** for **Minecraft 26.2** on a dedicated server.
2. Drop `nobeaconparticles-1.0.0+26.2.jar` into the server **`mods/`** folder.
3. Start the server. Players need **nothing**.

## Environment

**Server-only** (`environment: server`). Loader `fabric`. Game `26.2`. No client
side, no client entrypoint, no `client` mixins, no Fabric API.

## License

**MIT**. Own code; no copied snippets from third-party mods.

## Links

- Source/README: repository `nobeaconparticles`.
- Changelog: `CHANGELOG.md`. Research/evidence: `RESEARCH.md`. Tests: `TEST_REPORT.md`.
