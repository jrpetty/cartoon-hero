# Structural Integrity (NeoForge, Minecraft 1.21.x)

A **lightweight, deterministic structural-integrity gameplay system**. Player-built blocks must
trace a valid load path back to natural ground or a foundation, within their material's span, or
they fall. Pillars, buttresses and arches become meaningful.

This is a **building-rule system, not a physics simulator.** It deliberately favors *gameplay
clarity over realism*, *predictability over simulation*, and *local logic over global collapse*.

---

## TL;DR for players

- Natural terrain is always stable. Only blocks **you place** are checked.
- Each material can cantilever only so far from a support before it falls:

  | Material | Max unsupported span |
  |---|---|
  | Dirt / gravel | 1 |
  | Generic full block | 2 |
  | Wood (logs, planks) | 4 |
  | Stone (stone, brick, deepslate…) | 7 |
  | Reinforced (concrete, Reinforced Beam) | 12 |
  | Metal (iron/netherite/copper, Heavy Girder) | 20 |

  **Every** block you place is subject to the rules — full blocks, slabs, stairs, walls, fences,
  panes, bars, chains, trapdoors, torches, carpets, plants, redstone, signs, everything. Wooden
  slabs/stairs use the wood span and other slabs/stairs the stone span; anything without a more
  specific material is "generic" (span 2). The only exclusions are air, fluids (water/lava), and
  blocks tagged `structint:exempt` (the small escape hatch, e.g. scaffolding).

- Every building material's item tooltip shows its **strength tier** (Very weak → Extreme) and
  **max unsupported span**, so you can judge a block before you build with it.
- The three custom blocks are **craftable** (Foundation Anchor, Reinforced Beam, Heavy Girder).
- Build **pillars** under long floors, **buttresses** against walls, **arches** across gaps.
- A roof carried by two walls survives losing one wall, as long as the other is within span.
- A failing block **creaks and sheds dust** for a moment (configurable delay, default 0.75s)
  before it drops — failures are seen and heard, not instant.
- Falling blocks **hurt what they land on**, scaled by material strength — dirt stings,
  stone lands like an anvil, a metal girder is worse. Configurable (`collapseImpactDamageScale`).
- **Snow load**: snow piled on a roof eats into the span it can carry — a maxed wood roof
  sheds its far edge in deep snow, while reinforced and metal shrug it off. Clear the snow
  (or roof in something stronger) and the full span returns.
- **Any** lost support counts, not just mining: a wall foot blown out by TNT, burnt away, washed
  out by water, eaten by an enderman, or removed with `/setblock`/`/fill` brings down exactly
  what it held. Pistons carry ownership with the blocks they move.
- Overreach falls as a normal vanilla **falling block** — it drops, lands, and piles up. No
  debris, no ragdolls, no chunk-wide cascades.
- Localized in **11 languages** (EN, ES, FR, DE, IT, PT-BR, RU, ZH-CN, JA, KO, PL).
- Place the **Foundation Anchor** to root a structure anywhere (e.g. a bridge pier on a riverbed).

---

## What this is *not* (explicit non-goals)

No ragdolls. No visual physics debris. No randomness (the result is a pure function of the
blocks). No Newtonian forces or weight. No fluid dynamics. **No chunk-wide cascade destruction
unless it is genuinely unsupported.** Collapse is always the *local* set of blocks that truly
lost their load path — never "the whole connected component."

---

## 1. Core architecture

Two layers with a hard boundary between them:

```
dev.structint.core      ── pure Java, ZERO Minecraft imports. The algorithm.
        │   PackedPos          (x,y,z) <-> long, identical layout to BlockPos.asLong()
        │   CellRole           EMPTY | ANCHOR | STRUCTURAL
        │   Material            id + maxSpan
        │   GridAccess          the solver's entire view of the world (2 methods)
        │   SupportSolver       max-reach Dijkstra → which cells are stable
        │   StructuralEngine    flood a local region + solve it → which cells must fall
        │
        └── unit-tested with an in-memory grid, no game required
            (CoreSelfTest = dependency-free runner; SupportSolverTest and
             EngineDifferentialTest = JUnit)

dev.structint (+ .world/.event/.registry)  ── the NeoForge integration
            Config                 every span & budget, server-config driven
            ModBlocks/ModContent   Foundation Anchor, Reinforced Beam, Heavy Girder
            ManagedBlocks          per-chunk set of player-placed positions (data attachment)
            BlockClassifier        BlockState → role / span, via data tags
            LevelGridAccess        implements GridAccess over a live ServerLevel
            StructuralManager      receives edits, schedules checks, drains collapses
            StructuralEventHandler place / neighbour-notify / piston / tick / unload hooks
dev.structint.gametest  ── in-world GameTests: real server, real blocks, real collapses
```

