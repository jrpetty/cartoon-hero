# Voxelia MMO — NeoForge mod

A **NeoForge mod for Minecraft Java Edition** that adds a complete MMO
progression layer: **11 skills** that level from 1 to 500, a **talent tree** and a
**signature ability** per skill, **anti-farming rules** that keep a multiplayer
leaderboard fair, and a polished set of surfaces — skills hub, per-skill detail
pages, talent tree, character profile, leaderboards, an ability wheel, XP popups,
a corner HUD and a scoreboard sidebar. Builds to a standard mod **`.jar`** via
Gradle.

- **Minecraft:** 1.21.1
- **NeoForge:** 21.1.x (default `21.1.172`)
- **Java:** 21
- **Loader:** `javafml`

## The 11 skills

Every skill levels **1 → 500** on its own XP curve, stored as a persisted player
data attachment (kept on death). Each has passive per-level rewards **and** a
signature active ability (pick it with `G` — tap to cycle, hold for the wheel —
and fire it with `R`). Exact XP per action for every source is in
[`XpRates`](src/main/java/com/voxelia/mmo/skill/XpRates.java) and on each skill's
in-game detail page.

| Skill | Trains from | Per-level rewards | Ability (cooldown) |
| --- | --- | --- | --- |
| **Mining** | stone, and ores by rarity (coal 12 … diamond 60, ancient debris 80) | break speed, Fortune on ores | Miner's Focus — Haste + Night Vision (60s) |
| **Foraging** | logs (8), mushroom blocks, leaves (1) | break speed, Fortune on wood | Overgrowth — bonemeal burst around you (45s) |
| **Combat** | killing mobs | attack damage, life steal on kills | Frenzy — Strength + Speed (50s) |
| **Farming** | ripe crops, melons and pumpkins, nether wart, cocoa, berry picking, grown sugar cane / cactus / bamboo / kelp | max health | Hearty Meal — Regen + Saturation (60s) |
| **Acrobatics** | fall damage (pays well — falls are slow, risky XP) | higher jumps, softer landings | Leap — dash (6s) |
| **Fishing** | catching fish (40 XP a catch, 60 for treasure) | luck, treasure catches (chance scales to level 500) | Maelstrom — whirlpool that drags mobs in (90s) |
| **Excavation** | shovel blocks | dig speed, Fortune on shovel blocks | Excavate — mass-dig burst (180s) |
| **Defense** | taking hits from creatures | armor + toughness, Last Stand at low HP | Bulwark — deflect damage for a few seconds (300s) |
| **Cooking** | eating, and taking cooked food out of a furnace or smoker | saturation, Well Fed regen | Feast — party-wide feast buff (600s) |
| **Alchemy** | brewing potions (45) and drinking ones with effects (20) | potion duration | Panacea — cleanse + resist (180s) |
| **Archery** | arrow hits (half the damage dealt) | Power Shot damage on full draws | Volley — arrow storm (150s) |

Fortune never applies with Silk Touch or to a block a player placed (no dupes).
Abilities are deliberately **powerful but long-cooldown** — ultimates, not spam
buttons.

## Fair play (anti-farming)

Built for public servers with leaderboards. Every rule has a config switch in the
`integrity` section.

| Farm | Rule |
| --- | --- |
| Place a block, break it, repeat | Blocks a player placed pay **no XP and no skill Fortune** when broken. Placements are remembered per chunk and follow pistons (pushes *and* sticky pulls), falling sand and explosions — a blast that breaks nothing, like a wind charge, doesn't clear them. Stripping, tilling and bone-mealed trees stay natural. |
| Cobblestone / obsidian / basalt generator | What lava and water make is remembered like a placed block; ice, Frost Walker ice and snow layers pay nothing. |
| Hit a claim-protected block forever | Breaks refused by claim/protection mods pay nothing. |
| Plant a seed, break it, replant | Crops pay **only when ripe**. |
| Mob grinders and breeders | Spawner and bred mobs pay a fraction (`farmedMobXpMultiplier`, default ¼); spawn eggs and `/summon` pay nothing. |
| AFK in a berry bush / on magma | Defense trains only from hits by creatures. |
| Shield wall, mob swarm | Defense and Archery train only from hits that land — not blocked ones, nor ones during the moment of immunity after a hit. |
| AFK fish farm | After `overfishingLimit` (10) catches near one spot within 20 minutes, Fishing XP stops there; hopping between two spots or relogging doesn't reset it. |
| Tower-jump farm, pearl spam | Acrobatics pays nothing for landing within a few blocks of a landing from the last minute, past 6 landings a minute, or for an ender pearl's landing. |
| Cycle a potion through a brewing stand | A potion pays brewing XP once — the stand marks only what a brew changed, and shift-clicking can't re-use it. Water bottles pay nothing. A wall of stands pays at most `brewsPerMinuteLimit` (27, three stands' worth) a minute. |
| Another mod's block breaker or deployer | Machines acting as a player (fake players) earn nothing and never appear on leaderboards. |
| Chorus fruit on a full stomach | Eating pays per hunger point actually restored. |
| Creative mode | Creative and spectator play never trains skills. |

