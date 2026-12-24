# Changelog

## 1.3.0 — not released yet

- **Fabric.** Every Minecraft version CrawlSpace supports now has a Fabric jar beside its NeoForge or Forge one: 1.20.1, 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3. The files end in `-fabric.jar`. The server needs Fabric API and Forge Config API Port; vanilla clients can still join with nothing installed. The dungeons, commands, config and datapacks are the same.
- **Minecraft 1.21.1**, on NeoForge and Fabric. The same dungeons, with chiseled bookshelves where later versions have shelves.
- **A sticky piston can no longer pull a dungeon's walls out.**

## 1.2.1 — 2026-11-03

**Less lag.** Found by a server-thread audit on a busy modpack server (ZARP), then checked on a test server.

- **Planning a dungeon no longer holds up the server.** A dungeon's layout is worked out on worker threads, and many can be planned at once, so world generation with several threads (C2ME and the like) no longer queues behind one lock. Dig protection and room triggers wait for the plan rather than stopping the server to make it. After a restart, protection can take about a second to switch on in a dungeon nobody has visited yet.
- **`/crawlspace build` plans off the server thread**, says "Planning..." while it does, and places blocks for at most 15 ms a tick.
- **Old dungeons catching up after an update** do so for at most 3 ms a tick.
- **Room triggers are found by kind**, rather than every trigger in a dungeon being checked each time.
- **Fewer chunks loaded by accident.** Wall repairs, crumbling floors, the clock, the hunter, refills and the end of a survival fight now wait for their chunk to be loaded rather than loading it.
- A dungeon whose plan fails now leaves no dungeon there, rather than failing the chunk.

## 1.2.0 — 2026-10-25

- **A restock relights the spawners.** A dungeon spawner burned out (left as mossy cobblestone) or broken is put back when the dungeon restocks, and one still burning starts its count of monsters again. Spawners still burn out between restocks, so a dungeon is never a farm.
- **Luck finds rarer loot.** The player's luck attribute (the Luck potion, or a LegendQuest race, class or feat boon) now tilts every chest's rare pool: fewer empty rolls, more Mending, rare trims and netherite upgrades, and a bonus roll for every 2 luck. Without luck the odds are as before.
- **Genera can be elites and sentries.** A ZombieMod genus monster can still roll elite affixes, which go on top of the genus with their prefixes on its name ("Frenzied Harvester"), and can stand watch as a guard room's sentry ("Sentry Harvester"). A genus already big or fast never rolls Hulking or Frenzied. Asked for by ZARP. Armour and weapons by depth only fill the slots a genus left empty, so its player-head face and its own weapon stay.
- **ZombieMod genera in themes.** A theme's monsters and bosses can name a genus (`"genus": "zombiemod:harvester"`), and with ZombieMod installed they are dressed as it, so a lab can hold Patients and Harvesters. Bosses keep their name, size, health and bar on top. Needs ZombieMod 3.9.0 or later; without it the plain mob spawns. Asked for by ZARP.
- **Shelf skirting.** Now and then a room's columns stand in a skirt of shelves round their foot, and more rarely its walls are lined with shelves along the floor, with a column in each corner and gaps at every doorway. Shelves only go on floor nothing else is using, and never where they would cut off a doorway, a stair or a lever. Packs set how often with `pillar_shelves` and `wall_shelves`, and the block with the `shelf` role; the apocalypse example's mansion, cellars, lab and bunker use them.

## 1.1.0 — 2026-10-20

**Dungeon types, and themes of your own, from datapacks.** Asked for by Sable for a zombie-apocalypse world: research bases, old mansions and bunkers instead of crypts. Dungeons with no pack installed are as before, apart from the stair-well railing fix below.

