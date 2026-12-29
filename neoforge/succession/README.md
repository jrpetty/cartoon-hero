# Succession

Cleared land heals itself, the way abandoned fields do, for Minecraft 1.21.1 (NeoForge 21.1).
Server-side: it works on a dedicated server or in singleplayer.

## What happens

Around every player, a few surface spots are looked at each second, and each one moves a step
along the same road real land takes:

| Stage | What grows | When |
| --- | --- | --- |
| **Bare → grass** | Dirt beside grass greens over. | In daylight, if nothing smothers it (slabs, water). |
| **Grass → meadow** | The biome's own ground cover and flowers: ferns in taigas, tulip drifts in plains, blue orchids in swamps, pink petals in cherry groves. | On sunlit grass. |
| **Meadow → scrub** | Tall grass and large ferns as scattered tufts; the biome's shrubs (sweet berries in taigas, dead bushes in deserts and badlands), a few per chunk. | Once at least a third of the 48 surrounding grass blocks already carry plants. |
| **Scrub → woodland** | Saplings of the trees the biome grows, in the proportions it grows them: birch in birch forests, cherry in cherry groves, mangrove propagules in mangrove swamps, acacia in savannas, spruce in taigas, dark oak (always as a 2×2) in dark forests, the odd giant spruce or jungle tree as a 2×2. | In an established meadow, and only as fast and as dense as the biome is wooded: a cleared forest is sprouting saplings again within a couple of hours of play nearby, savanna trees stand far apart, plains and meadows stay open, deserts never grow trees. Saplings come up faster next to a natural tree of the same kind. |

Flowers, shrubs and trees are read from each biome's own worldgen (the same place bone meal
gets its flowers), so modded biomes regrow their own plants too.

Like vanilla grass and saplings, it all works by day and rests at night. Something sprouting
gives off a few green sparkles.

### Felled trees grow back

Fell a natural tree — a trunk standing on soil under natural leaves — and a sapling of the same
species appears where it stood after five minutes, whichever log you started on (tree-felling
mods included). A 2×2 trunk comes back
as a 2×2, and dark oak only ever as a full square. The leaves have to be the tree's own — touching
its trunk, or left hanging to decay over the stump if you felled it from the top — so a log wall
or a stripped post beside someone else's tree doesn't count, and leaves you place yourself never
do. If you build on the stump or light the clearing in the meantime, nothing is planted.
Pending replants are saved with the world. Mangroves are left out: they stand on roots, and
nothing could take root where they stood.

## Staying out of your way

- **Light is a claim.** Nothing grows where block light reaches — torches, lanterns, campfires,
  glowstone. Light your base and it stays exactly as you built it.
- **Paths and fields stay clear.** Dirt paths and farmland are never touched, and no sapling or
  shrub grows within two blocks of a path, farmland, bed, chest, barrel, crafting table,
  furnace, workstation, door, fence, wall or rail (the `succession:keeps_clear` block tag).
  Trails worn by Desire Paths stay walkable.
- Coarse dirt, podzol and other natural soils are left as they are.
- Only chunks that are already ticking near a player are touched; nothing ever loads a chunk.

## Configuration

`config/succession-server.toml` (a copy in `<world>/serverconfig/` overrides it for one world), or
**Mods → Succession → Config** in singleplayer.

| Setting | Default | |
| --- | --- | --- |
| `sampling.intervalTicks` | 20 | Ticks between sampling rounds. |
| `sampling.samplesPerPlayer` | 8 | Spots looked at per player per round. |
| `sampling.radius` | 24 | How far from a player spots are picked. |
| `sampling.dimensions` | `minecraft:overworld` | Where any of this happens. |
| `growth.sproutChance` | 0.2 | How readily bare grass sprouts. |
| `growth.saplingChance` | 0.03 | How readily a meadow in a fully wooded biome sprouts a sapling. |
| `growth.meadowThreshold` | 16 | Plants among the 48 neighbours before scrub and trees can follow. |
| `respect.claimLightLevel` | 1 | Block light that marks ground as claimed (16 = off). |
| `respect.particles` | true | Sprouting sparkles. |
| `replanting.enabled` | true | Replant felled trees. |
| `replanting.delayTicks` | 6000 | Ticks before a felled tree's sapling appears. |

Data packs can extend `succession:keeps_clear` (what woody growth stays away from) and
`succession:scrub` (which worldgen plants count as shrubs).

## Development

- `./gradlew build` — builds the mod jar.
- `./gradlew runGameTestServer` — runs the game tests in a headless server and exits non-zero
  if any fail. Test template: `src/main/resources/data/succession/structure/plot.nbt`, written by
  `tools/make_plot_structure.py`. Tests and template are left out of the release jar.
- `./gradlew runClient` / `runServer` — development client and server.
