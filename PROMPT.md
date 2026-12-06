# Agent Plan: Server-Side "No Beacon Particles" (Fabric, Minecraft 26.2)

## 1. Mission

Build a **server-side-only** Fabric mod for Minecraft 26.2 that stops ambient status-effect swirl particles (beacon, conduit, and any other effect applied with `ambient = true`) from being shown to players, while leaving the following untouched:

- Effect durations, amplifiers, buffs and HUD icons.
- Normal (non-ambient) potion particles.
- Vanilla/unmodded clients must connect and work with no client mod.

The agent decides exact hooks. The notes below are starting hypotheses to verify, not requirements.

## 2. Ground rules and constraints

- Server-only. Fabric entrypoint for server/common code only. No client classes (`net.minecraft.client.*`, `ClientModInitializer`) anywhere in the source.
- `fabric.mod.json`: set `"environment": "server"` (or `"*"` if it is verifiably harmless). Do not add a client entrypoint.
- No new packets, registries, blocks or items. Nothing that would make a vanilla client reject the server.
- Prefer zero Fabric API dependency. Add it only if a needed hook cannot be done otherwise.
- Minimal runtime cost. Avoid per-tick scanning of all entities. Hook only where particle data is built or sent.
- Do not change gameplay. Verify effect data is byte-for-byte unchanged apart from the particle presentation.

## 3. Phase 1: Research (write findings to `RESEARCH.md`)

1. **Confirm the 26.2 toolchain.** Check the current Fabric Loader, Fabric Loom and Fabric API versions for 26.2, the Java version required, and the mappings situation (recent Minecraft versions ship unobfuscated, so Mojang names may be used directly). Use the official Fabric docs, the Fabric develop site and the template generator rather than memory.
2. **Find how ambient particles reach clients.** Starting hypothesis (verify against 26.2 decompiled sources, since names may have changed):
   - `MobEffectInstance` carries an `ambient` flag. Beacon and conduit apply effects with it set.
   - `LivingEntity` has a server-side routine (something like `updateSynchronizedMobEffectParticles`) that builds a list of effect particles and an "ambience" boolean. It stores both in synched entity data.
   - The client reads that synched data and spawns the swirl, with a reduced spawn rate for ambient.
   - Note whether the particle list is built from visible effects only, and how ambient and non-ambient effects mix.
3. **Check for alternative or additional particle paths** in 26.2: any server-sent particle packets for beacons, conduits or effects, area-effect clouds, or newly added effect sources.
4. **Identify the candidate hook points** and compare them:
   - **A. Mixin into the particle-list builder.** Skip particles from ambient effects. Pros: simple, no packet work, non-ambient particles still work in mixed cases. Cons: affects every viewer, not per-player.
   - **B. Filter the entity-data packet per recipient.** Pros: could allow per-player opt-out. Cons: more complex, packet-construction cost, and a bundled-packet edge case.
   - **C. Wrap the ambient flag and return value only.** Probably insufficient, since the client may still read the particle list. Verify rather than assume.
5. **Study prior art.** Look at the existing "No Beacon Particles" idea or mod and similar server-side particle suppression mods for approach and pitfalls. Do not copy code, and check licenses before reusing anything.
6. **Decide scope** and record it in `RESEARCH.md`:
   - **Global:** suppress for everyone (the expected default, simplest).
   - **Per-viewer:** only if cleanly achievable with option B.
   - **Scope of "ambient":** whether other plugins or mods' ambient effects are also suppressed (probably yes, and that is the point).

## 4. Phase 2: Project setup

- Generate the project from the official Fabric template for 26.2.
- Name the mod id `nobeaconparticles` (or similar) and set a license and description in `fabric.mod.json`.
- Set up a Gradle `runServer` dev task and a way to run a headless dedicated server.
- Keep the repo clean: `.gitignore`, a short `README.md`, a `LICENSE`.

## 5. Phase 3: Implementation