- **Dungeon types.** A datapack can add kinds of dungeon (`crawlspace/dungeon/<id>.json`), each with its themes by depth, a weight, the biomes it is found in (optionally the only kind found there), its entrance style and its depth. Each dungeon picks its type from its own seed. The fantasy dungeons are the `classic` type, and a pack can switch them off.
- **New themes.** A theme file with a new name makes a new theme, starting from a `base` (any other theme). Besides its blocks, monsters and boss, a theme now sets its **layout** (room shapes, corridor styles, narrow corridors, floor heights, pools, room size), its **furnishing** (what fills a room, clutter, cobwebs, bookshelves, overgrowth, columns, beams, panelling, statues), **several bosses** with every stat (health, damage, speed, size, powers, minions, followers), and its **loot tables**.
- **A dungeon keeps the layout it was born with.** It saves a copy of its themes' layout and furnishing, so editing or removing a pack later changes its blocks, monsters and loot, never its walls.
- `/crawlspace types` lists the types in force, `/crawlspace build` and `showcase` take a type, `/crawlspace here` tells you which dungeon you are standing in, and `/crawlspace export` now writes types, layouts, furnishing, bosses and loot too.
- `docs/DATAPACKS.md` is the full reference, and `examples/apocalypse` is a worked pack: Research Base, Old Mansion and Fallout Bunker, eight themes, with the classic dungeons off.
- A datapack theme that no level can be planned with now leaves no dungeon there, rather than failing the chunk.
- **A stair well's railing no longer cuts off a doorway.** The railing round a hole down to the next level could rail off a door on the room side when the corridor beyond happened to lead round to it.
- **A second world in the same game starts clean.** In single player, quitting to the title and opening another world kept a little of the first: level titles already seen, a trap noticed, the safe spot a fall puts you back to, dig protection and mimic warnings. They are now forgotten when a world closes.

## 1.0.0 — 2026-10-15

The first full release, and the first for **Forge 1.20.1** as well as NeoForge 1.21.11, 26.1.2, 26.2 and 26.3. On 1.20.1, which has no mob scaling, bosses, elites and their packs are normal size, and the gelatinous cube steps rather than glides.


- **Dungeons can no longer be dug round.** In survival, the dungeon's walls, floors, ceilings, stairs, tower, locked doors and puzzle rooms will not break: the way down is through it. Hitting them says so: "The dungeon's stonework holds. Find another way." Chests, spawners, pots, cobwebs, furniture, wooden doors, trap plates and anything you placed yourself still break as usual. Creative is unaffected.
- Explosions still hurt and still break the dressing, but not the walls. Pistons cannot move them, and blocks that mining machines remove without the usual break event are put back after a few seconds.
- No building over a puzzle room's void.
- **A showcase dungeon.** `/crawlspace showcase` builds one with everything in it: every theme, feeling, trap, puzzle, vault and lock, to look round without hunting.
- **Vault cages are copper grates**, not a single iron bar through the item.
- **Objective rooms.** Big set pieces with a job: the Fighting Pit, the Firechasm, the Fountain of Light, the Tomb Chamber and the Idol Chamber. Do the job for a chest and replay tablets, and the portal frame in the wall takes you straight to the surface.
- **Two jobs for each objective room:** the Pit's waiting guardian, the Firechasm's stolen dragon's eye, the Fountain's vial of light, the Tomb that must be broken while the dead keep coming, and the Idol's summoning, which turns the shaman into a boss if you are too slow.
- **An objective room's way out appears only when its job is done**, beside the reward chest's moment, and ignores clicks for two seconds, so nobody is thrown out before seeing their reward. The Fountain's vial is poured into a dry basin by the wall instead of the frame.
- **A restock puts the dungeon back:** broken chests and barrels come back (filled), and every wooden door is shut again, as you come near after a restock.
- **Puzzle rooms on nearly every level:** about nine levels in ten have one now (it was under half), and a quarter have two. Any room shape the maze can walk takes one, not only rectangles (caves aside). Planner 26 (27 since the new ice boards): dungeons found before this are left as ordinary blocks.
- **Objective rooms are set pieces now**, after Warhammer Quest's room cards, in rooms a storey taller:
  - **The Firechasm:** a chasm four or five wide with lava three blocks down, crossed by a plank bridge that gives way behind you and mends after ten seconds. Some planks are rotten and snap at once, unless you are quick enough (LegendQuest: a DEX check). Fall in and you are burned and put back at the near end, not killed. A blackstone dragon sits on the far side, wings spread up the wall.
  - **The Fountain of Light:** a round basin with glowstone under the water and a raised bowl on a pillar in the middle, spilling light. Cracked floor, jars about, a corner gone green.
  - **The Idol Chamber:** a gold idol enthroned on a sandstone dais, red-eyed and horned, a burning orb before it and a carved square in the floor.
  - **The Tomb Chamber:** the sarcophagus on a raised plinth, a skull at its head, soul lanterns on four posts and cobwebs in the corners.
  - **The Fighting Pit:** three deep, with a barred cage in its far wall, bones, blood and spikes on its floor, one lamp hanging over it, and a gong on the far rim.
