# Extinction

Dinosaurs, dodos, four ancient ore tiers, five boss fights, a duel, and an asteroid you can aim. For **Minecraft 26.3** on **Fabric**.

![The strike](docs/strike.png)

**[Read the wiki](WIKI/README.md)** for every creature, item, block and boss, with pictures and recipes.

## Install

1. Make a Minecraft 26.3 instance with Fabric Loader 0.20.1 or newer.
2. Put `extinction-1.3.0.jar` and [Fabric API](https://modrinth.com/mod/fabric-api) for 26.3 in its `mods` folder.
3. For multiplayer, the server and every player need both files.

In creative, everything is in the **Extinction** tab (second page, use the arrows above the tabs), in the matching normal tabs, and in search.

## The road to extinction

| Step | Get this | From |
|---|---|---|
| 1 | **Living Amber** gear | Amber ore, Y -24 to 72, iron pickaxe. Craft it like any other gear. Better than iron, weaker than diamond, but mines what diamond mines |
| 2 | **Brood Totem** → fight **Vexra, the Broodmother** | 4 raptor claws, 4 amber, 1 raw dino meat |
| 3 | **Cretacite** gear | Deepslate ore below Y 8, diamond or amber pickaxe. Smithing table: amber piece + Broodmother's Claw + ingot |
| 4 | **Titan Totem** → fight **Gorrath, the Stonehide** | 4 dino bones, 4 cretacite ingots, 1 Broodmother's Claw |
| 5 | **Pyrolite** gear | Nether ore, cretacite pickaxe. Smithing: cretacite piece + Titan Plate + ingot |
| 6 | **Storm Totem** → fight **Zephyrax, the Sky Tyrant** | 4 copper ingots, 4 pyrolite ingots, 1 Titan Plate |
| 7 | **Iridium** gear | End stone ore, pyrolite pickaxe. Smithing: pyrolite piece + Storm Core + ingot |
| 8 | **Extinction Totem** → fight the **Omega Rex** | 4 dino bones, 4 iridium ingots, 1 Storm Core |
| 9 | Fight his rider, **Brakkus, the Red Giant** | He jumps off when the Omega Rex dies |
| 10 | **Chicxulub, the Last Dawn** | Brakkus drops it |
| ? | **Bloodmoon** | A broken blade from an End City, four bosses, and one duel. See [Bloodmoon](#bloodmoon) |

Use a totem on a **Primeval Altar**. Altars stand in ruined arenas across the Overworld, about half as common as villages and usually around 1000 blocks away (`/locate structure extinction:arena_verdant`, `arena_scorched` or `arena_frozen`), or craft one:

```
B A B     B = dino bone
S A S     A = block of amber
S S S     S = stone bricks
```

Boss drops double as smithing templates. Copy one with a dino bone above it and 7 ingots (or amber) of the previous tier around it.

### Gear powers

| Tier | Sword (right-click) | Full armor set |
|---|---|---|
| Amber | Entombs a target in amber for 2.5 seconds | Slowly regenerates you below half health |
| Cretacite | Raptor pounce | Speed and leap |
| Pyrolite | Wave of eruptions | Fireproof, burns attackers |
| Iridium | Calls a falling star | All of the above (faster regeneration), plus strength, resistance and no fall damage |

All gear takes the same enchantments as vanilla gear, at the table, on an anvil or with commands, and keeps them when you upgrade it on a smithing table. A full Iridium set takes away 80% of all knockback, twice as much as netherite, including being thrown by bosses. Only their ground shockwaves lift everyone alike. Iridium is the best material in the game to enchant, ahead of gold. Damage enchantments and Fire Aspect also count for the swords' right-click powers, the attack damage in the tooltip includes them, and an Iridium pickaxe with Efficiency V breaks stone instantly.

## Boss tips

**Two hits and you are dead.** Every real hit takes 70 to 95% of your health, on any difficulty, in the full armor set you are meant to bring:

| Boss | Bring at least |
|---|---|
| Vexra | Full Amber |
| Gorrath | Full Cretacite |
| Zephyrax | Full Pyrolite |
| Omega Rex and Brakkus | Full Iridium with **Protection IV on all four pieces**. With anything less, one hit kills |

Ground waves, fire breath and wind take about a quarter of your health instead. Blocking a hit knocks your shield down for five seconds, as with the warden.

Every boss has three phases, warns you before each attack, and has its health multiplied by the number of players within 200 blocks of the altar (two players, double health). Latecomers add to it; dying or leaving does not lower it. Creative and spectator players do not count. Particle rings mark where a hit will land. Ground shockwaves can be jumped.

- **Vexra** crouches before she pounces. Kill her raptors early; she keeps calling more.
- **Gorrath** ignores most damage. Bait the charge into a wall and he stuns himself. That is your window.
- **Zephyrax** stays airborne until a dive. Dodge it and he is grounded for a few seconds.
- **Omega Rex**: when the big ring forms around him in the last phase, run *toward* him. Everything outside the inner ring burns. His rider throws rocks at anyone who keeps their distance, and he roars solid blasts that pass through walls: sidestep late. **Below half health his hide glows and every shot bounces back at whoever fired it.** Only hits from close up count.
- **Brakkus** barely rests between attacks and steers when he charges. In his last phase he throws a tantrum, pounding the ground until he is worn out. For three seconds he takes 50% more damage.

### The Last Dawn

At 60% health, and again at 25%, Brakkus stops fighting, becomes untouchable and calls down a meteor of his own. Nobody can leave the ring.

- **First time: anchors.** Break the three burning rocks that tie the meteor to the ground. Any weapon does. Each takes 4 hits plus 3 for every player: 7 alone, 10 for two, 13 for three.
- **Second time: runes.** One rune per player. Each takes about 6 seconds to charge and has to stay occupied until every rune is full. Step off, or get knocked off, and yours drains within two seconds. Four rounds.
- Jump over the shockwaves he sends out meanwhile.
- The clock is set for your group and leaves a clean run one to three seconds to spare: about 15 seconds for the anchors and 34 for the runes when alone.

Make it and the meteor shatters and he is stunned for six seconds, taking 50% more damage. Fail and it kills every player there, whatever they wear. Only a Totem of Undying helps. The ground is never damaged. If nobody is left alive nearby, he heals completely and starts over.

![The Red Giant in the saddle](docs/rider.png)

## Chicxulub, the Last Dawn

Brakkus drops one, plus an Extinction Heart. The heart lets you craft another, so everyone in a group can have one:

```
I S I     I = iridium block       C = Broodmother's Claw
C H P     S = Storm Core          P = Titan Plate
I R I     H = Extinction Heart    R = breeze rod
```

Aim at a block or creature 30 to 160 blocks away and right-click. You rise off the ground, a beam splits the sky, and the asteroid lands eight seconds later. Everything within 26 blocks dies and the ground becomes a crater.

- The server decides the target, timing and damage. Everyone in the dimension sees the same strike, and players who join halfway through see the rest of it.
- A red ring shows bystanders how far to run.
- You cannot be hurt or move while casting. Hold **sneak** to skip the camera sequence.
- One-minute cooldown.
- Brakkus is immune: it was his meteor first. Used on the Omega Rex, it kills the beast, and the giant jumps off unharmed.
- PvP settings, spawn protection and bedrock are respected.
- Server owners can keep the blast but protect terrain: `/gamerule extinction:chicxulub_breaks_blocks false`
- Screen shake and flashes follow Minecraft's *Distortion Effects* and *Hide Lightning Flashes* settings.

## Red Button

Creative only: `/give @s extinction:red_button`, or the Extinction tab. Right-click any spot within 200 blocks. You are taken to orbit, where John Gleep of Galactic Demolitions has a button of his own.

- The crater is 20 times the volume of the Chicxulub's. Everything within 72 blocks dies, every boss included; the shockwave reaches 140.
- You cannot be hurt until it is over, and you float down if the ground under you is gone. Hold **sneak** to skip the camera sequence.
- Everyone nearby sees two galaxies collide in the sky, and a purple ring that shows how far to run. They have 14 seconds.
- `/gamerule extinction:chicxulub_breaks_blocks false` protects terrain from this too.

![John Gleep](docs/gleep.png)

## The Clash Button

Creative only: `/give @s extinction:clash_button`, or the Extinction tab. Right-click any spot within 200 blocks. Go-Getter, who is blue, and Broccoli, who is not, settle something in space: fists, asteroids, two beams. Then fist meets fist, space cracks like a window, and they carry on behind it until they come down on the spot you picked.

- The same crater, reach and rules as the Red Button: 72 blocks kill, 140 push. Nobody nearby is spared, bosses included, and you cannot be hurt until it is over. It takes 26 seconds to land.
- Everyone else sees two lights fighting in the sky, the sky breaking, and a ring that shows how far to run.
- Hold **sneak** to skip the camera sequence. With the accessibility option Hide Lightning Flashes on, the black and white frames are left out and the flashes are dimmed.
- `/gamerule extinction:chicxulub_breaks_blocks false` protects terrain from this too.

![The Clash](docs/clash.png)

## The Race Button

Creative only: `/give @s extinction:race_button`, or the Extinction tab. Right-click any spot within 200 blocks for a seat at the Cretaceous Cup. Pepper Comet leads from the gate, Tidal Marble comes from the back, and in the final straight both of them enter their zone: Meteor Lane and High Tide. It ends in a photo finish.

- It destroys nothing and hurts nobody. Afterwards there are fireworks over the spot you picked, for everyone to see.
- Takes 33 seconds. Hold **sneak** to skip the camera sequence.

![The Cretaceous Cup](docs/race.png)

## Bloodmoon

A bloody katana that has to be earned.

1. **Find it.** Every End City chest has a 5% chance of holding a **Broken Bloodmoon**. It never wears out.
2. **Feed it.** Land the final blow with it on Vexra, Gorrath, Zephyrax and Brakkus, in any order. The Omega Rex does not count, only his rider. Meteors, arrows and pets do not count, only the blade. It gets bloodier each time, and its tooltip shows who is left.
3. **Win it.** Right-click with the full blade at night, on open ground in the Overworld. **Kagero, the Last Owner** comes to take it back. Beat him and it becomes the real Bloodmoon, with its enchantments and name.

Lose, and the blade stays full. It drops with the rest of your things, and you can try again another night.

**He comes once a night for the whole server.** Whoever calls him first gets the duel, win or lose. Until the next night nobody else can call him, not even with another blade.

### The duel

One player against him. Nobody else, no pet and no meteor can hurt him, and nothing but him can hurt the challenger, apart from falls and the like. Others can walk into the ring, but they are only in the way, and his cuts hit them too. He has 400 health however many are watching. Two hits kill in full Iridium with Protection IV.

- He holds every cut back for a moment on the side it will come from, and stops turning just before it falls. That is when to move. After he hits you he steps back and lets you breathe.
- Block a cut with a shield and he staggers. Your shield is down for five seconds after that.
- Two red lines on the ground: he is about to dash between them.
- From his second phase he puts the sword away, a bell rings twice, and the lines are wider. Get out of them or you are in the combo. If he misses, he has his back to you.
- Arrows come straight back.

![The duel](docs/duel.png)

### The sword

In creative: `/give @s extinction:bloodmoon`, or the Extinction tab.

While you hold it, it stays in its scabbard on your left hip with your hand on the hilt, for everyone to see. The first attack comes straight out of the scabbard and up to the right. After that it stays out, and each further attack is one of four cuts, never the same twice in a row, with the blade already drifting into the next one while it recharges. It goes home 0.3 seconds after the attack is ready again. The bare blade drips on the floor.

**Right-click a creature within 24 blocks** and it freezes. You cut it to pieces in twelve strokes and slide the blade home, and on the click it notices.

- The world turns into black ink on a white page, with inverted impact frames, for you and for a player on the receiving end. Everyone else sees the same combo in full colour.
- Whatever you hit dies, players included. Their armor takes no damage. Bosses lose 10% of their health instead, and cannot be cut while they are invulnerable. Brakkus and Kagero turn the blade aside.
- It takes ten seconds to recharge, counted from the moment you start the combo. Every kill with a normal cut takes five seconds off.
- In creative it recharges in 6.5 seconds, takes a third of a boss's health, and nobody turns it aside.
- Nothing can hurt you until it is over. Hold **sneak** to skip the camera sequence.
- **Contains flashing.** Turn on *Hide Lightning Flashes* in the accessibility settings to remove the inverted frames.

![Bloodmoon](docs/bloodmoon.png)

## Dinosaurs

| Dinosaur | Behaviour | Tame with |
|---|---|---|
| Velociraptor | Hunts in packs | Meat |
| Dilophosaurus | Spits blinding venom | Meat |
| Tyrannosaurus Rex | Rare, hunts nearly everything | Meat |
| Triceratops | Peaceful until hurt | Wheat, hay, melon, berries, apples |
| Stegosaurus | Peaceful until hurt | Same |
| Brachiosaurus | Peaceful, enormous | Same |
| Pteranodon | Shy flier | Raw fish |
| Dodo | Peaceful until hurt. Fights for you | Seeds (wheat, melon, pumpkin, beetroot, torchflower) |

Raw or cooked meat both work. Every meal raises the odds of the next one, and an animal below 40% health gives in twice as easily. Expect about 3 meals for a raptor and 6 for a T. rex.

Sneak + right-click a tamed dinosaur to make it sit.

### Dodos

Dodos are too small to ride. They work like tamed wolves, only more stubborn: whatever you hurt, with any weapon, the whole flock hunts until it is dead. They will not switch targets if something else attacks them. Hit a second enemy and they go for it next.

Right-click a dodo to make it sit, which also calls it off. Feed two at full health to breed them. They never attack your pets, or players when PvP is off. A bigger flock kills faster, except against bosses and players.

### Saddles

![Saddled dinosaurs](docs/saddles.png)

Each species needs its own saddle. Hold it and right-click your tamed, adult dinosaur to put it on, then right-click again to ride. Press **jump** while riding to attack. Pteranodons fly where you look. Take a saddle off with shears; it also drops if the dinosaur dies.

| | Saddle | Ingredients | When you can make it |
|---|---|---|---|
| 1 | Stegosaurus | 4 leather, 2 dino bones | Right away |
| 2 | Triceratops | 4 leather, 2 amber, 2 dino bones | Amber |
| 3 | Velociraptor | 3 leather, 1 block of amber, 4 raptor claws | Amber |
| 4 | Dilophosaurus | 3 leather, 2 cretacite ingots, 1 Broodmother's Claw, 2 dino bones | After boss 1 |
| 5 | Brachiosaurus | 3 leather, 2 cretacite blocks, 1 Broodmother's Claw, 2 dino bones | After boss 1 |
| 6 | Pteranodon | 1 leather, 2 feathers, 2 pyrolite ingots, 1 Titan Plate, 2 dino bones | After boss 2 |
| 7 | Tyrannosaurus Rex | 3 leather, 2 iridium blocks, 1 Storm Core, 2 Titan Plates | After boss 3 |

```
Stegosaurus   Triceratops   Velociraptor   Dilophosaurus   Brachiosaurus   Pteranodon   Tyrannosaurus
   L L L         L L L          L A L          L C L            L L L          F P F          L S L
   B L B         A L A          R L R          I L I            K C K          I L I          K L K
                 B   B          R   R          B   B            B   B          B   B          P   P

L leather   B dino bone   A amber (block for the raptor)   R raptor claw   C Broodmother's Claw   F feather
P Titan Plate   S Storm Core   I ingot / K block: cretacite for boss 1 saddles, pyrolite for Pteranodon, iridium for T. rex
```

## Building it yourself

Needs Java 25.

```bash
./gradlew build
```

All art, models, sounds and data are generated by the scripts in `tools/` (Python with Pillow and NumPy, plus `oggenc` for sounds). Edit those, not the generated files. `tools/gen_wiki.py` draws the pictures for the [wiki](WIKI/README.md).

Headless tests:

```bash
./gradlew runGameTest
```

Scripted scenes in the real client, with screenshots in `build/run/client-<scene>/screenshots`. Scenes: `dinos`, `anims`, `bosses`, `rider`, `strike`, `gleep`, `clash`, `race`, `gleepworld`, `combo`, `combobig`, `blade`, `duel`, `items`, `creative`, `fight`, `ride`, `dodos`, `swords`, `worldgen`. Run `host` and `guest`, `ghost` and `gguest`, `khost` and `kguest`, or `chost` and `cguest`, at the same time for the two-player tests.

```bash
./gradlew runClientGameTest -Pscene=strike
```

MIT licensed. Not affiliated with Mojang.