1. Implement the chosen hook (most likely a Mixin on the `LivingEntity` particle builder).
2. Behaviour to implement:
   - Particles from effects with `ambient == true` are excluded from the synced particle list.
   - If only ambient effects remain, the synced list is empty and the ambience flag is consistent.
   - Non-ambient effects behave exactly as vanilla, including `hideParticles` (the "show particles" setting on `/effect give`).
3. Keep Mixin targets narrow and use `@Inject`, `@WrapOperation`, or `@Redirect` only if unavoidable. Prefer approaches that stay compatible with other mods.
4. Optional, only if cheap and safe: a tiny server config (JSON) with an enable toggle. If added, it must not require a client. Skip it if it complicates things. A `/reload`-free design is fine.
5. Make sure the mixin config declares only server-safe mixins in the `mixins` array, with no `client` array.

## 6. Phase 4: Testing (write results to `TEST_REPORT.md`)

Use a real dedicated server plus a **vanilla** 26.2 client (unmodded) as the main acceptance test.

| # | Scenario | Expected |
|---|----------|----------|
| 1 | Player stands on an active beacon (any beacon effect) | No swirl particles visible on the player, from first person or from another client. HUD icon and effect still present. |
| 2 | Conduit power in water | No swirl. Effect still works (underwater breathing, mining speed). |
| 3 | Drink a splash/normal potion | Normal potion particles still appear. |
| 4 | Mixed: beacon effect plus a drunk potion | Only the non-ambient potion particles show, and none for the ambient one. |
| 5 | `/effect give ... false` (hidden particles) | Still hidden, as vanilla. |
| 6 | Mobs with effects (e.g. a mob in beacon range) | Consistent with the chosen scope. |
| 7 | A second player joins while an ambient effect is active | No swirl appears for the late joiner. |
| 8 | Effect expires, removed by milk, or the player dies and respawns | No stuck or invalid particle state, no errors. |
| 9 | Server with the mod removed | Vanilla behaviour returns, with no save-data problems (the mod stores no data). |
| 10 | Dedicated server startup and shutdown | No `NoClassDefFoundError` or client-class loading. Clean log. |
| 11 | Soak and performance | Run with many players or entities in beacon range and compare tick time (spark or the vanilla `/tick` command) with and without the mod. No measurable overhead. |

Also check explicitly that effect durations and amplifiers are unchanged (compare `/data get entity @s active_effects` with and without the mod).

## 7. Phase 5: Packaging and docs

- Build the release jar (`./gradlew build`) and verify it loads on a clean dedicated server with only Fabric Loader.
- Write `README.md`: what it does and does not do, supported version (26.2), server-only note, the install step (drop the jar into the server `mods/` folder), known limitations (for example, global scope), and a license.
- Include a changelog and version numbering (`1.0.0+26.2`).
- Optionally prepare Modrinth page text (server-side, Fabric, 26.2).

## 8. Risks and open questions

- **Name or structure changes in 26.2.** The particle code may have been refactored. Confirm against the actual decompiled 26.2 sources.
- **Per-player vs global.** Shared synched entity data makes true per-viewer filtering harder. Decide early and document it.
- **Client behaviour.** A client may infer ambient behaviour from the effect packet's ambient flag. Make sure suppression does not depend on a client changing, and keep that packet unchanged so the HUD icon stays correct.
- **Other mods.** Check there is no conflict with common server mods that touch effect particles.
- **Version drift.** Pin to 26.2 in `fabric.mod.json` (`"minecraft": "~26.2"` or as appropriate) and note that other versions are untested.

## 9. Deliverables checklist

- [ ] `RESEARCH.md` with the chosen hook and rationale
- [ ] Working Fabric project (server-only) with source and Gradle build
- [ ] Release jar tested on a dedicated server with a vanilla client
- [ ] `TEST_REPORT.md` covering the test matrix above
- [ ] `README.md`, `LICENSE`, changelog

## 10. Suggested agent workflow

1. Run Phase 1 research first. Subagents can split the work: one on the toolchain and versions, one on decompiled-source particle flow, one on prior art.
2. Present the chosen hook and scope for approval before building if anything is ambiguous (especially global vs per-player).
3. Implement, then test against the matrix, and iterate.
4. Finish with a short summary: what was built, what was verified, and known limitations.