- **Objective rooms are dressed to match:** the theme's floor border and medallion, pilasters, coving all round, panelling with a dado rail, a colonnade two in from the walls, lamps hanging on chains and banners between the pilasters.
- **An objective's foe ends its own room's job wherever it falls.** The Idol's ascended shaman could chase you out of reach, die uncounted, and rise again as a new shaman, over and over.
- **The Firechasm's bridge stays up.** It was oak, and the lava below set it alight before anyone arrived; it is crimson now, which does not burn. No magma on the lip either: a monster standing on it burned itself.
- **The Tomb's reward chest opens.** It stands where the tomb was, and clicks on it were taken as clicks on the tomb.
- **The Tomb's lid stays broken** with the tomb, so its chest can be opened.
- **Sleeping guardians let you open doors and chests:** holding an item you cannot open one while sneaking, so a moment on your feet (a second and a half after sneaking) is still quiet.
- **Ice boards are a real puzzle now:** 7 across (5 in a small room) with stone pillars standing in them, crossed in one go: each step to a tile beside the last, every tile once, and stepping off or skipping a tile cracks the board back. The pillars are always placed so it can be done. While you are out on it, a monster comes every ten seconds or so, with knockback.
- **The Idol's summoning bar goes when the shaman dies.** It stayed on screen after the job was done.
- **The Firechasm's pedestal gives one relic**, not one a click: another only if it is lost.
- **The Eye-Thief stays dead.** If the dragon's eye is lost (into the lava, say), it turns up again on the far side, where he fell.
- **The Fountain's vial has to be found:** only one stone of the rim gives it, with a faint glint now and then; every wrong stone wakes a guardian, with knockback. One vial at a time, and none while one lies about, so no more endless vials.
- **The Tomb fights back harder:** every blow calls one to three of the dead (up to twelve about it), and once broken it stays broken, so its chest can be opened.
- **The Fountain's corrupted stones are cleansed, not broken:** each turns to clean quartz, so the rim stays whole and the water stays in, and each calls two guardians from the level below, with knockback.
- **The Tomb takes one blow a second**, so it cannot be clicked down before its dead arrive, and the dead it calls carry knockback (punch on a bow) to drive you off it.
- **The way out is part of the set piece:** set in the dragon's plinth, the fountain's rim, the idol's dais, the head of the tomb's plinth, or under the pit's gong. It looks like the stone around it until the job is done, and the room's first message says where it is.
- **Objective rooms are guarded from the level below.** The first time you go in, a band from the next level down comes for you.
- **Numbered guards can no longer be farmed.** A monster killed out of order gives no experience and drops nothing; the one that rises in its place pays once, when killed in order.
- **Strict numbered guards from the third level down:** one wrong kill and every one you have already killed rises again, and you start from I. Those give nothing the second time. The room says so as it wakes.
- **Survival rooms wait for you to be inside.** The bars drop once someone is in the room and nobody stands in a doorway, so they no longer push you out into the corridor, and the countdown shows to everyone inside.
- **`/crawlspace devshowcase`** (ops): one level with every objective room and every job in a row off a single hall, first jobs to one side and second jobs to the other: the Fighting Pit, Firechasm, Fountain, Tomb and Idol, two each. New jobs join the row.
- **`/crawlspace gotodoor <level> <what>`** (ops): outside a doorway of the room that holds it, facing in and stood back out of its wake range where the corridor allows, for testing what happens as you enter.
- **`/crawlspace info full`** (ops): everything on every level of the dungeon you are in: objective room and job, bosses (asleep, or waiting at an altar), prisoners, puzzles, vaults, survival rooms, cubes, levers, secret doors and traps. Click an entry to go there.
- **Corridor steps you can always climb.** Where nothing is free in front of a stair, the step is a slab instead, so a one-wide corridor never meets a stair's tall side.
- **Shrines shimmer.** An altar you have not used draws enchanting glyphs into it, so it reads as something to use.
- **The Fountain is easier to read and to leave.** Its water is level with the floor, so you can climb out without a block. "Collect a vial from the fountain" says what to do, the basin takes the vial from anywhere in your inventory, and you can carry only one. The vial and the dragon's eye can no longer be thrown for XP or after a stronghold.
- **Objective rooms are planned**, not borrowed: about half of a dungeon's middle levels get one, in a room built for it.
- **Replay tablets.** Read one in a dungeon and it wakes again at once, harder, for everyone in it: each tablet carries one boon (more XP, richer loot, longer blessings, gold) and one bane (tougher, fiercer, more monsters, more champions). The run lasts until the bottom boss falls. Tablets work in any dungeon, so they can be collected and traded.
- **Restocking.** Every 12 hours (configurable) a dungeon fills again: its rooms wake, its traps re-arm, its chests refill. Never while someone else is inside.
- **Seals for the deepest door.** The bottom altar wants a seal from each level above that has a lair (from its boss) or a puzzle (in its hoard). A vault token stands in for a missing one, and after half an hour on the bottom level the altar takes gold alone.
- **Token vaults.** Some treasure rooms are barred, with a cauldron outside. The guards of that level carry vault tokens; feed the cauldron enough and the bars rise.
- **The gelatinous cube.** A wall-to-wall cube of green jelly glides along a corridor, its last meals frozen inside. Touch it and it engulfs you; kill it and what it swallowed spills out, some of it still alive.
- **False lairs.** Some lairs are a pretender's: its boss falls too easily, and something far worse growls from behind a secret wall.
- **The thing you should not touch.** A sealed tomb ringed with skulls, warning you off. Open it anyway: it pays at once, and the Restless Dead fill every room you cleared on that level until you leave it.
- **Prisoners.** Some lairs keep a captive behind bars. Kill the beast, then free them: they leave you something, and tell you something true about the dungeon. The cell's bars join up round its corner, rather than standing as two separate stubs.
- **More for LegendQuest's dice** (with LegendQuest 2.9.2 or newer): spot a mimic, draw a trapped chest's needle, read a trap's tell or a shrine's omen, and slip past a sentry. The API has five new optional hooks for any RPG mod.
- **Sleeping guardians.** Some lairs above the bottom sleep, snoring. Sneak, and you can take the hoard from under their noses; stand up, strike, or creak a chest open, and the whole pack wakes.
- **Survival rooms.** Some guard rooms bar their doors as they wake: hold out for a minute against waves, and the doors open on a chest.
- **Teleport mazes.** Some puzzle rooms are a 3x3 of sealed cells joined only by pads in the floor. Find the pad that reaches the centre, where the hoard is.
- **The boss altar.** The bottom boss sleeps until you offer a gold ingot at the altar by the arena stairs. Beat it, and the altar can call it back, stronger each time ("Recalled II", "III"…), with a richer hoard.
- **Sentries.** Some guard rooms post a Sentry with a goat horn. If it sees you, you have three seconds to kill it before it sounds the alarm and the nearest rooms come for you. Sneak to get closer.
- **Door previews.** The block over a doorway says what's inside: gold-flecked blackstone for treasure, amethyst for a shrine, a bookshelf for a puzzle, iron for a guard room, and a wither skull over a lair.
- **Fixed: ice boards that could not be finished** because a tile melted to water by a torch or lantern. Tiles are blue ice now, and a damaged board mends itself as you step on.
- **Fixed: a crash two minutes after a portcullis dropped behind you**, as it lifted itself.
- **Fixed:** portcullis and window bars that did not join across a chunk line.
- **Tells.** Most traps leave signs nearby: a skull, a dead plant, a pebble, frost, a scorch mark, sculk. Learn to read them.
- **Mimics.** From the third level, the odd chest bites, or is trapped. Kill a mimic for what the chest held.
- **Shrines.** Every shrine has an altar. Use it for its gift, once: Sight, Vigour, Swiftness, Warding or Fortune. Some are cursed.
- **A book of rumours** on a lectern in the first room. It tells you what is below, and not all of it is true.
- **Numbered guards.** Some guard rooms wake monsters with numerals on their brows: kill them in order, I to IV. Out of order, and the one you killed rises again. In order, and a chest appears.
- **Ice boards.** Some puzzle rooms are a floor of ice: cross every tile exactly once. Step on one twice and the board cracks back. Cross them all and a chest appears.
- **Vaults.** Some treasure rooms hold three treasures on three pedestals. Take one, and the cages slam shut on the others.
- **The dungeon clock.** Every 45 seconds the dungeon rolls a die (`play.eventSeconds`, 0 for never), and on a 1 something happens: a wandering band you hear coming and from where, a sound in the dark, the light snuffed out, a swarm, a curse, a ghostly knight's warning, a stranger who will trade, falling rocks, or something glinting at your feet. Fighting is noisy and makes it likelier. `/crawlspace event <name>` to try one.
- **Solving a puzzle room blesses you**: opening its hoard gives a buff for six minutes.
- **Spawners burn out** after 24 monsters (`play.spawnerUses`, 0 for never), so a dungeon is not a farm.
- **A dungeon's spawners ignore light** (`play.spawnersIgnoreLight`, on by default): a torch on one no longer switches it off. Spawners outside dungeons are untouched.
- **More traps**, deeper down: alarms that wake the rooms around, webs, falling stalactites, freezing mist, fire, and ambushes. Spotted and disarmed like the others. `/crawlspace trap <kind>` to try one.
- **Level feelings.** Arriving on a level now shows its number and theme, and sometimes its mood: hollow walls (more secrets), damp air (pools everywhere), darkness (no lanterns, better loot), many feet (more monsters), clicking floors (twice the traps), or something large hunting the halls. A hunter is an elite that tracks you down, room by room, and you hear it coming.
- **Elites.** Now and then a dungeon monster is an elite, its affixes in its name: Venomous, Frenzied, Armoured, Hulking, Blinking, Burning, Splitting, Vampiric, two of them deeper down. They are tougher, and drop loot and extra experience.
- **New bosses**, chosen per lair: the Brood Queen, a silverfish five times the size of a normal one who births her brood; the Gnawing Mite, a giant endermite that blinks to you; and the Wardling Matriarch with her pack of tiny wardens, blind and hunting by sound. Every boss is enraged at half health.
- With ZombieMod installed, a dungeon's ordinary zombies may be ZombieMod's own kinds; its bosses never are.
- `/crawlspace summon boss <theme> [which]` and `/crawlspace summon elite [depth]` to try them out.
- **Works with Lootr** for per-player loot: every dungeon chest and barrel becomes a Lootr container, so each player gets their own. The key chest stays an ordinary chest, since there is one key per lock.
- **Portcullises.** On some levels the locked door is a portcullis, and its key is in a chest in the key room: a named key that opens that level's portcullis and no other. Deeper down, a portcullis may slam shut behind you as you walk into a room. A winch inside raises it, and it lifts on its own after a couple of minutes. The scored sill under the arch gives it away, and with LegendQuest you can spot it and jam it like any other trap.
- **One-way doors.** Some shortcuts are an iron door with its lever on one side only: you find the way back from the far end and open it from there. From the near side it will not open, and says so.
- **Rooms you can only fall into.** Some rooms have no way in but a pit from the level above: from outside, an iron door that will not open; drop in, and a lever by the door lets you out.
- **A finale.** The lair at the bottom of a dungeon is now often a sunken arena: a gallery round the walls, and stairs down into a pit twice the usual height where the boss waits, with a second hoard at the far end. The reason to go all the way down.
- **Windows.** Here and there, a corridor passing close to a lair, treasure room or shrine has iron bars through the wall: you see what is in there long before you find the way in.
- Fixed: a stair's railing could cover a trap plate, or cut a small room off from its own door.
- Fixed: features from neighbouring chunks (tuff, gravel, clay, moss, ore, water) could spill into a dungeon's walls as the world generated. New chunks of a dungeon are now put right as they load.
- **All of it is optional**: `[protection] enabled = false` in `crawlspace-server.toml` makes dungeons ordinary minable blocks again. There are separate switches for explosions and repair, and changes apply without a restart.