The boundary is the whole point: the structural rules are a pure, testable function of a tiny
`GridAccess` interface. The Minecraft side only has to answer *"what role does this coordinate
play, and what's its span?"*

---

## 2. Data structures for tracking support

**`ManagedBlocks` (per-chunk attachment).** A `LongOpenHashSet` of packed positions that a player
placed. It is the single source of truth for natural-vs-player:

> *Any participating block that is **not** in its chunk's managed set is natural terrain → an anchor.*

Because it is a **chunk `AttachmentType`**, it serializes and unloads with the chunk for free —
no global save data, nothing to scan. This is what keeps the system chunk-local.

**`LevelStructuralState` (per-level work queues).** Two FIFO queues, each with a dedupe set:
- `pendingChanges` — positions of edits awaiting a stability check;
- `collapseQueue` — positions already proven unsupported, awaiting their fall.

Both are drained under a per-tick budget so one huge edit can never stall the server.

**Packed `long` keys everywhere.** `PackedPos` uses the exact bit layout of vanilla
`BlockPos.asLong()` (26/12/26), so the same key flows through the chunk attachment, the work
queues, and the pure solver with zero translation.

---

## 3. Block update algorithm (placement + removal)

Checks are deferred to the next level tick, so they always see a settled world and bursts of
edits are batched.

**On a player placing a block** (`EntityPlaceEvent`, lowest priority, ignored if cancelled):
1. If it's a Foundation → clear managed (it's an anchor). Else if it participates (anything but
   air/fluid/fire/exempt) → mark it managed. Multi-cell placements (beds, doors) mark every cell.
2. Enqueue its position as a pending change. (Placing usually *adds* support; the one case that
   matters is a block placed too far out — it must immediately fall.)

**On any removal** — the single `NeighborNotifyEvent` hook, which vanilla fires for every block
change that updates its neighbours (player breaking, explosions, fire, fluids, leaf decay,
endermen, `/setblock`, `/fill`):
1. If the new state isn't load-bearing (air, fluid, fire) and a player block stood there, forget it
   and enqueue a check; if a *natural* block went from under or beside a player block, enqueue a
   check. A chunk with no player blocks is dismissed in O(1).
2. Snow appearing or deepening on a player block enqueues a check of that block (snow load);
   snow melting is just another removal.
3. Our own collapses are excluded — the solve that doomed a block already accounted for it.

**On a piston move** (`PistonEvent.Post`): pistons clear vacated cells without notifying, and
blocks land 2–3 ticks later, so each fresh moving-block carrier is read directly (it knows where
it came from), ownership is moved to the destination, and every cell involved is re-checked once
the blocks have landed. Mid-move cells read as anchors so nothing is judged on a transient.

**Per tick, per level:**
1. *Change phase* (budgeted): for each pending origin, **flood** the connected structural cluster
   and **solve** it once; add every unsupported cell to the collapse queue.