Abilities respect servers too: **Excavate** breaks blocks as real player breaks
(protection mods, spawn protection and the world border apply; the shovel wears per
block and the ability stops if it breaks), **Maelstrom** leaves other players alone
unless PvP is on and never grabs anyone's pets or villagers, and **Overgrowth**
respects spawn protection.

## Progression systems

| System | What it does |
| --- | --- |
| **Talents** | Each skill has its own 5-talent tree (max rank 5 each). You earn **1 talent point per 20 levels** in that skill — 25 points by level 500, exactly enough to **max every talent** in that skill's tree. Spend them on the Talent screen (Menu ▸ Talent Tree); refund one skill's talents there with two clicks, or everything with `/voxelia talent reset`. |
| **Death penalty** | By default (`deathPenaltyMode = PROGRESS`) dying costs **20% of your progress toward each skill's next level** — it stings, but never costs a level or a talent point. `TOTAL` takes 20% of every skill's total XP instead (one death at a high level can cost dozens of levels); `NONE` turns it off. |
| **Character level & titles** | Your character level is the average of all skills. Chat shows `[Lv 260 • Expert Miner] Name` — the noun is your best skill, and the rank climbs Novice → Apprentice (50) → Adept (125) → Expert (250) → Master (375) → Grandmaster (500). |
| **Level-up feedback** | Chat line, sound and particles — no full-screen popup — plus an **XP popup** beside the hotbar (skill icon, "+N", an easing progress bar, and a gold "▲ Mining 143" card when a level lands) and a "+N" flash on the corner HUD. Hover the chat line to see what the skill gives you now. Every **50th level** is a gold ★ milestone with its own sound, and reaching **500** in a skill is announced to the whole server. Earning a talent point announces itself in chat and on the action bar. One big XP grant that jumps several levels still announces every point, perk and milestone it passed. |
| **Advancements** | A Voxelia tab in the vanilla advancements screen: a first-steps advancement for each skill, plus five for real progress — **Awakened** (first signature ability), **Seasoned** (100 in any skill), **Veteran** (250), **Grandmaster** (500) and **Renaissance** (100 in every skill). Players who were already past one when it was added get it the next time they log in. |
| **Ability feedback** | Casting glows the screen edge in the skill's colour; buff abilities (Frenzy, Miner's Focus, Bulwark…) count down an "active" timer on the HUD; your selected ability chimes and pulses the moment it's ready again. |
| **Live perk readout** | Hover any skill card on the Skills screen to see exactly what it's granting you right now — "+12.5% break speed, +25% Fortune on ores, Haste w/ pickaxe" — with the server's own numbers, talent ranks folded in. No chat needed. |
| **Perk unlocks** | Every level-gated perk announces itself with a slim toast at the top of the screen and a chat line: each skill's **signature ability** (all at level **75** in that skill — Leap at Acrobatics 75, Volley at Archery 75, and so on) plus the four passives — **Haste** (Mining 25), **Telekinesis** (Mining 100), **Last Stand** (Defense 20) and **Well Fed** (Cooking 20). The toast names the perk and tells you how to use it, and reads the real levels from config. |
| **Leaderboards** | The server records everyone who has ever played to `voxelia_leaderboard.json` in the world folder, so boards rank **offline players too**. Read them in-game at Menu ▸ Leaderboards, or with `/voxelia top <skill\|character>`. |

The server is authoritative for everything: XP, talents, abilities and
cooldowns are validated server-side; clients only render.

## UI surfaces