## 0.2.0 — 2026-10-08

For Minecraft 1.21.11, 26.1.2, 26.2 and 26.3. **On 26.3 it now needs NeoForge 26.3.0.58-beta or newer**; for 26.3.0.33-beta to 26.3.0.36-beta, stay on 0.1.0. Your config carries over unchanged.

- **Puzzle rooms.** Some levels turn a plain room into a maze of one-wide paths over the void. Step off the path and the void throws you back to a restart block at the centre. Paths lead to every doorway, and the deepest dead end holds a hoard chest. On the first levels nothing needs a jump.
- **Deeper puzzle rooms get harder.** From level 2, paths have gaps to jump, crumbling stone bricks that give way a moment after you step on them (and re-form a few seconds later), and big dripleaf that tips you off if you stand still.
- **Leap of faith** (level 3 and deeper): the whole floor shows void, and the path over it is invisible. Throw things to find it: what lands on the path stays put; what falls in comes back to you.
- **Pit traps.** A 3x3 patch of stone brick in a room cracks and crumbles under you in about half a second, into a four-deep pit of dripstone spikes. A ladder appears so you can climb out. Spotted, hinted and disarmed like the other traps.
- **With LegendQuest** (2.9.1 or newer), stepping off a puzzle path, or standing on a pit as it goes, is an Athletics (Strength) check: pass and you are back on the block you last stood on.
- `CrawlSpaceApi`: `Perception.recovers(player, depth)`, optional, for that check. Mods that registered before it keep working.
- Datapacks: new roles `puzzle_void` (end portal by default), `puzzle_restart` (crying obsidian), `puzzle_hidden` (barrier), `puzzle_crumble` and `pit_tile` (stone bricks).
- **Fixed:** a stair right outside a doorway, which could not be climbed either way; corridors now meet every doorway level. New dungeons only: ones already generated keep their stairs.

