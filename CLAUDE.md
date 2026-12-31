# CLAUDE.md

Guidance for Claude Code working in this repository.

## What this is

**CrawlSpace**: procedural roguelike dungeons for NeoForge and Fabric. A tower pokes out
of the ground, a spiral stair goes down, and each level below is a planned
network of rooms and corridors, themed by depth and harder the further down.

*Tagline:* "Procedural roguelike dungeons for NeoForge and Fabric — for everyone who
misses Roguelike Dungeons and Dungeon Crawl." Name the old mods once, in prose,
in the store copy and on the website, never as keyword stuffing. Searching for
"crawl" also turns up crawling-posture mods, so the copy has to say "dungeon"
early.

It started (Sable, 2026-10-05) to fill the gap left by those older mods, none
of which reached 26.x. The design notes it grew from are in LegendQuest's
`docs/IDEAS.md` ("A roguelike dungeon for the fantasy setting"). **It works
without LegendQuest.** With LegendQuest it will gain perception and disarm
rolls; with StoryTeller, a games master. Both plug in through an
inward-pointing seam (LegendQuest's `PartyVoice`/`VoiceSupport` pattern), and
CrawlSpace never imports either.

**Server-side, vanilla first.** Everything is ordinary blocks and vanilla
entities, so an unmodded client can play: `displayTest="IGNORE_ALL_VERSION"`.

## Released: 1.0.0 (2026-10-15)

**1.0.0 is out on five lines:** 1.21.11 (`main`), 26.1.2, 26.2, 26.3 and,
for the first time, **Forge 1.20.1** (`forge1.20.1`). Tag `v1.0.0` on main
0ffca9c; CurseForge files 9195399 (1.20.1) and 9195400-9195403. LegendQuest
is declared an optional dependency. Sable chose 1.0.0 over 0.3.0 because a
lot had changed. New jobs and the planner rework (cycle types) are to come as
content updates.

Releasing, as done for 1.0.0:
- `CHANGELOG.md`, `CURSEFORGE.md` (the workflow fails if it did not change
  since the last tag) and `mod_version` on all five branches.
- Build every jar from a clean tree, so its stamp is the tagged commit.
- An annotated tag on main, then `gh release create --target <full SHA>`
  with all five jars attached. Publishing it runs the CurseForge workflow.
- `scripts/curseforge-upload.sh` reads the loader out of each jar, and a Fabric
  jar's required projects from its `fabric.mod.json`. Confirm the file ids from the run
  log; a 200 is acceptance, not approval.
- **Announce the release yourself, straight after publishing it** (Sable's
  instruction, 2026-11-25):

  ```bash
  gh workflow run announce.yml -R Sablednah/release-announcer \
    -f repo=Sablednah/CrawlSpace -f tag=vX.Y.Z -f dry_run=false
  ```

  It posts the release to six social networks and opens the Ko-fi paste issue
  within a minute. The announcer's half-hourly schedule was only running every
  7–11 hours, so it stays as a backstop. A release already announced is
  skipped, so a repeat is harmless. **`dry_run` defaults to true**, so leaving
  it off posts nothing. Check with
  `gh run list -R Sablednah/release-announcer --limit 1`. The CityWorld
  session owns the announcer.
- Afterwards, `scripts/port26/install-cs.sh <jar> <instance>` puts the
  released jar into each test instance. It waits until that game is closed.

The sections below are the build history, dated, and stay as written.

## Where it stands (2026-10-06, afternoon)

**Dungeons generate with the world, and their levers, secret walls and traps
work.** `/crawlspace build` still makes one on demand. Everything below was
seen on the Vivo rig.

- **Worldgen:** `crawlspace:dungeon`, a structure set whose spacing comes from
  the config (see "Worldgen"). The entrance tower is dressed for its biome.
  `/locate structure crawlspace:dungeon` finds them.
- **Triggers:** a floor lever in the KEY room opens the level's locked iron
  doors, right-clicking a secret wall crumbles it, and hidden trap tiles fire
  darts or gas, once each (see "Triggers").
- **Inner rooms:** one to three rooms inside each loop, with paths across it,
  so a level no longer reads as a ring.
- `./gradlew test` plans thousands of dungeons, checks every one, proves the
  blueprint is sealed and the triggers are wired, and draws sheets to
  `build/plan-renders/*.png`, traps included. **Look at the sheets after any
  planner change.**

**Populated and dressed (2026-10-06, evening):** rooms wake their monsters,
lairs have bosses with boss bars, chests and barrels roll loot by depth,
guard rooms may hold a spawner, and every room is dressed by role and theme.
See "Population" and "Dressing".

**Overnight 2026-10-06/07:** ported to `mc26.1`, `mc26.2` and `mc26.3` (see
"Versions"). Also: boss bars that survive restarts, monsters that leave each
other alone, and README, CHANGELOG and CURSEFORGE.md for 0.1.0. Nothing is
released, and there is no CurseForge project yet.

**2026-10-07 (day):** traps you can see, with decoys (see "Traps you can
see"), and datapack themes, monsters and entrances (see "Datapacks").
LegendQuest's perception support is merged for **LegendQuest 2.9.0** (not yet
released). Sable's MobHealth - Forge instance runs both, with `hints = "AUTO"`.

Not yet:
- The StoryTeller seam.
- The level layout as data. That is deliberate; see "Datapacks".

## Layout

| Package | What | Minecraft imports? |
|---|---|---|
| `plan` | the planner: topology, layout, routing, cells, heights, checks | **no** |
| `build` | `Blueprinter`: a plan as blocks by role (`Part`), not block states | **no** |
| `debug` | `PlanRenderer`, PNG sheets (AWT, headless: never call from a client) | **no** |
| `neoforge` | `Site` (one dungeon's identity), `Palettes`, `EntranceStyle`, `Builds`, `Triggers`, `CrawlState`, `CrawlConfig`, commands, `Tour` | yes |
| `neoforge.worldgen` | `DungeonStructure`, `DungeonPiece`, `ConfiguredSpread`, registration | yes |
| (root) | `CrawlSpace`, the mod class | yes |

Keep `plan` free of Minecraft. That is what lets the tests run thousands of
dungeons in seconds, and what keeps a version port to the thin layer that
places blocks.

## How a level is planned

`Planner` → `LevelPlanner` per level → `Router` per corridor → `PlanCheck`.

1. **Topology.** A loop through entry and exit, so there are always two ways
   to the stair down, plus branches (1–2 rooms) and a few shortcuts. One loop
   edge may be LOCKED, and its lever (role KEY) goes at the end of a branch.
2. **Layout.** Loop rooms sit on a lumpy closed curve, and branches point
   outward. Overlaps are pushed apart along the shallow axis (`relax`). The
   entry is pinned on the stair from above.
3. **Routing** (`Router`): A* over (cell, heading). The **turn cost** is the
   whole difference between STRAIGHT (square turns), ANGLED (45°), WINDING
   (cheap turns over value noise) and CURVED (ANGLED, then Chaikin-smoothed if
   the curve stays clear). Existing corridor is cheap to reuse, and the cells
   just beside it are dear, so junctions form and corridors don't run fused.
   **Spurs** (half of all branch heads) run to the nearest *connected*
   corridor and make T-junctions.
4. **Finishing:** walls (every rock cell touching open space), stairwells,
   pillars, pools, then heights. Room floors are chosen, and corridor floors
   come from a Laplace solve between them, so corridors ramp. A walkable step
   over 1 block flattens the level.
5. **Extra ways down** (`Planner.extraRoutes`): a pit (it lands in a pool on
   the level below) or a second stair, wherever a room sits over a room. Each
   is kept only if both levels still pass the check.

Every level shares one square, ±`LevelPlan.RADIUS` (120) around the tower.
That keeps a whole dungeon within vanilla's structure reach (pieces have to
stay within about 8 chunks of the start chunk; **re-verify against 1.21.11
source when building the worldgen**).

- **No step beside a doorway.** A stair next to a door cannot be climbed
  in either direction (Sable, seed 774: a stair outside a door blocked it).
  `solveHeights` holds every corridor cell beside a doorway level with it
  (an apron), as a fixed value in the Laplace solve, so the ramp starts a
  cell further out. `PlanCheck` rejects any corridor cell beside a doorway
  at a different height. Before, 26 such rises appeared in the first 42
  test dungeons.

## How it is built (`build` + `neoforge`)

Level `i`'s floor is at `-top - i * 12` relative to the ground at the tower.
`top` starts at 14 and `Blueprinter.requiredTop` deepens it until every
ceiling has `COVER` (3) blocks of ground over it. The command measures the
ground as the **lower** of `OCEAN_FLOOR` (which counts treetops) and
`MOTION_BLOCKING_NO_LEAVES` (which counts the sea's surface).

The vertical band of a level is floor block −3 to ceiling +8 (heights ±2,
clear height up to 6). That is why the spacing is 12: two levels can never
share a block. Each open cell gets floor, air and ceiling. Each wall cell is
solid from the lowest floor beside it to the highest ceiling. `BlueprintTest`
proves **no air the dungeon makes touches the world**, and that the proof can
fail.

The spiral stair is a 3×3 well: newel in the centre, one step per block
climbed round the 8 ring cells, lined in rock between levels. A pit is a 3×3
shaft into a one-deep pool, which breaks the fall.

Blocks are set with client updates and no neighbour updates, 20,000 a tick,
as in WadCraft.

## Worldgen

One structure, one piece covering the whole footprint. `DungeonStructure`
plans in the start chunk. It samples the ground every 8 blocks with
`getBaseHeight(OCEAN_FLOOR_WG)`, and each cell takes the lowest of the four
samples round it. `Site.fit` then sinks the levels under that and drops
levels until the lowest block clears the bedrock layers. A site where fewer
than `minLevels` fit gets no pieces, so nothing is placed there. Each chunk's
`postProcess` places only the blueprint columns inside its box.

- **A `Site` (seed, levels, top, style, origin) is saved in the piece, not the
  plan.** A saved plan would be hundreds of KB in one chunk. The plan and
  blueprint are regenerated from the seed and cached (see "The plan cache"), so
  **`Site.PLANNER_VERSION` must be bumped by any change that would alter an
  existing seed's dungeon.** A mismatch is logged, because parts of a dungeon
  not yet generated would no longer match the parts that were.
- Traps come from their own dice (`Dice.of(seed, index, 0x7EA95)`), so tuning
  them never moves a wall.
- **Spacing is config, not data:** `ConfiguredSpread` extends vanilla's
  `RandomSpreadStructurePlacement`, because that is the only type `/locate`
  searches. It overrides `spacing()`, `separation()` and
  `getPotentialStructureChunk`. The defaults are 36/16. Dungeon Crawl uses
  32/12, but a CrawlSpace dungeon is up to 15 chunks across, and below
  separation 16 two can overlap. The config is `config/crawlspace-server.toml`;
  NeoForge 21.x keeps server configs there, not per world.
- **The structure places in the LAST step (`top_layer_modification`).**
  Sable's rule: ours is the cutter, never the cut. Mineshafts, ores, springs
  and other structures are all laid first, and the dungeon carves through
  them. That also keeps springs out of its walls. Snow settles on the tower
  afterwards, which is right.
- **...but neighbours spill.** A chunk decorated later puts features a few
  blocks into its neighbours, including a dungeon already built there.
  `/crawlspace breaches` found 0.3–1% of the shell replaced by tuff, gravel,
  clay, moss, granite, water and ore on three fresh dungeons. **`Restamp`**
  puts each new chunk of a dungeon right once, the tick after it loads: every
  blueprint block that differs is set again. A chunk only loads as full once
  every neighbour has finished its features, so nothing spills in afterwards.
  Three more fresh dungeons on the rig audited at 0, one of them 16 blocks
  from a mineshaft.
- Biomes are Dungeon Crawl's list (`#crawlspace:has_structure/dungeon`), plus
  mushroom fields, mangroves, cherry groves and the pale garden. No ocean, river
  or deep lowland.
- **Planning runs on worldgen threads.** The planner is pure and allocates its
  own state. Its only statics are diagnostics, and those are concurrent.

### The plan cache never blocks the server (2026-11-02)

ZARP measured "Can't keep up" stalls of up to 55 s, and its audit found this:
`Site`'s cache was a synchronized LRU of six, and **the plan and blueprint
were built inside the lock** (about 140 ms + 150 ms each on an idle desktop;
43 s once under load on Vivo). The server thread took that lock many times a
tick (protection, triggers, restamping), so it waited whenever a worldgen
thread was building any dungeon, and after a restart, or once a seventh
dungeon was touched, it replanned a whole dungeon itself.

- **One `CompletableFuture` per dungeon** in a `ConcurrentHashMap` keyed by
  the `Site` record. The first asker builds; later askers wait on that future
  only. No lock is held while anything is built.
- **`Site.ready()` is the server thread's door**: it returns the plan or null,
  never blocks, and starts a build on a "CrawlSpace planner" thread if none is
  running. `Dungeons.at` answers only for ready dungeons, so everything that
  goes through it (protection, triggers, events) leaves an unplanned dungeon
  alone for the moment it takes. `Dungeons.any` ignores readiness, for
  operator commands. `Site.built()` blocks, for worldgen and commands.
- **Eviction never takes a dungeon in use:** finished slots unused for 60 s
  go, oldest first, down to eight. About 7.6 MB each for six levels.
- A failed plan is kept (it is deterministic) rather than retried every tick.
- `Restamp` waits for a dungeon to be ready (up to about a minute) and spends
  3 ms a tick, not four chunks. `Builds` stops a slice after 15 ms.
- `/crawlspace build` reads the ground from loaded chunks only (the generator's
  estimate elsewhere) and plans on a worker; it used to load up to 15x15 chunks.
- `Site.fit` skips level counts that cannot fit whatever the ground does, so
  fewer plans are thrown away. Same answers.
- **What `/locate` costs: one fit, with the server waiting.** Vanilla's
  presence check (`StructureCheck.canCreateStructure`) only asks whether
  `findGenerationPoint` returns a stub, and the fit is in the stub's piece
  generator, so most candidates cost a biome lookup. But a candidate in a chunk
  never generated comes back `CHUNK_LOAD_NEEDED`, and `getStructureGeneratingAt`
  then generates that chunk to `STRUCTURE_STARTS` on a worldgen thread while the
  server thread waits: one plan, up to five if levels are dropped, and the
  blueprint (`DungeonPiece`'s box needs `buriedTop`). Read in the 21.11.42
  sources. Not changed: a conservative box would make `Dungeons.at` claim the
  ground above every dungeon.

## Hints (Sable, 2026-10-06)

With LegendQuest, secret walls blend in, because its perception rolls are
meant to find them. Without it, `play.hints` (AUTO, ALWAYS, NEVER) turns tells
on:
- **Secret walls** use a related block that is in the theme's palette but not
  in its wall mix (chiseled among plain, cracked among mossy).
- **Dust**, sent only to the player within 9 blocks, about once a second:
  **red** over an unsprung trap, **green** at an unopened secret wall and over
  a treasure room's hoard.

Hints show however the player moves. Only traps need a foot on the ground.
The first version returned early for any airborne player, so a flying
creative tester saw nothing.

## Traps you can see (Sable, 2026-10-07)

Sable's rule: without LegendQuest, plates and wires you can see, with decoys,
and the particles pick out the real ones. With LegendQuest, the plate or wire
appears when you pass the check. Breaking it is a disarm attempt that can set
it off.

- **The blueprint carries the look.** `TRAP_PLATE` or `TRAP_WIRE` sits on a
  trap's cell: a plate in rooms, mostly wire in corridors. `DECOY_PLATE` or
  `DECOY_WIRE` sits on a `Trigger.Kind.DECOY` cell, about one per trap, kept
  off doorways and stairs and 2 cells from any trigger. All of it comes from
  its own `Dice` stream, so adding it moved nothing else in a dungeon.
- **Visibility is decided at placement.** `Palettes` builds a real trap's part
  as its plate only when no perception provider is registered
  (`CrawlConfig.trapsVisible()`), and as air otherwise. Decoys always show.
  A trap that lands on a corridor step's stair moves to the nearest clear
  flat cell within three (`Blueprinter.flatSpot`), or is left out, so every
  trap can be seen. Before this, 22 of 987 stayed hidden.
- **Revealed for everyone.** When a player notices a trap, `Triggers.reveal`
  places its plate or wire in the world. It is a real block, not a per-player
  fake, so breaking it is an ordinary block event, and a party can point it
  out to each other.
- **Breaking is a disarm attempt** (`Triggers.onBreak`): the block goes with
  no drop, then it is the perception mod's roll, or `play.disarmChance` (0.75)
  without one. A failure springs the trap and says "You set it off!". Sneak
  using the plate does the same. Breaking a decoy drops it and says "it was a
  decoy". Creative players break things as normal.
- `Dresser` keeps props, rugs and mine frames off plates. The new test
  `trapsAndDecoysHaveTheirPlates` caught both overwrites.

## Puzzle rooms (Sable, 2026-10-08)

Sable's brief was a parkour-style maze: the floor off the path looks like
end-portal void, and touching it sends you to a restart block at the centre.
Paths lead to the exits and one to a loot chest. With LegendQuest, an
Athletics check sends you to the block you last touched instead.

- **Chosen after everything else, from its own dice.** `Planner.puzzleRoom`
  runs once pits and second stairs are in. It turns one ROOM into a PUZZLE:
  rectangular, all open floor, 7 to 17 a side, on 45% of levels. Rooms are
  created with their role, so `Room.role` is no longer final, for this one
  change. No wall, room or other role moves. The trap and decoy counts in
  the tests are identical before and after.
- **The maze** (`Blueprinter.maze`) is a depth-first spanning tree over
  every other cell, grown from the centre. Each way in (a room cell beside
  walkable floor outside the room) joins it by the shortest path. The
  deepest remaining dead end gets a HOARD_CHEST, facing back along the
  path. Every other floor cell becomes `Part.VOID` **in place of the floor
  block** (y = floor - 1), with solid below. The end portal's surface then
  sits a quarter-block under the path, so it reads as sunken. Its inside
  shape is below a player standing on the path, so walking the edge is safe.
- **Paths are one wide and walkable: no jumps**, keeping Sable's standing
  rule. Sneaking stops you walking off an edge, as in vanilla.
- **The void is a real `end_portal`** for the look. So `Triggers.onTravel`
  cancels `EntityTravelToDimensionEvent` to the End for anything inside a
  dungeon. A diamond and a pig dropped in stayed in the Overworld (rig,
  2026-10-08). Players are moved by the tick first: a foot in the void, or
  on it if a datapack made it solid, means a check, then a move.
- **Catching yourself:** `Perception.recovers` is a default method (false),
  so older providers still compile and run. LegendQuest answers with an
  Athletics (STR) roll against 10 + level and always shows it. A pass goes
  to `LAST_SAFE`, the last path block stood on, if within 3. Otherwise the
  player goes to the room's `Trigger.Kind.PUZZLE` (the restart block).
  `/crawlspace perception always|never` drives this too.
- Dressing, monsters, traps and decoys stay out of puzzle rooms.
- **Tests:** `puzzleRoomsAreSolvable` walks every puzzle room from its restart
  block over path cells only, in 40 dungeons of 6 levels (66 rooms): every
  way in is reached, and the chest stands beside a reached cell.
  `noticesACutOffPuzzleDoor` voids one doorway's first step and expects
  that walk to complain, which proves it can fail. The reachability walk
  treats the void as a wall.
- Seen on the rig: the maze, the void, the restart block and the chest. A
  LegendQuest roll against 14 failed and went to the centre. The stand-in
  `always` caught and `never` went to the centre.
- `PLANNER_VERSION` is 5: puzzle rooms change what a seed builds.

**Harder with depth (Sable, 2026-10-08: "i dont mind jumps in the puzzle
room").** Jumps are allowed **inside puzzle rooms only**; everywhere else,
nothing needs one. Each room picks, from its own dice:
- **Leap of faith,** from level 3 (35%). Every floor cell shows `VOID` one
  block lower (f-2) over a floor at f-3. Path cells are `PATH_HIDDEN`, a
  barrier at f-1, and the rest are explicit air. Thrown items that miss come
  back: `onTravel` moves an `ItemEntity` that hits the void to its thrower.
  On the rig a diamond stayed on the path and an emerald returned. It needs
  the two layers below the room free (`roomFree`), else it is a plain maze.
- **Otherwise a maze,** with three hazards placed with odds that rise with
  depth (all zero on level 1). A **gap**: a tree edge's middle cell made
  void, so a straight one-block jump. A **`CRUMBLE`** block: stone brick,
  cracked, cobblestone, gone at 5 ticks a stage, re-formed 100 ticks later,
  so a room can never be left unsolvable. A **`DRIPLEAF`**: a big dripleaf
  on moss, vanilla's tilt. The centre and its four neighbours, the ways in,
  the chest and the cells beside it are never hazards. A gap beside the
  chest left nowhere to stand to open it, and the test caught that.
- **"Fallen" in a puzzle room** means below the path layer inside its bounds
  (the PUZZLE trigger's targets), or inside a void block. That rule covers
  crumbled holes, tipped dripleaf and the leap's open air. Standing *on* the
  void counts only where a datapack made it solid.
- **The maze void is sunk a block** (air at f-1, `VOID` at f-2, floor at
  f-3, and floor under every path block at f-2), where the two layers below
  the room are free. With the void in the floor layer, a player at a path's
  edge had their *centre* over the next column, and the check sent them
  back: Sable could not cross a room, though the leap of faith, whose void
  was already sunk, was fine. On the rig, standing with the centre 0.1 over
  the void column now holds, and stepping off still sends you to the centre.
  Where there is no room below, the void keeps the floor layer.
- `LAST_SAFE` is now recorded anywhere in a dungeon: the last block stood on
  whose floor is not void, air, crumble, dripleaf or a pit tile.

## Pit traps (Sable, 2026-10-08)

Stone brick that cracks and crumbles in a few steps, then is gone, over
dripstone spikes; with LegendQuest, a check to jump clear.

- **From the trap list, not the planner.** In `Blueprinter.triggers`, a trap
  on room floor becomes a pit half the time (`PIT_CHANCE`, own dice), if it
  fits. The 5x5 round it must be flat floor of one room, with nothing of the
  dungeon's in the six layers below. Otherwise it stays darts or gas. Tests:
  934 plate traps plus 53 pits, the same 987 in total as before.
- **The pit** has 9 `PIT_TILE`s at f-1, air at f-2 and f-3, `STALAGMITE` at
  f-4 on floor at f-5, and a 5x5 ring of wall from f-5 to f-2. The leak test
  proves it sealed. **Four deep, not three:** from three, the spikes cost 1
  health on the rig, and from four, 4 (two hearts).
- **Triggers:** a `PIT` at the middle, whose targets are the nine tiles, and
  a `PIT_EDGE` on each outer tile, pointing at the middle. Stepping on any
  tile fires it. Only the middle is a trap, for hints and noticing. Disarm
  by sneak-using a tile: success wedges it safe, failure sets it off.
- **Collapse** (`Crumbles`, 3 ticks a stage, never re-formed). Anyone on the
  patch may `recovers` back to `LAST_SAFE`; the rig showed "always" working.
  Forty ticks later a ladder goes up the north wall, so nobody is stuck: no
  jump is needed to get out.
- `Crumbles` is an in-memory scheduler, also used for the puzzle blocks, with
  `later(...)` for delayed jobs. A restart leaves a crumble at whatever stage
  it had reached.

## Portcullises (Sable, 2026-10-09)

Two kinds, both in the blueprint layer on their own dice, so neither moves a
wall. `PLANNER_VERSION` 6.

- **Keyed lock.** On half the levels that have a lock (`Blueprinter.keyLock`,
  `KEY_LOCK_CHANCE`), the locked doorway is iron bars (`Part.PORTCULLIS`)
  instead of an iron door. The KEY room then holds a `KEY_CHEST`, not a
  lever: the supplies loot table plus the key in slot 13 (`Keys`). The key
  is a tripwire hook with a name, lore, glint and a `crawlspace_key` tag in
  `custom_data`, `"x,y,z/level"`. The tag opens the bars, so a hook renamed
  on an anvil opens nothing. Using the bars (`Trigger.Kind.PORTCULLIS`, on
  the lower bar) with the right key spends it and raises them bottom-first.
  A key for another level says which; with none, it says the key is in a
  chest on this level. The lock is still on the loop, so a lost key costs a
  shortcut, never the way down.
- **Drops behind you** (from level 2, 40%). Over an ARCH into a ROOM, HALL,
  GUARD or LAIR with at least two doorways, so it bars the way back and
  never the way on. Its trigger (`PORTCULLIS_TRAP`, a trap for notice, hints
  and disarm) is the floor two cells in. It fires only when you walk *in*:
  `Triggers.PREV` holds where the feet were last look, and the drop needs
  them to have been nearer the arch. The archway is `PORTCULLIS_GAP` (air
  until it falls), and the floor under it is a `PORTCULLIS_SILL`, the tell
  (`floor_inlay` with hints on, otherwise the corridor floor). A `WINCH`
  lever inside raises it, and so does a timer after 2 minutes. Anyone in
  the arch is pushed into the room, never into the bars. Dropped bars are
  protected; raised, there is nothing to protect.
- **Seen on the rig (seed 6, level 2, 2026-10-09):**
  - Walked out through the arch: the bars stayed up.
  - Walked in: they dropped, with "Clang! A portcullis slams down behind
    you. A winch in this room raises it."
  - Using the bars said "It will not budge. Somewhere in the room, a winch
    raises it."
  - The winch raised them.
  - At the keyed portcullis with no key: "Locked. Its key is in a chest
    somewhere on this level."
  - The key chest held `crawlspace_key: "5000,47,5006/1"`. With that key:
    "The key turns. The portcullis grinds up.", the bars rose bottom-first,
    and the key was spent.
- **Testing aid:** `/crawlspace goto <level> portcullis|droptrap|winch`.
  `droptrap` stands you two outside the arch, facing in.
- The hall's aisle carpet used to lay itself over a winch. It now breaks
  round reserved cells.
- **Rig gotchas:** RCON `tp ... facing` did not move the client's pitch, so
  use explicit yaw and pitch. Clear the inventory before clicking, or a
  right-click places a block. Action-bar text is not in the client log, so
  screenshot it.

## One-way doors (2026-10-09)

A **shortcut back** (Dormans' "hidden shortcut"; Dark Souls' unlocked gate).
In `LevelPlanner.addShortcuts`, a shortcut between rooms at different hop
counts from the entry may be `LinkKind.ONEWAY` (`ONEWAY_CHANCE`, 0.35). The
link is oriented so `a` is the room further from the entry. Its `doorA`
becomes `Cell.DOOR_ONEWAY`, an iron door (`ONEWAY_LOWER`/`UPPER`), and
`Blueprinter.onewayLevers` puts a floor lever (`Trigger.Kind.ONEWAY`) just
inside room `a`, beside the doorway. From the near side the door says "It
will not open from this side."; the lever says "The iron door swings open: a
way back."
- `PlanCheck`'s without-locks walk treats it like the locked door: the exit
  and the lever must be reachable without it.
- A puzzle room is never a one-way door's far room, since its lever would
  stand on the maze.
- **Seen on the rig** (seed 14, level 1): closed from the near side and
  using it changed nothing; the lever opened it.
- Test: `onewayDoorsOpenFromTheFarSide` (each lever is in its door's own
  room; more than 15 in 30 dungeons).
- **Two old bugs the new layouts brought out**, both now fixed and tested:
  - A second stair added after the traps could put its railing over a trap
    plate. Traps within 2 of a stair or pit are now dropped.
  - The railing round a stair hole checked that it left the whole room
    reachable, but not its doorways, and it once railed a small treasure
    room off from its own door. Doorways are now checked too.
- The dressing walker in `BlueprintTest` now passes through levers, which
  have no collision, as in the game.

## Windows (foreshadowing, 2026-10-09)

`Blueprinter.windows`, after the dressing, on its own dice (`WINDOW_CHANCE`
0.65 per room). Where a corridor passes exactly three cells from a LAIR,
TREASURE, KEY or SHRINE room, the two wall cells between them become
`WINDOW_BARS` at eye level (f+1): one or two wide.
- **Conditions:** straight wall either side, the room and corridor floors
  at the same height, and no doorway, stair or pit within two of either end.
- **The cells in front, at eye level,** must be clear or hold only something
  hung on the wall, which comes down: a banner on a wall that is now bars
  would float.
- **They are rare**, about one level in four: corridors seldom hug a room at
  exactly three. A thicker wall would make a tunnel of bars through natural
  rock, so rare stays.
- **Tested:** `windowsSeeThrough` checks every bar has air on both sides in a
  straight line, and that 30 dungeons have more than 30 bars.
- **Seen on the rig** (seed 9, level 1, `goto 1 window`): the room's
  furniture shows through.

## The finale arena (Sable, 2026-10-09)

The reason to reach the bottom. On the bottom level, the LAIR becomes a
sunken arena (`Blueprinter.arenaPlan` / `arena`), after Warhammer Quest's
objective rooms (the Fighting Pit).
- **Shape.** Room cells with the whole 5x5 round them in the room are the
  pit; the rest is a gallery two cells wide at the doorways' height. The pit
  floor is `ARENA_DEPTH` (5) lower, so the arena stands eleven high. Under
  the gallery is solid wall down to the pit floor.
- **Flights.** Two straight flights of five `STEP`s, each facing back up on
  solid fill, from opposite edges where they fit, else one. A lair with a
  pillar or pool in the pit, a pit under 25 cells, or no room for a flight
  stays a plain lair: 23 of 40 four-level dungeons got one.
- **No railing.** The lair's furniture lines the gallery's outer ring, so a
  railing on the inner ring closed the gallery off (the dressing test caught
  it). The fall is five blocks, about a heart, and sneaking stops it.
- **Contents.** A second hoard chest goes at the pit cell furthest from the
  flights (with a TREASURE trigger), and a chandelier hangs over the middle.
  The boss and its followers stand in the pit: on the first rig run the boss
  woke on the gallery, beside the player.
- **Order.** The pit is settled before the triggers (`Blueprint.markArena`),
  so `clearAround` and `flatSpot` keep traps, decoys and winches off it. Before
  that, the pit erased a winch and a decoy placed there. The dressing runs as
  usual and its props in the pit are cleared with it.
- **Deeper.** The blueprint and the site's lowest block reach `BELOW` (10)
  under the bottom level's floor, not 4, and `Site.fit` keeps that clear of
  bedrock.
- **Tested:** `finaleArenasCanBeWalkedInto` walks from the gallery to the pit
  floor, climbing only by stairs.
- **Testing aid:** `/crawlspace goto <bottom level> arena` stands you on the
  gallery's inner corner.
- **Seen on the rig** (seed 4, two levels): the pit, both flights, and the
  furniture round the gallery. With the boss moved into the pit, three of its
  group were still there 8 s after waking, and the rest, the Bone Warden
  among them, had climbed a flight and reached the player on the gallery. They
  hunt; the pit is where they start, not a cage.

## Rooms you can only fall into (2026-10-09)

`Planner.pitRoom`, after `extraRoutes`, on its own dice (`PIT_ROOM_CHANCE`
0.6 per pair of levels). A room with a single door on the lower level (not
entry, exit, key, secret, lair or puzzle) gets a 3x3 pit above it from a
room on the upper level, with a pool to land in. Its one door becomes a
one-way door with the lever inside. From the corridor it is an iron door that
will not open, and from inside it is the way out (Shattered Pixel Dungeon's
pit room).
- The pool needs only a ring of floor round it below; the pit above needs a
  5x5 to walk round it. Kept only if both levels still pass the check.
- **The one-way door may be either end of a link** (`Planner.onewayRoom`:
  whichever door cell is `DOOR_ONEWAY`). A branch child's door is its
  `doorB`. Where the pool comes down by the door, the lever goes on the
  room's nearest floor.
- **Test:** `pitRoomsAreReachedFromAbove`, 7 in 40 four-level dungeons.
- **Seen on the rig** (seed 48, two levels): dropped 13 blocks through the
  pit into the shrine's pool. Its door was shut from outside, the lever was
  two blocks from the landing, and it opened the door: "The iron door swings
  open: a way back."
- **Rig gotchas:**
  - `/crawlspace info`'s first line, with the tower position, is not in the
    client log. The tower is 6 blocks south of where the build was made.
  - `goto` answers for the dungeon you are standing in, so a wrong
    teleport sends it to another dungeon.

## Lootr: per-player loot (Sable, 2026-10-09: "no need to re-invent the wheel")

Per-player loot is Lootr's job, and CrawlSpace works with it rather than
doing its own. Lootr takes over every container that has a loot table, and
CrawlSpace's chests and barrels are placed with one, never pre-filled.
- **The key chest has no loot table**, only the key, so Lootr leaves it a
  plain chest that everyone shares: one key, one portcullis.
- **`Restamp` touches only the shell and the open air, never the dressing,**
  so a chest another mod has made its own is not put back.
- **Seen on the rig (1.21.11, Lootr 1.21.11-1.20.34.104):**
  - Command-built: treasure chests became `lootr:lootr_chest`, and the key
    room's chest stayed `minecraft:chest` with the key.
  - A freshly generated dungeon: chests became Lootr chests, guard and lair
    barrels `lootr:lootr_barrel`, and `/crawlspace breaches` read 0.
- Lootr has NeoForge builds for 1.21.11, 26.1.2, 26.2 and 26.3.

## Elites, bosses and powers (Sable, 2026-10-09)

**`neoforge/Powers`**, after ZombieMod's design (abilities that run beside a
mob's own AI, kept on the mob as tags and picked up again on
`EntityJoinLevelEvent`). It copies the pattern, not the code, and has no
dependency: CrawlSpace works alone.
- **Elites:** a room's ordinary monster may roll one affix, or two from level
  4 down (`eliteChance`: 5% plus 3.5% a level, at most 30%, at most two a
  room). The affixes are Venomous, Frenzied, Armoured, Hulking, Blinking,
  Burning, Splitting and Vampiric. The prefix goes in the nameplate
  ("Vampiric Burning Skeleton"), coloured by the affix, or light purple for
  two. Elites get +25% health, drop two items from their depth's chest loot
  and give 12 XP; bosses give 60.
- **Bosses:** each theme has a list, and a lair takes one by
  `Dice(seed, level, 0xB055)`. Every boss enrages at half health: faster,
  harder hits, a roar, "X is enraged!", and a summoner calls a burst.
  - **The Brood Queen** (Caverns): a silverfish at scale 5, speed x0.45,
    births silverfish. Two blocks wide, so she cannot leave her lair through
    a door.
  - **The Gnawing Mite** (Old Mines): an endermite at scale 4 that blinks to
    you and sheds endermites.
  - **The Wardling Matriarch** (Deep Halls): a warden at 0.6 with at most
    three Wardlings at 0.4. Woken, they are angered at the nearest player,
    because wardens are blind and a still player is silent to them. Sonic
    boom damage is scaled by size squared: it is fixed in vanilla, so a
    Wardling's would otherwise hit as hard as a warden's. The `DIG_COOLDOWN`
    memory is renewed so they never dig back into the ground.
  - **Measured:** at damage 10 and 5 the pack took 200 health in 20 s; at 6
    and 3 with three Wardlings, a still player in iron lost about 3 a second.
  - A datapack `"boss"` still replaces a theme's list with one boss.
- **Dungeon monsters never change blocks** (`EntityMobGriefingEvent`), except
  creepers, whose blasts the explosion filter handles. A silverfish merging
  into a wall would vanish into it and swap a protected block for infested
  stone. On the rig, after the Queen and her brood had roamed the arena, no
  infested stone was found.
- **ZombieMod** (its session, 2026-10-09):
  - A direct `Mob.finalizeSpawn` call fires no NeoForge event, and
    ZombieMod rolls its types only in `FinalizeSpawnEvent`.
  - So a room's ordinary monsters now go through
    `EventHooks.finalizeMobSpawn`, and ZombieMod (or any mod) may make them
    its own; one that comes back named is not made an elite too.
  - Bosses, their packs, minions and splits keep the direct call and carry
    `zombiemod.noroll` (`Powers.NOROLL`), ZombieMod's generic opt-out tag.
  - Mobs' tags are `getTags()` on 1.21.11 and `entityTags()` on 26.1+.
- **Bosses notice you from 40 blocks.** An endermite's own 16 left the Gnawing
  Mite blind to a player across a big room.
- **`/crawlspace summon boss <theme> [which]` and `/crawlspace summon elite
  [depth]`** make one where you stand, to try them out.

## Feelings (2026-10-09)

A level's mood (Shattered Pixel Dungeon's level feelings), `plan/Feeling`,
chosen in `Planner` **before** the level is planned, from its own dice
(`Dice(seed, level, 0xFEE1)`), because some feelings change the plan:
- **HOLLOW:** up to two secret rooms at 0.8, not one at 0.45, plus a shortcut
  more, with secret shortcuts at 0.6, not 0.25.
- **DAMP:** pools in ROOM, GUARD and TREASURE rooms too, at 0.85.
- **DARK:** lanterns only at the stairs (and the lair), and loot a tier
  better (`Site.afterPlace`).
- **CROWDED:** encounters 0.3 likelier and two monsters more.
- **TRAPPED:** twice the traps, up to 24.
- **HUNTED:** a hunter (below).

Never the first level; from the second, `Feeling.chance` is 0.3 plus 0.05 a
level, up to 0.55.
- **Arrival:** the first time a player reaches a level this session,
  `Arrivals` sends a title, "Level 3: Sunken Halls", with the feeling's
  message as subtitle. `/crawlspace info` lists each level's feeling.
- **The hunter** (`Bestiary.hunter`):
  - Let loose on a HUNTED level's first arrival, ever, recorded in
    `CrawlState` under a marker key no block uses.
  - It is one of the theme's monsters as a two-affix elite, renamed "...
    Hunter" in dark red, scale 1.35, double health, follow range 96.
  - It appears on clear floor in the room furthest from the player. A room's
    middle can be a stairwell or pillar, and on the rig two hunters spawned
    there were never seen again.
  - **It stalks** (`Powers.stalk`, every 20 s). More than 32 blocks from
    anyone on its level, it moves out of sight to the room nearest them (at
    least 14 away, and at least 16 closer than it was) and roars there, so it
    is heard coming and from where. Left to its own pathfinding, a hunter 81
    blocks off through winding corridors drifted further away. With stalking,
    it reached the player within about 30 s.
- **Measured over 360 levels (`feelingsChangeTheirLevels`):**
  - Hollow: 2.7 secret doors a level, against 1.0 for none.
  - Trapped: 12.9 traps, against 5.1.
  - Damp: 268 pool cells, against 32.
  - Dark: no lantern away from the stairs.
  - Every feeling turned up at least 18 times.
- `PLANNER_VERSION` 7.

## More traps (2026-10-10)

`plan/TrapKind` is a weighted list by depth (`TrapKind.roll`):

| Trap | From level | Weight |
|---|---|---|
| darts | 1 | 4 |
| gas | 3 | 3 |
| alarm | 2 | 2 |
| webs | 2 | 2 |
| rockfall | 3 | 2 |
| frost | 3 | 1 |
| fire | 4 | 1 |
| ambush | 4 | 1 |

Each new kind is a `Trigger.Kind` of the same name, a trap like the others:
it has a plate or wire and decoys, and is hinted, noticed and disarmed, and a
disarm names it ("You disarm the web trap."). Their effects are in
`Triggers.spring`.
- **Alarm:** a bell, and every sleeping encounter on that level within 24
  wakes, its monsters set on you.
- **Webs:** cobwebs in the 3x3 round you, plus slowness.
- **Rockfall:** pointed dripstone, as falling blocks with no item drop, from
  the ceiling over you and some of the cells round you.
- **Frost:** `setTicksFrozen` past the freeze threshold, slowness and
  snowflakes.
- **Fire:** you are set alight and fire is put on the floor round you.
- **Ambush:** `Bestiary.ambush`, two or three of the level's monsters a few
  blocks off on standable floor, through the spawn event, set on you.

Seen on the rig: webs placed 10 cobwebs, frost froze the player for 208
ticks, fire lit the player and 4 floor blocks, the ambush brought 2 monsters
and the alarm woke 6. `/crawlspace trap <kind>` springs one where you stand
in a dungeon. `PLANNER_VERSION` 8.

## Puzzle blessings and spawners that burn out (2026-10-10)

- **Blessings** (Hypixel's Catacombs). Opening a puzzle room's hoard chest
  (`Part.HOARD_CHEST` in a PUZZLE room) gives one of Strength, Regeneration,
  Haste, Speed, Resistance or Jump Boost for six minutes, named on the action
  bar. Once per player per room, held in memory. Seen on the rig (seed 1,
  level 1): Haste at about six minutes, from opening the hoard.
- **Spawners burn out** at `play.spawnerUses` (24; 0 means never). A dungeon
  spawner counts what it makes on its block entity's persistent data, via
  `FinalizeSpawnEvent.getSpawner()`. At the cap it becomes mossy cobblestone
  in a puff of smoke, with "The spawner sputters and burns out." Its mobs are
  tagged as the dungeon's own. Seen on the rig with the cap at 3: three
  zombies, then cobblestone.
- **Rig gotcha:** a test spawner in a lit room spawns nothing. Give it
  `custom_spawn_rules` with light limits [0,15].

## The dungeon clock (Sable's Warhammer Quest power phase, 2026-10-10)

**`neoforge/Clock`.** Every `play.eventSeconds` (45; 0 turns events off),
each level with a survival player on it rolls a d6; on a 1, an event.
Fighting is noise: for 15 s after a player on that level hurts or is hurt
(`LivingIncomingDamageEvent`), a 2 counts too. There is no visible clock; each
event says what it is as it happens.

| Event | Weight | From level | What happens |
|---|---|---|---|
| band | 4 | 1 | 2 or 3 of the level's monsters (maybe an elite) in the nearest room at least 16 blocks from everyone, set on a player. They growl, and "Footsteps, to the south-west, coming closer." |
| spoor | 3 | 1 | a growl or rattle from such a room, and "Something moves in the dark, to the ...". |
| dark | 2 | 2 | Darkness for 20 s on everyone on the level. |
| swarm | 2 | 2 | 4 to 6 silverfish, or endermites from level 3, round one player. |
| curse | 1 | 3 | Weakness and mining fatigue for a minute: "A voice in the stone: 'Trespasser.'" |
| knight | 1 | 1 | Strength for 90 s and a warning. |
| stranger | 1 | 2 | a wandering trader, "the Stranger", who leaves after 3 minutes. |
| rocks | 1 | 3 | the rockfall trap on one player. |
| glint | 1 | 1 | one item from the level's chest loot at a player's feet. |

- No monster events on peaceful.
- Directions are compass points from the player's position.
- `/crawlspace event <name>` fires one where you stand.
- **Seen on the rig:**
  - Each event fired by command:
    - the band put two monsters 16 to 40 blocks off;
    - the swarm brought three, and the stranger one trader;
    - the dark, curse and knight effects applied;
    - the glint dropped a Tide Armor Trim;
    - the spoor and stranger messages read correctly.
  - With the clock at 5 s for 90 s, a band came on its own.
- **From the deck, not built:** Lost and Change of Plan (Sable: skip them),
  and the linked key events (the dying Dwarf's key and the portcullis). Those
  would need the planner to hold a key back for the deck.

## Vaults: take one of three (2026-10-10)

Brogue's reward rooms; Pixel Dungeon's crystal choice. `Blueprinter.vault`:
a TREASURE room from level 2, at `VAULT_CHANCE` (0.4) on its own dice, gets
three `PEDESTAL`s (chiseled stone bricks, the `pedestal` role) two apart
along one wall, away from doorways. Each is a `Trigger.Kind.VAULT` whose
targets are all three, the first being the group's.
- **`neoforge/Vaults`:**
  - The first time anyone comes within 10 blocks, an `item_display` appears
    over each pedestal (`getSlot(0).set`, since its setters are private). The
    items are three different ones from the chest loot a tier above the
    level's, gear before handfuls, made up with gems if short.
  - Using a pedestal gives its item and cages the other two in iron bars,
    their items still showing. One choice per vault, shared.
  - The state is kept in `CrawlState` under marker keys 200 and 201 above
    the first pedestal.
  - A cage over a pedestal is protected.
- **Seen on the rig** (seed 2, level 2): three items appeared. Taking the
  middle gave an enchanted, trimmed iron helmet; two cages of bars closed;
  using it again said "The cages hold. The choice was made."
- `goto <level> vault`. `PLANNER_VERSION` 9.
- **Rig gotcha:** a test player killed in one script sits on the death screen
  and makes every later teleport a silent no-op. Check health first, and
  click Respawn at (640,343).

## Ice boards (Hypixel's Ice Fill, 2026-10-10)

A puzzle room from level 2 is an ice board instead of a maze at `ICE_CHANCE`
(0.3), on its own dice (`Dice(seed, level, room, 0x1CE)`), so the rooms that
stay mazes are unchanged.
- **The board** (`Blueprinter.iceBoard`) is a square of `ICE_TILE` at f-1,
  two in from every edge (see "Harder since" below). The
  room is otherwise plain floor.
- **The trigger,** `Trigger.Kind.ICE_BOARD` at the centre, f+2: its first
  target is where the hoard appears, the rest are the tiles.
- **`neoforge/IceBoards`:**
  - A tile stepped on turns to packed ice.
  - Stepping on one twice cracks the board back to ice, but **the tile you
    are on counts as your new start.** Without that, on the rig, a perfect
    walk after a reset fell one short.
  - Every tile packed: a chest (loot a tier up) appears beyond the board,
    with a blessing.
  - Progress is held in memory.
- **Test:** `iceBoardsCanBeSolved` searches every size used (all 5x4 in 40
  dungeons) and proves it can be crossed once from every tile.
  `puzzleRoomsAreSolvable` skips ice rooms.
- **Harder since 2026-10-15** (Sable: "too easy", walked in rows): the board
  is 7 square (5 in a small room) with 3 pillars (1 on a 5) inside the edge,
  from `Dice(seed, level, room, 0x1CE5)`. A pillar set is kept only if it
  leaves the two tile colours within one of each other and
  `Blueprinter.iceCrossable` (depth first, Warnsdorff, a step budget) finds a
  crossing from an edge tile; otherwise no pillars. `IceBoards` now cracks the
  board back on a step not beside the last tile, and on stepping off it. While
  anyone is on an unsolved board a theme monster with knockback comes every
  140-260 ticks, at most 3 about. The test now checks every board built
  against `iceCrossable`, and that most are 7 across.
- **Seen on the rig** (seed 4, level 2): two tiles packed; the repeat reset
  the board, leaving 1 (your start); a snake packed all 20; the chest
  appeared; Speed was given.
- **Rig gotcha:** a command-built dungeon over a worldgen one loses to it in
  `Dungeons.at`, so its triggers are not the ones read. `/crawlspace info`
  saying "level 4" of a 2-level build was the giveaway. Build at least 300
  blocks from `/locate structure crawlspace:dungeon`.

## Ordered kills (Hypixel's Higher or Lower, 2026-10-10)

A GUARD room from level 2 wakes as `Trigger.Kind.ORDERED` instead of
`ENCOUNTER` at `ORDERED_CHANCE` (0.3), on its own dice
(`Dice(seed, level, room, 0x0DE5)`), with 3 or 4 monsters.
- `Powers.number` names each "I: Zombie" and so on, and tags its group (the
  trigger's position) and number. The room says "Numerals burn on their
  brows. Kill them in order: I to IV."
- **`Powers.ordered`, on death:** killed while a lower number lives, it rises
  again where it fell, set on the killer, with "Out of order! II rises again.
  Kill I first." The last of the group opens a chest, with loot a tier up,
  at the room's middle (the trigger's position, one down), with a blessing.
  The chest is logged.
- **Seen on the rig** (seed 1, level 2): four numbered monsters; killing II
  first brought II back; I to IV in order put a chest of
  `crawlspace:chests/tier2` in the room's middle. The room's floor was 5
  below the stairs' landing, so search by the logged position.
- `PLANNER_VERSION` 11. 12 is shrine altars and the rumour lectern.

## Objective rooms, quick exits, replay tablets (Sable's rulings, 2026-10-12)

**Objective rooms** (`Blueprinter.objective`, `neoforge/ObjectiveRooms`).
On each level between the top and the bottom, half the time
(`LevelPlanner.OBJECTIVE_CHANCE`; a showcase always, each placed one taking
the next type), the planner keeps a loop slot for it: `Role.OBJECTIVE` ('O').
- **Its room** is a rectangle, 15 to 19 across before the theme's scale and
  never under 15 after it. It is planned as one (Sable, 2026-10-12): it used
  to take the level's biggest plain rectangle, which only 16 dungeons in 40
  had. A pit in a cross-shaped room cut its arms apart, hence rectangles.
- **Clearing** still removes encounters, decoys and traps. It leaves a
  one-way door's lever alone, with its trigger.
- **A showcase's level 1** also plans a plain 15×15 rectangle kept open (no
  pool or pillars, `Room.open`), and a showcase picks its roomiest puzzle
  candidate: the objective rooms had taken every rectangle a teleport maze
  could fit in.
- **Clearing** goes to each cell's own ceiling. One height for the whole room
  cut through lower ceilings into the world.
- **The five rooms and their jobs** (the easiest from the Adventure Book;
  `Trigger.Kind.OBJECTIVE`, target 0 the type, 1 the exit frame, 2 the job's
  anchor):

| Room | Set piece | Job |
|---|---|---|
| Fighting Pit | a pit 2 deep, a ladder out | drop in; the Pit Champion rises; kill it |
| Firechasm | a 2-wide lava channel, a 3-wide bridge, a dragon head on its plinth | take the relic from its pedestal; drop it in the lava |
| Fountain of Light | a basin with a quartz rim and sea lanterns | break the 4 crying-obsidian stones; each costs 4 health |
| Tomb Chamber | a sarcophagus with candles | use it; the Tomb Lord rises; kill it |
| Idol Chamber | a gold idol with a piglin head | walk in; the Shaman (an evoker) and two vindicators wake; kill the Shaman |

- **Second jobs** (2026-10-12). Each room now rolls one of two jobs
  (`targets[0][1]`; a showcase alternates):

| Room | Second job |
|---|---|
| Fighting Pit | The Pit Guardian waits in the pit, no AI, until a player drops in or strikes it. |
| Firechasm | The Eye-Thief (a pillager) carries "The Dragon's Eye" (a heart of the sea: an eye of ender flew off after strongholds); use the dragon's head with it. If he dies and the eye is lost, he comes again. |
| Fountain of Light | Use its rim for a "Vial of Light" (dragon's breath: inert, one at a time), then pour it into the dry basin (`OBJ_BASIN`, a cauldron beside the exit's spot). The rim is whole, with no corrupted stones. The water is level with the floor, one block below the rim: sunk a block deeper, nobody got out without a block. |
| Tomb Chamber | 20 blows (uses). While it stands, a band of the dead comes every 20 s; the last blow breaks it. |
| Idol Chamber | The Shaman channels, no AI, under a 45 s purple bar. Kill him in time, or he becomes "The Ascended Shaman": a boss bar and three times the health. |

  Seen on the rig: all five done. The Ascended Shaman rose at 50 s, and 4 of
  the dead arrived during the blows. The guardian's wait is unproven: the
  test's `goto` dropped the player straight into the pit.
- **The way out (`EXIT_FRAME`) is air until the job is done** (Sable, 2026-10-12). `complete` builds it lit, and clicks on it in the next two seconds are ignored. It used to stand there from the start and double as the Fountain's hand-in, so a second click carried a player straight to the surface before they saw the chest. It is `mayBeMissing`, so protection never builds it early.
- **Foes** are elites with doubled health. If a started job's foe vanishes
  without dying (Peaceful, lava), the job can be begun again. On the rig, a
  Peaceful switch had left one started for good.
- **The relic** is fire-proof (`DAMAGE_RESISTANT is_fire`). An ordinary item
  burned up in lava within a tick, before the check saw it.
- **Done:** a chest (tier min 5, 3 + level/2) and 1-3 replay tablets, and the
  room's **quick exit** takes its eye. The exit is an end portal frame
  (`Part.EXIT_FRAME`) against a wall; using it puts you on the ground just
  north of the tower (origin, z - REACH - 3, heightmap). Before that, it says
  what the room wants.
- Each room tells its job as you enter. The markers are trigger + 1200
  (started), + 1201 (done), and stone + 1202 (broken).
- **Tested:** `objectiveRoomsAreWhole` checks types, frames and anchors;
  every type turns up, 16 rooms over 40 dungeons.
- **Seen on the rig:**

| Room | Result |
|---|---|
| Pit (seed 8) | champion killed: 1 tablet, frame lit |
| Firechasm (seed 2) | relic in the lava: 2 tablets, frame lit |
| Tomb (seed 7) | Tomb Lord killed: 3 tablets, frame lit; the exit put me on the surface |
| Idol (seed 24) | Shaman killed: 2 tablets, frame lit |
| Fountain (seed 4) | stones present; breaking them by hand was not driven from a script |

**Replay tablets and heroic runs** (`neoforge/Tablets`, `neoforge/Heroic`).
- **A tablet** is a flow pottery sherd named "Replay Tablet", with one boon
  and one bane (`crawlspace_tablet: "BOON:BANE"`) shown in its lore.
- **Reading one** inside a dungeon (using it) stores the traits for that
  dungeon (`traits:<origin>`) and restocks it at once, even with players in
  it, so a party can retry together. Everyone inside is told the traits.
  **The bottom boss's death ends the run** (Sable, 2026-10-12): the boss of
  the bottom level's lair or altar, within 48 blocks, but not a decoy. An
  ordinary restock also clears them; another tablet replaces them.
- **A tablet works in any dungeon**, not only the one it came from: players
  are meant to collect and trade them for good pairings (Sable, 2026-10-12).
- **Boons:**
  - XP: double experience (`LivingExperienceDropEvent`).
  - LOOT: refilled chests a tier up.
  - BLESSED: blessings last 12 minutes.
  - GOLD: monsters drop nuggets, sometimes an ingot.
- **Banes:**
  - TOUGH: ×1.5 health. FIERCE: ×1.5 attack. Both applied once, as a
    monster joins (`crawlspace_heroic` tag).
  - HORDE: a band of half as many again per room.
  - CHAMPIONS: twice the elite chance.
- **`/crawlspace useitem`** fires the item-use event for what is in hand.
- **Seen on the rig:** an XP:TOUGH tablet was read and spent, its room
  refilled, and the skeletons came back at 33 health, not 22. Later, an
  XP:CHAMPIONS tablet from a planned pit room (seed 13), then a boss killed
  at the bottom altar: "The heroic run is won", and the traits were cleared.

## Restocking (Sable's ruling, 2026-10-12)

`neoforge/Restocks`, with `play.restockHours` (12; 0 never), in real time, so
it comes round daily-ish at no fixed hour.
- **When:** a player's first visit starts the clock (`restockAt:<origin>` in
  CrawlState's new value map). When a player is in a dungeon whose time has
  passed, and no one else is inside, it restocks and tells them.
- **Lazy, so unloaded chunks do not matter:**
  - Every encounter trigger (rooms, lairs, decoys, survival, tokens) and
    the cube is un-fired (`CrawlState.unfire`), so each wakes again on
    approach.
  - Mimic and trapped-chest markers (chest + 150) are cleared.
  - The dungeon's epoch counter rises. A chest opened later whose
    `chest:<pos>` epoch is behind is cleared and given its table again
    (`Site.tableFor`, shared with first placement).
- **Left alone:**
  - Lootr's chests and anything not a vanilla chest or barrel.
  - What is done once: vaults, puzzles, seals, the tomb, the altar's count.
    An altar lair's boss, un-fired, sleeps until the next offering.
- **`/crawlspace restock`** forces one where you stand.
- **CrawlState** gained `unfire` and an optional `values` map
  (`Codec.unboundedMap`, `optionalFieldOf`), so older saves load as they were.
- **Seen on the rig** (seed 4):
  - Level 2: 5 of 13 rooms awake became 0 of 13 (6 rooms un-fired in
    all).
  - A chest emptied as if looted got `chests/tier1` back on use, and not
    again in the same epoch.

## Seals gate the finale's altar (Sable's ruling, 2026-10-12)

`neoforge/Seals`. Each level above the bottom that has a true lair gives a
seal when its boss falls; one with no lair but a puzzle gives a seal from the
puzzle's hoard, once; a level with neither owes nothing (`Seals.sources`).
- **A seal** is an echo shard named "Seal of the <theme> (level N)", glinting,
  epic, tagged `Keys.id(site, level)`.
- **The altar** takes no offering until every owed seal is set on it.
  Using it with a seal in hand sets that one: a marker at altar + 900 + level,
  and an item display hangs over the altar. With nothing in hand it says how
  many are set and which levels still owe one. The near-altar hint says how
  many it wants.
- **It can never lock anyone out:**
  - A vault token from this dungeon stands in for a seal (marker at
    altar + 940 + k).
  - After 30 minutes with someone on the bottom level, it takes gold alone,
    and says so. That is six patience markers (altar + 980 + k), one per five
    minutes counted in memory, so a restart loses at most one step.
- Rematches do not need the seals again.
- **Seen on the rig** (showcase): gold on the sealed altar was refused and
  kept. Level 3's boss dropped its seal. The altar took levels 1, 3 and 5,
  refused 2 and 4 (they owe none), hung three seals, and then woke its boss
  on gold. The token stand-in and the patience timer were not exercised on
  the rig.
- **Rig gotcha:** a player standing on a dying boss picks up its drop at
  once, so check the inventory, not the floor.

## Token vaults (Wynncraft; Sable's pick, 2026-10-12)

`Blueprinter.tokenVault`: from level 2, 35% of levels (`Dice(seed, level,
0x70CE7)`; a showcase has one on the first level where it fits).
- **The vault:** a treasure room with exactly one non-secret door (a door or
  an arch). Its doorway becomes a portcullis.
- **The cauldron** (`Part.CAULDRON`, `Trigger.Kind.TOKEN_VAULT`) goes in the
  corridor beside the door, in a nook: wall beyond it, corridor going on
  outward. Placed anywhere else, it stood across a corridor running along the
  wall (seed 5).
- **The carriers:** the level's plain guard room (or, failing one, any room
  with a pack) becomes `Kind.TOKENS`. Its monsters are tagged carriers and
  each drops a Vault Token (`neoforge/Tokens`): a named, glinting trial key
  tagged with `Keys.id(site, level)`, so it opens only its own vault. The
  room says "These guards carry vault tokens."
- **Opening it:** using the cauldron with tokens in hand takes up to what is
  still needed, min(4, the room's pack). The count is kept as CrawlState
  markers at cauldron + 700 + n. Short, it says "2 of 4 tokens"; full,
  `Triggers.raise` lifts the bars.
- **Optional:** it is a bonus, never the way on.
- **Tested:**
  - `tokenVaultsCanBeOpened`: 29 over 40 dungeons, each with bars, a
    cauldron, and enough tokens on its level.
  - `triggersAreWired` counts a vault's bars as wired.
  - On the rig (showcase, level 5): 4 carriers dropped 4 tokens; one use of
    the cauldron took all 4 and the bars rose.

## The gelatinous cube (Sable's D&D night, 2026-10-12)

`Blueprinter.cube`: from level 2, 40% of levels (`Dice(seed, level,
0xC0BE)`; the showcase's level 2) put a `Trigger.Kind.CUBE` on the longest
3-wide corridor of at least 16 cells. Its targets are the corridor's centre
line, `{x, f, z}` per cell.
- **The cube** (`neoforge/Cubes`) wakes once when a survival player comes
  within 20 of its beat. It is a size-5 slime (2.6 blocks, nearly wall to
  wall) with no AI, health 60 + 12/level, named "Gelatinous Cube", and it
  never splits (`MobSplitEvent` is cancelled).
- **It glides.** Each tick it moves 0.05 blocks along the beat and back, set
  by position and never jumping: slimes have no pathfinding, and the plan
  already knows the corridor.
- **The slime is invisible**: its model's solid core hid everything inside.
  What you see is a block display of lime stained glass, scaled to the
  slime, which the prisoners show through. The slime still takes the hits
  and its touch still burns.
- **What it has swallowed:** one or two of the theme's monsters (no AI, no
  gravity, silent, unharmed while held) and item displays (bone, skull, gold,
  a sword). All are moved with it every tick, with `teleport_duration` on the
  displays.
- **Engulfing:** a player inside its box gets Slowness III and "The cube
  engulfs you! Its acid burns."
- **Killed:** the prisoners fall out at half health with their AI back and
  set on the nearest player. The swallowed items drop, along with a tier
  min(5, 2 + level/2) roll. The body dissolves.
- **After a restart** (`onJoin`) its beat is found again from the blueprint,
  and what it held nearby is gathered back.
- **Seen on the rig** (showcase, level 2):
  - A 20-cell beat; it moved about 5 blocks in 4 seconds.
  - Through the glass: a skeleton and a zombie, a skull, bones.
  - Killed: no split, the prisoners free (no `NoAI`), 9 stacks on the floor.

## False lairs (Tomb of Horrors; Sable, 2026-10-12)

`LevelPlanner`: a lair above the bottom becomes a pretender's at
`FALSE_LAIR_CHANCE` (0.35; a showcase always has one on level 3, where its
lair is forced). The loop's lair room is re-roled `Role.FALSE_LAIR`, and a new
`Role.LAIR` room hangs off it by a `LinkKind.SECRET` link.
- **The decoy** is dressed, lit, sized and windowed as a lair. It has a lair's
  lintel too (that is the point), and a certain encounter of
  `Trigger.Kind.DECOY_BOSS`.
- **The pretender:** `Bestiary.wake` makes it the level's boss, same name and
  bar, then `Decoys.pretend` takes 60% off its max health.
- **When it falls:** "That was too easy... It was only a pretender.
  Something far worse growls behind these walls." A roar and smoke come from
  the real lair's spot, so the player knows to look, and roughly where.
- **Finding the wall:** LegendQuest's WIS check on secret doors finds the
  seam; without it, `play.hints` dust shows it.
- The real lair is an ordinary `BOSS` lair, so sleeping guardians and
  prisoners apply to it, not the decoy.
- The rumour book knows: "The lair on level N is not what it seems."
- **Tested:**
  - `falseLairsHideTheRealOne`: 32 over 40 dungeons. Each has a secret link
    to a real lair, a pretender, and a real boss, and none is on the bottom
    level.
  - On the rig (showcase, level 3): the pretender Gnawing Mite had 28 health
    and the real one, asleep behind the wall until approached, 70.

**What it shook loose: teleport mazes cut off rooms beyond them.** The new
layouts put a teleport maze in a through-room (seed 15). Its sealed cells
walled off everything past it, which the reachability test caught. Most
puzzle rooms are through-rooms (69 of 70 sampled had two or more doors), so
a maze must be passable by its pads:
- The free floor round the grid must be one connected piece, with an entry
  pad whenever a door opens onto it.
- The test's `walk` follows pads as edges.
- The tomb now also needs a clear 5x5 (a walkway round it), and a showcase
  places it on the first level from 2 where one fits.

## The thing you should not touch (Death Frost Doom, 2026-10-11)

`Blueprinter.forbidden`: half of dungeons (`Dice(seed, 0xF0B1)`) put one on a
random level from 2 down (a showcase: always, on level 2). It goes in an
ordinary room or hall, on the clear 3x3 nearest the room's middle that is
away from doors: `Part.FORBIDDEN` (chiseled polished blackstone) with a skull
at each corner, and `Trigger.Kind.FORBIDDEN`.
- **The warning:** within 6, once a session, "...Everything about it says: do
  not touch."
- **Using it** (`neoforge/Forbidden`) breaks the seal once (CrawlState):
  - It pays at once: a `chests/tier(min 5, 3 + level/2)` roll.
  - The Restless Dead rise. Every encounter room on that level already
    cleared (fired) wakes again; its new monsters are tagged
    `crawlspace_restless`, and 30% drop a tier-3 item.
  - A purple "The Restless Dead" bar follows players on that level.
  - Chat says what changed and the way out: "N rooms you cleared on this
    level are full again. Leave the level and they lie still."
- **Ending it:** 10 s with nobody on the level discards the restless, with
  soul puffs. On Peaceful the seal will not break.
- **`/crawlspace use <pos>`** sends a real `RightClickBlock` for a block
  through `Triggers.onUse`. That tests a click's effect without aiming one,
  which ate most of this test: arrows knocked the view round, and a
  generated dungeon overlapping the build answered `goto` instead.
- **Seen on the rig** (showcase, level 2):
  - The seal broke: 2 cleared rooms refilled (8 restless) and 5 stacks
    dropped at the tomb.
  - Leaving the level: "the Restless Dead lie still (8 gone)".

## The prisoner (Against the Giants, Goblin Punch, 2026-10-11)

`neoforge/Prisoners`. Half the lairs above the bottom keep one
(`Dice(seed, level, 0x9815)`; all in a showcase), placed as the lair wakes.
- **The cage:** a corner of the lair (two walls) far from the boss and away
  from doors, with iron bars on its open sides, two high. Inside is a
  villager named "Prisoner": no AI, persistent, and unharmed while caged
  (`Prisoners.onHurt` cancels its damage; 26.3 has no `setInvulnerable`).
- **Using the prisoner or the cage's bars** (the bars take most clicks): while
  a boss lives within 48 they refuse, "Not while it lives!". Otherwise the
  bars lift and they leave three items from a loot roll (tier min 5,
  1 + level/2).
- **The rumour:** they tell one line from `Rumours.truths`, the rumour book's
  lines without its lies, then vanish in a puff three seconds later.
  `Rumours.book` is split into `truths`, `writeLies` and `write`, with the
  same output as before.
- **Two test traps on the rig:**
  - The test switched to Peaceful after the lair woke, which despawned the
    boss, so the prisoner walked free "while the boss lived".
  - The first teleport for the click put the player inside a wall.
- **Seen on the rig** (showcase, level 3):
  - Refused while the boss lived.
  - Freed once it was dead, saying "On level 6 there is a vault with three
    treasures. You may take only one." (true), and leaving three gifts.

## Five more perception hooks (2026-10-11)

`api/Perception` gained five default methods in 0.3.0. Each answers no, so
play without an RPG mod is unchanged, and an older provider keeps working:
- `spotsMimic`: asked the first time a player opens a mimic. On a pass, "Teeth
  line the lid...", the chest stays shut, and a second opening bites (their
  choice). `Mimics.WARNED` remembers who was asked.
- `disarmsChest`: asked as a trapped chest opens. On a pass the needle is
  drawn and the trap never springs (it is used up).
- `readsTell`: within 4 of a flat tell (`TELL_*`). Skulls and webs are left
  out: they are dressing too, and a reading over every skull would lie.
- `readsOmen`: within 5 of a shrine's altar. On a pass the player is told
  which shrine it is and what it does, or that it is cursed.
- `evades`: the first time a sentry would see a player. On a pass, "The
  sentry's eyes pass over you", and that sentry never sees them.

`Shrines.notice` asks the tell and omen hooks once per player per thing per
session, from Triggers' once-a-second tick, and only when a provider is
registered. LegendQuest answers them with its own d20 checks; its
`CrawlSpaceSupport` overrides none of them with `@Override`, so it still
compiles against an older CrawlSpace.

## Sleeping guardians (Mowzie's Frostmaw, 2026-10-11)

`neoforge/Sleepers`. A lair above the bottom level (the bottom has its altar)
sleeps at `CHANCE` 0.4 (`Dice(seed, level, 0x5133)`; every one in a
showcase).
- `Bestiary.wake` lulls the boss and its pack: `NoAI` plus the tag
  `crawlspace_asleep`, both saved with the mob. The room's line is "...
  sleeps in its lair. Go quietly: sneak, and it may not wake."
- Now and then it snores (`FOX_SLEEP`, a puff).
- **It wakes**, roaring, with its whole pack set on the player, when:
  - a survival player comes within 8 blocks (and 6 up or down) without
    sneaking;
  - it is hit;
  - a chest or barrel within 12 is opened without sneaking. Sneaking, it
    says "You ease the lid open. It does not stir."
- Sleepers are re-registered as they load (`onJoin`), so a restart leaves
  them asleep.
- No planner change: it is all decided as the room wakes.
- **Seen on the rig** (showcase, level 3, the Gnawing Mite and four): asleep
  as I crept in sneaking to 3 blocks; awake the moment I stood up.

## Survival rooms (Hades, Dungeon Now Loading; Sable's pick, 2026-10-11)

A guard room from level 2 that is not numbered is `Trigger.Kind.SURVIVAL` at
`SURVIVAL_CHANCE` (0.2, its own dice). In a showcase it is every third guard
room (numbered is `r.id % 3 == 0`, survival `== 1`). It is an encounter, so it
wakes like one, and then `SurvivalRooms.start`:
- **Seals the doors.** Each non-secret doorway of the room (from the plan's
  links) gets iron bars, f to f+2, where there was air or a door. Doors come
  down top half first with no neighbour updates, so none pops off as an
  item. Wherever possible it says why and for how long: "The doors slam shut!
  Hold out for a minute, and they open again."
- **Runs a red bar,** "Hold out! N s", for 60 s. A band
  (`Bestiary.band`, 2 + level/2) comes every 15 s at one of the room's spawn
  spots, set on a player inside.
- **At 60 s, always:** the bars lift and the doorways are put back. A chest
  (tier min 5, 2 + level/2) appears at the room's middle, with a blessing.
- **A restart mid-fight** loses the countdown. Markers at door + 600
  (sealed) and + 601 (opened) let `SurvivalRooms.mend` open any sealed
  doorway with no fight behind it as a player comes within 24.
- **Seen on the rig** (showcase, level 2): 8 doorway blocks sealed, the bar
  counting down; `/tick sprint 1300` ran 4 waves, then the bars were all
  gone and a chest stood in the middle.
- `goto <n> survival`.

## Teleport mazes (Hypixel's; Sable's pick, 2026-10-11)

`Blueprinter.teleportMaze`: from level 2, a puzzle room that is not ice is a
teleport maze at `TELEPORT_CHANCE` (0.3, its own dice). A showcase takes
turns (maze, ice, teleport), and where its turn does not fit it tries the
other.
- **The grid:** 11x11, split by walls into 3x3 cells, three blocks square,
  walls to the ceiling. A ring of wall goes wherever the room has floor round
  it; where the room is exactly 11 across, its own wall closes the grid.
- **Pads** (crying obsidian, `Part.TP_PAD`) sit in the floor at the
  edge-middles of each cell; you land at a cell's middle.
  - Each outer cell has two. One goes round a shuffled cycle through all
    eight cells, so the centre is always reachable.
  - The other scatters you, except in one cell, where it goes to the centre.
  - The centre holds the hoard (a puzzle hoard, so it blesses) and a pad
    back out.
  - An entry pad goes on free floor outside the ring if there is room; if
    not, a door opens straight into a cell.
- **Trigger:** `Kind.TELEPORT_MAZE` at the centre. Target 0 is the hoard;
  each other target is a pad, `{x, y, z, toX, toY, toZ}`.
- **Placement:** centred first, then flush with each wall. Centred, a room 13
  across leaves a one-block margin that is all ring, so a door on that side
  opened into a wall. Only 3 mazes turned up in 60 dungeons before the flush
  tries, 10 after.
- **`TeleportMazes.step`** works off the blueprint. A pad will not fire twice
  until you step off it, nor within 10 ticks of the last.
- **Tested:**
  - `teleportMazesCanBeSolved`: from every cell and the entry, pads reach the
    centre; the centre has a way out; every pad lands on clear floor.
  - On the rig (showcase, level 3), an explorer script stepping on pads
    reached the hoard in 6 hops, and the exit pad brought it back to where it
    walked in.
- `goto <n> teleport` stands where the exit pad sends you.

## The finale's altar and rematches (Sable's pick, 2026-10-11)

`Blueprinter.altar` puts `Part.BOSS_ALTAR` (a lodestone) and a
`Trigger.Kind.ALTAR` on the finale's gallery. It goes beside the head of a
flight down into the pit, facing it, on clear floor. A lair too small for an
arena has no altar and its boss wakes as before.
- **`Altars.sleeps`** keeps the boss asleep against every other waker: walking
  near, an alarm trap and a sentry's horn. Nothing but an offering wakes it.
- **The hint:** within 7 blocks, once a session, it says "Offer a gold ingot
  on it to wake the Brood Queen", or "can call ... back, stronger".
- **Using it:**
  - Without gold, it says what it wants.
  - With the boss still alive, it says so.
  - With gold, one ingot is taken (none in creative) and the boss wakes
    through the ordinary `Bestiary.wake`.
  - On Peaceful it says nothing answers, and keeps the gold.
- **Rematch:** the n-th summon after the first is "<name>, Recalled
  <roman(n+1)>". Max health ×(1 + 0.5n), attack ×(1 + 0.25n). Its bar is
  renamed (`Bosses.rename`). Falling, it drops a `chests/tier(min 5, 3 + n)`
  roll where it fell. The count is `CrawlState` markers at
  altar + (500 + n), so it survives a restart.
- `goto <n> bossaltar` stands two from it.
- **Two traps found on the rig:**
  - Scaling the *base* health took a 124-health boss to only 134, because
    most of a boss's health is a modifier on top of the base. Recalls now
    add `ADD_MULTIPLIED_TOTAL` modifiers.
  - A boss dying on the pit floor is below `Arrivals.levelAt`'s band, so
    `died` found no level and dropped nothing. It finds the altar by
    distance instead.
- **Seen on the rig** (showcase, the Bone Warden):
  - It slept until offered. A click without gold did nothing; one with gold
    took an ingot and woke it at 124 health.
  - Recalled II, then III after a restart (the count held), then IV at
    310 health, which dropped 10 stacks as it fell.
- **Tested:** `finalesHaveAnAltar` gives 20 altars in 20 arenas over 30
  dungeons, all on the bottom level.
- **Commit history:** sentries (88a9c8c) swept up half of this by accident: a
  background commit's `git add -A` ran while this was being written, so that
  commit does not compile on its own. The next commit completes it.

## Alarm sentries (the Caves of Chaos; Sable's pick, 2026-10-11)

`neoforge/Sentries` runs a sentry; `Bestiary.wake` posts it as the room wakes.
- **Which rooms:** half of guard rooms (`Sentries.posts`:
  `Dice(seed, level, trigger, 0x5E47)`; every one in a showcase), never a
  numbered room. The first monster without a name of its own becomes the
  sentry: an elite keeps its name.
- **The sentry:** "Sentry" in gold, a goat horn in its off hand.
- **The watch:** it sees the nearest survival player within 16 blocks (8 if
  they are sneaking), with a clear line of sight. It raises the horn: the
  action bar says "The sentry raises its horn! Kill it before it sounds the
  alarm."
- **Three seconds later,** if it lives, the horn sounds. The two nearest rooms
  still asleep on its level wake (marked fired, as an alarm trap does), and
  their monsters get a follow range of 64 and are set on the player.
- Killed in time, it says "The sentry falls before it can sound the alarm."
  Each sentry sounds at most once. The watch list is in memory, so a restart
  stands sentries down.
- **Seen on the rig** (showcase):
  - Left alone on level 2: the guard room woke, then 0 of 8 awake became 3
    of 8.
  - Killed within the three seconds on level 5: only its own room woke
    (1 of 11).

## Door previews (Hades; Sable's pick, 2026-10-11)

`Blueprinter.previews` runs after dressing. On every door into a room that
has a sign, it turns the lintel (the wall block over the opening: f+2 over a
door, f+3 over an arch) into that room's sign:

| Room | Lintel |
|---|---|
| treasure | gilded blackstone |
| shrine | amethyst |
| puzzle | chiseled bookshelf |
| guard | iron block |
| lair | polished blackstone, with a wither skull on its corridor face |

- Every door, no dice: a sign that is only sometimes there is one nobody
  learns.
- Never over a secret door, which it would give away.
- **Sable picked a lit candle for shrines.** A candle needs something to stand
  on and a lintel has no ledge, so it is amethyst.
- **The trap found on the way:** the dresser frames most doorways with
  `PILASTER`s, so a check for plain `WALL` found only puzzle rooms (which are
  not dressed). The lintel may be wall, pilaster, accent, panel or dado.
- **Tested:** `doorsPreviewTheirRooms` counts every kind over 30 dungeons
  and checks none is over a secret door.
- **Seen on the rig:** a lair door with the skull over it, and a guard
  room's iron lintel.
- `goto <n> preview` and `goto <n> lairdoor` stand two from one.
- The new parts are shell, so protection holds them. Unprotected, an iron
  lintel is nine ingots, which is the owner's choice.

## Ice tiles are blue ice, and a board mends itself (Sable, 2026-10-11)

Tiles were plain ice, which melts to water when a block light of 12 or more
is nearby: a torch, or the room's own lantern. A board with a hole in it can
never be finished (Sable's screenshot: one tile gone to water, the board
stuck).
- **Fresh tiles are now blue ice** (`IceBoards.FRESH`). Blue ice and packed
  ice never melt, and blue against packed reads more plainly than ice
  against packed.
- **`IceBoards.mend`** runs whenever anyone steps onto a board. It puts back
  any tile that is neither fresh nor packed: packed if it was crossed,
  fresh if not. A hole cannot be stood on to be noticed, so it is mended
  from the tile next to it. Boards built before this change mend their plain
  ice to blue the same way.
- `goto <n> ice` stands you where the hoard appears, facing the board, and
  `goto <n> numbered` finds a numbered guard room.
- **Seen on the rig** (showcase, level 6): 20 blue tiles. One was set to
  water; stepping onto the next packed that tile and the melted one came
  back blue.

## A task that schedules a task crashed the server (Sable, 2026-10-11)

A dropped portcullis trap lifts itself two minutes later. That lift is a
`Crumbles.later` task, and it schedules one more task per bar so they rise
in turn. `Crumbles.tick` ran due tasks while iterating `LATER`, so adding
to it mid-loop threw `ConcurrentModificationException` from the server
tick and took Sable's single-player world down, exactly two minutes after
he walked through a drop trap. The Mimic he was killing at the time was a
coincidence.
- **The fix:** take what is due off the list first, then run it. The
  crumble loop, `Powers.tick` and `Bosses.tick` now iterate copies too: a
  collapse runs its own code, and a summoning power adds monsters that are
  tracked as they join.
- **Reproduced before fixing** with `~/rig/crawlspace/droptest.sh x z`:
  drop the trap, `/tick sprint 2500`. The old build went down with the same
  trace (`Crumbles.java:90`); the fixed one stayed up and the bars rose.
- **The rule:** nothing run from a tick loop over a shared list may be
  trusted not to add to that list. Collect, then act.

## The showcase dungeon (Sable, 2026-10-10)

`/crawlspace showcase [levels] [n]` builds a dungeon with every feature in
it, for seeing them without hunting. Six levels by default, one per feeling.
It is an ordinary dungeon, planned and built the ordinary way, so what comes
in pairs still comes in pairs: a lever and its door, a portcullis and its
key's chest. `plan/Showcase` only bends the rolls:
- A feature's chance is always yes: puzzle and pit rooms, locks, one-way
  doors, tells, vaults, windows, portcullis traps, leaps.
- The rest take turns:
  - each level gets the next theme and the next feeling;
  - trap kinds rotate, whatever the depth;
  - puzzle rooms alternate maze and ice;
  - locks alternate lever and key;
  - guard rooms alternate numbered and not;
  - chests cycle plain, mimic, trapped (on every level);
  - shrines cycle their gifts.
- Encounters and ambushes keep their normal odds, so it is not a swarm.

**It is marked in the seed** (top 32 bits `0x5C0E5C0E`), so it stays a
showcase after a restart with nothing more to save: everything about a
dungeon is rebuilt from its seed. A random seed hits the tag about once in
four billion.

**Tested:**
- `theShowcaseHasEverything` checks that it has all 5 themes, all 6
  feelings, every trap kind, lever, portcullis, vault, ice board, numbered
  room, boss, pit and one-way.
- On the rig: built, and `goto` found the vault, portcullis, lever,
  one-way, drop trap, tell, altar, puzzle and a window (level 1).
- Windows need a corridor near a lair or treasure room, so not every level
  can have one.

## Bars and railings across a chunk line (Sable, 2026-10-10)

A portcullis whose bars did not join across a chunk line. `postProcess`
re-shapes connecting parts against their neighbours, but only within the
chunk being built. A bar at its edge saw bare rock where the next chunk's
bar would go, and nothing went back to it once that bar arrived. Each
connecting part is now also passed to `markPosForPostprocessing`. That is
vanilla's own pass: it re-shapes the block when its chunk becomes full, by
which time every neighbour has placed its blocks.
- It mends new chunks only. A bar already placed wrong stays wrong (break and
  replace it).
- On the rig, five fresh dungeons had 16 neighbouring bar pairs and none
  unjoined. None was clearly on a chunk line, though, so the evidence is the
  mechanism.
- `/place structure` places into chunks that are already full, so it gets no
  such pass.
- `~/rig/crawlspace/bars.py x y z r h` counts the bars in a box that face
  another bar without joining it.

**Vault cages are waxed copper grates.** A lone iron bar over a pedestal has
nothing to join, and stood as one thin post through the item (Sable's
screenshot). A grate is a whole see-through cage, and waxed, so it never
turns green. `Protection` holds `Vaults.CAGE`. Seen on the rig: the two
pedestals not taken became grates, their books visible inside.

## Trap tells (Goblin Punch's checklist, 2026-10-10)

`Blueprinter.tells` runs after dressing, on `Dice(seed, level, 0x7E11)`. It
gives 3 traps in 4 a sign within two blocks, never on the trap and never by a
door:

| Trap | Tell |
|---|---|
| darts, alarm | a skull |
| gas | a dead coral fan |
| webs | a cobweb |
| rockfall | a pebble (a stone button on the floor) |
| frost | a snow layer |
| fire | a scorch (black carpet) |
| summon | sculk vein |

- A skull or a web is in the way, so those go only on room floor against a
  wall. The flat ones also go in corridors and mid-room.
- All of them stand only on plain floor (`SOLID_FLOOR`), never on a tile that
  does something.
- Corridor darts, the commonest trap, mostly have none. That is fine: a
  delver who reads tells should still be careful.
- **Measured** over 40 four-level dungeons: 155 flat tells for 697 traps.
  `trapsHaveTells` asserts that every flat kind appears. `goto <n> tell`
  visits one.
- **Seen on the rig** (seed 7): a dead fan beside a gas wire on level 3, and
  a pebble beside a rockfall plate in a level 4 corridor.
- **Rig gotchas:**
  - `fill X replace X` counts only changed blocks, so it reports 0 for
    blocks that are there.
  - `execute as <player> run fill` sends its reply to the player, not to
    RCON.

## Mimics and trapped chests (2026-10-10)

`neoforge/Mimics`: from level 3, an ordinary dungeon chest (`Part.CHEST`) is
sometimes not what it seems. It is a surprise 1 time in 10, from its own dice
(`Dice(seed, pos, 0x31C)`), so the same chest always does the same thing, and
each one happens once (marker at pos+150).
- **Half bite.** The chest becomes a Mimic: a Husk wearing a chest, 30+4/level
  health. It keeps the chest's loot table in its persistent data, and
  `Mimics.died` rolls it at its feet, plus the chest. Only a vanilla chest
  bites: a Lootr chest is one per player, and a mimic would take it from all
  of them.
- **Half are trapped.** The chest opens as usual, and a web, gas, alarm or
  rockfall trap springs on whoever opened it ("Click. The chest was
  trapped!").
- Creative players open them normally.
- `/crawlspace chests` counts plain, mimic and trapped chests on your level
  and names the nearest of each. That is how to find one on the rig.
- `/crawlspace chests open <pos>` does what a click on that chest does,
  without aiming.
- **Seen on the rig:**
  - A clicked mimic (seed 12, level 4) became the Husk wearing a chest.
  - Opened by command (seed 14, level 3, `chests/tier2`) and killed, one
    dropped 6 stacks and a chest.
  - A trapped chest gassed its opener (Poison).
- **Rig gotchas:**
  - `mk.sh` leaves the player in creative, so nothing happens.
  - A chest needs pitch set explicitly (`tp x y z yaw 60`); `tp ... facing`
    did not reach the client's pitch.
  - An Escape left over from an earlier step opens the game menu, and the
    next click is lost.

## Shrines (Diablo's; Pixel Dungeon's wells, 2026-10-10)

Every SHRINE room now has an altar. A pooled shrine's stands by the wall (the
pool takes the middle). Using it (`neoforge/Shrines`) gives that shrine's gift
once per player, and the action bar names it:
- Sight: monsters within 40 glow for 90 s.
- Vigour: a full heal, then Absorption II.
- Swiftness: Speed II and Haste.
- Warding: Resistance and Fire Resistance.
- Fortune: Luck, plus a clock "glint" at your feet.
- Cursed (weight 2 of 16): Nausea and an ambush.

Which one comes from `Dice(seed, level, room, 0x5A1)`, so the same room is
always the same shrine. A second use says it is quiet. **Seen on the rig:**
"Shrine of Vigour" gave Absorption; a second use said it was quiet. Use is held in memory
(a restart refills them; fine for a once-each gift). `goto <n> altar` stands
you two from one.

## The rumour book (Keep on the Borderlands, 2026-10-10)

`Part.RUMOURS` is a lectern against a wall of level 1's entry room, three or
more from its middle, never by a door. `Site` puts a written book in it from
`Rumours.book`. The book is made from the plan itself:
- each level's feeling;
- portcullis keys;
- vaults;
- the bottom boss, by name (`Bestiary.bossName` makes the same pick as the
  lair's wake);
- two lies, at random places from the dungeon's dice.

It is a vanilla written book, so any client can read it. `goto 1 rumours`.
**Seen on the rig** (seed 5): "The Crypt is safe. Nothing lives there now."
(a lie), "Level 2 is flooded" (DAMP), the keys on levels 2 and 4, a fire lie,
and "At the very bottom waits the Drowned Reeve."

## Protection (Sable, 2026-10-09)

**`neoforge/Protection`** keeps the shell whole, so the way down is through the
dungeon, not round it. The shell is `Part.shell()`: walls, floors, ceilings,
stairs, tower, iron doors and their lever, beams, and the puzzle rooms.
Everything else breaks as usual: dressing, trap plates (still a disarm
attempt) and whatever a player placed. A block counts as the dungeon's only
while it is still the block the palette put there.

- **The client is stopped, not corrected.** A survival player inside a
  dungeon (feet in a cell the blueprint set) gets a transient
  `block_break_speed` modifier of ×0. A client then never cracks or predicts
  a break. Measured on Vivo 2026-10-09: an Efficiency V diamond pick held 4 s
  left the wall untouched; at ×1 it broke stone in 1 s. Hitting the shell
  from outside (from a cave) puts the hold on for 3 s.
- **Breakable blocks are mined by the server.** At ×0 the client still sends
  START and ABORT; the server times the dig from vanilla's own
  `getDestroyProgress` (computed with the modifier briefly removed), sends
  the cracks under an id that is not the player's own (the level never sends
  a breaker its own progress), and calls `gameMode.destroyBlock`. Measured: a
  placed dirt block broke by hand within 3 s, with cracks showing.
- **Behind it, for anything without hands:** the break event is cancelled on
  the shell (fake players, drills); explosions keep only non-shell blocks;
  pistons cannot push, pull or crush the shell; and every 5 s shell missing
  within 8 blocks of a player is put back from the blueprint. Repair only
  fills air, never where an entity is, and never touches what goes by
  design: crumble, dripleaf, pit tiles, iron doors, opened secret walls.
  Measured: a wall removed by `/setblock` came back within 7 s, and TNT took
  a placed dirt block but not the wall beside it.
- **No placing a block within two above a VOID cell**, which is a bridge.
- **Config `[protection]`**: `enabled`, `explosions`, `repair`. All default
  on, and they apply live: the hold came off and back on as the file was
  edited, with no restart.
- `BlueprintTest.protectedShellSealsEveryLevel`: no breakable block
  underground may touch the world. It found BEAM in the ceiling layer, which
  is why BEAM is in the shell. `noticesABreakableHoleInTheShell` proves the
  test can fail.

## Datapacks (2026-10-07)

`ThemeData` (a `ResourceManagerReloadListener`, registered on
`AddServerReloadListenersEvent`) reads two folders on every load and
`/reload`:

- `data/<ns>/crawlspace/theme/<name>.json` has `blocks` (role to block, or a
  weighted list), `mobs` (which replaces the theme's list) and `boss` (which
  changes only the fields it names). The file names its theme with "theme",
  or by file name (`sunken_halls.json`).
- `data/<ns>/crawlspace/entrance/<style>.json` has `blocks`, `designs`
  (keep/round/pyramid/temple weights) and `biomes` (ids or `#tags`, which
  claim those biomes ahead of the built-in rules). A new name makes a new
  style, starting from "stone".

Everything is laid over the code defaults key by key. Unknown roles, blocks
and entities are skipped with a warning naming the file and the key.
`/crawlspace export` writes what is in force as a complete datapack in
`<world>/crawlspace-export/`. `examples/datapack` turns the Crypt into
sandstone with "the Dune King", and adds a basalt entrance that claims
badlands. On the rig both took effect after a `/reload`.

- **Every role is looked up by name**, from records flattened by reflection
  (`Palettes.fields`), so a field added to `Fittings` is a new role with no
  second list to keep in step. **Every block property is set through
  `with()`**, which skips properties the block lacks: a pack can put a plain
  block where a stair was without crashing worldgen. A non-door block given
  as a door fills the doorway.
- **The layout is never data, on purpose.** A generated dungeon is planned
  again from its seed for every chunk it touches. If a pack could move a
  wall, installing or editing one mid-world would change half a dungeon.
  Blocks, monsters and towers can change between sessions without breaking
  one. `Theme`'s shape and corridor weights stay in code.
- Loot was already data: the `crawlspace:chests/tier1..5` and `supplies`
  tables can be overridden like any loot table.

## Shelf skirting (2026-10-21)

Sable's photo: shelves (the 1.21.9 block) standing on the floor as skirting
along a wall and round a column's foot. `build/Shelves` lays them **last, on
its own dice, on floor still empty**, so it moves no prop, trap or trigger,
and `ShelvesTest` proves the only differences are shelves and corner columns.
Each room rolls `pillar_shelves` and `wall_shelves` separately (both always
rolled, so one never shifts the other). Wall runs need square walls 7 across
and get a column in each corner; nothing goes within a cell of a doorway,
stair, pit or pool, on a trigger or its targets, or in front of anything but
plain wall. **A room whose shelves would cut off a doorway, stair, lever,
winch or hoard is undone**: forcing shelves into every room cut off 83 rooms
before that check, none after. Unpowered shelves do not chain (the block only
joins when powered), so no neighbour pass is needed. Seen on the rig in the
example Mansion: a wall run and a column wrap, facing into the room.
Built-in chances are low (0 to 0.3) for variety; fingerprint updated, planner
unchanged.

## Dungeon types and data themes (2026-10-17, 1.1.0)

Asked for by Sable for ZARP's zombie apocalypse: different "dungeons" (research
bases, a Resident Evil mansion, bunkers) chosen per dungeon, "as much
configurable as possible" so other mod makers can reuse the mod. The reference
for pack makers is `docs/DATAPACKS.md`; `examples/apocalypse` is the worked pack.

- **Every theme rule is data now.** `plan/Dressing` holds what `Dresser` used to
  decide by theme name (about 25 `theme.equals("Old Mines")` checks), and
  `Theme` carries one. The built-in values reproduce the old rules exactly,
  including which dice are rolled: a knob at 0 skips its dice roll, as the old
  name check did.
- **`FingerprintTest` pins the built-in dungeons block for block**: 12 seeds, 9
  levels, every block and trigger, as one number. It was taken before the
  refactor and proven to notice a single 0.05 cobweb chance on Deep Halls.
  **A change that is meant to alter dungeons updates this number, with its
  reason in the test's list. PLANNER_VERSION moves too only when rooms, walls or
  triggers move**: an older-planner dungeon loses its protection, traps and
  clock, which is far worse than a few dressing blocks that differ. The first
  update was 4bf3c89 (a stair well's railing, found by the mobile port).
- **`ThemeKnobsTest`**: every shape alone and every corridor style alone, at
  both ends of the room scale and the most height spread, and every flavour
  with all dressing on and all off, plans and stays sealed. The ranges a pack
  may set (`Theme.MAX_SPREAD`, `MIN_SCALE`, `MAX_SCALE`) are what it proved,
  and `ThemeJson` clamps to them.
- **A dungeon saves a copy of its themes' layout and dressing** (`Site.themes`,
  a JSON string from `ThemeJson.snapshot`), and is replanned from that copy,
  never from the pack. This replaces the old rule that layout must never be
  data: the rule existed because a pack edit would move walls in half-built
  dungeons, and the copy removes that risk. Blocks, mobs, bosses and loot are
  still looked up live by theme name. An unchanged built-in list saves nothing
  (null), so older saves and the classic type are untouched; a built-in theme
  in a custom list is stored by name only. `ThemeSnapshotTest` checks the round
  trip, including that re-saving a restored copy writes the same string.
- **Inheritance is flattened in `ThemeData`**: a theme's JSON is merged over
  its base's (key by key for blocks, layout, dressing, loot and boss), down to
  a built-in root, which `Palettes`, `Bestiary` and the layout defaults start
  from. Cycles and unknown bases fall back to the Crypt with a warning.
- **Types** (`DungeonTypes`): picked in `DungeonStructure.findGenerationPoint`
  from `Dice.of(seed, 0, 0x7E1D)`, weighted, among types that fit the biome;
  exclusive types claim theirs outright. **With only one eligible type there is
  no roll**, so a world without packs plans exactly as before. Weight 0
  everywhere means no dungeon.
- Tests have no Minecraft on the classpath, so `ThemeJson` (snapshot, read,
  write) touches only Gson and slf4j, which `build.gradle` adds for tests.
- **Seen on the Vivo rig (1.21.11, 2026-10-17)** with `examples/apocalypse`:
  the pack loaded with no warnings; `/crawlspace build` made a Research Base
  (white concrete and quartz, lecterns, cauldrons), an Old Mansion (dark oak,
  red banners, cobwebs; brick cellars) and a Fallout Bunker (concrete, green
  banners, barrels); every custom boss summoned with its name, health, size and
  powers; and a **worldgen** dungeon in a forest was an Old Mansion with a
  woodland entrance, reported by `/crawlspace here` after a server restart, so
  the saved copy was read back from the structure piece. Vivo was on mains with
  no battery and other sessions' rigs running: planning took 43 s under load
  once, and a teleport to fresh terrain stalled the server long enough to
  time the client out. Build near terrain that already exists.
- **A base's trim shows through.** A lab based on Deep Halls kept Deep Halls'
  coving, newels, landings and banners until the pack set them, and looked
  like Deep Halls at the stairs. The example themes set every trim role, and
  the guide says to.

## Population

- **Encounters, not endless spawns.** Each room may hold an `ENCOUNTER`
  trigger, and a lair holds a `BOSS`. The trigger sits a block above the
  floor, so its key never collides with a floor trigger, and its targets are
  spots the dressing left free. `Triggers.wake` spawns the group when a
  non-creative player comes within 10 blocks.
  - **On peaceful nothing wakes and nothing is used up.** The rig's
    `server.properties` says peaceful and reapplies it on every restart, so
    set `/difficulty normal` before testing.
- **`Bestiary`:** vanilla mobs per theme. Armour (leather, chain, iron,
  diamond by depth) goes only on mobs that show it, and every mob gets extra
  health by depth.
  - **Bosses:** a named mob per theme, with much more health, a harder hit,
    and vanilla's SCALE attribute. Clients see it big with nothing
    installed.
  - `Bosses` keeps a vanilla `ServerBossEvent` per boss, in memory. The
    boss carries `crawlspace_boss` and `crawlspace_bar_<colour>` as entity
    tags, and takes its bar again on `EntityJoinLevelEvent`, after a restart
    or a chunk reload. Seen on the rig, 2026-10-07.
- **A room's monsters never fight each other.** Everything `wake` spawns is
  tagged `crawlspace_mob`, and damage and retargeting between two tagged mobs
  are cancelled (`Bestiary.onHurt`, `onTarget`). Without this, the Bone
  Warden's stray arrows hit its zombies, they turned on it, and it was
  "slain by Zombie" seconds after waking, before anyone reached the lair.
  Spawner mobs are untagged and behave as vanilla.
- **Natural monster spawns are off inside dungeons.** For generated ones this
  is the structure's `spawn_overrides`; for command builds,
  `Triggers.onSpawnCheck`, which refuses only NATURAL spawns, so spawners
  still work. Without this, five creepers spawned in the dark and blew the
  lair boss half to death before anyone arrived.
- **Loot:** `data/crawlspace/loot_table/chests/tier1..5` and `supplies`,
  generated by `scripts/make-loot.py`; **edit the script, not the JSON.** Every tier also has a
  **rare pool**: Mending books first, rare books, armour trim templates (rarer
  patterns deeper), the netherite upgrade from tier 4, and trimmed, enchanted
  armour. The script prints how often a rare roll pays per tier, from 46% at
  tier 1 to 100% at tier 5, so check those numbers rather than a comment. A
  level's tier is `1 + index / 2`, and a hoard (treasure room or lair) is one
  tier richer. `Site.afterPlace` sets a chest's table, and a spawner's mob,
  as the block is placed, for both worldgen and command builds.

## Entrances (`Towers`)

There are four designs, each wrapped round the stair's hole, with a floor at
y = -1 and the door or opening to the north:
- **KEEP:** buttressed quoined corners, string courses, barred windows, and
  corbels under a crenellated parapet. It has a storey above the ground
  floor.
- **ROUND:** banded, with a stepped cone and finial, or battlements.
- **PYRAMID:** stair-faced steps, a capstone, a tunnel and a chamber.
- **TEMPLE:** a stepped platform, a colonnade, an entablature and a
  pediment.

The biome style weights the choice: deserts lean to pyramids and temples,
jungles to mossy pyramids, snow to keeps and round towers. The style's
`Style` record supplies the materials (trim, stair, window, pillar, roof).

Constraints every design keeps:
- Nothing below ground touches the 5×5 round the hole, which is the stair
  well's.
- The ground floor stays clear to y = 6, the newel's top.
- Each design fits within `Towers.REACH` (6), which is also CityWorld's
  tower piece.
- The blueprint reaches `Blueprinter.TOP` above ground.

`BlueprintTest.everyTowerDesignIsSoundAndClimbable` builds every design in
every style.

## CityWorld

CityWorld (`../CityWorld-ReForged`, its own session's repo: **read it, never
edit it**) only builds structure sets on `#cityworld:allowed`. It keeps its
city off any chunk near a structure **piece** whose box reaches the natural
ground, if the structure is a surface one or declares `reserve` in its
`structure_fit` data map. CrawlSpace ships both declarations in its own jar:
- `data/cityworld/tags/worldgen/structure_set/allowed.json`, with ours as an
  optional entry, so new CityWorld worlds have dungeons with no ticking. An
  existing world keeps its own saved choice.
- `data/cityworld/data_maps/worldgen/structure/structure_fit.json`:
  `crawlspace:dungeon` with `reserve: true`.

Without CityWorld neither file is read. The tag names an optional entry, and
the data map type is never registered.

**The dungeon is two pieces for this** (`DungeonPiece.Part`): TOWER is the
7×7 columns round the origin, all the way down; BURIED is every other
column, with a box that tops out at the highest buried block, at least
three below the ground. Only the tower surfaces, so the city leaves a small
plaza rather than a fifteen-chunk meadow. A piece saved before the split
has no part and places everything.

## Dressing (`Dresser`, pure)

- Props come by role and theme:
  - the crypt has sarcophagi, skulls and candles
  - the mines have barrels, timber frames and rails
  - the caverns have stalagmites and moss
  - the deep halls have braziers and chains
  - shrines get an altar, lairs a hoard, a throne and bones, halls a carpet
    aisle, and treasure rooms their hoard.
- Every room also gets a finish: a floor border and medallion, pilasters
  every fourth wall cell, and ceiling beams in crypts and mines. Built themes
  get a skirting course too.
- **Reserved cells:**
  - two cells round doorways
  - the five-by-five of stairs and pits, which is seven-by-seven for a stair
    down
  - triggers, and the cells round a lever or hoard.

  A room's props are committed only if its doorways, stairs, lever and hoard
  are still reachable. `BlueprintTest.dressingLeavesEverythingReachable` checks
  the whole level afterwards, treating props as walls.
- **Railings round a stair down** are placed only if a walk from the
  railing's gap still reaches the whole room. A cross-shaped room had its
  arms cut off from the stair. The tower gets none: its floor is only the
  ring round the hole. Falling into any spiral lands on a step at most four
  blocks down.
- The interior finish: coving all round under the ceiling, panelling with a
  dado rail in lived-in rooms (planks in the mines), table sets, pots, rugs,
  and chandeliers in rooms six or more tall.
- Railings, fences and coving are set again once their chunk is in
  (`Block.updateFromNeighbourShapes`), so they join up.

## Perception: the seam for RPG mods (`api/`)

`CrawlSpaceApi.setPerception(Perception)` lets an RPG mod decide who notices
traps and secret doors, and who disarms traps. CrawlSpace never imports the
mod. That is the inward-pointing seam from the design notes, like
LegendQuest's `PartyVoice`.

- `notices(player, TRAP | SECRET_DOOR, depth)` is asked once per player per
  thing, when they come within 5 blocks, and remembered in memory (a restart
  rerolls). Whatever a player noticed is then shown to them with the hint
  particles, and nothing else is.
- `disarms(player, depth)`: sneak-use a known trap's floor tile, or anything
  standing on its cell. A failure springs it. With no provider, a known trap
  simply disarms.
- `hints = AUTO` now means "on unless a provider is registered". Before, it
  meant "off if LegendQuest is installed", which hid everything in a pack
  where nothing yet did the finding.
- `/crawlspace perception always|never|half|off` registers a stand-in, for
  testing the hook without an RPG mod.

## Triggers

All of them are ordinary blocks or floor tiles that `Triggers` watches, never
redstone: a vanilla client sees a lever and an iron door, and the mod does the
wiring. `Blueprinter` emits `Trigger`s beside the blocks, at blueprint
positions. At runtime `Dungeons.at(level, pos)` finds the `Site`: generated
dungeons through the structure manager, command builds through `CrawlState`.
The site's cached blueprint then answers "is there a trigger here".

- **Lever:** the event fires before the lever flips, so the doors follow the
  state it is about to take. `DoorBlock.setOpen` moves both halves and plays
  the sound.
- **Secret wall:** right-click it, and it is destroyed, with particles and no
  drop.
- **Traps** (see also "Traps you can see"): checked every 2 ticks for a player on the ground, looked up
  through a per-player cache refreshed every 40 ticks. **Darts fire from the
  nearest wall's face above head height, angled down.** Fired level from a
  narrow corridor's wall, they started inside the player and missed.
- `CrawlState` (SavedData) keeps which triggers have fired, so a sprung trap
  stays sprung across restarts. It also keeps command-built sites.

## Testing on Vivo

The rig is `~/rig/crawlspace` on Vivo: display `:6`, game 25587, RCON 25597
(password `csdev`), a normal-terrain world (`level-seed=crawlspace`).
`restart.sh` stops and restarts both server and client. Refresh it with a tar
of `git ls-files -co --exclude-standard` over `~/rig/crawlspace/CrawlSpace`.

Drive it over RCON:
- `execute as TestBuddy at TestBuddy run crawlspace build 6 42`
- `execute as TestBuddy run crawlspace goto 4 hall`: a corridor style or room
  role, facing along or across it, which is how screenshots get aimed.
- `/crawlspace info` also reports the level you stand on: rooms awake,
  traps sprung, and the nearest sleeping room.
- **Forge 1.20.1 (branch `forge1.20.1`, 2026-10-15, released in 1.0.0;
  a request from a commenter; Sable played it and found it all OK).** Built with ModDevGradle's `legacyforge` plugin,
  Forge 47.4.10, Java 17. `plan` and `build` are unchanged and all tests
  pass. The runtime is ported from 1.21.11:
  - Mechanical renames are `scripts/port26/fix1201.py` (idempotent).
    `port1201.sh` ports a main commit the way `port.sh` does for 26.x, but
    expect hand fixes: main writes 1.21 APIs.
  - Item data is NBT (`ItemNbt`: name, lore, our keys, a glint from a hidden
    dummy enchantment); there is no per-item rarity.
  - Saved data goes through the same codec via `NbtOps`, so the file matches.
  - Loot tables are `loot_tables/`; regenerate with `make-loot.py 1.20.1`
    (books take `enchantments`, trims are NBT, no flow or bolt trims).
  - Attribute modifiers are UUIDs from their names (`Powers.uuid`).
  - **Lost on 1.20.1:** the scale attribute (bosses, elites, Wardlings and
    split copies are all normal size; a Wardling's sonic boom is cut by a
    fixed 0.36 in `LivingHurtEvent`), display teleport smoothing (the cube's
    glass body steps rather than glides), and tuff bricks, pale oak, copper
    grates and bogged (stone bricks, birch, glass and stray stand in).
  - Protection's mining hold is a hidden Mining Fatigue V: there is no
    block_break_speed attribute.
  - No slime split event: a dying cube is shrunk to size 1 first.
  - **Seen on a local 1.20.1 server:** it boots, worldgen places dungeons
    (3756 stone bricks, chests, a spawner in the core of one found by
    `/locate`), every loot table rolls, and with a temporary console patch the
    showcase (6 levels, 179666 blocks) and the objective gallery built with no
    exceptions or statue-parse warnings. **Nothing a player does has been seen
    on 1.20.1:** Vivo was unreachable that night.
- **Objective set pieces (planner 25) are templates in `build/SetPieces`**:
  layers bottom up, rows from the back wall to the front, written facing
  south and turned to face the room. Letters are block states as /setblock
  takes them, stored per position in the blueprint's statue table
  (`Blueprint.statue`, part `OBJ_STATUE`) and parsed once each by
  `StatueBlocks`; a string that does not parse logs and stands as stone
  bricks. `Part.STATUE` is the Dresser's older statue and is not this. The
  exit frame wears a disguise from the same table until its job is done.
  **Block ids in those strings are not checked by the compiler**: `chain`
  became `iron_chain` in 1.21.9, and a rename like that shows only as stone
  bricks in game.
- The firechasm bridge is `OBJ_PLANK`/`OBJ_ROTTEN`, crumbled through
  `Crumbles.PLANKS` from Triggers' per-tick step check; a fall is caught in
  `ObjectiveRooms.chasm` (perception `recovers`, LQ's DEX) or burns and puts
  the player at the near foot (the trigger's target 3).
- **`/crawlspace devshowcase` builds the objective gallery** (`plan/Gallery`,
  a seed tag like the showcase's). `Planner.plan` hands a gallery seed to
  `Gallery.plan`, which skips the level planner: one level, an `ENTRY` hall
  through (0, 0) where the tower stair lands, and an open 15x15 `OBJECTIVE`
  room per job off it on straight 3-wide corridors, alternating north and
  south. `Blueprinter.objective` sees `LevelPlan.gallery` and gives the k-th
  room `Gallery.job(k)`. **A new job means adding to `Gallery.JOBS`**, which
  `galleryHasEveryJob` checks against the blueprint.
- `/crawlspace info full` lists everything on every level of the dungeon you
  stand in (or your last build), from its plan and blueprint, so it answers
  for a dungeon nobody has walked. Each entry runs `goto` when clicked; the
  hover on an objective says its job.
- Survival rooms seal on the first 10-tick check that finds a player inside
  and none within 2.5 of a doorway, not at wake: a room wakes from the
  corridor, and bars dropped on a player pushed them out (Sable, 2026-10-12).
- `goto <level> <role>` now stands in a room's corner, looking across it, so
  screenshots show the room rather than a pillar.
- `goto <level> lever|locked|trap|secretdoor` stands you two cells from a
  trigger, facing it. Step onto a trap with `tp TestBuddy ^ ^ ^2`. For the lever
  or wall, aim with `tp ~ ~ ~ ~ 38` and click with
  `xdotool mousemove --window $W 640 360 click --window $W 3`.
- **`goto trap` assumes a straight line, and dressing can block it.** On
  2026-10-07 it stood the player facing a polished andesite pilaster, with
  the trap behind it and every walkable neighbour of the trap filled. Check
  the cells with `execute if block` before blaming input.
- **Disarming sneaks, and sneaking lowers the eye from 1.62 to 1.27.** From
  two cells out, the trap tile is at pitch 32, not the 38 that aims a
  standing click at a lever, and 38 lands one cell short. In general, aim at
  atan(1.27/n). Hold the key with `xdotool keydown --window $W shift`. A
  notice message does not say which trap was noticed, so look for its red
  particles: on 2026-10-07 the trap `goto` faced failed its roll, and the
  noticed one was two cells further on.
- **The rig is peaceful in `server.properties`.** A restart re-applies it and
  vanilla discards every hostile mob as it loads, so a "does X survive a
  restart" test needs `difficulty=normal` in the file, not just the command.
  Put it back afterwards.
- Give TestBuddy night vision: the dungeon is meant to be dark.
- **Store screenshots** (the four towers, 2026-10-07):
  - Restart display `:6` at 1920x1080 and resize the client window with
    `xdotool windowmove $W 0 0; xdotool windowsize $W 1920 1080`. The
    `overrideWidth` option did nothing.
  - On Vivo, `~/rig/crawlspace/place.sh <x> <z> <seed>` stands the player on
    an exact block and builds, printing the tower origin.
    `cam.sh <origin> <dx dy dz> <aim-dy> shoot` previews or shoots with F1 and
    F2. Read the origin back instead of computing it after a spreadplayers.
  - A datapack with only `"designs": {"keep": 1}` per style pins a design.
  - **1.21.11 renamed `doDaylightCycle` to `advance_time`.** The old name is a
    parse error over RCON, and the sun kept moving.
  - The shots are in Sable's `Downloads/crawlspace-screens`.
- **`Level.getHeight` answers the world's minimum Y for an unloaded chunk.** A
  build just after a teleport was refused on a coast because most of its
  footprint read as bottomless. `ground()` loads the chunk first.
- Framing a tower: spectator, then `tp X Y Z facing ox oy oz` from above and
  to one side. A camera at ground level ends up inside a tree.
- The world on the rig is `worldgen1` (`level-name` in `server.properties`).

Builds are remembered in memory only, so after a restart, rebuild the same
seed in the same place to use `goto`. The same seed means the same blueprint,
which sets 0 blocks.

## Decisions worth not relitigating

- **`Dice` (SplitMix64), never `java.util.Random` or `Math.random`.** Derive a
  stream per job with `Dice.of(seed, salts...)`, so one extra roll doesn't
  reshuffle every later dungeon.
- **Clearance is measured, not hoped for.** A corridor's centre stays at least
  `2 + halfWidth` (Chebyshev) from every room floor, so a wall always survives
  between a corridor and a room it is not entering.
- **Doorways sit on straight wall, one wide.** The floor either side of the
  door cell is the room's, and the wall either side is not.
- **Odd-sized rooms**, so there is a centre cell for a 3×3 stairwell.
- **A spur may only join a corridor already connected to the entry.** The
  nearest corridor is often the spur's own branch, and joining it made an
  island: two rooms joined only to each other. That was 90% of rejected
  attempts until fixed; `PlanCheck` caught it, which is what it is for.

## The tests prove each check can fail

`PlannerTest` breaks sound plans on purpose (walls up a doorway, breaches a
wall, makes a cliff, removes a landing) and asserts the check notices. Add one
of those for every new check. A check only ever run against good plans has
unmeasured power (LegendQuest's CLAUDE.md, "Known traps").

`RejectedTest` draws the first attempt the planner threw away
(`build/plan-renders/rejected.png`) and prints its problems. Run it when retries
climb: `manySeedsAreSound` prints the retry count and the reasons.

## Build

There is no system Java:

```bash
export JAVA_HOME=/home/sable/.gradle/jdks/eclipse_adoptium-21-amd64-linux.2
./gradlew test               # 300 seeds x 8 levels, plus the sheets
./gradlew test -Pseeds=2000  # a longer soak
./gradlew build
```

Never report success from a command that prints it unconditionally; grep the
output for `error:|FAIL`.

## Artwork

Sable's logos (2026-10-07) are in `art/`, with full-size originals on solid
black. `src/main/resources/crawlspace-icon.png` (256px square) and
`crawlspace.png` (the nameplate, 1100px wide) are cut from them with the black
cleared. The mods.toml template declares `iconFile`, `bannerFile` and
`logoFile`, as LegendQuest does. The cut flood-fills the background from the
edge after closing gaps in the outline. A plain flood fill leaked through
WadCraft's open badge and holed the dark panel behind its letters; the closing
is what stopped that. `art/` is on `main` only.

## Licence: MIT, so ideas only from GPL sources

CrawlSpace is MIT. **CityWorld (GPL-3)** and **Shattered Pixel Dungeon (GPL-3)**
were read for ideas only: CityWorld's deterministic seeded planning, contexts
and palettes, and SPD's loop builder and connection rooms. **No code was
copied**, and none may be, or the licence would have to change.

## Versions and dev ports

Branch per version, ported forwards (`main` → `mc26.1` → `mc26.2` → `mc26.3`),
as in LegendQuest (its `docs/VERSIONS.md`). **Docs live on `main` only.**

| Branch | Minecraft | NeoForge | Java | ModDevGradle |
|---|---|---|---|---|
| `mc1.21.1` | 1.21.1 | 21.1.251 | 21 | 2.0.141 |
| `main` | 1.21.11 | 21.11.42 | 21 | 2.0.141 |
| `mc26.1` | 26.1.2 | 26.1.2.95 | 25 | 2.0.141 |
| `mc26.2` | 26.2 | 26.2.0.59 | 25 | 2.0.144 |
| `mc26.3` | 26.3 | 26.3.0.33-beta (capped below .37) | 25 | 2.0.147 |

What each drop cost, so the next port knows where to look:
- **26.1:** four renames. `ServerBossEvent` takes a UUID, `SavedDataType` an
  `Identifier`, `displayClientMessage` became `sendOverlayMessage`, and
  `ChunkPos.toLong` became `pack`, with the same encoding, so seeds keep
  their dungeons.
- **26.2:** entity constants moved to `EntityTypes`. Dyed blocks are
  `ColorCollection`s (`Blocks.CARPET.pick(DyeColor.RED)`), and
  `DripstoneThickness` became `SpeleothemThickness`.
- **26.3:** structure placement was reworked. `StructurePlacement` is an
  interface, and the registry holds `MapCodec`s with no placement type.
  `ConfiguredSpread` returns its codec typed as vanilla's random spread.
  Structures sample biomes through the context's `biomeResolver`, and
  `getStructureWithPieceAt` takes coordinates.

`~/rig/verify-version.sh <branch>` on Vivo (fed `git archive <branch>` on
stdin) boots a server-only dev server for a branch on ports 25588/25598. It
checks `/locate`, `/place structure`, the loot tables and the log for
errors, then stops. Run it after every port. `/place` needs every chunk
under the buried piece loaded, which is ±120 blocks (`LevelPlan.RADIUS`),
exactly the 256-chunk force-load limit. A smaller force-load just answers
"That position is not loaded". The script writes `~/rig/cs-verify/<branch>.result`.

- **26.x renamed `Entity.getTags()` to `entityTags()`.** Main-branch code that
  touches tags needs that edit when it is carried forward.

### 1.21.1 (2026-12-24)

`mc1.21.1` (worktree `~/crawlspace-neo/mc1.21.1`), made from `main`, and
`mc1.21.1-fabric` made from that. To carry a main commit over, cherry-pick it,
then run `scripts/port26/fix1211.py`, which does the older names. By hand:
- `CrawlState` goes through `SavedData.Factory` and `NbtOps` with the same
  codec, so the saved file is the same as on later versions.
- Displays are loaded from a plain tag (`body.load(tag)`).
- The relic is `FIRE_RESISTANT`, which 1.21.2 replaced.

Nothing is lost here that 1.20.1 loses: scale, `block_break_speed`, copper
grates and tuff bricks are all in 1.21.1. Pale oak is birch, and shelves are
chiseled bookshelves. A pack that names a shelf block gets a warning and the
theme's old block.

### Fabric (2026-12-23)

Six more branches, one per version, each off its NeoForge or Forge line:
`mc1.21.1-fabric`, `mc1.21.11-fabric`, `mc26.1-fabric`, `mc26.2-fabric`, `mc26.3-fabric` and
`mc1.20.1-fabric`. Fabric Loom with Mojang's names; Fabric API and Forge Config
API Port are required. The worktrees are in `~/crawlspace-fabric`.

- **Handlers keep the NeoForge line's bodies.** `fabric/event` holds small
  classes named like the loader's events, each with a `BUS`; `FabricEvents`
  fires them from Fabric API callbacks and the `mixin` package.
  `fabric/Persist` stands in for `getPersistentData()`.
- **Carrying a main commit over:** cherry-pick it, then
  `scripts/port26/fixfabric.py src/main/java <main's CrawlSpace.java>`. It does
  the renames and names any listener the Fabric entry point lacks.
  `CrawlSpace.java` and `CrawlWorldgen.java` are the branch's own.
- **The self-test never ships** (2026-12-31). It ends by stopping the server, so it is
  a mod of its own, `crawlspace_selftest`, in `src/selftest`, built to
  `build/selftest` and loaded only by `runSelfTest`. It was inside all six 1.3.0
  Fabric jars, behind a flag. Before a release, look for `MinecraftServer.halt`
  (`method_3747` in the 1.20.1 to 1.21.11 Fabric jars) with `javap -p -c`, not `strings`.
- **`./gradlew runSelfTest` is the check to run after every port.** It starts a
  real server on the jar that ships, with a fake player, and tries about 70
  things a handler or mixin does. With the mixins taken out, 28 of them fail.
  On 1.20.1 under WSL, put `scripts/wsl-stubs` first on PATH, or the server's
  hardware probe runs for ten minutes.
- **Run it with an instance's own mods too**, but leave out any that a client
  must have: SlashRails kicked the fake player, and seventeen checks failed for
  that alone. With Lootr, the two mimic checks fail, because it takes the
  chests over.
- Mixins into lambdas name them by hand (`method_47123`, `method_17227`,
  `lambda$create$3`), so check those first on a new Minecraft version.
- Vanilla-client rig on Vivo: `~/rig/crawlspace-fabric`.
  `chain.sh "mc26.3 26.3" ...` starts a server and an unmodded client per line,
  plays a lever, a door and two digs, and leaves pictures in `out/`. It uses
  `:6`, 25587 and 25597, the same as the main rig, so one at a time.
  `one.sh mc1.21.1-neo` does 1.21.1 with more (traps, events, bosses, and a
  restart), and a folder with a `run.sh` starts as NeoForge. A 26.3
  server has its whitelist on by default.

`gradlew` lost its executable bit coming in from the Windows drive. That is
fixed on every branch; if a new script arrives the same way, use
`git update-index --chmod=+x`.

The dev server's ports are **25587 (game) / 25597 (RCON)**, the next free pair
after WadCraft's 25586/25596. Check `~/dev/README.md` on Vivo before claiming
them for a rig.