The mod claims **one screen keybind**. `K` opens the Skills screen — the hub — and
the **Menu** button in its top-right drops down everything else:

```
Menu ▾
  Skills [K]            ← you are here
  Talent Tree      (3)  ← unspent points show as a green pill
  Character Profile
  Leaderboards
  ───────────────
  Skill Sidebar   On/Off
  Corner HUD      Full / Ability / Off
  HUD Corner      Top Left →  (click to cycle the four corners)
  XP Popups       On/Off
```

When there isn't room beside the panel (common at 1080p, GUI scale 4) the panel
slides aside so the dropdown never covers it.

The same Menu button sits on every Voxelia panel, so you can hop between the three
screens and flip the display toggles without ever leaving the UI. ESC closes the
dropdown; ESC again closes the screen.

| Surface | Open with | Shows |
| --- | --- | --- |
| **Skills screen** | `K` / `/voxelia menu` | Card per skill with its item icon, XP bar and tooltip (live perks, ability status, next talent point); locked abilities wear a padlock; **click a card for that skill's detail page**, right-click to select its ability; Character card opens the profile |
| **Skill detail** | Click a skill card or profile tile | Big header and XP bar; a 1–500 timeline of every talent point, the ability and passives (hover for details, next unlock labelled); a "How to train" table with the XP each action pays at your real rate; the ability's description, cooldown, status and a Select button; live perks; a next-level estimate. ← / → page through skills |
| **Ability wheel** | Hold `G` | Every ability around the crosshair with icon, padlock or cooldown; point and release (or click) to select |
| **Talent screen** | Menu ▸ Talent Tree | Skill list (with unspent-point pills), the selected skill's 5 talents, a footer that tells you where your next point lands, and a two-click Refund for that skill |
| **Character profile** | Menu ▸ Character Profile, or `/voxelia profile` | Your skin's face and title, career stats (best skill, talents, XP, playtime, kills, deaths), a tile per skill, and your nearest unlock and talent point |
| **Corner HUD** | Menu ▸ Corner HUD / HUD Corner (or `/voxelia hud`, `/voxelia hudpos`) | Full mode: per-skill levels + easing XP bars and the selected ability; Ability mode: just the ability (active timer, cooldown, READY, or progress toward your first unlock). Steps aside while a Voxelia screen is open |
| **XP popups** | Automatic (Menu ▸ XP Popups) | A card per skill that just gained XP, beside the hotbar; steers clear of the sidebar and HUD |
| **Sidebar** | Menu ▸ Skill Sidebar (or `/voxelia sidebar`; off by default) | Vanilla-scoreboard-style list of all skill levels + Character line |
| **Leaderboards** | Menu ▸ Leaderboards, or `/voxelia leaderboards` | Server top ten per skill (or overall) with podium medals, your own rank in the footer |

New players (zero XP) get a one-line pointer to `K` on first login, and a welcome
toast a few seconds later.

## Commands

| Command | Side | Purpose |
| --- | --- | --- |
| `/voxelia skills` | server | Your levels and XP |
| `/voxelia stats` | server | Combat/progression stats |
| `/voxelia bestiary` | server | Mob-mastery kill tallies |
| `/voxelia talents` | server | Your talent ranks |
| `/voxelia talent reset` | server | Refund all talent points |
| `/voxelia top <skill\|character>` | server | Top ten, including offline players |
| `/voxelia grant <skill> <amount>` | server (op) | Grant XP |
| `/voxelia menu` / `profile` / `leaderboards` | client | Open the Skills / Profile / Leaderboard screens |
| `/voxelia hud` / `sidebar` | client | Toggle the HUD / sidebar (also in the Menu dropdown) |
| `/voxelia hudpos <corner>` | client | Move the HUD (`top_left`/`top_right`/`bottom_left`/`bottom_right`) |
| `/voxelia rewards` | client | Print what each skill grants |

## Keybinds (rebindable in Options → Controls)

Only three — everything that isn't an ability lives in the Skills screen's Menu.

| Key | Action |
| --- | --- |
| `K` | Skills menu (the hub) |
| `R` | Use selected ability |
| `G` | Tap: cycle to the next ability. Hold: open the ability wheel |

## Config

