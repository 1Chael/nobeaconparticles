# No Beacon Particles

**Server-side-only Fabric mod for Minecraft 26.2.** Removes ambient status-effect
swirl particles — the ones from **beacons**, **conduits**, hot-spring nausea,
nautilus breath, and any effect applied with `ambient = true` (including other
mods') — without changing anything else. **Vanilla, unmodded clients connect and
work normally; no client mod is required.**

Mod id `nobeaconparticles`, version `1.0.0+26.2`. Fabric Loader `>=0.20.1`,
Minecraft `~26.2`, Java `>=25`. **No Fabric API.** Singleplayer/LAN are
unaffected for vanilla; on LAN, clients don't need the mod (server applies it).

## What it does

- Suppresses particle output of `MobEffectInstance.isAmbient() == true` effects on
  every `LivingEntity` (players + mobs), by narrowing vanilla's own filter in
  `LivingEntity.updateSynchronizedMobEffectParticles()`.
- **Stops vanilla beacons from re-setting `show_particles`.** `BeaconBlockEntity`
  re-applies `MobEffectInstance(..., ambient=true, visible=true)` every ~4 s;
  because vanilla `MobEffectInstance.update()` copies `other.visible`, it would
  reset `show_particles` back to `1` (e.g. after `/effect ... hideParticles`) on
  the same effect. A narrow `@Redirect` on the construction inside
  `BeaconBlockEntity.applyEffects` rebuilds it as `(ambient=true, visible=false,
  showIcon=true)`. (Rendered particles are removed anyway; this just stops the
  flag.) 
- Implemented as two narrow Mixins (`require = 1`, compose with other mods); no
  client injection. See `RESEARCH.md`. 

## What it does **not** do

- **No gameplay change.** Rendered ambient particles are removed; **only one
  effect-data nuance is added (beacon-applied `visible` / `show_particles`
  forced `false`, `ambient` + `showIcon` + all else preserved).** Originally
  (rendered-only) nothing else; this `show_particles` addition was explicitly
  requested. 
- **No effect changes to duration, amplifier, `ambient`, `showIcon`, effect
  application, sounds, HUD icons (incl. ambient blue border), or effect packets.**
- **No other effect data changes:** **non-beacon-applied** effects are
  **completely unchanged**, incl. **non-ambient** drunk splash potions, `/effect`
  (`hideParticles=false/true`), conduit-applied conditions on non-shared
  effects, mobs. *(Caveat, vanilla `MobEffectInstance.update()` merging on the
  *same* effect type can interact between sources; beacon re-applies `visible`;
  our change only changes what beacon re-applies.)*
- No `/particle`, potion-splash, area-cloud, beacon-beam, block, or other
  particle suppression; no per-player filtering; no client injection; no new
  packets, registries, blocks, or items; no persistence.
- **No config toggle in 1.0.0.**

## Scope

**Global** for every viewer. Scope of "ambient" = `MobEffectInstance.isAmbient()`,
**not** limited to beacon/conduit; **other mods' `ambient=true` effects are also
suppressed.** Known limitation: global, not per-player. Pinned to 26.2; other
versions untested. Internals are version-fragile but `require=1` fails loudly.

## Install

1. Install **Fabric Loader 0.20.1+** for **Minecraft 26.2** on a dedicated server.
2. Drop `nobeaconparticles-1.0.0+26.2.jar` into the server **`mods/`** folder.
3. Start the server. Players need **nothing**.

## Verify (optional, vanilla client; server port 25589)

Manual checklist mirrors `TEST_REPORT.md`. Automated: `./gradlew test`,
`./gradlew runGameTest`, `./gradlew build`. Real-server smoke details in
`TEST_REPORT.md`. `/data get entity @s active_effects` is identical with/without
the mod; `/tick query` shows no added overhead.

## Build

```
./gradlew build      # -> build/libs/nobeaconparticles-1.0.0+26.2.jar
```

Requires JDK 25. Server-only `fabric.mod.json`; mixin config has no `client`
array; no Fabric API.

## Docs

`RESEARCH.md` (evidence + hook choice), `TEST_REPORT.md` (test matrix + honest
limitations), `CHANGELOG.md`. Spec/plan under `docs/superpowers/`.

## License

**MIT** — see `LICENSE`. Own code; no copied snippets from third-party mods
(reviewed prior art; e.g. "No Beacon Particles" by boyonk913 is All-Rights-Reserved).

## Modrinth

**Modrinth-ready.** Server-side Fabric, Minecraft 26.2, MIT, no Fabric API, no
client, no new packets/registries, no persistence. Artifact
`nobeaconparticles-1.0.0+26.2.jar`; version `1.0.0+26.2`. Page text:
`MODRINTH.md`; changelog `CHANGELOG.md`. 

Optional publishing via Minotaur (`com.modrinth.minotaur` 2.10.0):
`./gradlew modrinth` with env `MODRINTH_TOKEN` (secret) and `-Pmodrinth_project_id=<id>`
(or `vars.modrinth_project_id`); token never committed; `MODRINTH_TOKEN` unset →
task fails, `build` unaffected. CI: `.github/workflows/build.yml` +
`.github/workflows/modrinth.yml`. **Not yet published**; no project ID/token set. 

**Scope note for listing:** global; suppress *all* `ambient=true` effects incl.
**other mods'**; only particle presentation; effects/HUD/duration/amplifier
unchanged; vanilla clients.
