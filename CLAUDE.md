# Extinction

A Fabric mod for Minecraft 26.3: dinosaurs, four ore tiers, five boss fights, a duel, and several cinematic weapons and buttons. Mod id `extinction`, package `dev.extinction`.

[README.md](README.md) is the player guide and the source of truth for how everything should behave: recipes, boss mechanics, damage, cooldowns, timings. Read the matching section before changing a feature, and update it in the same change.

[WIKI/](WIKI/README.md) is the detailed player wiki. **It has to be updated whenever anything a player can notice changes**, see [Wiki](#wiki).

## Versions

Java 25, Fabric Loader 0.20.1, Fabric API 0.170.0+26.3, Loom 1.20-SNAPSHOT. All set in `gradle.properties`, which also points Gradle at Homebrew's `openjdk@25`. If `./gradlew` cannot find Java:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home
```

Minecraft 26.3 is unobfuscated, so names in the code are Mojang's own. Many APIs differ from older versions: check signatures with `javap` on the jars in `~/.gradle/caches/fabric-loom/minecraftMaven` instead of guessing.

## Layout

| Path | What is there |
|---|---|
| `src/main/java` | Server and shared code: items, entities, bosses, damage, networking |
| `src/client/java` | Rendering, cameras, HUD, client mixins. Never reference it from `main` |
| `src/gametest/java/dev/extinction/test` | `ServerTests`, `ClientScenes`, `Multiplayer` |
| `src/main/resources` | Mostly generated, see below |
| `tools/` | The generators |
| `docs/` | README pictures |
| `WIKI/` | Player wiki, for GitHub and Obsidian. Pictures in `WIKI/Assets` |

Main packages: `entity` and `entity/boss` (dinosaurs, bosses), `gear`, `strike` (Chicxulub), `bloodmoon` (katana, combo, duel), `gleep` (all the buttons).

## Generated files

Models, textures, sounds, recipes, loot, tags and language files are written by Python scripts. **Edit the script, never its output**, or the next run overwrites the change.

| Script | Makes |
|---|---|
| `tools/dinos.py` (kit in `rig.py`) | Creature and character models with their textures |
| `tools/gen_assets.py` | Items, blocks, other textures, language, recipes, loot, tags, advancements, structures |
| `tools/gen_sounds.py` | Sounds, synthesised from scratch. Takes sound names to make only those |

```bash
python3 tools/dinos.py && python3 -W ignore tools/gen_assets.py
```

They need Pillow and NumPy, and `oggenc` for sounds. A new model also has to be listed in `client/model/RigLoader`, and a new sound in `ModSounds` and in `SUB` in `gen_assets.py`.

`src/main/resources/extinction.accesswidener` and `fabric.mod.json` are written by hand.

## Build and test

```bash
./gradlew build
```

This also runs every headless server test. The mod ends up in `build/libs/extinction-<version>.jar`. To run only the server tests:

```bash
./gradlew runGameTest
```

Anything visible has to be looked at in the real client. A scene plays a script and saves screenshots to `build/run/client-<scene>/screenshots`:

```bash
./gradlew runClientGameTest -Pscene=strike
```

- Scenes are listed at the top of `ClientScenes`. Always name one: without `-Pscene` nearly all of them run.
- Two-player tests are pairs that must run at the same time: `host`+`guest`, `ghost`+`gguest`, `khost`+`kguest`, `chost`+`cguest`.
- Most scenes take about a minute. Run independent ones in parallel, after compiling once with `./gradlew gametestClasses`.
- Look at the screenshots. A scene that passes can still look wrong.
- Sounds cannot be checked this way. Say so instead of claiming they are fine.

## How the cinematics work

- The server decides target, timing and damage, and sends one payload. Clients only draw. Players who join halfway get the current age.
- Tick marks live in one `*Timeline` class per show, shared by server and client. Change them there only.
- All buttons share `GleepManager`, `GleepPayload` and `RedButtonItem`; the `Show` enum tells them apart. Each has its own client classes (`ClientGleep`, `ClientClash`, `ClientRace` and their visuals).
- A new show has to be hooked into `CinematicCamera`, `StrikeHud`, `StrikePose`, `StrikeVisuals`, `ClientStrikes` and `ExtinctionClient`.
- Sneak always skips the camera work, never the effect. Flashes and shaking must respect *Hide Lightning Flashes* and *Distortion Effects*.
- `RenderTypes.lightning()` writes depth, so glows drawn with it hide whatever is drawn behind them later. Use `ClashVisuals.shine` for layered light.
- Submitted models are drawn at the end of the frame. The same `ModelPart` in two poses in one frame shows the last pose twice; bake a second one.

## Rules that are easy to break

- Both server and clients need the mod. Test multiplayer when touching payloads.
- Shows that dig craters respect `extinction:chicxulub_breaks_blocks`, spawn protection, PvP settings and bedrock.
- In a duel only the challenger can hurt Kagero, and he comes once a night for the whole server (`LastDuel`).
- Do not remove registered data components, even unused ones like `DUELED`: items in existing worlds carry them.

## Wiki

`WIKI/` has a page for every creature, boss, weapon, item, block, structure and button, plus guides. Update it **in the same change** as anything player-facing: stats, recipes, drops, spawning, attacks, cooldowns, controls, commands, names, textures, models, and anything added or removed.

- The pages are written by hand. Their numbers come from the code and data, so look them up there (`Species`, `Tier`, `ModEntities`, the boss classes, `src/main/resources/data`) rather than copying from memory.
- One number often appears on several pages: a boss on its own page, in `Bosses/README.md` and in `Guides/`. Search the whole folder for the old value.
- Something new gets its own page, a row in the `README.md` of its folder, and links from related pages. Follow the layout of its neighbours: picture, a sentence or two, a stat table, then the details.
- Write for players: plain words, no class names, readable from start to finish.
- Use relative Markdown links and images only, no `[[wiki links]]` and no HTML, so that both GitHub and Obsidian show them. File names use hyphens, never spaces.
- Creature pages list colours and pattern from the painter in `tools/dinos.py`.
- The version at the bottom of `WIKI/README.md` follows `gradle.properties`.

Everything in `WIKI/Assets` except the screenshots in `Scenes` is drawn by a script. Run it after changing a model, texture, recipe or structure. New creatures have to be added to `WILD`, `BOSSES` or `EXTRA` in it, and new vanilla ingredients to `VANILLA`:

```bash
python3 -W ignore tools/gen_wiki.py
```

It ends with a check for broken links, missing pictures and pages nobody links to. To run only that:

```bash
python3 tools/gen_wiki.py --check
```

## Releasing

1. Raise `version` in `gradle.properties` and the jar name in the README's install steps. Every build that is handed out gets a new version, so file names never repeat.
2. Update the wiki, and run `python3 tools/gen_wiki.py --check`.
3. Run `./gradlew build` and the scenes for whatever changed.
4. Zip the jar next to it in `build/libs` and send that zip. Do not copy it to Downloads.

Do not commit or push unless asked.

## Unfinished

`maren`, `juno`, `orrin` and `uninvited` in `tools/dinos.py` are finished models for a three-realm button that does not exist yet. Nothing uses them.