2. *Collapse phase* (budgeted): pop cells, re-verify against the now-current world (so a player
   who quickly props something up isn't punished), and turn each survivor-of-re-check into a
   vanilla `FallingBlockEntity`.

**Key correctness property — one solve is complete.** The solver only relays support *through
supported blocks*, so an unsupported block can never be holding anything else up. A single solve
therefore returns the *entire* set of blocks that lose support from an edit. Collapsing them can
never destabilize a block the solve judged stable, so we can stagger the known doomed set across
ticks (gradual, local) **without** re-flooding after every block — no cascade bookkeeping, no
risk of runaway propagation.

---

## 4. The stability model (pseudocode)

Each block carries one number: **remaining reach** — how many more blocks of horizontal
cantilever it can still support. A block is **stable iff some path gives it reach ≥ 0.**

```
reach(anchor)            = CAP            // natural terrain & foundations: effectively infinite
support flows along two edge types, from any already-supported cell S with reach r:

  vertical (cell directly ABOVE S):       reach = r                  // resting on a column → INHERIT, no reset
  horizontal (4 cells beside S):          reach = min(r, span(side)) - 1   // cantilever, costs 1 per step

  (there is deliberately NO downward edge: nothing is held up by the block above it)

a cell is stable  ⇔  best reach over ALL paths ≥ 0
```

Computed as a **max-reach Dijkstra** (always finalize the highest-reach frontier cell first):

```
solve(region):
    best = {}                                  # cell -> highest proven reach
    pq   = max-heap by reach
    for cell in region:                        # seed: anchors bordering the region
        for n in 6-neighbours(cell):
            if role(n) == ANCHOR and n not in best:
                best[n] = CAP; pq.push(n, CAP)

    while pq:
        (p, r) = pq.pop_max()
        if r < best[p]: continue               # stale
        up = p + (0,1,0)
        if role(up) == STRUCTURAL: relax(up, span(up))          # vertical reset
        if r > 0:
            for h in 4 horizontal neighbours of p:
                if role(h) == STRUCTURAL:
                    c = min(r, span(h)) - 1
                    if c >= 0: relax(h, c)                       # cantilever
    return { c in region : best[c] >= 0 }
```

Why this satisfies the design:
- **Calibrated spans.** A material with span `S` cantilevers *exactly* `S` blocks from a support
  (dirt 1, wood 4, stone 7…). Verified by tests.
- **Multi-path / redundancy.** `best` is the *maximum* reach over all paths. A roof is supported
  from whichever wall is nearer; remove one wall and the near half still stands. Removing an
  intermediate block never collapses a structure that still has another valid load path. This is
  explicitly **not** single-path connectivity failure.
- **Vertical load & pillars.** A block inherits the reach of the block beneath it, so a column
  rooted on the ground carries the anchor's full reach straight up — pillars of any height stand.
  Because it *inherits* rather than *resets*, the tip of a maxed-out cantilever (reach 0) cannot
  act as a fresh anchor: stepping up one block off it buys no new span, so the "staircase" cheese
  is closed. A genuine ground pillar at the new spot still grants a full fresh span.
- **Deterministic.** The result is the unique fixed point of a monotone relaxation — independent
  of iteration order, tie-breaks, or which block was touched.

---

## 5. Performance strategy

- **Event-driven, never polled.** Work happens only when blocks change, never on a schedule and
  never as a world scan.
- **Local flood, hard size cap.** Each check floods *only* the touched structural cluster (anchors
  and air wall it off). `maxStructureBlocks` (default 32,768) bounds per-check CPU. A structure
  larger than the cap is treated as **stable** (never mass-collapsed) — a deliberate fail-safe.
- **Solve on a flat graph.** The flood gives every block a dense index and records its span, its
  structural neighbours and the reach it gets straight from any anchor; the max-reach search then
  runs on plain `int` arrays with a bucket queue — no hashing, no allocation per block.
- **Classify once.** `LevelGridAccess` resolves each block state's role and span once per pass
  (a build uses a handful of states), caches every chunk it touches, and never loads one.
- **One solve per structure per tick.** A burst of edits inside one structure (an explosion, a
  snowfall) is solved once; later edits in an already-solved structure are skipped, since the
  world can't change mid-phase.
- **Per-tick budgets.** `nodeBudgetPerTick` caps blocks analysed per tick across all checks, and
  `changeBudgetPerTick`/`collapseBudgetPerTick` cap checks and falls, so a 10,000-block demolition
  spreads smoothly instead of spiking.
- **One solve is complete (see §3),** so collapse staggering needs no re-flooding.
- **Chunk-local, self-cleaning state.** Support tracking lives in chunk attachments; per-level
  queues are dropped when idle and on unload. Unloaded chunks read as anchors, so the system never
  chases work into chunks that aren't in memory.

**Measured in a real server** (GameTest, after JIT warm-up): a full check of a solid 16,000-block
building takes **≈5.7 ms** — about 0.35 µs per block. Complexity per check is
`O(blocks + cap)`, with `blocks ≤ maxStructureBlocks`.

---

## 6. NeoForge implementation approach (events, hooks, registration)

- **Events** (`@EventBusSubscriber`, game bus, server-side only):
  - `BlockEvent.EntityPlaceEvent` → `StructuralManager.onBlockPlaced` (players only; lowest
    priority; skipped if cancelled, so claim/protection mods are respected)
  - `BlockEvent.NeighborNotifyEvent` → `StructuralManager.onNeighborNotify` (every removal path)
  - `PistonEvent.Post` → `StructuralManager.onPistonMoved`
  - `EntityLeaveLevelEvent` → re-mark landed collapse blocks
  - `LevelTickEvent.Post` → `StructuralManager.tick` (drains the queues)
  - `LevelEvent.Unload` → drop per-level state
- **Data attachment** (`NeoForgeRegistries.Keys.ATTACHMENT_TYPES`): `ManagedBlocks` on chunks,
  with a `Codec` so it persists.
- **Registration** via `DeferredRegister` for blocks, items, creative tab, attachment type.
- **Config** via `ModConfigSpec` (SERVER type): all spans and budgets.
- **Classification via data tags** (`structint:structural_wood`, `…_stone`, `…_reinforced`,
  `…_metal`, `…_dirt`, `foundations`, `exempt`) so packs can reclassify without code.
- **Collapse via vanilla** `FallingBlockEntity.fall(...)` — reuses the gravity Minecraft already
  ships. No custom physics. Collapse-spawned falling blocks are flagged (entity attachment) and,
  on landing (`EntityLeaveLevelEvent`), re-marked as player-managed so piles stay in the system.
  Blocks with a block entity (chests, furnaces, shulker boxes, signs, …) are dropped via
  `destroyBlock` instead of a falling entity, so their contents are never voided.

---

## 7. Build & test

Requires JDK 21.

```bash
gradle build              # mod jar + unit tests (downloads NeoForge + Minecraft on first run)
gradle runGameTestServer  # in-world tests: boots a headless server and runs dev.structint.gametest

# The pure structural core needs no Minecraft and runs in seconds:
javac -d out $(find src/main/java/dev/structint/core -name '*.java') \
             src/test/java/dev/structint/core/CoreSelfTest.java
java  -cp out dev.structint.core.CoreSelfTest
```

Three layers of tests, all run by CI before a jar is published:

- **Unit** (`SupportSolverTest`, `CoreSelfTest`): cantilevers, pillars, redundant roofs, arches,
  weak links, the step-up rule, snow math, local-tail collapse, the over-budget fail-safe.
- **Differential** (`EngineDifferentialTest`): the fast engine the game runs must agree exactly
  with the plain reference solver on 24,000 random structures and origins.
- **In-world** (`StructuralGameTests`, 17 tests in a real server): span limits for wood, stone
  and slabs; pillars; natural terrain; the step-up rule; foundation anchors; a roof surviving the
  loss of one wall; a creaking block saved by propping it up; supports lost to water, fire and
  wall removal; pistons carrying ownership both ways; snow load; falling-block damage; a chest
  keeping its contents; and a 16,000-block building checked, standing, and timed.

The in-world suite is verified to catch regressions: disabling the removal hook or impact damage
makes exactly the five tests covering them fail.

> Pin `neoforge_version` in `gradle.properties` to a build that matches your target Minecraft
> 1.21.x; the default targets 1.21.1.

---

## 7a. Crafting

| Block | Recipe | Yields |
|---|---|---|
| Foundation Anchor | ring of 8 Smooth Stone around 1 Iron Ingot | 4 |
| Reinforced Beam | 6 Stone Bricks (top+bottom rows) + 3 Iron Ingots (middle) | 3 |
| Heavy Girder | 8 Iron Ingots around 1 Reinforced Beam | 2 |

## 8. Tuning

Everything lives in the server config (`world/serverconfig/structint-server.toml`):
material spans, snow load, warnings and impact damage, the support cap, `maxStructureBlocks`, and
the per-tick budgets. Set
`enableCollapse=false` to track integrity without dropping blocks (e.g. on a creative server), or
`onlyPlayerPlaced=false` to subject every full block to the rules.

## 9. Known boundaries

Hardened in two passes: an adversarial audit (safe collapse routing for multi-cell blocks,
attachments and containers; no free natural anchors; O(cluster) collapses with cancellation), then
in-world testing, which closed the removal-path gap — every support loss now propagates, pistons
carry ownership, and cancelled breaks or placements can no longer leave stale ownership behind.

What remains, deliberately:

- **Programmatic placement** (`/setblock`, `/fill`, structures, other mods) isn't marked as a
  player's, so it reads as natural terrain (stable). Right for map-makers; a `/fill` build won't
  obey the rules. Removals by any of those *are* noticed.
- **Replacing** a player's block with a different one by command keeps it the player's (only
  removals are tracked, which keeps the hook cheap on redstone).
- **`onlyPlayerPlaced=false`** is an expert/experimental mode — with every block structural it can
  tear down natural overhangs and cave ceilings. Leave it `true` (the default) for normal play.
- A connected structure larger than `maxStructureBlocks` is treated as stable (logged at debug).
- Weight/load accumulation is intentionally absent — span is the single, predictable knob.

## 10. Roadmap — candidate features

A backlog of novel, on-theme ideas that reuse the span/load-path math (not yet built). Each stays
deterministic, local, and gameplay-rule-first.

**New load-graph primitives (blocks)**
- **Keystone** — a span-1 block that promotes to a full anchor the moment it gets support from two
  opposing sides within span; completing an arch makes the structure "set." (Monotone → still a
  deterministic fixpoint.) ⭐ high-impact, self-contained.
- **Diode beam** — conducts reach one direction only; lets you deliberately starve a wing.
- **Load splitter** — one strong feed in, three fixed modest branches out (a routing hub).
- **Support relay** — transmits load only while redstone-powered: switchable bridges, drop-floors.
- **Curing concrete** — placed weak, ramps a tier at a time only while continuously supported
  ("scaffold a span, let it cure, pull the scaffold").

**Anchors & load as economy**
- **Finite-reach anchors** — foundations grant a *number* (Stake 8, Foundation 64, Bedrock ∞)
  instead of infinite CAP. One-line change to the Dijkstra seed; big design space. ⭐
- **Span permits** — a consumable that raises a *chunk's* allowed span tier (area license, not
  block ownership).