## 0.1.0 — 2026-10-07

The first version.

- **Dungeons generate with the world.** An entrance building leads down a spiral stair to themed levels: Crypt, Sunken Halls, Old Mines, Caverns and Deep Halls. The building is a keep, a round tower, a pyramid or a temple, chosen and dressed by biome.
- **Levels are planned, not tiled.** Each level is a loop of rooms with rooms in its middle, branches and shortcuts. Corridors run straight, at angles, curved or winding, and ramp between rooms with stairs on every step. Every level is checked: everything reachable, and nothing needs a jump.
- **Monsters by theme and depth.** Rooms wake their monsters when you approach, spawners appear from the first level and multiply deeper down, corridors hold ambushes, and lairs have named bosses with boss bars. Natural monster spawning is off inside dungeons.
- **Traps, secrets and locks.** Dart and gas traps sit under pressure plates and tripwires, among decoys that do nothing. Break a plate or wire, or sneak-use it, to try to disarm it (75% by default, `play.disarmChance`); fail and it goes off. There are also secret walls, and a lever that opens its level's locked iron doors. Pits drop to the level below.
- **With LegendQuest** (2.9.0 or newer), a trap's plate or wire stays hidden until a character notices it with a Wisdom check, and disarming is a Dexterity check.
- **Datapacks** can change any theme's blocks, monsters and boss, change entrance styles and add new ones for chosen biomes. `/crawlspace export` writes the built-in ones as a datapack to edit.
- **Loot** in five tiers by depth, with a rare pool: Mending, rare books, armour trim templates, the netherite upgrade, and trimmed, enchanted armour.
- **Boss bars** come back after a restart, and a room's monsters never fight each other, so a lair's boss is waiting for you rather than killed by its own minions.
- **Hints** for players without a perception skill: secret walls in a tell-tale block, and faint particles near traps, secret doors and treasure. `play.hints` sets this to AUTO, ALWAYS or NEVER.
- **`CrawlSpaceApi`** lets an RPG mod supply its own perception and disarm checks.
- **CityWorld:** dungeons are allowed by default, and cities keep clear of the entrance.
- **Commands** (operators): `/crawlspace build`, `goto`, `info`, `undo`, `cancel`, `export`, `perception`.
- **Config:** spacing (36), separation (16), max and min levels, hints, disarm chance.
