# No Beacon Particles

**Server-side-only Fabric mod for Minecraft 26.2.** Removes ambient status-effect
swirl particles — from **beacons**, **conduits**, hot-spring nausea, nautilus
breath, and any effect applied with `ambient = true`, **including other mods'**
ambient effects — without changing anything else. **Vanilla, unmodded clients
connect and work normally; no client mod is required.**

---

## Summary

`nobeaconparticles` `1.0.0+26.2`. Fabric Loader `>=0.20.1`, Minecraft `~26.2`,
Java `>=25`. **No Fabric API.** No new packets, registries, blocks, or items; no
persistence; no gameplay change; **MIT**.

## What it does

- Stops particle output of `MobEffectInstance.isAmbient() == true` effects on all
  `LivingEntity`s (players + mobs) by narrowing vanilla's own filter in
  `LivingEntity.updateSynchronizedMobEffectParticles()`. Single narrow Mixin
  `@WrapOperation`, `require = 1`, composes with other mods.

## What it does **not** do

- **No effect changes:** duration, amplifier, `ambient`, `visible`,
  `showIcon`, `hideParticles`/`showParticles`, effect application, sounds, HUD
  icons (including the ambient blue border) are untouched; effect packets
  unchanged; **`/data get entity @s active_effects` identical with/without the
  mod.**
- **Non-ambient effects are completely unchanged** (drunk splash potions,
  `/effect` non-ambient, `hideParticles=false/true`).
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