**Failure as a designed tool**
- **Sacrificial strut ("fuse")** — pre-mark blocks the solver drops first; authored controlled failure.
- **Keystone demolition** — a charge that reads out how many blocks depend on this one (solver diff
  with it as air) as a redstone signal, then pulls exactly that span on command.

**Span-literate threats**
- **Sapper mobs** — mine your lowest-reach load-bearing block (the keystone), then re-query.
- **Undermine burrowers** — eat the natural ground anchor beneath a pillar's feet.
- **Overload-by-crowd** — mobs crowd a cantilever; each on a block applies a flat −1 span, so a
  horde drops the bridge from under itself. (Occupancy is an integer modifier, not weight.)

**Solver as a side-channel**
- **Spawn-proof by suspension** — maxed cantilever tips (reach 0) read as precarious → no mob spawns.
- **Structure-validated multiblocks** — a machine powers on only because it genuinely stands as one
  load path (any shape); switches off when a buttress is mined.
- **Public solver API + datapack rulesets** — reloadable span JSON plus `isSupported` /
  `remainingReachAt` and a "support flipped" event for other mods/maps.

**Environment as a span input**
- ~~**Snow load**~~ — *shipped*: snow depth subtracts span, capped, with strong materials immune.
- **Mineshaft integrity** — apply the cantilever rule to *mined-out* ceilings: player-dug tunnels
  wider than the ceiling's span cave in unless timbered. Integrity governs removal, not just building.
- **Pre-stressed ruins / donated anchors** — worldgen structures born at reach 0 (stable until
  disturbed) and mid-air/cliff foundation features to bridge off during exploration.