- **`config/voxelia_mmo-common.toml`** — the global XP rate and every reward
  coefficient, talent rules (`maxRank` — points per level are derived so a maxed
  skill fills its tree exactly), every ability's unlock level and cooldown, the
  death penalty (`deathXpLossPercent`, `deathPenaltyMode`), and the anti-farming
  rules (`integrity`: `ignorePlacedBlocks`, `farmedMobXpMultiplier`,
  `overfishingLimit`, `acrobaticsRepeatGuard`, `brewsPerMinuteLimit`). The server syncs what clients
  need to show real numbers.
- **`config/voxelia_mmo-client.toml`** — HUD visibility, mode (`FULL`/`ABILITY`),
  panel, corner and offsets, the sidebar toggle, XP popups and the ability-ready
  chime.

## Build the jar

Requires JDK 21 and network access to the NeoForge + Mojang Maven repositories.

```bash
cd mc-mod
./gradlew build
```

`./gradlew build` also runs the JUnit test suite (game-bootstrapped unit tests).
The mod jar is produced at:

```
build/libs/voxelia_mmo-neoforge-1.21.1-1.0.0.jar
```

Drop it into the `mods/` folder of a Minecraft **1.21.1** instance running
**NeoForge 21.1.x** (client and/or server).

### Run it in a dev environment

```bash
./gradlew runClient    # launches a dev client with the mod loaded
./gradlew runServer    # launches a dev server
```

### Download a pre-built jar (CI)

Every push builds and tests the mod on GitHub Actions and publishes the jar to
the rolling **`voxelia-mod-latest`** release, plus an artifact on the run page
of **[Build NeoForge mod](../../actions/workflows/build-mod.yml)**.

> ℹ️ **Build environment note.** This project was authored in a sandbox whose
> network policy **blocks `maven.neoforged.net` and `libraries.minecraft.net`
> (HTTP 403)**, so `./gradlew build` could not run *there*. It builds cleanly
> anywhere with normal network access — **verified green on GitHub Actions**,
> which compiles against the real NeoForge 21.1 API.

## Retargeting another Minecraft / NeoForge version

Edit `gradle.properties` — `minecraft_version`, `neo_version`, and the matching
version ranges — then rebuild. The Java targets the 1.21.x NeoForge API surface;
larger MC jumps may need small source updates.

## Project layout

```
mc-mod/
├── build.gradle / settings.gradle / gradle.properties   ModDevGradle build
├── gradlew / gradlew.bat / gradle/wrapper/              Gradle wrapper
└── src/
    ├── main/java/com/voxelia/mmo/
    │   ├── VoxeliaMMO.java                 @Mod entry point
    │   ├── skill/        Skill, SkillCurve, PlayerSkills, PlayerTalents, Talent
    │   ├── registry/     VoxeliaAttachments, VoxeliaEntityAttributes
    │   ├── progression/  Progression, SkillEffects, TalentLogic, Abilities
    │   ├── event/        ProgressionEvents, ChatTitleEvents, BonusDropEvents, ...
    │   ├── network/      payloads + VoxeliaNetwork (server-authoritative sync)
    │   ├── command/      VoxeliaCommands
    │   ├── config/       VoxeliaConfig, VoxeliaClientConfig
    │   └── client/       screens (Skills/Talent/Profile/Leaderboard), HUD, sidebar,
    │                     milestone toasts, keybinds, client caches
    ├── main/templates/META-INF/neoforge.mods.toml       (expanded at build)
    ├── main/resources/   pack.mcmeta, lang, advancements
    ├── main/java/com/voxelia/mmo/dev/  UiShowcase + IntegritySelfTest — dev-only (not in the jar)
    └── test/java/        JUnit tests (skill curve, talents, level cap, death penalty,
                          anti-farming rules, advancement data)
```

**UI screenshots.** `./gradlew runShowcase` boots a throwaway world, seeds a
mid-game character, screenshots every Voxelia screen into
`run-showcase/screenshots/`, and quits. CI runs it under a virtual display on
every push and publishes the images to the `voxelia-ui-shots` release, named by
commit, so UI changes always come with real before/after captures. After the last
screenshot it runs a live fair-play self-test inside the running world — real block
placement, tool use, bone meal (and bone meal beside a block in the other hand),
side-by-side sticky pistons, explosions, falling sand, lava meeting water, the brewing
stand's shift-click and throw, damage that lands or bounces off, ender pearls, fake
players — and logs a `[selftest]` PASS/FAIL line for each of 61 checks.
