# Changelog

Every change to the Arena Engine and the modes around it, newest first.

**This file is updated with every change.** If a commit touches the engine and is
not in here, that is a bug in the process, not an omission worth living with — the
whole point is that one file answers "what is different now".

Legend: **feat** new capability · **fix** something that did not work · **change**
behaviour that was already there · **docs**

---

## Unreleased

### The Maze, rebuilt

The Maze worked, and most of it was the same grey corridor. It is now eight
places with a road into each, under a sky of its own, and every block of it is
checked.

- **feat** **Eight sections that look like eight places.** The Hive, the
  Rustworks, the Overgrowth, the Boneyard, the Cistern, the Frost Gallery, the
  Hollow and the Bloom each have their own stone, plants, lamps, haze, drifting
  air and distant sounds, and a landmark court in the middle with a waystone
  that says where you are. The name comes up as you walk in. Seven of them have
  a way out somewhere. The Hive does not.
- **feat** **Walls more than twice the height**: forty blocks, buttressed round the Glade.
- **feat** **Roads.** Each of the four doors has a paved road to the two sections
  it serves, and a sign over it that says which two. The paving gives out before
  the exit does.
- **feat** **A sky.** Cloud and night lights drawn to be seen from the bottom of a
  corridor, a sun and moon that keep the Maze's clock, and amber light before the
  doors shut. The lights turn red while the walls are moving. When somebody finds
  the way out, a column of light stands over it until it closes.
- **feat** **A chart you can plan with.** The hub's chart was coloured squares. It
  now draws the corridors people have walked, with every opening, the walls that
  move marked in amber, and a list of the eight sections and how much of each is
  known. The way out is still never on it.
- **feat** **The panel says where you are and what to do about it**: the section,
  the weather, day three of eight, and one short line on what comes next. Over it
  is the whole day as a strip, with the doors and midnight marked on it, in place
  of a second clock that was never quite the same as the first. A raid says which
  wall it is at, and whether that wall is still standing.
- **feat** **The Glade's table has a proper front page**: the day so far, what you
  are carrying, what the Glade has left, and everybody in it and their trades.
- **feat** **A Glade that is a place, not a village.** The houses, the barn and the
  tower are gone. It is woods now, thicker towards the walls, with a lake, a
  beach, one very old oak with the beds under it, a patch of crops and a dirt
  trail to each door. The lift still stands in the middle, inside a ring of
  standing stones: four for the trades, four for the skills, the orders and the
  charts, one each for food and bandages, and an arch with the bell in it.
- **fix** **A night nobody slept through.** With nobody left in the Maze but
  spectators, the night was over as soon as it began. It takes somebody in a bed.
- **feat** **Sand.** The beach and the bed of the lake can be dug, and fill in again
  overnight. The rest of the ground still does not give.
- **change** **Every game starts on a different page.** The walls still move in the
  same order for ever, but a new game comes in somewhere else in it, so the way
  out on your second first morning is not the way out on your first.
- **change** **The caches are worth finding.** Twenty-eight a day, in dead ends and
  at every landmark, and some hold a torn page that rules sections out.
- **change** **Nothing about the Maze needs a command.** Bandages and rations come
  from a bench and a barrel, races are called by sneaking and using the bell, and
  you leave from the hub. `/maze` is for operators only.
- **fix** **Black patches in broad daylight.** The game works out light after the
  blocks have gone in, and some of the Maze was being put away before its turn
  came. It is kept until it has been lit, every block's light is checked when the
  Maze is built, and again wherever a wall moves and round each player as they go.
- **fix** **Parts of the Maze could not be walked to**, and some days had no route
  to the way out until one was cut through the walls. The plan is now one
  connected piece with every moving wall shut, so no night can strand anybody.
  A test walks a hundred and twenty days of it on every build.
- **fix** **Nothing floats and nothing is half there.** Lanterns with nothing over
  them, vines left hanging where a wall had opened, fences and bars that did not
  join, single halves of tall plants, branches made of logs that only met at their
  corners. The last thing a build does now is ask every
  such block, by the game's own rules, whether it can be where it is.
- **fix** **An empty Maze ended the game.** Everybody logging out, or the server
  restarting, threw the run away. The clock now stops and waits.
- **fix** **Sleeping in the Glade blew up the hut.** Beds work, and when everybody
  is in one it is morning.
- **fix** **The way out could be sealed behind the person who found it**, if they
  found it after dark. While it is open, the doors and the walls stay as they are.
- **fix** The big Grievers were wider than the corridors, and the holes raiders
  made were narrower than the raiders. Every landmark now has a way round it that
  fits one, so there is nowhere to stand and wait for morning.
- **fix** The horde in front of the exit burned in the sunlight.
- **fix** A closing door could shut somebody inside it. It pushes them out.
- **fix** Any named potion cured a sting. Only serum does.
- **fix** The run clock could be started from beside the exit, and kept going in
  the Glade.
- **fix** The first delivery came up before anybody had a trade to be given
  supplies for. Late joiners get their share too.
- **fix** Runner experience for standing still, double crops from unripe plants, and
  credits for changing trade over and over are gone.
- **fix** The posts, desks, signs and lamps that make the Glade work cannot be
  broken by accident.

### The Fifth Sun

The Temple and the Bridge were the same run every time. The horde grew; you did
not, except for a better sword. This is the update that changes that, and gives
the place a sky, a voice and monsters of its own.

- **feat** **Blessings of the gods.** You choose a patron on arrival and one of
  three blessings after every round. Six gods, twenty-four blessings, most with
  three ranks: Huitzilopochtli sets things alight, Tlaloc's lightning leaps
  through a crowd, Quetzalcoatl makes you faster, Tezcatlipoca deals in luck and
  dodges, Mictlantecuhtli feeds you on kills, Xipe Totec keeps you standing.
  Four ranks with one god earns their devotion, which adds something extra. One
  legendary per god; a boss kill always offers one, while there is one left. You
  get one reroll, and another for every boss. The next round waits while anybody
  is choosing, for up to thirty-five seconds; then the gods choose. Closing the
  cards does not lose them: **G** brings them back (rebindable, under Aztec
  Abyss). What you carry is shown as icons under the run panel and on the recap.
  Everything goes when the run ends.
- **feat** **Blessings on player maps.** A ruleset with `"blessings": true` deals
  the same cards on the same schedule. Classic Hold and the brutal ruleset both
  have it; pick either in the Creator's Publish tab. Somebody joining late is
  owed half of the choices they missed, up to six.
- **feat** **Omens.** From round three, every two to four rounds is played under
  a different rule: Creeping Fog, the Swarm, Walk of the Titans, Volatile Blood,
  Blood Moon, Totality. The sky, the title card, the panel and the bar all say
  which. Never on a boss round and never the same one twice running. An omen
  survived makes rare and legendary blessings likelier. The old fog round is now
  one of the six.
- **feat** **Three original creatures.** The Griever, the Obsidian Warlord and
  the Devourer have their own models, textures, glowing eyes and animation in
  place of a big spider, a ravager and a warden. The spider, ravager and warden
  underneath are untouched, so everything that worked on them still does.
- **feat** **Bosses with moves.** Stand off from the Warlord and it leaps to where
  you were. The Devourer calls the dead up through the floor under every hunter.
  Both draw the ring they will hit and give a second and a half to leave it.
- **change** **A boss is as tough as the squad fighting it**: each hunter past the
  first makes it 55% tougher. The Warlord also has more health than before, to
  answer blessings.
- **change** Bosses are only outlined when nobody is within 38 blocks of them.
- **feat** **A sky.** The Abyss was black. It now has a carved sun-stone eclipse
  over the temple, stars, two ranges of far-off pyramids with fires on them, and
  light that changes with the round, the omen and the boss.
- **feat** **The gods are on the Temple's wall.** The wall round the arena was
  forty-eight blocks of bare stone. It now carries the faces of all six gods and
  two sun stones, each the full height of the wall. They are dark when a run
  begins and wake one by one, the first with round one and the last with round
  twenty, so the walls show how far you have come. Worlds that already have a
  Temple are painted the next time they load; nothing has to be reset.
- **change** The arenas are much clearer. They had the Nether's fog on top of
  their own, which began five blocks from your face; now there is one fog, and
  it begins at forty on round one and closes in as the rounds climb. The
  Creeping Fog omen is as thick as it was.
- **feat** **Original sound and music.** Twenty-seven sounds made for the mod.
  The music is three layers of one piece, and how much of it you hear follows
  the fight: a drone between rounds, drums in a round, the rest for a boss. The
  Maze has a piece of its own: a tune in the Glade while the doors are open,
  gears and groaning stone once they shut, and a pulse that rises as a Griever
  gets near you, which is worth listening for.
- **feat** **Hits you can read.** Damage comes off what you hit as a number, the
  crosshair marks hits, criticals and kills, quick kills build a named streak,
  and the camera shakes for a slam. The shake follows the game's own Distortion
  Effects slider, down to none.
- **feat** **The portal's cards show the places**, photographed in the game.
- **fix** **Night in the Maze is dark when it starts.** The doors sealed while
  the sun was still up, and the first minute or two of every night was in
  daylight. The sun now sets through the last minute before the doors close, and
  the sky lightens through the last minute before they open.
- **change** Grievers have their own calls, and their footsteps are timed to
  their legs. They smoke much less, now that there is something to see.
- **change** The Devourer no longer keeps you in the dark. The warden it is built
  on blinds everybody near it, over and over, so the last fight of the run was
  against something you could not see.
- **change** The red flash when you are hurt is a third as strong.
- **fix** **The Bridge could win itself.** The horde comes in 132 blocks from the
  door you arrive at. With a view distance of eight chunks or less that end was
  not loaded, so the wave was written off as gone: rounds cleared with no kills,
  and round twenty handed over the run. The arena now keeps its own ground
  loaded while somebody is in it, whatever the server's view distance is. Player
  maps do the same.
- **fix** **Breakers crossed the whole Bridge in three to five seconds.** Four
  speed bonuses had been stacked on them, and in Minecraft the ground a mob
  covers goes up with the square of its speed. They now run at 6.5 blocks a
  second when they first appear and 9 at most, against a sprinting player's 5.6:
  you have fourteen to nineteen seconds to meet one before it is at the Heart.
- **change** Nothing else in the horde runs faster than 7 blocks a second before
  an omen has its say. Late vindicators and pillagers were reaching 10.
- **fix** **Both Temple bosses arrived inside the pyramid**, in solid stone, and
  stayed there. They now arrive at the foot of the south stair, on the nearest
  ground they fit on, and are let out if a leap ends inside a wall.
- **fix** A boss that vanishes from the world is no longer counted as beaten. It
  comes back five seconds later, as hurt as it was.
- **fix** The round bar went on naming the last round, or a dead boss, until the
  next one began. It now counts down, or says who is being waited for.
- **fix** F1 hides the run panel along with the rest of the screen.
- **fix** You arrived half a block off the arena's centre line, so the Bridge's
  door and the Temple's stair sat to one side.
- New setting: `enableBlessings` in the mod's config file, on by default.

### Player maps play like the built-in arenas

- **feat** **A run panel for player maps and play-tests.** A map played on the
  engine showed nothing but a boss bar, and on a map with a points economy -
  most of them - that meant a whole run without ever seeing your points: your
  balance only appeared while you looked at a shop sign. The same dark plate
  the Temple and the Bridge use now sits in the top left: the map's name, the
  round (and the last round, on a finite ruleset), how much of the wave is
  left with a bar, the countdown between rounds, your points in the map's own
  currency, your kills, the squad, and the objective. Lobby, countdown and
  script-driven maps get their own wording. The H key hides it like the arena
  panel, and it takes itself down if the server stops sending it.
- **feat** **A recap at the end of a player map's run.** It ended on "The run
  is over." in chat. A run that comes to something - everybody down, the last
  round cleared, banked at an extraction, a script calling it won or lost -
  now gets the same end-of-run screen as the arenas, with the map's name, the
  round reached (or the time lasted, on a map with no rounds), kills, the
  points you finished on and your personal best on that map. Stopping a
  play-test by hand gets none. The recap arrives after the trip home, so the
  loading screen can no longer swallow it.
- **feat** **Every card in Player Maps shows the map's record**: the furthest
  round anybody has reached on it and who, solo or in a group, or "no record
  yet - be the first".

### The Map Creator, without a single command

Every authoring tool was an `/arena` command, and every one of them is
operator-only - so the password that let a player into the Workshop let them
build and nothing else. They could not check a map, test it, save it or put it
on the portal. They could not even leave: the Workshop had no exit, and the
commands that would have taken them out were the ones they were not allowed to
run.

- **feat** **The Creator Console.** Right-click the air with the Map Wand. Three
  pages: *Build* (what the wand has marked out, Check the map, a ruleset
  picker, Play-test / Stop the test), *Publish* (save the marked-out area under
  a name, set its title, pitch, difficulty and rules, publish it, update it,
  take it off the portal) and *Markers* (every marker the engine reads, one
  click to put its sign in your hand, with what each is for). It runs the same
  code the commands run, gated on being in the Workshop and being let in -
  not on being an operator.
- **feat** **A password box** instead of `/creator <password>`: the portal's
  Map Creator tile opens it when the Creator is locked, the word is shown as
  dots while you type it, and a wrong guess says so. One guess a second.
- **fix** **The Workshop has a way out**: a signed lodestone in front of the
  arrival pad, and the console's *Leave the Workshop*. Where you were, the
  game mode you were in and everything you carried are put away on the way in
  and given back on the way out - nothing made in creative follows you into a
  survival world. (Somebody already inside from before this change has nothing
  put away; they go to the world spawn in the default game mode and keep what
  they hold.)
- **fix** **Playing a published map no longer strands you in the Abyss.** The
  run ended and left everybody standing at the map's slot, thousands of blocks
  from anything, with no way back short of dying. The portal now remembers
  where you came from, and the end of the run sends you there.
- **change** The welcome lines and the wand's lore describe the console and
  the exit stone instead of listing commands.
- **fix** **A play-test that ends by itself puts you back to building.**
  Everybody down, or the map won, left the author in survival in the
  Workshop - and the console no longer offered *Stop the test*, because there
  was no test to stop. They are put back in creative, healed.
- **change** The console's Build page lays out the six steps from nothing to
  the portal, with a tick against each one it can see is done. The check's
  findings take their place once there are any. It used to say "press Check
  the map", which is the fourth thing to do.
- **change** **The stock rules are called by their name.** The console said
  "Built-in rules" and the portal said "Classic Hold" for the same map; the
  console uses the ruleset's own name now, and a play-test runs exactly the
  rules the published map will.
- **fix** The Publish page's Difficulty and Rules buttons were cut off
  ("Rules: Built-in rul"). They have captions and show only the value. The
  title and pitch boxes open at the start of the text, not its last forty
  characters. "1 ways in" is "1 way in".
- **fix** The play-test's chat line still said to type `/arena stop`.

### The arenas, start to finish

- **fix** **You arrive in front of the portal frame, not inside it.** The
  frame's diamond side was a hand's width from your left eye: a cyan wall down
  the edge of the screen for the opening seconds of every Temple and Bridge
  run. You now step out of it, centred on the opening.
- **fix** **Player maps face you into the map.** Arrival kept whichever way you
  were facing, and the portal sends everybody in facing due south - so on a map
  whose spawn sat against its south wall, the first thing you saw was the wall,
  with the horde coming in behind you. Spawns and respawns now face the middle
  of the map, or the nearest way in when the spawn is the middle.
- **fix** **Temple arrivals face the pyramid.** The arrival facing said SOUTH
  while its own comment, and the portal frame's, said "toward the temple" - so
  every run began staring at the south gate nine blocks away, with the first of
  the horde coming out of the arch you were looking at.
- **change** **The horde comes out of a gate nobody is standing near.** A gate
  with a player within 24 blocks is skipped while another will do; with every
  gate crowded the farthest is used, so a wave is never held back by where
  people stand. The Temple's south gate stops spawning into a fresh squad's
  faces.
- **fix** **A round could never end.** A wave mob that failed to spawn was still
  counted alive, and a mob that left the world without dying - removed by
  another mod, refused on join, lost with an unloaded chunk - was waited for
  for ever. Failed spawns are written off, and every two seconds the round's
  alive-count is checked against the mobs actually there; three misses in a
  row and it is corrected.
- **feat** **The Bridge fort has a back door.** Players arrive behind the fort,
  and the only way in was round the outside to the gateway facing the bridge.
  An iron postern with a button on each side now opens from the arrival
  straight into the courtyard. Zombies cannot open or path through an iron
  door, so the bridge is still the only way in for them. Existing worlds get
  the door cut on their next run.
- **fix** On the Bridge, the round-ten boss "charged from the temple steps".
  It comes thundering down the bridge now.
- **fix** The extraction glyph was announced as "to the south" to everybody.
  It now says how far and which way it is from where each player stands.
- **change** The Abyss is lit like the Nether (ambient light 0.1, was 0): the
  arena geometry reads at a glance, and the fog and red haze keep the mood.
- **change** The first trip into a fresh maze shows the build's progress above
  the hotbar every second instead of one chat line and then silence.
- **feat** **Leave the maze from the hub.** The only voluntary way out was
  typing `/maze leave`. The Glade hub (M) has a *Leave the maze* button now,
  which asks twice and only works from inside the Glade - out in the corridors
  it would be a way to step out of a Griever's reach with a click.

### Every screen can finally be seen

Since 1.20.2, vanilla's screen render paints the background itself. Every
screen in this mod painted its background, drew its panels and text, and then
called the vanilla render for its buttons - which painted the opaque backdrop a
second time, over all of it. Only shadowed text, item icons and buttons
survived. The picker's cards had no bodies, the trade sheet's columns were
empty, the Glade's chart was a black square and "Your runs" looked blank. The
first full client tour photographed it; nobody had ever seen these screens as
written.

- **fix** **All ten screens draw in the right order.** A shared base
  (`AbyssScreen`) owns it: backdrop once, then the screen's own content, then
  widgets, then tooltips. The order cannot be got wrong by a subclass any more.
- **change** **One palette and one set of shapes** (`UiKit`) for every screen:
  raised panels, tags, meters, a stepped-pyramid ornament under the mastheads,
  and secondary inks chosen against the ground they sit on - the old "faint"
  grey was seven shades off the backdrop. Body text is drawn with its shadow.
- **change** **The portal picker, rebuilt.** The two arenas side by side as
  cards (pitch, difficulty, your best round), and the Maze, Player Maps and Map
  Creator as tiles of their own - no more dark-grey captions on grey buttons.
  Cards and tiles are real widgets: Tab, Enter and the narrator all work.
- **fix** **Records no longer overlaps itself.** The SOLO/GROUP headers sat on
  the tab buttons and the map title on the first row. Map paging moved up
  beside the title; runs from a map that has left the portal still get a name.
- **change** The run recap names the arena and the kind of run, shows the
  round large, lays its stats out in two columns and counts down on its button.
- **change** **The arena HUD names the map you are on** ("THE LONG BRIDGE",
  not "THE AZTEC ABYSS" everywhere) and shows how much of the wave is down as a
  bar. The round boss bar names the map too. The squad panel stacks under it.
- **fix** The low-health vignette's side bands faded top to bottom instead of
  inward from the edges.
- **fix** Animations on screens ran by frame count - twice as fast at 120 FPS.
  They run by time now.
- **fix** **Every screen fits at GUI scale 4** - what "Auto" picks on a 1080p
  monitor, so what most players have. The trade sheet's four columns hung off
  both sides of the screen, the induction's cards ran under their own button,
  and the order slate, the victory sheet and the console were cramped. The
  Glade's screens and the Creator Console now keep the layout they were
  designed for and draw at the largest whole GUI scale that gives it room -
  scale 3 inside scale 4 at 1080p - so every font pixel is still a whole
  number of screen pixels and the text stays sharp. Clicks are converted to
  match. The portal's own screens lay themselves out at any size.
- **feat** The tour photographs every one of those screens at scale 4 while it
  is open, and clicks a real tab at that scale - through the mouse handling,
  not by calling the button - to prove the clicks land where they are drawn.
- **fix** Item tooltips on the induction and the requisition slate are drawn
  at the pointer, at the GUI's own scale. Drawn inside a fitted screen they
  were placed against the wrong screen size and drifted away from the cursor
  near the bottom and right edges.
- **change** Player Maps prints the game a map plays - the ruleset's name and
  its whole pitch - under its own heading. It shared one line with the name
  and was cut off at the card's edge, usually on a dash.

### The Maze looks like the Maze

- **fix** **Grievers were drawn as plain oversized spiders.** The skin layer
  checked a tag that only exists on the server, so it never applied on any
  client. It now reads the Griever team, which every client is told about.
- **change** **A new Griever skin**, painted onto the spider's actual UV
  layout: armoured plates, a riveted spine with glowing vents, jointed metal
  legs, mandibles, and eight amber eyes that stay lit in the dark. Regenerate
  with `tools/griever_texture.py`.
- **fix** **Day one is day one.** The HUD and the hub said DAY 0 while the bar
  and chat said Day 1.
- **change** The maze bar drops the layout's internal name ("doors_day_0") and
  reads "Day 1 · Doors seal in 24:51".
- **fix** **The hub's Trade sheet and Order slate buttons typed commands on
  your behalf**, so on a server that restricts commands they did nothing. They
  ask the server directly now.
- **change** Messages that told players to type `/maze …` point at the place
  in the Glade instead (the Slate by the Box, the Trade Board, the hub key as
  you have it bound).

### The Outpost is retired

- **change** **The third arena is gone** - the map, its economy, shop, Mystery
  Box, power-ups, draughts and boarded windows. The picker shows the two arenas
  that are finished.
- **fix** Nothing anybody owned is lost: gear the Outpost was still holding in
  its vault goes back to its owner the next time they log in, added to what
  they carry, overflow dropped at their feet. A stored choice of the old map
  becomes the Temple. Its old records stay on disk; it no longer gets a page
  of its own in Records, and runs on it still show in "Your runs".
- **change** The monuments lose their third column, and a monument raised
  with three columns has the stale one cleared on its next rebuild.

### The tour

- **fix** Screenshots wait for the screen to have been drawn for several
  frames - the first tour photographed two loading screens.
- **fix** The between-rounds shot put its camera inside the floor.
- **feat** New shots of the maze itself: from above, down a corridor, and a
  Griever close up at night.
- **feat** The Map Creator, end to end: the lock, a small arena built and
  marked, the console, the check, a play-test, saving, titling and publishing
  it, leaving, and playing it from Player Maps.
- **fix** The maze aerial looks down more steeply: at a shallow angle the top
  of the frame was sections the software renderer had not built yet, which
  came out as wall tops hanging in the sky.

### The build boots a server before it ships

Nothing in this project had ever run before it reached the live server: CI
compiled the jar and a human read the bytecode, and the first process to load
the mod was the production server, in front of players. That is where every
recent error came from, and it stops here.

- **feat** **A headless dedicated server boots the mod in CI**, on every push,
  before the jar is published. NeoForge's game-test server starts with the mod
  installed, runs the smoke tests below, and fails the build if any fails - or
  if the boot itself throws. Any stack frame of the mod's own code in the boot
  log fails it too, so an exception swallowed in a tick is caught, not shipped.
  A build that fails never becomes the dist jar.
- **feat** **Smoke tests** (`gametest/SmokeTests`): both dimensions load; all
  eight shipped rulesets parse with zero unrecognised keys and zero script
  warnings, carry a title and blurb, and the free-mode ones actually parse as
  free (the Key Hunt bug, as a test); the maze's fixed geometry agrees with
  itself (holes never in the Glade, doors on the rim, every layout's exit
  exists); every hand-written payload codec round-trips; the map validator
  reports a missing spawn against real chunks.

### Nothing of the Abyss follows you out

- **fix** **The round bar no longer haunts the overworld.** Every planned exit
  tore it down; any other route out of the dimension (a portal, a teleport, an
  operator) left "The Aztec Abyss — Round 7 | 340 pts" pinned to the top of
  the screen, driven by a run you were no longer in. Leaving the dimension by
  any route now clears the round bar, the Heart bar, the engine's bar and the
  in-run HUD state. Walking back in re-creates them.
- **change** **The re-entry countdown is gone from the overworld HUD.** It sat
  in the top-right corner for up to twenty hours. The portal already says the
  same thing when you touch it, which is the only moment it matters.

### Coming up into the Glade

- **fix** **The induction screen actually opens.** Arriving in the maze with
  no trade used to freeze you in the Box while chat told you to right-click a
  post on a board you could not walk to — a soft-lock with instructions. Now
  the decision is put in front of you the moment you arrive: four cards, one
  per trade, with the pitch, the actual kit you would come up with as item
  icons (hover for names), who already wears it, and what your first rank
  buys. Pick one to read the long version; press the button to come up as it.
  Keys 1–4 and Enter work too. Re-sent every few seconds as insurance against a
  packet lost in the dimension change; a repeat refreshes the roster in place
  rather than yanking you back to the top.
- **fix** **No more zoom on arrival.** The old hold was Slowness at amplifier
  250, and vanilla scales the field of view with movement speed — so a speed
  of nothing halved your FOV and held it there. The hold is now the screen
  itself (a screen you cannot dismiss blocks every movement key by the ordinary
  rules), plus a silent horizontal anchor as belt-and-brace. Nothing touches
  your camera, your speed or your legs.
- **change** The `/maze job` chat spam every five seconds is gone with it.

- **feat** **Treating is a right-click, not a command.** The Med-jack's whole
  job is being physically there, and it was reached by typing `/maze treat`.
  Now a Med-jack right-clicks the runner who is Changing; the command still
  works for anyone with it in their fingers, and both land in the same place.
  Every "type /maze job" hint in the maze now points at the board instead.

- **change** **A treat holds the Changing off for five minutes.** It bought
  thirty seconds (forty-five at rank two) on a ninety-second clock - a stay of
  execution, not a rescue. Now five minutes at rank one, seven and a half at
  rank two, plus a minute per rank of Steady Hands; rank three still cures
  outright once a day. Times are shown as minutes and seconds.

### The portal picker fits its window

- **fix** **Cards no longer overlap the header or the buttons.** The stack was
  centred by an offset that went negative when three full cards (about 240px)
  met a 1080p window at GUI scale 3 (about 190px to give) — so the Temple's
  title sat on the subtitle and the Outpost's record row sat under the first
  button. The layout now yields instead of overflowing: the shelved map folds
  to a one-line strip and the gaps tighten; if that is still too tall, every
  card keeps title, tag and record and drops its blurb. Decided per frame from
  the live height, so resizing cannot leave the wrong shape behind.
- **change** Card bodies are visibly lighter than the backdrop (they were seven
  shades apart, which on most monitors is no card at all), and the empty
  "Player maps" button is readable rather than grey on grey.

### The maze learns object permanence

- **feat** **Grievers go home.** One with nobody to hunt used to stand exactly
  where its last chase ended, forever. Now it walks back to the nearest
  Griever hole and prowls the mouth — the holes become the geography of the
  night, and the corridors near one stay frightening at all hours because that
  is where the unemployed wait.
- **fix** **No more wall-hack locks.** A forced target (spawn, noise, the
  Risen's roar) was permanent: a Griever that heard you once would pathfind at
  you through every wall on the map until one of you died. The lock is now
  perception — line of sight or noise in earshot keeps it warm, ten quiet
  unseen seconds break it, and vanilla's own re-acquisition already needs line
  of sight. Round a corner, go quiet, and you have actually escaped. A dry
  rasp marks the moment it loses you. Venom now breaks a lock too.
- **feat** **Solo scaling.** The maze assumed a squad: the cap scaled count
  per runner, so a lone runner met as many Grievers per head as a crew of five
  and each took three times as long to kill with nobody to peel it off. Solo
  Grievers now carry ~60% health and pull their blows, duos ~80%, three-plus
  is full strength; a small crew's night also fills slower, and a lone
  defender's raid is two attackers at a three-wide breach instead of three at
  four. Announced each morning — a hidden handicap reads as an easy game, not
  a fair one.
- **feat** **Waypoint torches on the chart.** The hub's chart page now draws
  every standing soul-torch waypoint as a flickering soul-flame point, block-
  precise, swept against the world at open so a torch the reshape walled over
  is not still burning on the sheet.

### The engine: tension, shelves, and honest publishing

- **feat** **The Director is authorable.** Its pressure reading was
  engine-private. Now `when: {"intensity": {"at_least": 70}}` reads it (0–100),
  `pressure_high` / `pressure_low` fire once at the turns (70% up / 30% down,
  with hysteresis so boss music cannot stutter), and `{intensity}` / `{pace}`
  are placeholders. Works in free mode too — nothing to pace there, but the
  measurement means just as much. See MAPMAKING.md, "The Director, scriptable".
- **feat** **Rulesets introduce themselves.** `title` and `blurb` fields; all
  eight shipped rulesets got an authored sentence each. Shown in `/arena
  rules` and on the portal's new browser — a menu of games instead of a shelf
  of file ids.
- **feat** **Player maps are browsable on the portal.** The picker's cramped
  row of four buttons became one door to a scrolling shelf of cards — every
  published map, however many, with title, author, difficulty, the author's
  pitch, and which game it plays (the ruleset's own title and blurb).
- **feat** **Publish-time validation now pairs map with ruleset.** The one
  moment both are in hand catches the mistakes neither side can see alone: a
  script rule testing a region no `[Region]` on the map is named for, and an
  `open_area` no door or horde marker carries. A clean scan now says so out
  loud, so silence is never ambiguous.
- **feat** **Defend objectives change colour as they die.** The bar fragment
  was the same white at 600 health and at 12. Green while healthy, amber from
  three-fifths down, red past three-quarters gone — percentages of whatever
  `hp=` the author wrote.
- **fix** **The ruleset linter stopped crying wolf.** Seven root keys the
  parser genuinely reads — `lobby`, `progression`, `skills`, `items`,
  `classes`, `waves`, `functions` — were reported as unrecognised, teaching
  authors to ignore the one warning system the format has.
- **fix** **keyhunt.json actually plays.** Its `mode: "free"` sat at the root
  where the parser never looks (free mode lives under `rounds`), and its
  `respawn: true` was a boolean where an object is read — so The Key Hunt was
  silently running as a default round-survival with respawns off. Its unread
  `display` name became the new `title`.

### The doors grind shut

The Glade doors used to teleport between open and sealed in one tick — the most
dramatic moment in the source material, spent on a block update. Now they take
five seconds either way:

- **feat** **A closing you can watch — and dive through.** Each door's slab
  crosses the passage in four moves, twenty-five ticks apart, outer columns
  first. The last thing to exist is a one-block slit down the centre; someone
  sprinting for the Glade at dusk has until the fourth grind to make it. Opening
  runs the same order backwards, so at dawn the slit appears first and widens.
- **feat** **It sounds like stone.** Every move is a grindstone scrape at each
  door plus a puff of deepslate dust off the moving column; the final move lands
  with an anvil boom and "The doors have sealed." / "The doors are open. Run."
  The closing broadcast warns "§c5 seconds" the moment it starts.
- **change** Boot, new-game and reshape convergence stamp the doors instantly
  and silently to whatever state the clock says — the animation only plays for
  a real transition, never as a correction. A restart mid-grind resolves to the
  finished state.

### The Changing, scored properly

The first cut froze a full-grown Griever in place for the drama and called it a
husk. A statue with particles on it is not a transformation — the transformation
is the size. Rebuilt as a scene:

- **feat** **It grows.** What stands up starts at a third of scale — something
  small and wrong on the floor where a person just was — and swells to full size
  across the rise, driven through the scale attribute tick by tick, convulsing as
  it comes. Stone-brick debris kicks out of the floor the whole way: clawing out,
  not materialising.

- **feat** **The name is the reveal.** Until the roar the tag over the husk is
  drawn with §k — the font's scrambling glyphs — static that has not resolved
  yet. At the roar it snaps to the victim's name.

- **feat** **Scored, with a held breath.** The heartbeat quickens from every
  twelve ticks to every four, pitch climbing; something structural cracks on the
  off-beats; at the halfway groan everyone within twenty blocks takes a pulse of
  Darkness — the warden's own trick, the corridor's light dying around it. Then
  the last dozen ticks are silent and still. Nothing. The roar lands out of that
  silence with thunder under it, and the shockwave puts anyone stood over the
  husk on their heels.

- **feat** **The victim's last ten seconds are a ramp, not a reminder.** Their
  heartbeat climbs second by second where everyone can hear it, and in the last
  five their own screen closes in — pulsed Darkness while the world goes out for
  them specifically. A turned player gets their own parting words on the
  disconnect screen: what stood up wears your name, and your Glade has to put it
  down.

- **feat** **A Risen occasionally sounds like who it used to be** — one quiet
  player-hurt sound roughly every ten seconds. The cheapest line in the feature
  and the one that will get clipped.

- **fix** **Restart insurance.** The rise lives in a static map, so a server
  stopping mid-scene reloaded the mob as a no-AI, invulnerable statue that could
  never be finished or killed. Any Risen found frozen with nobody driving it is
  released on the spot, checked from the Griever sweep with the list it already
  holds.

- **fix** The rise no longer calls `finalizeSpawn`, which is where vanilla rolls
  skeleton jockeys — a passenger on the husk would have turned the worst moment
  in the maze into a joke. It also no longer inherits a random pack roll: every
  Risen is the same fixed monster, because it is the same story every time.

### feat — the Changing pays off, and every run is remembered

- **feat** **The fourth sting no longer just kills you.** Whoever the venom takes
  gets back up as a Griever wearing their name, and the Glade has to put down
  somebody they were running with an hour ago. It is the single most quoted thing
  about this setting and it has never actually happened in the mod until now.

  The victim's side is untouched, deliberately: same damage, same record, same
  trip out of the dimension, same lockout. Nobody controls what stands up — a
  player who dies and then gets to play the monster has not lost anything.

  It comes up over two and a half seconds rather than appearing, because a
  monster that blinks into existence is a spawn and one that claws out of the
  floor is an event. Three beats: the floor gives (warden emerge, a shriek, a
  column of soul), the husk swells on a widening ring of soul-fire with a
  heartbeat under it, it cracks at the halfway mark, then it roars, thunder
  lands, and it takes its first target. It cannot be hurt or move while it comes
  up, so the drama is never a free hit for either side. Named and name-visible,
  unlike every other Griever in the maze — you are meant to read this one from
  down the corridor and know exactly what it is.

- **feat** **`RunHistory`: what happened, run by run.** The boards answer "who is
  best", which is a question about other people. Nothing answered "how did I do",
  which is the one a player actually asks — and the game kept no memory of it at
  all. Outcome, day or round reached, how long it lasted, kills, how much of the
  maze you had charted, squad size, and when. Twenty runs per player, newest
  first: a diary, not an archive.

  Recorded at every ending — escaping the maze, being taken by it, turning, and
  banking or losing an arena run.

- **feat** **The Records screen has two tabs now**, still one press from the
  portal where it always was. **Records** is the boards as before. **Your runs**
  is the history: a summary strip (runs kept, got out, best, kills, and a count
  of how many times you turned) over one card per run, scrollable. Each card
  leads with its outcome in the colour of what happened — gold for getting out,
  red for being taken, and a deeper red for the Changing, which is its own ending
  and looks like one.

  The history rides in the same packet as the boards, because somebody opening
  Records at the portal is asking both questions at once and two packets to
  answer one press is a screen that arrives in pieces.

### fix — the maze rebuilt itself on every boot

The other half of the report, and the half that actually explains "quite an
issue when it reboots".

- **fix** **The maze is no longer raised at server start.** `LevelEvent.Load`
  fires for *every* dimension when the server boots, and the maze's handler
  called `MazeBuilder.beginIfNeeded` there — so on any world whose maze was not
  already stamped, every single boot kicked off a full 576-block build, loading
  and writing every chunk in the map, with nobody on the server.

  The cruel part: **deleting the maze dimension to clear the problem up
  guaranteed the next reboot did the most expensive thing possible.** That is
  the exact remedy a server admin reaches for, and it made things worse.

  It was also redundant. `sendToMaze` already calls `beginIfNeeded` and queues
  whoever asked with a progress message while it stamps, so the map is raised by
  somebody wanting to walk into it — the only moment it is actually needed.

- **fix** A player standing in a maze that was never stamped — logged out in it,
  or the dimension deleted under them — now triggers the build. Checked once a
  second and only when the dimension has somebody in it, so an empty maze still
  builds nothing.

### fix — the maze ran itself on an empty server

Reported from production: the maze dimension appeared to be loaded the whole
time, the log filled with ModernFix `ENTITY_MOUNT ... would cause deadlock`
warnings naming Grievers, spiders and chickens, and reboots got slower and
slower. All three are the same bug.

- **fix** **An empty maze now does nothing at all.** `MazeRuntime.tick` returns
  immediately when no player is in the dimension — no clock, no spawns, no
  block writes, no entity sweeps.

  The old guard was one tick away from correct and never got there. It ended the
  game when the last player left, and ending a game calls `newGame()`, which sets
  `played` back to `false` — so on the very next tick "empty and never played"
  read as *carry on*, and the whole simulation ran again on a server nobody was
  on. Every night it called `MazeNight.fall`, which probes block states right
  across the 576-block map to find corridors — **loading chunks all over the
  maze** — and spawned a batch of mobs with `setPersistenceRequired()` so they
  never despawned. Nothing cleared them. That is the accumulation, the chunk
  loading, and the slow reboot.

  The warnings are the same story: `fall` calls `finalizeSpawn`, and vanilla
  rolls **spider jockeys and chicken jockeys** there — mounting emits
  `ENTITY_MOUNT`, and emitting it during chunk load is exactly what ModernFix
  warns about. Both the spawns and the chunk loads stop with the guard.

  Also running unattended: the midnight reshape rewriting ~14,000 blocks, the
  job board rewriting its signs once a second, and a day-stalker Griever spawned
  every day.

- **fix** **`endGame` sweeps the night away with the Grievers.** Nightlife is
  spawned persistent so it does not evaporate mid-fight, which means something
  has to clear it, and the moment an empty maze should be empty is when the last
  player leaves. Previously it stood in the region files until the next game's
  dawn — on a quiet server, indefinitely.

**Existing worlds:** the guard stops any further accumulation, and the sweep
clears what a finished game leaves. A world already carrying thousands of mobs
from before this fix gets cleaned on the next game's dawn (`MazeNight.lift`),
or immediately by deleting the maze dimension — it rebuilds itself.

### The Glade's front door — a HUD, a hub, and the chart drawn at last

The maze's UI grew the way settlements grow lanes: four screens, eleven
commands, and a boss bar one line long. The facts a player steers by — the door
clock, the sting tally, what they carry — lived in chat scrollback, which is to
say they lived in memory. This gives them a fixed place on the screen.

- **feat** **The maze HUD.** A quiet top-left panel, maze dimension only: day
  and threat, the door clock (green while the day is yours, amber inside the
  warning window, breathing red in the last thirty seconds), your trade in its
  colour, sting pips when you are stung and a CHANGING countdown when you are
  worse, your carry and run clock when you have one, the larder and chart line
  always. Rows that do not apply do not draw — an unstung player has no sting
  row, not a zero in one. Centre-screen banners for the three exceptions: THE
  WAY OUT IS OPEN with its countdown, THE WALL IS UNDER ATTACK, and GET INSIDE
  when the doors are about to seal *and you are actually outside* — a deadline
  already beaten is noise. The H toggle (same as the Abyss HUD) hides it; the
  boss bar stays, because it is the one line a player who asked for less chrome
  still gets.

- **feat** **`MazeStatePayload`** — the HUD's feed. One packet, whole state,
  once a second, sent from the same loop that has always updated the boss bar,
  so the server walks nothing new. The clock crosses as raw phase plus the two
  lengths so the client can tick the countdown smoothly *between* packets; a
  countdown that only moves when a packet lands reads as lag, not as a clock.

- **feat** **The Glade hub** — `M`, or bare `/maze`, which never did anything
  before. Two pages. **Status:** you (trade, stings, chart share, load), the
  Glade's ledger (larder, order pot, threat, alarms), and the roster of who is
  sworn to what. **Chart:** the star — the 96×96 grid actually drawn, every
  cell anybody has walked tinted by the section colour banded into that
  corridor's real walls, brighter where *you* have personally been, gold where
  a Builder left a mark, the Glade square and its four doors from the builder's
  own tables, and you as a breathing blip. The existing screens are reached
  from here, not rebuilt — Trade sheet and Order slate buttons run the commands
  that always opened them.

  The chart deliberately never shows the exit. It is what the Gladers *know*,
  and the way out is the one thing the maze never lets anybody know for long.

- **feat** `/maze hub`, the `M` keybind (rebindable, Controls → Aztec Abyss),
  and three accessors the packets needed: `MazeSting.changingSeconds`,
  `MazeRuntime.escapeSecondsLeft`, and `MazeCharts`' three `toByteArray`
  passthroughs — the wire wants exactly the shape the save file already uses.

- **docs** The H4 orphan-doc check caught its second real mistake during this
  work: inserting `changingSeconds` above `isChanging` stranded the latter's
  javadoc. Caught pre-push this time, which is the check doing its job.

**Unverified in play, more than usually.** Everything above compiles and its
shape is checkable in the jar, but a HUD's real test is standing in the maze at
dusk — layout collisions, colour reads, whether the banners land at the right
moments. This needs eyes on a screen, not javap.

### Stage H6a — the check that should have caught H6

H6 failed to build. `portalAmbience` already had a local called `portal` — the
real portal, at the far end of the annex — and hoisting the *doorway* position
out of a loop introduced a second one. Renamed to `doorway`, which is what it
is, and which the comment two lines below was already calling it.

- **docs** **`tools/duplicate_locals.py`, wired into `tools/precheck.sh`.**
  precheck reported clean and CI failed four minutes later, so the interesting
  question was why. The header of `precheck.sh` claimed a duplicate local
  "was sitting in javac's output the whole time" and only a truncated histogram
  had hidden it. **That was wrong**, and believing it is what let this through: a
  full javac pass with the real duplicate in place produced 3,806 errors and not
  one of them mentioned it. Without Minecraft on the classpath javac never
  attributes a method body, so the duplicate-local check never runs at all. The
  claim in the header is now corrected rather than left to mislead the next
  reader.

  Java's scoping rule is simple enough to check without a parser: push a scope on
  `{`, pop on `}`, complain when a declaration names something already visible.
  The one subtlety is that `for`/`catch`/`try` headers scope to the block that
  *follows* them — without that, every second `for (ServerPlayer p : …)` in a
  method reads as a redeclaration, which was **29 false alarms** on this source
  on the first run. Validated both ways: zero findings on the tree as it stands,
  and it pinpoints the exact line when the real bug is put back.

### Stage H6 — outside the engine: the job board was counting to nine thousand

H1–H5 covered the Arena Engine. This is the same audit over the maze, the round
manager and the global event handlers, and it found one thing much larger than
anything in the engine.

- **change** **`MazeCharts.percentOf` stops walking the grid.** It counted a
  chart's progress by stepping through all ninety-six by ninety-six cells —
  **nine thousand two hundred and sixteen** — asking `inGlade` and then
  `BitSet.get` for each. The Glade's job board asks every Runner for their
  percentage once a second, so four Runners meant roughly **thirty-seven thousand
  grid steps a second, forever**, to produce numbers that change only when
  somebody walks down a corridor they have not walked before.

  The denominator never varies — 8,960 chartable cells — and a `BitSet` counts
  its own bits sixty-four at a time, so the same answer comes out of one masked
  population count: **9,216 steps become 144 words.** The mask is built once at
  class load. Verified equivalent to the old loop by exhaustive comparison of the
  cell set and by random trials of the arithmetic, including the empty and full
  cases.

- **change** `Griever.loaded` holds its search box instead of rebuilding it. The
  box is the whole maze and has not changed since the maze was stamped, and the
  method is asked twice a second — once by the night pack, once by the
  day-stalker.

- **change** `portalAmbience` built a `BlockPos` for the portal inside the loop
  looking for a player near it, once per player per second. Built once now, and
  reused for the sound that follows.

- **change** `MazeRaid.raiders` tests `isAlive()` before reaching into a mob's
  persistent data — the same reason as H3 and H5, and it matters more here
  because the box covers a whole side of the maze, pets and all.

**Found and deliberately left alone**, with reasons, because "efficient" is not
worth a behaviour change I cannot test:

- `Griever.loaded` is called **twice** a second and each call scans the whole
  576×576 maze. `tickGrievers` and `tickStalker` filter it to *disjoint* subsets
  — non-stalkers and stalkers — so one shared snapshot would serve both and halve
  the scans. It is probably safe. It also rests on an invariant no compiler
  checks, and a future edit that made either function touch the other's subset
  would break the day-stalker silently. Left as two scans.
- `MazeClock.pushSky` sends a time packet to every player **every tick**, twenty
  times vanilla's rate. The packet carries `doDaylightCycle=false`, so the client
  holds the value between packets rather than drifting — which means the earlier
  reason for keeping it per-tick was wrong, and cutting it to once a second would
  quantise the sky into steps of about 0.17°, almost certainly invisible. Almost
  certainly is not certainly, and this is the sky.
- `PortalEvents.onPlayerTick` reads every player's persistent data on every tick,
  in every dimension. Creating that data is a one-time cost per player, so the
  per-tick expense is small; what is left is that every player on a server gains
  a `NeoForgeData` compound in their save file whether or not they have ever
  touched this mod. Fixing it properly needs a "does this entity already have
  persistent data" probe, and guessing at an API signature has cost three CI
  cycles on this project already.
- `RoundManager` already carries this pass — its hot paths have explicit comments
  about a full entity sweep per tick having been the most expensive thing the
  mode did, and about a plain loop replacing a stream. Nothing left worth taking.

### Stage H5 — the last two loops that ran every tick

The engine files H1–H3 had not reached. Both of these are hotter than anything
fixed so far, because neither is throttled at all.

- **change** **A zone's effect is resolved once, when the map is scanned.**
  `tickZones` runs on every tick with no throttle, and standing in a zone meant
  lower-casing the effect name, parsing it into a `ResourceLocation`, building a
  `ResourceKey` and looking it up in the registry — per player, per zone, twenty
  times a second — to arrive at the same answer every time. Four players in three
  zones was around **two hundred and forty registry parses a second**. The new
  `Machines.ZoneEffect` holds the resolved effect, the amplifier and the squared
  radius, and a zone whose sign names nothing usable is skipped without touching
  a player at all.

- **change** **Barricades stop rebuilding their own geometry.** `Barricades.tick`
  also runs every tick, and each still-boarded opening built two `AABB` objects
  and re-derived how long a board holds — ten openings on the Outpost, twenty
  times a second. Both are now worked out in the constructor. The biter check
  also tests `isAlive()` before reaching into a mob's persistent data, for the
  same reason as `onEngineDamage` in H3: reading that data creates it, and there
  is no reason to leave a mark on something already dead.

- **change** `tickZones` has documentation for the first time — it was the only
  per-tick method in `EngineArena` without any, and the thing worth writing down
  is *why* it is unthrottled when its neighbour `tickZoneRules` is not.

**Considered and rejected.** The barricade's biter check could iterate the
arena's own `alive` list instead of scanning entity sections. It would be much
cheaper and it would be **wrong**: two of the three spawn paths that tag a mob as
an engine mob never add it to `alive`, so the check would silently miss biters
from gates and from `[Spawner]` markers. Left as a scan.

### Stage H4 — twenty-four comments that were describing the wrong thing

Not a line of behaviour in this one. H2 turned up two javadoc blocks in
`EngineArena` left stranded above the wrong methods, which was worth asking how
many more there were. Twenty-four, in every package.

- **docs** **Removed 24 orphaned comment blocks.** A javadoc sitting directly
  above another javadoc, with no declaration between them, is always a mistake
  here: the first describes a member that has since moved, been renamed or been
  replaced, and it is now attached to whatever ended up underneath it. `/arena
  rules`' documentation was sitting on `/arena ready`. A comment about picking a
  weighted gate was on the method that picks a *steered* one. `Script.fireBlock`
  was documented as "runs every rule listening for an event". Every one of them
  was confidently wrong, which is worse than absent, because the whole style of
  this codebase is that the prose is the explanation.

  Three were not deleted but moved, because the orphan was the correct
  documentation for a neighbour that had none: the purchase contract on
  `DealerSign.buy`, `rulesetId()`, and `livingPlayers()`.

  The diff removes no line that is not a comment, and adds none that is not one
  of those three.

- **docs** **`tools/orphan_docs.py`, wired into `tools/precheck.sh`.** These are
  invisible to javac, to a linter, and to a review of the change that created
  them — the orphan is only wrong relative to a line somewhere else that moved.
  Tested by injecting one and confirming both the detector and precheck fail.

### Stage H3 — the script layer stops reading the whole rulebook

H1 and H2 were about work done more often than it needed to be. This one is about
work done on behalf of maps that never asked for it, and it reaches outside the
engine: one of these was costing servers that have never run an arena at all.

- **change** **Rules are indexed by the event they answer to.** Every `fire`
  walked the ruleset's whole list and string-compared each rule's event to find
  the few that cared. That is the wrong shape for how it is used: `player_hurt`
  fires on every blow anybody takes, `break_block` on every block anybody mines,
  `tick` once a second — so a map with forty rules paid forty comparisons each
  time to run two of them. A fire is now two map lookups and iterates only the
  rules written for it. The order inside an event is the order the author wrote
  them in, which is the order they run in and the only one that was ever load
  bearing.

- **change** **The hooks ask whether a map cares before doing the work of
  telling it.** `break_block`, `block_placed`, `use_block`, `item_dropped`,
  `interact_entity` and `player_hurt` each turned a block state, an item or an
  entity type into a registry-id String, and worked out which region the player
  was standing in, *before* handing all of it to a script that in most maps has
  no rule for that event at all. New `Script.handles` answers that in a map
  lookup, and the whole preparation is skipped.

- **fix** **`onEngineDamage` no longer touches every mob on the server.** It is
  called for every living thing hurt anywhere, in any dimension, whether an arena
  is running or not — and it opened the mob's persistent data before asking
  anything else. Reading that data *creates* it, so a server where nobody has
  ever entered the Abyss was still attaching an empty NBT compound to every
  zombie a player swung at, and then writing it to disk with the chunk. The
  Insta-Kill check — a long comparison, and false almost always — goes first now.
  Filed as a fix rather than a change because a mod should not leave marks on a
  world it is not being used in.

### Stage H2 — the questions signs were being asked twenty times a second

Same shape of pass as H1, one level down: not "which region is this" but "how big
is it". A marker is a sign, and a sign cannot change while a run is going, yet the
engine was reading shapes back off them on a tick. Nothing here changes what any
of it does.

- **change** **`Marker.intArg` no longer builds a String for a default it is
  about to throw away.** It read
  `args.getOrDefault(key, String.valueOf(fallback))`, and Java evaluates that
  second argument whether the key is present or not — so every ask for an option
  a sign did not set allocated a String of the default, trimmed it, and parsed it
  back into the number it started as. This is the most-called accessor in the
  engine and **the miss is the common case**, because defaults are the point of
  having defaults. One `get` and a null check now.

- **change** **A region's shape is worked out once, with its id.** H1 fixed the
  id and left the radius and the height being re-read per region, per player,
  five times a second — each one an `intArg` miss, so each one a String built and
  parsed. Ids, radii and heights now live together in a `RegionShape` built when
  the map is scanned, and the radius is stored squared because every reader
  compares it against a squared distance. `power` keeps its own reads: it uses
  different defaults (8 and 6, not 4 and 4) and is not on a tick.

- **change** **The objective reads its marker once.** `hold` asked for its radius
  twenty times a second, `percent()` re-read the maximum health every time
  anything drew the bar, and `defend` rebuilt its bounding box every second. The
  two radii are kept separately on purpose — `defend` floors at two blocks and
  `hold` at one, and collapsing that would quietly resize every objective written
  with `radius=1`. The `defend` scan also tests `isAlive()` before reaching into
  a mob's persistent data, which is the cheaper half of the pair.

- **change** A collected power-up is identified once rather than twice. Working
  out which kind a drop is means deep-copying the stack's custom data, and the
  sweep's filter had already done it. The key it stores its birth time under is a
  constant now instead of a concatenation built on every read.

- **change** `support` compares squared distances. It is the only quadratic loop
  in `MobBrains` — every supporter walks the whole horde — so it is the only one
  where a square root per pair was buying nothing.

- **docs** Removed two orphaned javadoc blocks left behind in `EngineArena` by
  H1: a comment for a `block-event guard` method that does not exist, and a
  duplicate of the `routes` comment sitting directly above the real one.

**Still unverified in play.** Everything in H1 and H2 is checked by reading the
published jar's bytecode. None of it has been run in Minecraft.

### Stage H1 — the same work, without the garbage

All thirty capabilities are in. This is the efficiency pass over what they added,
and it changes no behaviour: every optimisation here produces byte-identical
results, just fewer times and with fewer allocations.

- **change** **Region ids are lower-cased once, when the map is scanned.** Six
  places ask "which region is this" on a tick — the region sweep, the zone rules,
  `regionAt`, `regionPos`, `power` and the script's own lookups — and every one
  called `arg("id", …)` then `toLowerCase()` per marker, per player, several
  times a second. Each call allocates a fresh String for a value that was fixed
  when the map was stamped and cannot change while a run is going. Nine regions
  and four players is about **a hundred and forty-four throwaway Strings a
  second** to answer a question whose answer never changes.

- **change** **Routes are grouped once instead of assembled per call**, and this
  was the worst of them. `patrol` asks for its route for every patrolling mob
  every five ticks, and the old `route()` lower-cased every waypoint on the map,
  allocated a list, **and sorted it** — so ten patrollers on an eight-waypoint map
  meant forty sorts a second producing forty identical lists. It is a map lookup
  now.

- **change** Rejected an optimisation of my own before it shipped: caching the
  lower-cased id *on* `Marker` in a `WeakHashMap`. `Marker` is a record, so its
  `hashCode` hashes every component — the args map included — which makes the
  cache lookup more expensive than the lower-casing it was meant to save. The
  callers that loop hold the ids beside their lists instead.

### Stage G2 — ready-up, and death that leaves you in the room

**All thirty capabilities are now implemented.**

- **feat** **`/arena ready`.** The lobby could count heads and count seconds and
  nothing else, so a squad that was assembled and geared still waited out a
  timer, and a squad still sorting its kit got dragged in by one impatient
  person. Both are the same gap: the only thing the lobby could not ask was the
  players.

  Readiness only ever makes the wait **shorter** — the head count and the timer
  still start a run on their own, because a lobby that will not begin until
  everybody clicks is one a single idle player can hold hostage. Everyone
  present saying yes skips the rest of the wait, but only once there are enough
  of them to play, or the first person to arrive alone starts the run by agreeing
  with themselves.

- **feat** **Spectator on death.** Dying ended a player's involvement completely
  — a dead body's inventory screen, or sent home — so a squad of four became two
  people playing and two doing something else. That is the worst thing a co-op
  mode can do, because a run is usually at its most interesting shortly after
  somebody dies.

  Vanilla spectator rather than a bespoke camera: it already free-flies, already
  clips through the map, and already lets you left-click a teammate to ride their
  view — which is a follow-cam and a killcam, for nothing. Building those would
  have been three systems to reproduce a game mode that has shipped since 2013.

- **fix** **Survival is restored when the run stops.** Spectator is a state this
  class puts people into, so taking them out of it is this class's job — without
  it, a run ending would leave somebody unable to touch anything until they
  logged out. Caught while writing the spectator docs: I had referred to a
  `restorePlayer` method that does not exist, and no exit path reset the game
  mode at all.

### Stage G1 — reading the records, and packs that say what they need

- **feat** **`/arena records [map]`.** The leaderboard has been recorded since
  runs began, and the only way to read it was a screen opened from a particular
  block in a particular dimension. A record nobody can look up is a record nobody
  plays for, which is most of the point of keeping one. With no argument it
  reports the map being played now, so the common case — somebody between rounds
  wondering what the bar is — costs no typing.

- **change** **Item 29 was mostly already built, and I am not building it twice.**
  I started a `Records` SavedData before checking, and `data/Leaderboards` already
  does per-map keys, top-N, placement and maps-with-records, and is already
  written to at the end of every run. The new class was deleted unshipped. What
  was genuinely missing was a way to *read* it, which is the command above.

- **feat** **Engine versioning for map packs.** `MapManifest.ENGINE_VERSION`, now
  4, and a pack may state the engine it was built for.

  A pack written against a later engine already loads on an earlier one and
  quietly does less — unknown markers ignored, unknown actions doing nothing,
  unknown conditions passing. That forgiveness is deliberate and worth keeping.
  But it means a map can be half-broken with no symptom, and the author is the
  last person to find out, because it works on *their* server.

  So loading is never refused over a version. `/arena maps` marks such packs and
  says once, at the bottom, that they load and play but cannot use everything
  they were written with. Saying "this map expects more than I have" is the whole
  feature.

### Fix: two missing imports, and a check that can actually find them

- **fix** **`Ruleset.java` used `JsonElement` and `EntityType` without importing
  either.** Three builds failed on it — E3, F1 and F2 — because the parsers added
  in Stages E and F introduced both types and neither was in the import block.

- **change** **`tools/missing_imports.py` reads the source, not javac.** The
  earlier attempt drove this off javac's output and could never have worked, for
  a reason worth writing down: without gson or Minecraft on the classpath, a file
  with a missing import fails at its *import block* first — "package
  com.google.gson does not exist" — and javac never reaches the line where the
  unimported type is used. The very case the check exists for is invisible in its
  output. That was tried twice and produced nothing both times.

  Reading the source needs no classpath at all. For each file: collect the
  CamelCase identifiers used unqualified, subtract everything the file is
  entitled to see — imports, own declarations, package siblings, `java.lang` —
  and report what is left.

  Nested types inherited from a supertype (`CustomPacketPayload.Type`,
  `BlockBehaviour.Properties`) are legal unqualified and unresolvable without the
  classpath, so they surface as false positives. Nineteen of those are baselined
  in `precheck-known.txt` and only *new* names are reported — which is sufficient,
  because the bug this catches is always a type introduced by the edit in hand.

  **Verified by removing each import in turn and confirming it fires**, then
  confirming the restored tree passes. The previous two versions of this check
  were shipped untested and did nothing; this one was tested first.

### Stage F2 — skills, and getting better at a map across runs

- **feat** **Skill trees as data.**

  ```json
  "progression": { "xp_per_kill": 10, "xp_per_round": 250, "xp_per_level": 1000 },
  "skills": [
    { "id": "tough", "name": "Tough", "cost": 1, "max_rank": 3, "health_per_rank": 4 },
    { "id": "quick", "name": "Quick", "cost": 2, "max_rank": 2,
      "effect": "minecraft:speed", "amp_per_rank": 1 } ]
  ```

  The maze has a skill tree and it is written in Java, so it belongs to the maze
  and nowhere else. Lifting it into data means any map can have one — and more
  usefully, a map can have one that is *about* that map, because the effects are
  named by the author rather than chosen from a list somebody else wrote.

- **feat** **Experience that outlives the run.** Paid automatically per kill and
  per round cleared, plus `{"grant_xp": {"amount": 500}}` for anything else a map
  wants to reward. New conditions `level` and `skill`, and placeholders `{level}`,
  `{xp}`, `{skill:tough}`.

  `saved_var` could already remember a number forever, which is the hard half —
  but a map wanting levels had to invent the whole shape of them out of
  arithmetic every time, and no two maps would have agreed on it. Zero for either
  rate means no progression, which is most maps, and costs a comparison.

- **change** **Two things are derived rather than stored, deliberately.** A
  player's *level* is total experience divided by the rate, and their unspent
  *points* are their level minus the cost of everything already bought. Storing
  either beside the total gives you two numbers that can disagree after a long
  enough session — and a progression system nobody can audit is one nobody
  trusts. Ranks live in `SavedVars`, which already survives restarts and is
  already scoped per player per ruleset, so nothing new remembers anything.

- **change** Skills are reapplied when a run starts, not only when bought. A
  skill purchased last week is worth nothing if it takes effect solely at the
  moment of purchase, which is the first thing a persistent system gets wrong.

### Stage F1 — items a map invents, and roles as loadouts

- **feat** **Data-authored items.** A map can declare its own:

  ```json
  "items": [
    { "id": "vault_key", "base": "minecraft:tripwire_hook",
      "name": "§eVault Key", "lore": ["Opens the east vault"], "glow": true }
  ]
  ```

  `{"give": {"id": "vault_key"}}` hands one over; a map's own id wins over a
  vanilla one of the same name.

  A map could hand out any vanilla item and nothing else, so a key, a quest
  token, a named relic or a briefcase of documents all had to be some existing
  thing the player was *told* to pretend about. Registering real items is not
  available to a datapack — but almost nothing about a key needs registering. It
  needs a name, a look, and an identity a script can test for, and all three are
  data components on an ordinary stack.

  The identity is written into `CUSTOM_DATA`, not inferred from the name,
  because a name is a display string and a player with an anvil can change it.

- **feat** **Classes, as loadouts rather than as a system.**

  ```json
  "classes": [
    { "id": "medic", "name": "Med-jack", "items": ["minecraft:golden_apple"],
      "max_health": 24, "effect": "minecraft:regeneration" } ]
  ```

  `{"give_class": {"id": "medic", "target": "@self"}}`.

  This needed **one action and no new grammar**, because a class is a tag plus
  some things in your hands — and Stage A already shipped tags, `@tagged:`
  selectors and the `tag` condition. `@tagged:class_medic` was already how you
  address them; `{"tag": "class_medic"}` was already how you ask. The only
  genuinely new logic is dropping the previous `class_` tag before adding the
  next, or a player who switches keeps every selector they ever matched.

### Stage E3 — patrol routes, boss phases, and the wave parser put back in scope

- **fix** **The wave-table parser was pasted into `defaults()`.** It referenced
  `root`, which does not exist there, and the build failed. Two methods end
  `return new Ruleset(b);` and the programmatic replace silently took the first.
  Moved into `parse(String, JsonObject)`, where `root` is the argument.

- **feat** **Patrol routes.** `[Waypoint] route=east order=1`, and a spawner that
  names a route gets a mob that walks it.

  Everything the engine spawns beelines at the nearest player from the instant it
  exists, which makes every enemy the same enemy and every room the same room. A
  patroller has somewhere to be — so a map can have a guarded corridor you *time*
  rather than a horde you outrun, and, more usefully, it can have quiet that ends.
  Legs sort by the `order` an author wrote, not by where the scan found them,
  because a structure block's position inside an NBT file is not something anybody
  can see or control. The route is abandoned on sight rather than politely
  finished: a guard that walks past you having noticed is not a guard.

- **feat** **Boss phases.** A boss crossing 75%, 50% or 25% health fires
  `boss_phase`, carrying the entity id as subject and the band as `amount`.

  Every boss in this mod is written in Java, because there was no way to say "at
  half health it calls for help and the lights go out" in data. Rather than build
  a phase system with its own vocabulary of attacks, immunities and enrages, a
  threshold simply **fires an event** — and everything a phase might want is a
  verb the script already has: `spawn` adds, `power` off, `set_rule` harder,
  `set_bar` retitled, `effect` to enrage. A phase is an ordinary rule, and needed
  no new grammar at all.

  The first sighting is deliberately not a phase change, or every boss would fire
  one the instant it spawned at full health — the kind of off-by-one that makes an
  author distrust a whole feature.

- **change** `tools/precheck.sh` now states its real limit rather than implying
  coverage it does not have. **A block pasted into the wrong method is invisible
  to it** — javac never attributes any method body without the classpath, so the
  bad reference is never reached. This was tested, not assumed: a deliberate
  out-of-scope reference produced no error at all. The guard against that class of
  mistake is not the script, it is asserting the match count before every
  programmatic replace, which is what would have caught this one.

### Stage E2 — exact waves, and gates that know what they are for

- **feat** **Wave tables.** A round can be written out instead of rolled for.

  ```json
  "waves": [
    { "round": 7, "mobs": [ { "id": "minecraft:husk", "count": 12 },
                            { "id": "minecraft:vindicator", "count": 1,
                              "behaviour": "charger" } ] }
  ]
  ```

  The weighted table answers "what tends to come out", which is the right
  question for an endless mode and the wrong one for a designed fight. A boss
  round meant to be one warden and four healers is not a distribution, it is a
  list — and rolling for it means the round that matters most is the one the map
  has least control over.

  A listed round overrides both the roll *and* the count: twelve husks and one
  breaker is thirteen mobs, not thirteen rolls that average out to it. Numbers
  still come from the ruleset's own entry for that entity, so writing a boss
  round does not mean restating every husk's health — a wave says *what* comes,
  the mob table says what it is worth. The queue is shuffled, so an exact roster
  is still not an exact *order*. Rounds with no line written roll as before, so
  an author writes the three that matter and leaves the rest alone.

- **feat** **Spawn hints.** A horde marker can say what kind of way in it is —
  `hint=pressure`, `hint=flank`, `hint=ambush` — and the Director steers by it.

  The Director has always measured how a run is going and had exactly one lever:
  how *fast* the horde arrives. Every gate was interchangeable to it, so a squad
  being taken apart and a squad coasting got the same fight at different speeds.

  - **pressure** — the obvious way in, favoured while the squad is comfortable.
    That is the fight they are set up to win, and the one that should feel like
    the map working as intended.
  - **flank** — behind the line, favoured as intensity climbs. This is what turns
    "more of them" into "you are holding the wrong corner".
  - **ambush** — held back until the squad is well on top, so it reads as the map
    answering them rather than as noise.

  Hints **bias** weights rather than replacing them, and a map that names none
  behaves exactly as it did. That is the only acceptable way to add a steering
  wheel to something that already drove.

### Stage E1 — enemies that do something

- **feat** **Behaviour packs.** A mob entry takes a `behaviour`, and the mob
  acts on it:

  ```json
  { "id": "minecraft:husk", "weight": 15, "from_round": 6, "behaviour": "charger" }
  ```

  `charger`, `leaper`, `sniper`, `burrower`, `support`.

  A ruleset could already give a zombie more health, more damage, a helmet and a
  colour. It could not make one behave differently — and that is the whole
  difference between two maps and two *games*. Every enemy in every map walked at
  you in a straight line and hit you; the only variable was how long that took.
  The existing `role` field is the proof: it sets potion effects and nothing
  else, so "brute" is a slow zombie and "runner" is a fast one and neither has a
  tactic.

  What each one is *for*, which is the part that matters:

  - **charger** closes in bursts with a wind-up you can hear and see. Not faster
    on average — faster *suddenly*, which is a different problem to solve. The
    warning fires on the wind-up, not the charge, so it arrives before the
    problem. Phase is derived from the mob's id so a pack does not charge in
    lockstep.
  - **leaper** jumps the last few blocks, so cover stops being cover.
  - **sniper** backs away as you close and hurts you from range. Backing away
    matters: a ranged enemy that lets you walk up to it is a melee enemy with
    extra steps. This one has to be chased, which is the only thing that makes a
    room's shape matter.
  - **burrower** goes under what it cannot get round and comes up behind you —
    but only after failing to reach you, and only onto open ground. The answer to
    a map with one perfect corner, not a mob that teleports onto your head.
  - **support** never attacks; it mends and hastens everything near it. The only
    one not trying to hurt you, which is what makes it interesting: it turns a
    horde from a queue into a question about what to shoot first.

- **change** **Ticked, not `Goal` classes.** Vanilla goal sets differ per entity
  type, so a goal that works on a zombie can do nothing at all on a spider — and
  an author naming a behaviour has every right to expect it on whatever they
  spawned. A tick loop also runs where the rest of the engine runs, can be
  traced, and cannot leave a half-registered goal on an entity that outlives the
  run. It is the same shape the maze's day-stalker already uses, which is the
  evidence it holds up in play.

### Stage D3 — barricades any map can have

- **feat** **`[Barricade]` markers.** Boards a horde tears off and players nail
  back on, for any authored map.

  ```
  [Barricade]
  id=east_door
  boards=5 width=3 height=4 seconds=3 block=minecraft:oak_planks
  ```

  **Why this is not the Bridge's barricades.** Those exist and could not be
  reused: they are addressed by gate index against a hardcoded `ArenaMap`, with
  board layout, gate width and pen geometry all constants for four gates that
  exist in one map. Everything true about them is true about *that map*, which is
  exactly the property an engine cannot have. This is the same idea rebuilt on
  the only thing an authored map has — a marker you stood next to and named — so
  size, board count, material and how fast it comes apart are all read off the
  marker.

  Three things carried over from the Bridge because they are what makes a
  barricade work, and one deliberately changed:

  - **Boards strip from the top down**, so the last plank standing is the one
    across the floor. A glance tells you how long a barricade has left, with no
    number anywhere.
  - **They do not mend between rounds.** The breather is the repair window, which
    is what gives the breather something to be for.
  - **A barricade is a throttle, never a wall.** One a horde cannot pass is a map
    that plays itself; one it passes instantly is scenery.
  - **Changed:** gnawing is counted per barricade, not per mob. Ten zombies on
    one gate is still one gate coming apart at the speed the map asked for —
    otherwise a big round strips every barricade in the time it takes to walk to
    one, and the throttle stops throttling exactly when it is needed.

  Right-clicking near a stripped barricade repairs it and eats the click: a
  player stood there holding planks is repairing, not trying to place a block
  against it, and asking them to aim at the exact missing plank is a puzzle
  nobody wants mid-horde.

- **feat** Two more events: `barricade_broken` and `barricade_repaired`, both
  carrying the barricade's id as subject and the boards left as `amount`.

### Stage D2 — the lights

- **feat** **`power`** — cuts or restores every light in a named region.

  ```json
  { "power": { "region": "east_wing", "on": false } }
  ```

  ENGINE.md designed an `abyss:light` marker — "a light the engine may turn off"
  — and it was never built, so darkness was something a map could describe and
  not do. That matters more than it sounds: the lights going out is the cheapest
  way there is to change a room you have already shown somebody, and most of
  what makes a horde frightening is not being able to see it arrive.

  Emitters are taken out through the **tracked-block system**, so restoring is
  the same machinery that cleans a run up afterwards rather than a second
  remembering of the same thing — and turning the power back on puts the exact
  blocks back, wall torches facing the way they faced. Restore walks a copy of
  the tracked map, because putting blocks back writes to the map it is reading,
  and it skips anything whose remembered state was not a light, so a `fill` or a
  `move` in the same region is not quietly undone by the lights coming on.

### Stage D1 — geometry as a verb

- **feat** **`fill`** — a box of blocks in one action. Promised in ENGINE.md,
  never built, and its absence is why a map could not have a tide, a closing
  wall, a flooding cellar or a bridge that builds itself: `set_block` does one
  block, and a hundred of them is not a rule, it is a transcription.

  ```json
  { "fill": { "from": [0, 64, 0], "to": [16, 64, 16], "id": "minecraft:water" } }
  ```

  **Corners go through the same expression reader as every other number**, and
  that is the whole of item 14. A scheduled hazard is not a bespoke verb, it is
  `every` + `fill` + a variable:

  ```json
  { "every": { "seconds": 5, "times": 12, "do": [
      { "add_var": { "name": "tide", "by": 1 } },
      { "fill": { "from": [0, "{var:tide}", 0], "to": [64, "{var:tide}", 64],
                  "id": "minecraft:water" } } ] } }
  ```

  Rising water, spreading gas, a lava floor and a ceiling coming down are all
  that shape. Composed out of pieces that already existed rather than a verb per
  hazard — which is the difference between an engine and a feature list.

- **feat** **`move`** — takes a box of blocks and puts it somewhere else. One
  translation per call, deliberately: animation is `every` wrapped round it,
  which is simpler than a track *and* more useful, because the same verb makes a
  lift, a closing wall, a rotating bridge and a platform that only moves while
  somebody stands on a plate. The schedule belongs to the author, not the engine.

  Read first, then written, so a move overlapping its own source does not eat
  its own tail — which a one-block lift always does.

- **change** Both are bounded and reversible: capped at 32,768 blocks an action,
  refused outside the arena's own bounds so a map can only reshape itself, and
  every write goes through the tracked-block system, so a run that rearranges the
  map leaves it unrearranged for the next one.

### Stage C2 — `set_rule`: a run that can change its mind

- **feat** **`set_rule`** — the last of the promises ENGINE.md made and never
  kept, and the one it called "the dangerous, wonderful one".

  ```json
  { "set_rule": { "path": "rounds.per_round", "to": 8 } }
  { "set_rule": { "path": "rounds.per_round", "by": "{var:rage}" } }
  { "set_rule": { "path": "rounds.per_round", "reset": true } }
  ```

  A map's difficulty was decided before anybody arrived and could never answer to
  what happened. "From round thirty the horde is twice the size", "killing the
  warden halves every price for the rest of the night", "on the last life the
  breather doubles" were all unsayable.

  **The ruleset file stays immutable and read-once** — two runs of the same map
  should be the same game. What changes is a layer the *run* carries over it,
  which dies with the run, so nothing a script does can leak into the next game
  or back to the file on disk.

  **Overrides are clamped to the same bounds the loader uses.** A script is data
  from a stranger exactly as a ruleset is, and does not get to ask for four
  hundred simultaneous zombies by a route the file was not allowed to take.

  Paths: `rounds.base_count`, `rounds.per_round`, `rounds.concurrent_cap`,
  `rounds.breather_start`, `rounds.breather_min`, `economy.powerup_chance`,
  `downed.bleedout_seconds`, `downed.revive_seconds`. Readable back through
  `{rule:rounds.per_round}`.

- **change** Ten read sites in `EngineArena` now go through override-aware
  accessors — `countFor`, `breatherFor`, `concurrentCap`, `powerupChance`,
  `bleedoutSeconds`, `reviveSeconds`. These *shadow* the `Ruleset` methods rather
  than replacing them: the ruleset still answers for what the file says, the
  arena for what this run is actually doing.

  One bug caught in my own work before it shipped: `by` was adding to the
  override map's value, which is nought until something writes to it — so "add
  two" to an untouched rule would quietly have meant "set to two". `ruleNow`
  resolves override-or-file, which is the number actually in play.

### Stage C1 — the sky, the weather, and places that hold their own rules

- **feat** **`set_time`** — moves the sky, in numbers or in words
  (`dawn`, `noon`, `dusk`, `midnight`), absolutely or by an offset, with an
  optional `frozen` that holds it there. Sent as a packet per player rather than
  written to the level, because `setDayTime` on a non-overworld level is a no-op
  — its level data is a read-only view of the overworld's. This is the same
  technique the maze already proves works for its own clock.

- **feat** **`weather`** — `clear`, `rain` or `storm`, per player, for the same
  reason: a custom dimension reads the overworld's weather and cannot be told its
  own. The game-event packet is what the client actually listens to.

- **feat** **`zone` — a region that carries its own rules.** A region could be
  entered and left and that was the whole of it: the script was told about the
  crossing and the place itself had no properties. So everything true "in the
  vault" had to be written as a rule for going in and a matching one for coming
  out, kept in step by hand forever, and wrong the first time somebody died
  inside and respawned elsewhere.

  ```json
  { "zone": { "id": "flooded", "effect": "minecraft:slowness", "amp": 1 } }
  { "zone": { "id": "vault", "no_build": true, "no_pvp": true } }
  { "zone": { "id": "plinth", "no_damage": true, "heal": 1 } }
  { "zone": { "id": "flooded", "clear": true } }
  ```

  Vocabulary: `effect` + `amp`, `damage`, `heal`, `no_fall`, `no_build`,
  `no_pvp`, `no_damage`. Effects are **reapplied** every second rather than
  tracked-and-removed — a three-second effect topped up each second cleans itself
  up when you walk out, whereas tracking who is in what is the version that
  leaves somebody permanently slowed after a disconnect.

  `no_build`, `no_pvp` and `no_damage` are enforced ahead of the script, because
  they are properties of the place and should hold whether or not the map has a
  script at all.

### Stage B — the half of the game the script could not hear

Nine events, a veto, and clocks with names. Every one of these was a thing the
engine already did and could not be reacted to.

- **feat** **`player_hurt`, `player_down`, `player_revived`.** The entire
  downed-and-revive system — the thing that decides most co-op runs — was
  invisible to scripts. `player_hurt` fires *before* the blow lands, which is
  what makes vetoing it mean anything.
- **feat** **`purchase`, `powerup_taken`, `objective_damaged`.** A purchase is
  the most meaningful thing a player does in a points map and nothing could react
  to one. An objective was losing hit points in silence — no alarm at a quarter
  left, no reward for driving the biters off. `objective_damaged` carries the
  bite as `amount` and the percentage left as its subject.
- **feat** **`block_placed`, `item_dropped`, `interact_entity`.** Half of what
  players do with blocks is *add* them, and the engine watched only the taking
  away. `interact_entity` closes the last of the four ways a player can touch the
  world: blocks were covered in both directions and entities in neither.
- **feat** **`cancel`.** Every event reported the past — the block *was* broken,
  the player *was* hurt — so a map could dress an outcome up but never prevent
  it. "This wall cannot be mined", "no fall damage in the pit", "you cannot drop
  the flag", "not for sale to you" are all now one action. Cancellable on
  `player_hurt`, `break_block`, `block_placed`, `item_dropped`,
  `interact_entity` and `purchase`; a harmless no-op anywhere else, because
  which events can be stopped is the engine's business and not something a map
  should have to track.
- **feat** **Named timers.** `{ "timer": { "id": "bomb", "seconds": 90,
  "bar": "§cDetonation", "on_end": [ … ] } }`, plus `stop` and `add`. Every
  countdown so far was hand-assembled from `every` plus a variable plus a rule
  watching for zero — four moving parts for one idea, rebuilt slightly
  differently in every map and wrong differently in each. A timer counts itself
  down, shows itself if asked, fires its own actions at zero, answers the
  `timer` condition while it runs, and prints through `{timer:bomb}` and
  `{timer_clock:bomb}`. Fires `timer_end` as well, so other rules can listen.
- **feat** **The `amount` condition.** How much an event was about — damage
  dealt, price paid, hit points taken off. Compared with the same four
  comparators as everything else.

### The script layer gets branching, reuse and sums

Stage A of the engine programme. Three absences made real maps unwritable rather
than merely limited, and all three are the same shape: the state was expressible
and the *relationship between* states was not.

- **feat** **`if` / `else` inside `do`.** Conditions lived only at the top of a
  rule, so every branch of every decision was a whole separate rule listening to
  the same event with the opposite test written out by hand. Two branches doubled
  the rule count; three tripled it; none could share a step. It is the same
  `when` grammar, asked where the decision actually is.

  ```json
  { "if": { "when": { "var": { "name": "keys", "at_least": 3 } },
            "do":   [ { "open_area": "vault" } ],
            "else": [ { "message": "Still locked." } ] } }
  ```

- **feat** **`functions` and `call`.** A named action list, run by name. A map
  with one reward sequence and six ways to earn it wrote that sequence six times,
  and the seventh edit missed one of them. Calls nest eight deep and stop.

- **feat** **Arithmetic, in every numeric field.** New `Expr`: a JSON number is
  taken as written, a JSON *string* is evaluated. `"to": "{var:kills} * 10 -
  {var:deaths} * 25"`, `"count": "2 + {players}"`. Eleven numeric fields read
  through it — amounts, counts, healths, durations, hearts, weights, delays — so
  there is no list of which ones accept sums. They all do.

- **feat** **`one_of` — weighted choice.** `chance` could make one thing happen
  sometimes; a choice between four outcomes meant four rules with hand-computed
  percentages that stopped adding up the moment a fifth arrived. Weights are
  relative and need no arithmetic from the author.

- **feat** **Selectors.** Actions hit the whole run or the one player who tripped
  the trigger, and nothing in between. A `target` on the action now picks:
  `@self`, `@others`, `@nearest`, `@random`, `@team:red`, `@tagged:carrier`.

- **feat** **`tag` / `untag` and the `tag` condition.** The engine's memory of a
  player that is not a number — who has the flag, who has been marked, who
  already opened this door once. `@tagged:` targets them.

- **feat** **`not`** — the inverse of any condition, including itself. Every
  negative test previously needed a variable flipped by a second rule.

- **change** **The action budget is now spent across the whole tree**, not per
  level. Thirty-two actions is thirty-two actions whether they are flat or eight
  calls deep, so branching cannot multiply the ceiling.

- **change** **Unknown-name warnings now recurse.** A typo inside an `if`, a
  `one_of` branch or a `delay` body was invisible to `/arena rules` — worse than
  a typo at the top level, because it only misfires when that branch is taken.
  `call` also warns when it names a function that does not exist.

**Still not a language, and deliberately.** `if` and `one_of` branch but never
loop. `call` has a depth wall. `Expr` does integer arithmetic with no assignment,
no function and no way back into the script. Nothing here can fail to terminate,
which was the original promise of this layer and is worth more than the ceiling.

### The relics cannot be made. They can only be won.

- **change** **Both recipes are deleted.** `obsidian_edge.json` and
  `griever_fang.json` are gone from the datapack. There is no arrangement of
  materials that produces either weapon any more — the crafting table has never
  heard of them.

  The only way either exists in the world is being handed to a player who
  finished the mode it belongs to: the Edge on clearing the Temple's final
  round, the Fang on walking out of the maze's exit portal. Both grants were
  already gated on actually finishing — `victory && map == TEMPLE` for one,
  the escape block itself for the other — so removing the recipes leaves
  exactly one door in, and it is the right one.

  **The consequence, stated plainly:** lose one and it is gone. There is no
  replacement path. This reverses the earlier decision to keep a recipe as a
  safety net for players who died holding it.

- **fix** **Knockback, Looting and Sweeping Edge did not work on either
  weapon.** All three target `#minecraft:enchantable/sword`, and that tag file
  did not exist in the mod — only `sharp_weapon`, `weapon`, `fire_aspect`,
  `durability` and `vanishing` did. So Sharpness worked and Looting silently
  did not, which is the worst kind of gap because nothing tells you.

  With `enchantable/sword.json` added, both weapons now take the complete
  vanilla sword set and nothing else:

  | Enchantment | Tag it needs | Status |
  |---|---|---|
  | Sharpness, Smite, Bane of Arthropods | `enchantable/sharp_weapon` | already worked |
  | Fire Aspect | `enchantable/fire_aspect` | already worked |
  | Unbreaking, **Mending** | `enchantable/durability` | already worked |
  | Curse of Vanishing | `enchantable/vanishing` | already worked |
  | **Knockback, Looting, Sweeping Edge** | `enchantable/sword` | **fixed** |

  Deliberately absent: `enchantable/mining`, `mining_loot`, `bow`, `crossbow`,
  `trident`, `mace`, `armor`, `equippable`, `fishing`. Nothing meant for a
  pickaxe, a bow or a breastplate will go on a sword, and these are swords.

- **change** The messages both modes print on victory said the weapons could be
  rebuilt — "seven obsidian and two sticks builds another", and a "spare shard"
  to bind a new Fang to. Both were about to become lies, so both are rewritten
  to say the opposite: there is no other way to get one. The Way Out shard is
  still handed out, and is now openly what it always looked like — proof you
  came through, binding nothing. Griever Stingers still mend a Fang on an
  anvil; they just no longer build one.

### The Griever Fang reaches 1.5 blocks

- **change** **The Fang's attack range is now 1.5 blocks, down from the player's
  default 3.0.** It had no range attribute at all before, so it reached exactly
  as far as a fist. It now carries a `-1.5` modifier on
  `entity_interaction_range` in the main hand — an item cannot *set* an
  attribute it does not own, only move it, so the number is expressed as the
  distance taken off rather than the distance left.

  It reads correctly for what the thing is: a fang is a knife, not a sword, and
  envenoming a Griever now means standing close enough to be hit by one. The
  tooltip says so outright rather than leaving players to notice their swings
  missing.

### An efficiency pass, starting where the work actually is

- **change** **Bulk block writing goes through a cursor now, not
  `level.setBlock` per block.** New `worldgen/Bulk.java`. Stamping the maze is
  4.3 million writes — 468 blocks a cell across 9,216 cells — and every one of
  them went through `ServerLevel.setBlock(pos, state, 2)`. That is the right
  call for placing one block and the wrong one for placing four million, in
  three ways:

  - a fresh `BlockPos` per write, all of it garbage a moment later;
  - a chunk resolved from the position per write, even when the last six hundred
    writes were in the same chunk;
  - **and the expensive one: a neighbour-shape cascade per write.**
    `Level.markAndNotifyBlock` runs `updateNeighbourShapes` unless flag 16 is
    set, and flag 16 was not set anywhere in this mod. Every write read its six
    neighbours and asked each whether it wanted to change shape — roughly fifty
    million extra operations across a build, spent reconciling stone bricks
    against stone bricks.

  A `Bulk.Writer` holds one mutable position and one resolved chunk, so a run
  down a wall column costs one chunk lookup and no allocation. When nobody is in
  the level — which is every tick of the initial build, since the maze refuses
  entry while it is stamping — writes go straight into the chunk: no client
  packet, no point-of-interest check, no shape cascade. When somebody *is* in
  the level, as during the nightly reshape, writes go through `setBlock` with
  `2 | 16`: clients are told, because somebody can see it, but the cascade is
  still skipped.

  This is safe for what it writes and only for what it writes — floors, walls,
  bedrock, barriers, air, none of which have connection state. Every wall block,
  fence, pane and pane-like thing in the mod is a one-off decoration placed
  outside these loops and still goes through the ordinary path.

- **change** The nightly reshape gets the same treatment, which also stops it
  knocking the ivy off the wall next to a door it opens and dropping it as an
  item. The maze no longer litters itself with vines every midnight, and no
  longer pays for the drop.

- **fix** **Griever Venom was cancelling itself within a tick of being applied.**
  The venom ticks from the one hook that runs in every dimension, and its bite
  ledger asked `ServerLevel.getEntity(uuid)` for the bitten mob — which is
  level-scoped. A mob burning in the maze is not in the overworld, so the
  overworld's pass looked for it, did not find it, and dropped the bite. With
  five levels ticking, a bite was thrown away almost as soon as it was dealt and
  seven damage a second for five seconds was landing as roughly one hit. Bites
  now expire on their own clock and nothing else; a pass that cannot see the mob
  simply is not the pass that owns it.

- **change** Smaller per-tick work, all of it on paths that run twenty times a
  second for the length of a run:
  - the arena's boss bar rebuilt its title every tick — six string fragments, a
    lookup into the power-up and draught tables, and a `Component` — to produce
    the same text as the tick before. It is built once per change now, like the
    HUD next to it already was.
  - the total-wipe check allocated a stream pipeline and a lambda capture every
    tick to answer a question that usually resolves on the first player.
  - `MazeData.load()` took a monitor every tick of every maze game for a flag
    that has been true since the first tick of the first game. It reads a
    volatile and branches now, and only locks on the one call that does work.
  - the reshape drama and the Griever sweep each seeded a fresh `RandomSource`
    per pass to draw one float out of it; both use the level's own.

  Nothing here is dramatic on its own. They are on the hottest paths in the mod,
  which is the only reason they are worth naming.

**Not done, and deliberately:** the arena, temple, bridge, outpost and Glade
builders still write through `level.setBlock`. They are one-shot builds of a few
hundred thousand blocks against the maze's four million, and their loops are
threaded through walls, fences, stairs and trapdoors whose shapes genuinely do
depend on their neighbours — so converting them is a much larger diff for a much
smaller win, and would need doing block by block rather than loop by loop.

### The Obsidian Edge is drawn properly

- **change** **The Edge's item texture is redrawn as an actual macuahuitl.** The
  old one was a brown stick with dark speckles on it: teeth scattered at
  sub-pixel spacing that merged into a mass, wood that was the brightest and
  most saturated thing in the sprite, and a rake that stepped by nought or two
  columns at random so the silhouette read as noise. It is now a flat hardwood
  paddle with prismatic obsidian blades set down both long edges, a cord-bound
  haft and a flared pommel.

  Three things make it read at sixteen pixels. The rake is dead regular — one
  column of travel every two rows, snapped to whole pixels — so the stepping is
  uniform and the eye follows a straight weapon. The teeth alternate sides on
  that same two-row beat, so each edge saws in step with the rake instead of
  fighting it. And every edge pixel is glass, with the wood pulled darker and
  less saturated than before, so the silhouette is obsidian and the wood is only
  what holds it. Checked at magnification against both a dark background and the
  vanilla inventory slot grey, since the shadowed teeth have to survive both.

- **docs** `tools/obsidian_edge_texture.py` draws the sprite and writes it into
  the resource tree. The texture is now generated rather than hand-poked, so the
  reasoning above lives next to the pixels and the next revision starts from the
  geometry instead of from a PNG. Pass a path as an argument to also get a
  magnified proof sheet.

### The Heart of the Bridge — permanent, and death cannot take it

- **feat** **Clearing the Bridge's final round permanently gives you ten more
  hearts.** Not an item: a fact about the player. It survives dying, respawn,
  logging out and server restarts, applies in every dimension, and there is
  nothing to carry, drop, burn or forget in a chest. Granted once — holding
  the Bridge twice does not make forty hearts — and your health is topped up
  as it lands, so you do not finish the map on half of a bigger bar.
- **fix** **This replaces two versions that were both wrong.** As an off-hand
  item it lost to a Totem of Undying forever (the grand prize alone hands out
  three totems, and a totem cancels a death where hearts only delay one). As a
  carried item it was better, but it could still be dropped, burned, or taken
  off you by the exact event this reward is meant to outlast. So the Heart
  Core item, the Heart Shards and their recipe are all gone; the reward is the
  effect itself.
- Stored on its own persistent, copy-on-death attachment rather than in the
  run state, whose codec is already at `RecordCodecBuilder`'s sixteen-field
  ceiling — and re-checked on a slow tick, because a respawned player is a
  fresh entity with fresh attributes and the flag is what carries across.

### The Edge is open; the Fang is not

- **change** **The Obsidian Edge is crafted from ordinary obsidian again** —
  seven around two sticks, for anybody who wants to mine for it. Beating the
  Temple simply hands you one, which is the reward: having it now, and
  without the digging. (Altar Obsidian is gone; it had no job left.)
- **change** **Finishing a map hands over the finished weapon** to *every*
  player standing there at the end — the Temple the Edge, the maze the
  Griever Fang and the Venom book, plus a spare Way Out shard so a lost Fang
  can be rebuilt.
- The Fang stays exclusive, because its haft is a shard of the portal and
  only escapees carry those out. The Bridge needs none of it: ten permanent
  hearts, nothing to drop.

### Only the people who finished can make them

Both relics are still crafted — with the same recipe shape — but the
*materials* are the gate, because that is the only gate Minecraft actually
enforces. (A recipe-book "unlock" is a UI hint: anyone who knows the pattern
can still craft the item.)

- **feat** **Altar Obsidian.** Clearing the Temple's final round hands you
  **seven pieces of the altar** — exactly one blade's worth. The Obsidian
  Edge's recipe is unchanged in shape (seven around two sticks), but ordinary
  obsidian will no longer do it.
- **feat** **The Way Out.** Escaping the maze hands you a shard of the portal
  you came through. The Griever Fang is two Griever barbs bound to it, so the
  Fang cannot exist in the hands of anyone who did not get out.
- **change** Griever Stingers still drop from kills, so an escapee who never
  fought one carries their shard until they go back in and earn the barbs —
  the token keeps.
- **The bar for each, stated plainly:** the **Temple's Edge** requires
  *clearing the final round* (round 20 by default — the boss round; dying on
  19 gets you the ordinary tiered loot and no relic). The **maze's Fang and
  Venom** require *escaping* — surviving to the deadline without getting out
  is a loss, and pays nothing.
- **change** Griever Stingers still drop, and are now purely the Fang's repair
  material — so keeping one in the field costs you Grievers.

### The Griever Fang — the maze's weapon

- **feat** **Grievers now drop a Griever Stinger.** The barb survives the
  thing it belonged to, and it is the only material the Fang can be built or
  mended with — so the maze's weapon is paid for in the hardest currency the
  maze has.
- **feat** **The Griever Fang**: two stingers and a haft, crafted in the shape
  of the thing itself. It **envenoms on every hit** with no enchantment
  needed — it *is* a Griever's barb — and it is the Obsidian Edge's opposite
  number in every respect: light and quick where the Edge is heavy and slow.
  6 attack damage at a faster-than-sword swing, 500 uses.
- **change** **Both relics now say what they do.** A power a player cannot see
  is one they will never plan around, so the Edge and the Fang carry their
  real mechanic on the tooltip — *"Ignores 70% of armour"*, *"Envenoms on
  every hit"* — under their own flavour lines.
- The Venom book still matters: the Fang carries venom natively, so the book
  is what puts it on your axe, your bow, or a netherite sword instead.

### The Obsidian Edge — the Temple's weapon

- **feat** **A new weapon: the Obsidian Edge**, the mod's first real item. The
  Aztec *macuahuitl* — a wooden blade set with teeth of knapped obsidian,
  which takes an edge sharper than surgical steel and opens armour a sword
  would skate off.
- **feat** **It ignores 70% of whatever the target is wearing.** Against a
  bare zombie it is a heavy club; against anything armoured it is the
  difference between chipping at a wall and getting through it. Done by
  working out what armour is *about* to eat and cancelling most of it, so the
  hit keeps its knockback, sweep and enchantments — it just lands like the
  plate was not there.
- **feat** **Crafted with 7 obsidian and 2 sticks**, in the weapon's own
  shape: obsidian all the way around, two sticks up the middle for the shaft.
  The item's texture is that same shape — teeth down both edges, wooden core.
- **change** Heavy rather than quick: 8 attack damage (netherite's number) at
  a third slower swing than a sword. 720 uses, mended with obsidian,
  fireproof — it came out of lava to begin with. Takes ordinary sword
  enchantments, and Griever Venom goes on it happily.
- **feat** **Beating the Temple hands you one**, in the reward chest. The
  Bridge does not give it; that map's reward is still to come.

### Griever Venom — what you carry out of the maze

- **feat** **Escaping now hands you an enchantment, not a trophy.** Every
  escapee walks out with a **Griever Venom** book: take it to an anvil and put
  it on whatever you already fight with — sword, axe, bow, crossbow, trident.
  The reward is a verb, not an item to leave in a chest, and it works
  everywhere: the arenas, the overworld, and the maze itself if you go back.
- **feat** **What it does.** A hit envenoms: **7 damage a second for 5
  seconds**, straight through armour, and for the first **3 seconds the target
  loses you completely** — it cannot hold a target while its blood is burning.
  Bosses take the damage and shrug off the blindness, because a finale you can
  switch off with one arrow is not a finale. It refreshes rather than stacks,
  and it never affects players.
- **fix** **The blindness is real, not cosmetic.** Vanilla's Blindness effect
  does not actually stop a mob tracking you, so the venom clears the target
  itself and holds it clear — through the arena's retarget sweep, the
  Grievers' hearing, and the day-stalker's ears alike, all three of which
  would otherwise hand the target straight back.
- **feat** Venom kills are credited to whoever applied it, so a Griever that
  dies of it still pays their bounty and lands on their tally.
- Tunable: `mazeVenomDamage`, `mazeVenomSeconds`, `mazeVenomBlindSeconds`.

### Small functionality

- **fix** **The horde groans a quarter as often.** On the Temple and the
  Bridge, every zombie moaned on vanilla's own eight-second clock — thirty of
  them was a wall of noise that never stopped. Each mob's idle call is now
  spaced roughly four times further apart; the horde still sounds like a
  horde, without being a car alarm. Hurt, death and attack sounds untouched.

### The ceremony, and the ruins

- **feat** **Escaping gets its ceremony.** Getting out now opens a victory
  screen over your arrival home: *YOU GOT OUT*, your run in the numbers that
  were actually the run — days survived, share of the maze charted, Grievers
  killed, raids the wall held, your final sprint's time — and your line
  written into **THE HALL OF THE OUT**, a permanent ledger of every escape
  the server has ever seen. It survives the game, the session, and the
  restart; nothing a later game does takes a line off it. Death has had a red
  screen and the server door for a while — the win finally weighs the same.
- **feat** **Three ruins stand in the corridors.** Somebody sheltered out
  here once: a room hollowed inside a cell, broken pillars, moss and cracked
  brick underfoot, cobwebs in the rafters, and a stocked barrel under a
  lantern — bread, torches, string, flint. Spread across three quarters of
  the maze, sited deterministically away from the Glade, the camp, and every
  toggle door (the reshape never writes a wall through a shelter), and carved
  strictly inside their cells so the maze graph — and every route the
  verifier proves — is untouched. A Runner caught by dusk finally has
  somewhere to steer for. (`GEOMETRY_VERSION` 16 — existing worlds restamp.)

### Death puts you out — all the way out

- **feat** **Dying in the maze disconnects you from the server** (dedicated
  servers only — singleplayer and LAN keep the old behaviour). Four seconds to
  read the red screen, then the server door, with your record as the parting
  words: how many days you lasted, how much of the maze you charted, and where
  your charts fell. Permanent death in a group game should not leave you
  standing in a lobby watching other people's game — and the disconnect screen
  is the one place the game can say what your run amounted to with your full
  attention on it.

### The screens, and the clock

- **feat** **Choosing a trade is a screen now, not a command.** Right-click any
  post on the trade board — the sign, the roster board under it, or the wood
  they hang on — and the sign-up sheet opens: the trade's name in its colour,
  a real description of what the days look like and what the Glade counts on
  you for, who is already on the roster, and a deliberate confirm ("Take the
  trade? The Glade will be counting on you") — with a gold warning if you
  already have a different trade. Chat and commands are out of the loop; the
  old command still works but just lands on the same signing-on path.
- **feat** **The requisition slate shows what you are buying.** Every
  catalogue line now draws the actual item, hovering the icon shows the real
  item tooltip, and a new **crate strip** under the list shows *your* slate as
  items with counts and a running total — the crate you will actually open
  tomorrow, visible while you fill it. (The payload now carries item registry
  ids so the client can draw the real thing.)
- **change** **Days are 25 minutes now** (up from 10; nights stay 10). The
  maze day finally has room for a real run, a second trip, and an evening
  decision, and the night stays the short sharp thing it was designed as.
- **feat** **Sleep skips the night.** Every hut has a bed, and if everybody in
  the maze is asleep, dawn comes early — through the same rollover a waited
  night takes, so the reshape, the Box, and the day counter behave
  identically. A raid night cannot be slept through while the raid is
  running; the wall does not care that you are tired.

### The day-stalker, the forecast, and the economy audit

- **feat** **The day-stalker.** From the second day, one Griever walks the
  corridors while the sun is up — and it is **blind**. It acquires you by
  sound alone: sprint and it turns toward you, walk and it must be close,
  crouch and you do not exist. Six quiet seconds and it loses the thread. It
  has a dry daytime rasp unlike anything the night uses, it cannot enter the
  Glade, and killing it (standing bounty applies) buys the rest of the day
  quiet. First time it hears you, one line — *"It hunts by sound. Walk
  quietly — or crouch, and you are nothing."* — and never again.
- **feat** **The raids are in the notes.** Every volume of The Last Group's
  Notes carries one damp page generated from the real raid calendar: *"Tested
  it on the third night. Came in strength on the fifth, and the seventh, and
  the eighth. Count the nights. They do."* The forecast stays true if the
  schedule is ever retuned, because it is read from the schedule.
- **feat** **The final night always raids.** The hashed schedule's next slot
  fell just past the end of the game, so the deadline night was quiet — now
  the finale is pinned: the last night the Glade is defending the wall *and*
  the runners are making the last sprint. (In player terms the raid nights
  are: a probe on night 3, full raids on nights 5 and 7, and the finale on
  night 8.)

### The trades close their loops

- **fix** **Forging finally pays the Builder's own ladder.** The forge paid
  the Glade's pool but zero trade experience — the only Builder XP in the
  game was placing survey marks in corridors, a Runner's verb in a Builder's
  hat. Each forge now pays 8 XP; a day at the anvil is a skill point.
- **feat** **Raid nights are the Builder's biggest night.** Every block a
  Builder sets into the breach counts toward the day's quota (the quota
  clamps it) and pays 4 XP. Defending the wall *is* the trade.
- **feat** **Waypoint torches join the catalogue** (4 for 3 points). Soul
  torches cannot be crafted in the maze, so the waypoint system previously
  belonged exclusively to Chartwrights at rank two — a strange shape for a
  tool whose whole point is shared knowledge.
- **feat** **A lost Runner's Chart can be replaced** — on the catalogue at 5
  points. The kit's copy was the only one obtainable; losing the trade's
  defining tool with no way back is a dead end, not a cost.
- **fix** **Torch-surveying pays like walking.** Chartwright rank three
  charted cells without crediting the day's quota or the trade's ladder;
  fresh cells from a planted torch now pay both, at a lighter rate.

### The requisition economy: audited back to front, five faults fixed

- **fix** **The pool no longer collapses on restart.** The per-head allowance
  (`heads`) carried a comment swearing it was saved; it never was. A restart
  mid-day reloaded it as zero, the pool shrank to bounty-plus-work, and every
  order already filed was refused as over budget. It is on disk now.
- **fix** **Orders are delivered to everyone who paid, present or not.** The
  dawn delivery only built crates for players standing in the dimension;
  anyone asleep in the real world (or waiting in the overworld) had their
  points spent and their crate silently destroyed by the settle. Every slate
  is now filled, with the owner's name on the crate.
- **fix** **A refused order says why.** The over-budget message was computed,
  returned, and thrown away — the click just silently redrew, which reads as
  a broken button rather than an empty pot. The reason now shows.
- **fix** **The ledger is per-game.** Game end cleared neither slates nor
  bounty: the previous game's unfilled orders were delivered on the next
  game's second morning, and bounty crossed sessions. Both reset now.
- **fix** **Use-it-or-lose-it starts on day zero.** Work credits from the two
  handout mornings piled up and inflated the first real pool; they now expire
  daily like every other day's. And the day's-work toast shows the increment
  ("+3 to the pool (18 today)"), not the running total dressed as one.

### The Chartwright, the waypoints, and the notes that predict tomorrow

- **feat** **Chartwright** — a fourth Runner skill. Rank 1: pin a **living
  copy** of your Runner's Chart to the new chart table in the Glade (vanilla
  map copies share their data, so the pinned sheet keeps filling in as its
  Runner keeps walking — the group's picture becomes a physical thing that
  lives in the safe ground). Rank 2: the Box adds two waypoint torches to your
  kit at dawn. Rank 3: planting a waypoint torch charts the cells around it as
  if walked.
- **feat** **Waypoint torches.** Any soul torch planted in a corridor becomes
  a blue marker on every Runner's Chart, at the exact spot, for as long as it
  stands — breadcrumbs that survive the doors moving. Knock it down (or let
  the reshape wall it over) and the mark quietly leaves the charts. Capped at
  24, because a chart that is all dots is noise.
- **feat** **The chart table** — a third civic desk beside the trade board,
  cartography table on a tiled plinth, Chartwrights only.
- **feat** **Two new Grievers in the pack.** A quarter are **skitterers** —
  fast, fragile, small, with a high skittering tell in the dark; a quarter are
  **bulls** — slow, half again as strong, immovable, announced by a low bellow.
  In a maze you hear before you see, and hearing *which* one is coming is
  information. (The standard call is untouched; each kind adds its own on top.)
- **feat** **The job board shows each Runner's chart percentage** next to
  their name — the board is where you look to see who to ask about the
  north-east.
- **feat** **The Last Group's Notes.** The Dead Glade's lectern now also hands
  over a written book: one page per day, quoting the door calendar — how many
  ways open and close in each night, where the movement clusters, and which
  wall the portal stands in. The maze's schedule is fixed, so the previous
  group's diary genuinely predicts tomorrow. Lore that is also intel, worth
  carrying home because it is true.
- **change** **The notes dry out three days at a time.** A volume covers today
  and the two nights after it — a book that named every portal for the whole
  game made finding the camp once into solving the game. Return on a later day
  and the lectern hands over the newly legible pages ("the ink beyond here has
  run"), so the camp is somewhere you go *back* to, through corridors that
  have moved since last time.
- **change** **The midnight reshape writes ~25× fewer blocks.** With a fixed
  calendar only about eight doors move a night, so the reshape now writes only
  the doors whose state changed — plus any door the route carve physically
  forced open since last time, which the state never knew about (tracked in a
  carve ledger so shortcuts cannot quietly drift the maze open over the days).
  `MazeDoors` itself became a pure cached calendar (`dayState(day)`), which is
  what the lore book quotes and the diff reads.

### Night raids on the Glade

Standing inside the walls at night used to be perfectly safe, which made the
night a wait. On **raid nights** it is not a wait: a pack of Grievers picks a
stretch of the Glade wall and batters it — audibly, for the better part of a
minute, cracked courses spreading before anything gives — and if nobody does
anything about it, the wall opens and the night comes inside.

- **feat** **Raid nights are part of the fixed calendar**: a small probe
  early, then full raids at deterministic 2–5 night gaps, the same in every
  game — in player terms, a probe on night 3 and full raids on nights 5 and 7
  (the pinned night-8 finale arrived in a later entry above). Veterans get to
  be standing on the wall with torches when the first blow hits.
- **feat** **The night-2 probe teaches the mechanic while the stakes are
  low**: two raiders, a two-by-two crack instead of a four-wide breach, a
  quieter warning ("something is testing the west wall"), and a +3 purse for
  holding it. Night four's full raid finds the group drilled, not surprised.
- **feat** **The defence has two jobs.** Fighters kill the pack — every raider
  pays the standing Griever kill bounty. Builders **plug the breach with
  blocks**: the hole is the one stretch of wall that accepts placement (the
  ring is otherwise outside buildable ground), and a plugged breach genuinely
  holds until renewed battering tears it open again.
- **feat** **Holding the wall pays.** If the pack dies without the wall ever
  opening, +5 credits into the pot for everyone who stood the night — on top
  of the kill bounties.
- **change** Raiders that break through are exempt from the "Grievers get
  thrown out of the Glade" rule — on a raid night, inside is the point. Dawn
  still clears them like any other Griever.
- **fix** **The wall always comes back.** At dawn the ring is rebuilt whole
  (it is seeded, deterministic construction, so the rebuild is exact) —
  no drifting damage across days, no permanently ruined safe ground, and a
  restart mid-raid costs the raid rather than the wall.

### The calendar is fixed, and the nights are gentle

The door schedule now depends on the day number and **nothing else** — not the
session, not the seed. Day three of this game is day three of every game: the
same doors standing, the same portal live, the same breaches into the Dead
Glade camp. Veterans genuinely get to learn "on day three you go north", the
way you learn a place with weekdays.

- **change** **A handful of doors a night, not a tenth of the maze.** Nightly
  flips drop from ~20 doors to exactly **8** of the 200. Yesterday's map is
  96 % true.
- **feat** **The whole shipping calendar is verified exhaustively, not
  statistically.** Because the schedule is one fixed sequence, the verifier now
  walks the literal days that will ship: 30 days, every one passing on small
  flips alone — no held nights, no atlas nights, no carve — with the camp
  enterable every day.
- **feat** **The calendar seed is chosen, not rolled.** `0xCD4` was found by
  offline search so that day zero is the authored base layout itself and days
  0–8 (the whole game, deadline included) put **all seven portals** on duty at
  least once — with one back-to-back repeat left in on purpose.
- **change** Breach picks and reshape detection key off the day-named layout
  (`doors_day_N`), so the ways into the Dead Glade repeat with the calendar too.

### The breathing maze

The seven-preset rotation is gone. The maze is **one layout** now, and every
midnight a few of its two hundred doors change — some that were open close,
some that were closed open. The bones never move. Yesterday's map stays almost
entirely true: worth keeping, wrong exactly where it kills you. (`MazeDoors`, a
new SavedData that walks the door history forward deterministically, so a
restart lands on the identical state.)

- **feat** **Always a route — proven, not hoped.** Every day's door state must
  pass acceptance *before* it is adopted, day zero included: all four Glade
  doors reach the day's portal, and the Dead Glade keeps at least one breach
  onto live corridor. A flip set that seals either is re-rolled up to eight
  times; then the doors hold still; then the state reshapes from the **atlas**
  (day_6 — the authored layout verified to reach all seven portals). The
  physical 70 % carve stays underneath as the last resort. Simulated over 300
  in-game days: the carve was needed **zero** times and the camp was enterable
  **every** day (`tools/verify_maze_presets.py`, rewritten as the simulator).
- **fix** **Routes through the Dead Glade no longer count.** The route check
  treated the camp's ten-by-ten footprint as walkable corridor, but its wall
  ring physically seals it bar three one-block breaches — on 10 of 300
  simulated days the *only* "route" to the portal threaded through those walls.
  The graph check now treats the camp as solid, and the guaranteed carve
  sidesteps it the way it already sidestepped the Glade instead of smashing
  the camp wall open.
- **feat** **The portal moves too.** Which of the seven portals is live is
  drawn fresh each day, and it may land on the same one twice — a door that
  sometimes stays put is more unsettling than one that always moves.
- **change** **The Chart Floor is gone; a lake is there instead.** The walk-on
  mosaic mapped a maze that now rearranges itself nightly, and it never earned
  its floor space. In its place: a pond with reeds, a stand of trees, a log to
  sit on. Quieter, and honest.
- **feat** **Runners carry a Runner's Chart** — a real map, scale fitted to the
  whole maze, handed out with the trade kit. It fills in as you walk, like any
  map: where you have been, not where the doors stand today.
- **change** Survey charts no longer track per-layout detail (there is only one
  layout now); everything banks into the one shared union chart.
- **change** `MazeClock` no longer draws a starting preset — everything about a
  game's maze follows from its session number, over in `MazeDoors`.

### Small functionality, no gameplay touched

- **fix** **Escaping through the portal now banks your survey.** The escape path
  paid the job experience under a comment saying *"out is home"* — and silently
  stranded the field notes, which the same rule says were earned. An escape is
  the definition of surviving; the notes (and any recovered ones you were
  carrying) file exactly as they would walking in the door.
- **feat** `/maze work` shows what you are carrying unfiled — the number a Runner
  actually weighs "push on or turn back" against.
- **change** The picker's enter button is named after the map it will enter —
  *"Enter — The Long Bridge"* — instead of making you glance back up to check
  which card was lit.

---

### The roster honest, the arenas dressed, the maze reviewed

**The Outpost is shelved — COMING SOON.** It needs rethinking rather than
shipping half-liked. The card stays on the picker as a teaser: dimmed, tagged
COMING SOON in gold, unselectable. The server refuses it too, because a client
can send any id it likes — and `byId` snaps a choice stored before the shelving
back to the Temple, so nobody falls into a map that is not ready. The picker's
subtitle now says two battlefields, because it is two.

**The Temple's wall stops being bedrock.** Forty-eight courses of the one block
that reads as "placeholder", wrapped around the whole arena — the biggest
visible surface on the map looked like a world-edit mistake. It is banded
blackstone masonry now: polished bricks with a fifth of them cracked, a dark
string course every sixth row, a chiselled crown, the same rare gilded glint
the temple itself uses, and a ring of forty-eight soul-lit sconces at head
height so the wall holds a line of cold light all the way round at night.
Existing worlds redress themselves through the same retro-fit path the
gatehouses already use, and the gates are re-cut through the new facade.

**The Bridge's pylons get the silhouette they were named for.** The banding was
dead code — both branches of the ternary returned the same block, so the
"colossal" pylons rendered as plain one-wide brick posts. Chiselled string
courses every fourth row now, and a second full-height column outboard, so they
actually carry from the far end of the span. Worlds built before the fix
restamp just their pylons via a probe on the first string course.

**Maze review:**
- **fix** **Every interactive block in the maze fired twice per click.** The
  right-click event fires once per hand and cancelling the main-hand pass does
  not stop the off-hand one — so the chart dial turned two pages per click, the
  lens skipped a zoom level, and the trade and order desks opened their screen
  twice in the same frame (which is what a "broken" skills menu looks like).
  One main-hand guard fixes all of them.
- **fix** **The Dead Glade's breaches spread across faces now.** The north wall
  has far more reachable candidates than the others — ten of ten against
  nought-to-four — so a flat pick sometimes put all three breaches on the same
  wall and "the way in moves" quietly became "you always come in from the
  north". Faces are now covered before any wall doubles up. Re-verified: all
  seven presets enterable, no two share a set, and every preset spans three
  distinct faces wherever the maze physically allows it.
- **feat** **The Chart Floor has a key.** Nine colours and nothing anywhere said
  what any of them meant — the one person who watched the palette get added knew
  gold was the exit, and everybody else was guessing. Nine samples now stand
  along the south kerb beside the dials, each the exact block the floor paints
  with a name under it, so the key cannot drift from the map.
- **change** Geometry version 13 → 14.

---

### Three blocks of soil, where there was one

- **fix** **Both clearings were a single block of turf laid over a six-block drop
  to bedrock.** Nothing under the grass at all — the flat generator lays no
  layers, and the builder wrote one block at floor level and bedrock seven down.
  It has been that way since the maze was first stamped.
- Grass on top and two of dirt beneath it now, in the Glade and in the Dead
  Glade, the way ground works.
- That also fixes something quieter: **the field's water channel had nothing to
  sit on.** A single water block over void is not a channel.
- The Box's floor and the Chart Floor still lay their own deepslate over the
  soil — they run after the ground pass, which is the order that was already
  right.
- **change** Geometry version 12 → 13.

---

### The chart is a map now, not a heat map

- **feat** **The Chart Floor zooms, and at close range it draws the actual maze.**
  It was one fixed view: ninety-six cells of maze squeezed into forty-two blocks,
  so a single tile covered two and a bit cells and **a wall was physically
  unrepresentable**. It could tell you *that* a region had been walked and never
  once *what was in it* — which is the only thing a maze map is for.
  - **A second stone, the Lens**, beside the existing chart dial. Three settings:
    the whole maze for orientation, a quarter for planning, and **close at three
    tiles to the cell** — the resolution at which corridors and walls become
    separate things.
  - At close range each cell is drawn as its middle plus its four edges, and each
    edge is read from the live graph: **open where there is a way through, wall
    where there is not.** Corners are always wall, because that is where four
    cells meet.
  - Walls are only drawn for the chart that is actually standing tonight. A wall
    on last Tuesday's map is a guess, and the floor does not guess.
  - The close view **centres on wherever the last person to walk out there got
    to** — a close map of the Glade is a close map of the one place nobody needs
    one.
- **feat** **Nine colours where there were four.** Unknown, wall, corridor, Glade,
  Dead Glade, marked, runner, and two landmarks the map never showed at all: the
  **live exit** in gold and the **Griever holes** in red, both only once somebody
  has actually charted that cell. The four Glade doors are picked out in lime so
  you can see which one you are looking at.
- Landmarks beat coverage when a coarse tile contains both — the reason to look
  at this thing is to find the four or five places that matter.
- A runner at close range now fills their whole cell rather than one lost pixel.

---

### The maze was unwinnable, and I did that

- **fix** **You could not reach the portal.** Removing the guaranteed carve left
  the shortest route from a Glade door to the exit at **1,700 to 2,700 blocks** —
  between **51% and 81% of a ten-minute day** at a perfect sprint, one way, on a
  route you would have to already know, with no dead ends, no Grievers and no
  pause. It was technically solvable and practically impossible, and there was no
  way to scout it either, because the round trip is over 100% of the day.
- **The carve is back, but bounded to 70% of the way.** That is the whole design:
  carve nothing and it is unwinnable; carve all of it and you get a 300-block
  corridor with a puzzle at the end. Seventy per cent lands at **400–1,050
  blocks** — a one to three minute run out, a round trip inside two thirds of a
  day, and the last stretch still genuinely maze. The Runners have beaten a path
  out of the Glade over the weeks they have been here; they have not beaten one
  all the way to a door that moves every night.
- Verified against the world as built — camp walls, frozen toggles, breaches and
  all: **all seven presets reachable and returnable**, 12–32% of the day one way,
  24–63% round trip.
- The full carve is kept as a fallback for a door that still cannot get there,
  and still says so to any operator present.
- **fix** **The outer rim is no longer bedrock.** It announced the edge of the map
  from a corridor away — the one block in the whole maze that looks like nothing
  else, telling a Runner they had wasted a trip before they were close enough to
  find out. It is the maze's own stone now, mossy and cracked like every other
  wall. Nothing outside the Glade comes apart anyway, so the only thing bedrock
  was adding was the giveaway.
- **change** Geometry version 9 → 10, so existing worlds restamp the rim.

---

### Charts you can lose, and a board that says who is who

- **feat** **A Runner's survey is carried now, not banked instantly.** Charting
  used to land on the Glade's map the moment a boot touched a new cell, which
  made the most dangerous job in the mode completely risk-free at the thing it
  exists for: walk out, chart forty cells, die at the far end of the map, and the
  Glade kept every one. Nothing a Runner carried could be lost, so nothing a
  Runner did was a gamble. It now goes onto the chart when you walk back through
  the door — exactly as job experience already did, and banked in the same place
  for the same reason.
- **feat** **Die out there and your notes fall where you fell.** A real item, in
  a real place, that somebody can go and get. The whole value is that it has a
  *location*: a spot on the map that is suddenly worth going to and gets more
  dangerous the longer it is left. Everyone is told it is out there and how much
  is on it.
- **Whoever files them gets the credit** — the cells *and* the day's work. A
  recovery run is real work and is paid as such; crediting the corpse instead
  would mean the person who walked out to fetch them got nothing.
- **change** The **Chart Floor only shows what came home.** A Runner three
  hundred blocks out watching their own progress appear on a map they are nowhere
  near was always the wrong picture — the Glade knows what it has been told.
- **fix** The *"the Glade has charted N%"* milestone moved to the moment notes
  are filed. It was announced as a Runner stepped on a cell, reading a percentage
  that had not changed yet, and it repeated on every step at that mark; it now
  fires once, when the number actually moves.
- **feat** **The job board shows the roster.** Under each trade's post, who has
  taken it and what level they are — up to four names, then "+N more", because a
  truncated list that does not say it is truncated is worse than no list. The
  board told you the four jobs existed and nothing about which anybody was doing,
  so working out whether the Glade already had a Med-jack meant asking out loud
  and hoping. That is a decision the whole supply system now hangs on: a trade
  with nobody in it is a quota nobody fills and a crate that never comes up.
- Redrawn only when it changes, because a sign block entity rewritten every
  second is a packet to every client every second for a board that changes about
  four times a game.

---

### The bell

- **feat** **A bell in the Glade that tolls the last two minutes before the doors
  seal.** The deadline that actually kills people was the one thing this mode
  said quietest: a single line of chat sixty seconds out, which arrives, scrolls
  and is gone. If you were deep in the maze with something chasing you, the next
  thing you knew about it was the sound of the doors sealing. A warning you can
  miss is not a warning.
- **The cadence is the information.** Every ten seconds at first, every five
  inside a minute, every second inside twenty — so you never have to count,
  because the gaps tell you how bad it is. A metronome that never changes is
  something you stop hearing after the second toll. The last twenty seconds ring
  a shade louder and higher: the same bell, rung by somebody who has started to
  panic.
- **It reaches the far corners.** Played at each listener rather than at the
  tower, so a 576-block map cannot swallow it — but scaled by distance and
  pitched *down* the further out you are. In the clearing it is a bell rung
  nearby; forty cells out it is something deep and far off you have to stop and
  listen for. Both of them know exactly what it is.
- Anyone outside the Glade also gets the count itself on the action bar. People
  standing in the clearing do not, because it is not about them.
- **feat** A **stone bell tower** with lanterns either side, lit and tall, so
  *"head for the bell"* works as a direction at night.
- **fix** Caught before shipping: the first position tried sat inside the Chart
  Floor's 44-block clear square, which is laid *afterwards* — the tower would
  have been erased and paved over, existing in the code and nowhere else. Moved
  south of it and checked against every other structure in the clearing.
- `mazeBellSeconds` in the config, default 120, zero to silence it. Geometry
  version 8 → 9.

---

### The Dead Glade gets a wall, and the way in moves

- **fix** **The camp had no perimeter at all.** `clear()` removed the boundary
  walls along with everything else, so it was a sixty-block hole open on all four
  faces. The maze did not route *around* it, it just stopped — and the presets had
  nothing to say about how you approached it. A landmark with no edge is not a
  landmark.
- **feat** **It is walled now, in the maze's own stone** — mossier and more
  cracked than the corridors you walked to get there, because it is older and
  sorrier. The only ways in are **three breaches** where the wall has fallen,
  corridor-wide and head-high with a ragged top edge and the rubble left in place.
- **feat** **The breaches move with the reshape.** The camp is fixed for the life
  of the world; which sections of its wall are down is chosen from the layout's
  own name, so a preset always opens the same ones and *"on day four you go in
  from the east"* is a real thing a veteran can learn. **No two of the seven
  presets share a set.**
- **fix** **Breaches are chosen from the ones that actually go somewhere.** They
  are picked from the candidates opening onto corridor reachable from a Glade
  door, not by hash alone — and that is not theoretical. Verified against the real
  dataset: picking by hash alone put **every breach on unreachable corridor for
  day_7**, which would have sealed the camp for a whole day with nothing to say
  why. Day_7 has only 4 usable candidates of 40, against 13–18 for the others.
- **verified** `tools/verify_maze_presets.py` gained a fifth part that ports the
  shipped selection algorithm and checks it: **all seven presets enterable, 0 of
  21 preset pairs sharing a breach set.**
- If a future preset ever does seal the camp off entirely, the reshape says so to
  any operator present rather than leaving a landmark that silently cannot be
  entered.

---

### The Dead Glade

- **feat** **There is a second clearing out there, and somebody else built it.**
  The maze had exactly two destinations — the way out, and back home — which made
  exploration a pure cost: the only reason to turn down an unknown corridor was
  that it might be the exit, and if it wasn't, the trip was wasted. A map with one
  prize in it is a puzzle, not a place.
  - **Not the middle of the map**, because the middle of the map is your Glade —
    cells 40–55 of 96, dead centre. It sits deep in the **south-west** instead,
    around cell (16, 70): about twenty cells past your own wall and at least
    twenty from any exit, so reaching it is a decision about how to spend a day
    rather than something you pass on the way to anything.
  - **Ten cells across against your sixteen.** Smaller on purpose — it has to read
    as the same kind of place without competing with home, and a ruin the size of
    the Glade would be a second settlement rather than a warning.
  - **It is your Glade, finished.** The same deepslate Box cage with the bars torn
    open and broken off at uneven heights. The same three huts, walls standing to
    different heights with holes knocked through and a few rafters still up. The
    same fenced field, gone to dead bush, the fence *mostly* still standing —
    mostly is what makes it sad. Twenty-two graves where you have fourteen. Podzol
    and gravel where your Glade has grass, cobwebs indoors, and ninety pieces of
    fallen stone scattered through it.
  - **Their map room still stands**, in deepslate, cracked but not collapsed —
    the one thing any group in here would build to last.
- **feat** **Their charts are the reward.** Right-click the lectern in their map
  room and everything they had surveyed — 29 cells square around their camp — is
  marked onto your Glade's chart, free, in one go. Deliberately **information
  rather than loot**: a chest of iron would make this a supply run, and the one
  thing this place should change is what the Glade *knows*. Once per game, and it
  pays the reader a Runner's day's work.
- **fix** **The nightly reshape would have grown walls back through the camp.**
  Two of the two hundred toggle points sit inside the footprint, so the reshape
  now skips any toggle standing on ground the camp has cleared — the walls came
  down long before you got here and they do not come back.
- **verified** All seven presets re-solved with the camp in place: **28 of 28**
  door-to-exit routes still go through, and no Griever hole falls inside the
  footprint. Checked rather than assumed, even though carving a clearing can only
  add connectivity. `tools/verify_maze_presets.py` now models the camp.
- **change** Geometry version 7 → 8, with its own marker block, so existing
  worlds carve it in.

---

### The Glade stops looking like boxes on grass

A pass over every structure in the clearing. Two of the defects were comments
describing something the code did not do, which is the worst kind: the file
reads correctly and the world does not match it.

- **fix** **The huts had flat roofs.** The comment said "roof, pitched along the
  short axis" and the code laid one flat layer of slabs across the whole
  footprint. Three identical flat-topped boxes was the homestead from every angle
  in the Glade. They are now proper gables — stairs up both slopes to a slab
  ridge, filled gable ends, and a one-block overhang all round, which is most of
  why a pitched roof reads as a roof rather than as a triangle.
- **fix** **The field's fence was one side of four, and there was no gate.** The
  comment claimed "a fence and a gate so it reads as tended"; there was a single
  row along the north edge and the other three sides ran out into the grass. A
  fence on one side does not read as tended, it reads as an unfinished fence.
  Now fenced all the way round, with a real gate on the side facing the Box, a
  lantern on each post, and a composter, cauldron and hay bale at the entrance so
  it looks like somewhere people come to work.
- **fix** **Trees were growing through the huts.** The woods are scattered after
  the homestead goes up and the two passes knew nothing about each other, so
  trunks came up through floors and canopies through ridges. Anything scattered
  now checks the column is clear first.
- **feat** **The huts have insides.** They were bare apart from a single crafting
  table. Now a straw pallet with a blanket, a barrel, a rug down the middle, a
  composter and a pot by the door. Deliberately no bed: beds do not work in this
  dimension, and a bed you cannot sleep in is a promise the Glade breaks every
  night.
- **feat** **The Deadheads are graves rather than stubs.** Fourteen lone cobble
  wall blocks in a podzol patch read as scenery. Each is now turned earth around
  a headstone, and about a third are still tended — a candle, or a poppy someone
  left.
- **change** Geometry version 6 → 7, so existing worlds rebuild the Glade rather
  than keeping the old one.

---

### The Runner's quota goes to 80 cells

- **change** **60 → 80 cells.** For scale: a cell is 6×6 blocks with a four-wide
  corridor through it, in walls 18 high, so eighty cells is a shade under **500
  blocks** of new ground — about a fifth of a full traverse of the map, which
  runs 1,662–2,706 blocks depending on preset.
- It stays **new** ground rather than distance walked, deliberately. Distance is
  the one Runner metric that could be farmed on the spot: pacing a corridor you
  already know would pay exactly as well as finding one you don't. Legwork is
  still paid, on the XP track, by the existing per-100-metres award.

---

### One pot for the Glade, and a day's work that pays into it

The requisition economy stops being six private allowances and becomes one
shared budget that the whole Glade earns together. Two halves: what you are
given for being here, and what you did today.

- **change** **The pool is `50 × the people in the maze`, totalled, not split.**
  Six players is 300 credits in one pot, not six wallets of 50. This is the first
  thing in the supply system that makes another player's decision your problem,
  and it unlocks the thing private budgets structurally cannot: **concentration**.
  Six people with 50 each can never buy a Griever Serum. Six people with 300
  between them can decide, as a group, to spend a quarter of the day on one.
- **feat** **A day's work pays into the pot, up to 30 credits a head.** Each trade
  has a quota and every quota is worth the same 30 — equal ceilings on purpose,
  because the moment one trade pays better than another the trade board stops
  being a choice and becomes a question with a right answer. You are paid the
  fraction you managed, so there is no cliff at the end of the day:
  `credits = 30 × min(1, units ÷ quota)`. Half a quota is half the money.

  | Trade | Counted in | Quota | Config |
  |---|---|---|---|
  | Track-hoe | food produced | 100 | `mazeQuotaFarm` |
  | Runner | cells charted the Glade had never seen | 80 | `mazeQuotaChart` |
  | Med-jack | bandages (1) and patients treated or revived (3) | 12 | `mazeQuotaCare` |
  | Builder | things forged | 5 | `mazeQuotaForge` |

  Food is read off the block's **real loot table** rather than a hand-written
  list, so a crop this code has never heard of counts correctly, and the
  Track-hoe's own double-harvest counts too — that yield is real food in the
  larder. Wheat is deliberately **not** food, so wheat-into-bread is paid once
  rather than twice. The Builder is counted in forged items rather than blocks
  placed, because a wall you can put up and take down forty times is not a day's
  work and any metric you can farm standing still is one somebody will.
- **feat** **`/maze work`** — your quota, a progress bar, what you have earned the
  Glade and what the pot currently stands at. A quota you cannot see is a quota
  nobody works toward.
- **change** **The requisition screen is now the Glade's, not yours.** The bar
  shows the whole pot with its three sources picked out — heads, work in green,
  bounty in gold — so *"we are short because nobody farmed"* is a glance rather
  than an argument. Each line shows what the Glade has on order with your own
  share underneath, and a slim second bar tracks your personal quota.
- **change** **Anyone can commit the pot, and every commitment is announced.**
  `NAME put 25 on 1× Griever Serum (140 left)` goes to everyone in the maze.
  Visibility is the arbitration, which is how it would work down there anyway. A
  per-head cap would be safer and would also stop the group deliberately pooling
  everything into one serum, which is the main reason to have a shared pot.
- **change** Charting no longer feeds a personal allowance — `yours × 2 + Glade's`
  had no meaning once the pot was shared. The Runner's quota replaces it, and it
  is a better incentive: it pays for **new** ground every day rather than paying
  forever for a corridor walked on day one.
- **fix** **The headcount is snapshotted at dawn** and held all day. A pool that
  tracked the live count would shrink when somebody logged off at dusk —
  underneath orders already filed against it. The Glade was fed for six this
  morning; it is still fed for six at midnight.
- **fix** Heads are struck **every** morning, not only from day 2. Otherwise the
  pool sits at zero through day one while the dusk warning is telling people to
  file an order against it.
- **change** Settling spends the pot **cheapest-first**: the head allowance and
  the day's work expire, and only what the Glade committed beyond those eats into
  a Griever bounty. Whatever is left of a bounty still rolls.

---

### The maze was three to six times too small, and nobody could have known

All seven presets were solved offline against the real dataset, replicating
`MazeData.isOpen` and `MazeBuilder.carveRoute` exactly — including `Deco.hash`'s
32-bit overflow and `String.hashCode`. The verifier is committed at
`tools/verify_maze_presets.py`; run it whenever the dataset changes.

- **fix** **`carveRoute` had never once reached an exit — 0 of 28 door/preset
  combinations.** Every exit sits on the rim, at cell 0 or cell 95, and the walk
  refused to step onto `GRID - 1` or below `1`, so it stopped short of its
  destination every single time. The method's own documentation called itself
  *"the promise that there is always a way out"*. It had never kept it. Nothing
  noticed because the dataset connects on its own.
- **fix** **And on its way to not arriving, it was cutting a motorway.** Four
  near-direct corridors from the four Glade doors, every day, most of the way
  across the map. That turned the authored 1,662–2,706 block journey into a
  252–552 block one. **The maze was between three and six times smaller than it
  was drawn to be**, and the reason it felt crossable inside a single day was a
  bug, not a design.
- **change** **The guarantee now checks before it cuts.** `MazeData.exitReachable`
  walks the graph from a door to the day's exit — excluding the Glade, because a
  route across the clearing is not a route through the maze — and the carve only
  fires for a door that genuinely cannot get there. All 28 combinations pass
  unaided, so in practice nothing is cut and the maze is full size. If a future
  preset ever does strand a door, the fallback fires **and says so** to any
  operator present, rather than papering over an authoring mistake in silence.
- **fix** The fallback's bounds were corrected to the whole grid, rim included,
  so that if it ever does fire it can reach the cells it is aimed at. That takes
  it from 0 of 28 arriving to 27 of 28.

**Verified, and worth stating plainly:** all seven presets are solvable from all
four doors; all seven exits are distinct and spread across all four sides of the
map; and any two presets share between **0% and 5.4%** of their winning route, so
yesterday's path is never today's. Wall layouts differ by only 2–4%, which is the
honest number — the presets are told apart by *where the route goes*, not by
looking different.

---

### Golden apples in the corridors, and a leaner day

- **feat** **Apple caches.** A thing you can no longer buy has to be a thing you
  can find, or it has quietly stopped existing — so six golden apples are laid in
  the corridors every night when the maze reshapes, and one in eight is the
  enchanted one.
  - **A lantern beside each one.** Twenty-eight chests already hold golden apples
    at depth and nobody has ever gone *looking* for a chest — you open the ones you
    walk past. A cache you can see is a different thing: a light burning at the end
    of a dead end is visible from the junction, and the whole point is the moment
    somebody stops, looks down a side corridor they were going to ignore, and says
    there is something down there.
  - **Dead ends only, and deep only** — fourteen cells minimum from the Glade, so
    the light is never something you spot from the doorway and the walk is the
    price. Re-laid with the reshape like the chests, so yesterday's map is worth
    nothing.
  - `mazeAppleCaches` in the config, default 6.
- **change** **Base requisition points 100 → 80.** A hundred covered a day's
  building, a day's food and a couple of iron with room to spare, which made the
  evening decision a formality for anybody who had charted anything at all. Eighty
  covers the same day with nothing left over, so the first real choice — walls or
  food or metal — arrives on the base allowance rather than only biting the people
  who never leave the clearing.

---

### Arrows come off the sheet, flint goes on

- **change** **You can no longer requisition arrows.** Same rule as the golden
  apple: the Box sells stock, not the finished thing. All three components are now
  on the sheet — **flint** (new, 8 for 3), feathers (8 for 2) and sticks (16 for 1)
  — so sixteen arrows costs **2.75 points crafted** against the 3 they used to cost
  in a bundle. Slightly cheaper for doing the work, and it now takes three lines
  and a crafting table instead of one click.
- **feat** **Flint is on the catalogue.** It had to be: there is no gravel in the
  maze and the floor never breaks, so flint had no source at all. Without it the
  fletching table was missing a leg and a bow was an ornament — string and sticks
  were both already buyable, so you could make the bow and never feed it.

---

### The golden apple comes off the sheet

- **change** **You can no longer requisition a golden apple.** It was the one line
  that sold the answer rather than the stock — eight points and the best heal in
  the game turned up in a crate, which is exactly what the no-weapons-no-tools
  rule exists to prevent. Gold is still on the sheet at 3 a bar and apples come off
  the leaves in the wood, so a golden apple is now **eight bars and an afternoon in
  the trees**: 24 points and some actual work, against 8 points and a click.
- **fix** **The Glade's wood was quietly decaying to bare trunks.** The forty
  hand-built trees placed their leaves with `setBlock` and no neighbour update,
  which leaves every leaf at distance seven — precisely vanilla's decaying
  condition — so the whole wood random-ticked itself away over the first day. It
  was survivable while the wood was scenery and timber. It is not survivable now
  the wood is the only source of apples and therefore the only route to a golden
  apple. Hand-built leaves are placed persistent; trees grown from catalogue
  saplings were always fine and are untouched.
- Golden apples in the starting kit, the day-zero crate and deep maze chests are
  **unchanged** — the rule is that the Box does not sell you one, not that they
  stop existing.

---

### The slate is a screen, and a bounty you can actually spend

- **feat** **`/maze order` opens the requisition screen.** Ordering supplies meant
  reading a thirty-eight line catalogue as it scrolled past in chat and then typing
  `/maze order beetroot 3` from memory. Nobody makes a good decision that way: you
  cannot weigh a golden apple against four iron when only one of them is on screen,
  you cannot see what you have left without asking, and the price list is gone by
  the time you have thought about it. The evening choice is the spine of the whole
  supply system and it was being made blind.
  - A rail of eight groups down the left — Metal, Stone, Timber, Cloth, Soil, Food,
    Camp, Medical — and that group's lines on the right. Eight short lists you can
    flick between, because thirty-eight rows do not fit on a Minecraft screen at any
    sane scale and paging through one is worse than the chat sheet was. Left and
    right arrow keys move between groups.
  - The budget bar across the top is what the screen is for: committed against
    total in one bar, the bounty portion picked out in gold at the far end, moving
    the instant you add a line. "Can I afford the serum" is now a look, not a sum.
  - A gold spine on every line that is on the slate, so a filled order is legible
    without reading a number, and a red footer that says **Nothing filed. The Box
    comes up empty tomorrow.** whenever the slate is bare.
  - The `+` is dead when you cannot afford the line and the `−` is dead when you
    have not ordered one, so the two mistakes the system can punish you for are
    unclickable rather than explained afterwards.
- **feat** Catalogue entries carry a **group**, derived into the tab rail rather
  than listed separately, so a new line cannot end up in a group the rail has never
  heard of — the commonest way a menu like this rots.
- **fix** **A Griever killed late at night paid nothing.** The broadcast promised
  twenty points on tomorrow's slate, and for a kill at noon it delivered: you had
  all afternoon to spend them. For a kill at half past midnight it was a lie — the
  points landed, dawn came a minute later, the slate had already been filed, and
  `clearAll` wiped the lot unspent. The hardest thing in the game paid nothing
  precisely when it was hardest. Bounties you did not get the chance to spend now
  roll to the next day; the charting allowance still expires, because that is what
  forces the evening decision. Dawn says how much carried.
- **fix** The Box quoted **tomorrow's budget before settling up**, so the number it
  told you at dawn included bounty points it was about to take off you. It is now
  quoted after the day closes out, when it is a real number.
- **change** `/maze order text` keeps the printed catalogue, for the same reason
  the trade sheet kept its own: it is the only version you can read back after the
  screen is closed.

---

### A bounty on Grievers, and four of them per head

- **feat** **Killing a Griever pays 20 requisition points**, announced to the whole
  Glade. It is the hardest thing anybody does in here — well over a hundred health,
  knockback resistant, and it takes a squad — and until now it paid a serum roll
  and an advancement. Now it pays in the currency that decides what tomorrow looks
  like.
- **change** The bounty sits **outside** the charting cap. A ceiling that swallowed
  it would mean a well-mapped Glade is paid nothing for the hardest thing in the
  game.
- **change** Bounties are **saved**, so a restart mid-day does not wipe what a
  squad bled for, and they clear with the slates each dawn.
- **change** **Four Grievers per person**, up from two — climbing by one every
  other day to the ceiling of seven, as before. With the noise mechanic landing in
  the same batch, two per head was a night you could walk through.

### The trade sheet is a screen

Skills lived in chat. Twelve lines of grey text scrolling away above a hotbar is
not a place anybody makes a decision — you cannot compare two options that are
not on screen together, you cannot see what a rank costs against what you have,
and the whole thing is gone the moment somebody else says anything. A
progression system nobody can look at properly is one nobody engages with.

- **feat** `SkillTreeScreen` — three columns side by side, one per skill, full
  height. That is the entire point: a trade has exactly three choices and the
  decision is a *comparison*, so they have to be visible at the same time.
- **feat** Each column is a **ladder**. Ranks you own are ticked, the one you are
  about to buy is lit, the ones above are dim but legible — so you can see where a
  column *goes* before committing a point. Knowing Stride ends at Second Wind is
  what makes its first rank worth buying.
- **feat** A points meter across the top showing progress to your next point, and
  a spare-points counter that **breathes** when you have any. It is the only thing
  on screen that moves, and only when it matters — a number you have to remember
  to look at is a number that sits unspent for a week.
- **feat** Per-trade accent colour, read off the display name the server already
  sends. Re-deciding it client-side would be two sources of truth for one fact.
- **feat** Unlearn is a two-click confirm rather than a command you have to know.
- **change** **The client decides nothing.** Clicks send a skill's name; the server
  re-checks the trade, the ceiling and the balance exactly as the command did, then
  re-sends the whole sheet. No optimistic update — a client that guesses its own
  progression will eventually show somebody a rank they did not buy.
- **change** `/maze skills text` keeps the old chat sheet for anyone on a server
  without the client mod.

### The reward is for surviving

- **change** **Work done beyond the Glade wall is now carried, not banked.** Step
  back inside — or out through the portal — and it settles. Die out there and it
  goes with you.
- **fix** Experience used to bank the instant it was earned, so dying with a full
  day behind you cost nothing but your inventory. The reward was for **going**, and
  a reward for going is a reward for taking risks you have no reason not to take.
  Every calculation about whether to push one more corridor before dusk came out
  the same way: yes, always, because losing cost nothing.
- **change** Work done **inside** the Glade still settles at once. A Track-hoe
  pulling carrots by the firepit has not risked anything to do it.
- **feat** The status bar shows `▲` and what you are carrying, so the number you
  stand to lose is in front of you while you decide whether to keep going. A stake
  nobody can see is not a stake.
- **change** A carry is deliberately **not saved** — one trip, and a trip does not
  survive a restart any more than the runner does.

### An ending, a deadline, noise, and weather

- **change** **File no order and nothing comes up.** The crate still arrives and is
  still yours; it is simply empty and sits on a red pad. A consolation ration would
  make the deadline advisory, and an advisory deadline is not one. The dusk warning
  now also tells anyone with an empty slate, so the rule is harsh but never unfair.
- **feat** **Eight days.** A Glade that has not found the way out by the end of the
  last day does not get a ninth. The final three days count down loudly — a
  deadline nobody is counting down to arrives as a surprise, and a surprise
  deadline is just an unfair one. Configurable; 0 removes it.
- **feat** **The way out is a five-minute clock.** The first person through starts
  it; everyone else has until it runs out, and the maze keeps whoever does not make
  it. Finding the exit used to end the game for one person and change nothing for
  anybody else — which turns a co-op mode into four parallel solo ones at the exact
  moment it should be most together. This is the only rule in the mode that makes
  somebody else's success into your problem.
- **feat** **An ending with an account.** Days survived, percent charted, cells
  marked, the larder, and who walked out against who did not. A week of work used
  to end in silence: one person vanished through a doorway and the rest were left
  standing in a field. Every number was already being kept and nobody was ever
  shown them.
- **feat** **Noise.** Sprinting carries 30 blocks, walking 9, crouching nothing at
  all. Movement was free, so a corridor asked nothing of you moment to moment and
  the walking between turns was dead input. It pairs pointedly with **Stride**: the
  Runner's own skill makes them faster and therefore easier to hear, which is the
  right kind of cost for a perk. The Grievers' own sounds are untouched — this only
  changes what makes them turn round.
- **feat** **Weather.** Roughly one night in five. **Fog** is vanilla Darkness, which
  pulses the edge of vision rather than blacking it out — navigable and horrible
  rather than unplayable. **Rain** silences the Grievers' approach.
- **change** Rain is implemented at the **sound source**, not on the player. There
  is no vanilla effect that deafens somebody and inventing one would mean a client
  mod — but the thing rain is meant to take is the approach noise, and that is made
  server-side. Silencing it there is the same mechanic with none of the machinery,
  and it is more honest: on a wet night the thing really is quieter, not your ears.

### The requisition slate — the Box stops giving and starts filling orders

The Box delivered a fixed crate every dawn, which made it **weather rather than a
system**. Nobody ever decided anything about it: the same seeds and the same iron
arrived whether the Glade was starving, out of arrows, or sitting on a fortnight
of surplus. A supply line nobody chooses is scenery with items in it.

- **feat** `MazeOrders` — a catalogue with a price on everything and **100 points
  a day**. `/maze order` reads the slate, `/maze order <id> [qty]` commits,
  `/maze order cancel <id>` and `/maze order clear` refund.
- **change** **From the second morning the automatic crates stop.** Two days of
  handouts is enough to learn the place; after that the supply line is a decision
  somebody makes every evening.
- **feat** **Points come from ground covered** — your own charting counts double,
  the Glade's counts single, capped at 400. A Runner who has walked half the maze
  is genuinely richer; a Track-hoe who never leaves the clearing still gets more
  each week because the settlement is doing well. Nobody is punished for the trade
  they took, and everybody now has a reason to want the maze charted.
- **change** **No weapons, tools or armour on the catalogue, ever.** You order iron
  and wood and you *make* them. That keeps the bench relevant, gives the Builder's
  forge bonus somewhere to matter — their versions are simply better — and stops
  the Box being a shop that sells the answer to every problem.
- **change** **Points do not roll over.** Banking would turn a daily decision into
  an occasional one and let a cautious Glade skip four days to buy something
  enormous on the fifth, which is a worse game than choosing what you need
  tomorrow morning.
- **change** Priced as **bundles**, not per unit — 32 cobblestone for 2, 8 string
  for 3, 1 diamond for 7. "One cobblestone for a point" is not a decision anybody
  wants to make thirty-two times; the bundle is the unit of thought.
- **feat** One crate per person, ringed around the outside of the cage rather than
  inside it — eight crates do not fit in a five-by-five box and a queue to reach
  your own supplies is a bad first minute of the day.
- **change** Order nothing and you get **bread**, not an empty crate. Forgetting
  should be a bad day, not a fatal one.

### Bearings — a third Runner skill that gives nothing away

- **feat** **Bearings** replaces the deleted Endurance, and is deliberately the
  least powerful thing on the sheet. Rank 1 names the section you are standing in;
  rank 2 adds the compass point and distance back to the Glade; rank 3 warns you
  within about twenty blocks of a Griever hole.
- **change** It gives away **nothing the maze is keeping from you**. It says where
  you *are*, which is the one fact a person who runs this place for a living would
  simply have — and it never says where the exit is, because that is the entire job
  and no skill should shortcut it. Section colours are already banded into the
  corridor walls, so rank 1 only saves you looking up.
- **change** Rank 3 pairs with the Griever holes, which are fixed and chartable —
  a veteran would learn where they are eventually, so this is that knowledge
  arriving a fortnight early rather than knowledge nobody could have had.
- **change** Silent while the Changing is running. A compass reading written over
  a death countdown is the wrong information at the worst possible moment.

### Endurance removed

- **change** The Runner's **Endurance** skill is gone — topping saturation back up
  on a timer was a slow drip of free food that fought the Box, the field and the
  larder all at once, which is three systems undermined by one line. Runner keeps
  **Stride** and **Cartographer**.
- **change** No rebalance needed alongside it: maxing Runner now costs 6 points at
  55 xp each (330) against Builder's 9 at 40 (360), so the trades still land in the
  same place. Anybody who had spent points in it gets them back automatically —
  `MazeSkills` reads ranks by id, and an id that no longer exists simply has no
  rank, while `/maze forget` refunds a whole trade free anyway.

### Maze: five defects, three of them ones I introduced today

- **fix** **The first day's crate was never delivered.** `TheBox.deliver` only ever
  ran from `newDay`, and `newDay` only runs on a day *rollover* — so day zero, the
  one day whose crate is meant to contain **two cures**, got nothing at all. The
  first Changing of every game was unanswerable, which is precisely the lesson the
  two cures existed to prevent teaching. `markPlayed` now reports the transition,
  so the moment a game begins has something to hang on.
- **fix** **Kit farming.** A game ends when the maze empties, so a lone player could
  walk out, end the game, walk back in and be handed a second kit — four more
  golden apples per round trip. Session alone cannot close it, because the session
  is *supposed* to advance. Kits are now gated on a new game **and** ten real
  minutes, so the round trip costs more than the kit is worth.
- **fix** **Beds worked in the maze.** `bed_works` was still `true` after the maze
  took its own clock, so a bed could only either do nothing (confusing) or shove
  the overworld's time while the maze's sky ignored it (desync). Neither is a
  feature.
- **fix** **The sting counter lost its denominator.** Making the threshold
  per-player for Antivenom quietly cost the bar its `/4`, leaving a runner reading
  "Stung 3" with no idea whether that was survivable — the exact number the entire
  mechanic is built on. `hudFragment` now takes the player so it can print it.
- **fix** **A level 4 Builder's mark charted into the union, not the layout.** It
  never appeared on the chart anybody was actually looking at, which made the top
  Builder perk invisible on the Chart Floor it was designed for.

### The engine can remember between runs

`Vars` opens by describing itself as **"what a run remembers"**, and that turned
out to be the whole limitation. Every number the engine could hold died the moment
the run ended, so nothing that happened in a map could ever matter to the next one.
That rules out an entire *category* of game rather than a genre: a campaign, any
progression, a persistent world, a player profile. None of them are hard. There
was nowhere to put the number.

- **feat** `SavedVars` — `set_saved_var`, `add_saved_var`, `set_my_saved_var`,
  `add_my_saved_var`; `saved_var` and `my_saved_var` conditions; `{saved_var:x}`
  and `{my_saved_var:x}` placeholders. World scope and player scope, same as run
  variables, same comparators as everything else.
- **change** **Namespaced by ruleset** unless the author passes `"global": true`.
  Two maps that both count `score` do not fight — which matters far more here than
  for run variables, because a run's names vanish in twenty minutes and these do
  not. A campaign spanning several maps asks for `global`, and has thereby said out
  loud that it intends to share.
- **change** **Bounded**: 512 world names, 128 per player. Run variables are capped
  so a map cannot hang a server; these are capped for a different reason — they are
  written to disk, and a downloaded map should not be able to grow your save file
  forever any more than it should be able to run a program.
- **feat** `aztecabyss:keyhunt` now has real progression: the world counts how many
  times the vault has been cracked and **opens the north door for good** once
  anybody has done it, returning players are greeted by name-count and handed a
  golden apple, and the win line reads *"cracked {saved_var:cracked} times. You:
  {my_saved_var:escapes}"*.
- **feat** `EngineArena.level()` — conditions needed the world to read saved state
  and the matcher only had the arena.

### The engine can move people

`teleport_to_spawn` was the only way the script could move anybody, which meant
**the one destination a map could name was the one the engine had already named**.
No checkpoints, no jail, no second stage, no start line — and the last of those
is a hole I put there myself one iteration ago, because a lobby that cannot move
people to the start when the countdown ends is half a lobby.

- **feat** `teleport` action — `{ "teleport": { "region": "start_line" } }`, or raw
  coordinates for a spot a map never needed to name. Regions are the destination
  because they are the **only named places an author has**: they are how a map
  says *the vault*, *the start line*, *jail*.
- **fix** `EngineArena` could answer "which region is this position in" and not
  "where is the region called `start_line`" — the wrong half of the question.
  `regionPos()` adds the other half.
- **change** A teleport to a region that does not exist **says so** to anyone
  tracing, rather than silently doing nothing forever. That failure mode — accept
  bad input, do nothing, say nothing — is the single most common bug shape in this
  engine's history, and it is worth two lines to not add another one.
- **feat** `heal` and `clear_effects` actions. `heal` with no argument heals fully,
  because making an author write the number for the common case is a tax on the
  common case.
- **feat** `aztecabyss:keyhunt` is now the worked example of the **entire chain
  built this session**: it waits for players, counts down, teleports everyone to
  the start line on `phase_start`, tells them `{players}` are in the hunt, tracks
  keys on a live bar, asks for a key at the vault door and spends it, and
  teleports and heals the winners inside when the third lock turns. Not one step
  of that was expressible this morning.

### The engine can say what it knows

Every text the script layer produced was a **literal**. An author could count
keys, captures, lives and flags — the entire point of having variables — and had
no way whatsoever to show a number to anybody. The state was tracked perfectly
and communicated not at all, which is the difference between an engine that
knows the score and a game that tells you it. This turned out to be a bigger hole
than the sidebar I had queued, and it is the prerequisite for one.

- **feat** Placeholders in `message`, `actionbar`, `title`, `set_bar` and
  `team_message`: `{var:x}`, `{my_var:x}`, `{total_var:x}`, `{team_var:red:score}`,
  `{round}`, `{seconds}`, `{time}`, `{phase}`, `{players}`, `{player}`, `{team}`.
- **change** Rendered **per recipient**, not once. `{my_var}` and `{player}` mean
  different things to different people, and a message resolved once would show the
  whole squad the first player's numbers.
- **change** `set_bar` has no viewer — one bar for everybody — so per-player
  placeholders resolve blank there rather than silently showing somebody else's.
- **change** Anything unrecognised is left **exactly as written**. A map that puts
  `{foo}` in a message meant to, and an engine that eats it is an engine that
  corrupts text it does not understand.
- **change** Deliberately no arithmetic, nesting or conditionals — the same reason
  `Vars` holds integers and nothing else. A map downloaded off the internet should
  not be able to run a program on your server, and every expression language is one
  bad idea away from being able to.
- **feat** `keyhunt`, `capture` and `hunger` now all carry live bars —
  `§6Keys §f{var:keys}§7/3`, `§cRed §f{team_var:red:score} §8— §9Blue …`,
  `§f{players} §7left`. Not one of those lines was expressible yesterday.

### The engine can see the people playing it

**There was no event for a player dying.** That is a strange hole in a game
engine, and it is why "drop your flag when you die", "count the deaths",
"respawn with a penalty" and every elimination format other than the one built
into `tickLastStanding` were all unwritable.

- **feat** `player_died` event, fired from **both** death paths — the ordinary one
  in `tick()` and the bleed-out in the co-op modes. Firing only from the first
  would have made co-op the one place where dying never happened.
- **feat** It carries a subject: `respawn` if they are coming back, `final` if they
  are out. Those are different events to a map and were previously the same
  silence.
- **feat** `player_joined` event, carrying the headcount. Somebody arriving is a
  thing a map may want to react to — a lobby greeting, a team assignment, a
  headcount that opens the gate — and the engine knew it had happened and told
  nobody.
- **feat** `players` condition — `{ "players": { "at_least": 4 } }`. A gate that
  opens at four, a rule that only applies when the squad is down to two, a
  solo-only secret: none could be asked.
- **feat** `subject` condition — the general form of `killed`. Every event now
  carries what it was a fact *about*, and this reads it. `killed` stays as an
  alias because `{"killed": "zombie"}` reads like English and
  `{"subject": "zombie"}` does not; they are the same test.
- **feat** `aztecabyss:capture` now **drops the flag when the carrier dies** — the
  single most canonical rule in capture the flag, and it could not be written
  until today. `aztecabyss:hunger` sounds a cannon on each elimination.

### Phases — the engine learns that a game has a before

A run began the instant somebody walked in. There was no *before*: no lobby, no
start line, no countdown, no warmup, no overtime, no intermission. Every game in
this engine started mid-sentence, which ruled out every format that has a
beginning — a reaping, a ready-up, a race start, a draft, a shop phase between
rounds, sudden death.

- **feat** `"lobby": { "min_players": 2, "countdown_seconds": 20, "wait_seconds": 120 }`
  — the arena waits, shows who it is waiting for, counts down audibly for the last
  five seconds, and then starts. **On a timeout**, because a lobby that waits
  forever for a fourth player never starts on a quiet evening: the wait is a
  preference, not a requirement, and the engine should always eventually play.
- **feat** `phase` condition, `set_phase` action, `phase_start` event. Phases are a
  **free-form string**, not an enum — the engine ships `lobby`, `countdown` and
  `active` because every game needs those three, and an author can invent
  `overtime`, `intermission` or `sudden_death` without asking. A rule gated on
  your own phase is written exactly like one gated on the engine's.
- **change** Creating the arena and beginning play were the same act and should
  never have been: one is a server concern, the other a game concern, and a lobby
  is precisely the gap between them. `beginPlay` now does what `start` used to do
  inline — and carefully, since `beginRound(1)` already fires `run_start` and
  firing it twice would re-run every opening rule.
- **change** During a non-active phase the shops, doors, regions, scheduled work
  and script all stay live; only the game stops. A lobby you cannot gear up or
  ready up in is a loading screen.
- **change** The run clock only advances in `active`, so `seconds` still means
  "since the game started" rather than "since the server made an arena".
- **feat** `aztecabyss:hunger` now opens with a real reaping — two players
  minimum, a 20-second countdown, and a 2-minute timeout. It is the format that
  most obviously needed a start line and had been starting without one.
- **change** Every existing ruleset is untouched: no `lobby` block means no lobby,
  and a game that used to start instantly still does.

### The engine can read the player

The audit finding: the script layer could read the run, the round, the clock, the
regions, the teams and its own variables — and could not read **the player**.
Nothing anywhere could ask what somebody was carrying, and `give` had no
counterpart. That is why no map in this engine has ever had a key, a fetch quest,
a delivery, a toll or a trade: they were not hard to write, they were
*unwritable*.

- **feat** `has_item` condition — `{ "has_item": { "id": "minecraft:tripwire_hook",
  "count": 1, "slot": "any" } }`. Searches the whole inventory by default rather
  than the held slot, because "do you have the key" is almost never "are you
  holding the key right now" — somebody who bagged it to fight something has not
  stopped having it. `slot` narrows to `mainhand`, `offhand` or `armor` for the
  cases that do care.
- **feat** `take` action — the counterpart `give` never had. Without it an item
  could be required but never **spent**, so every key opened every door forever
  and every delivery could be made twice. A toll you pay once is a different
  mechanic from a check you pass, and only one of them was expressible.
- **feat** `killed` condition — **`mob_killed` never said what died.** It fired
  identically for a zombie and for the boss, so "when the boss dies, open the
  vault" — the most obvious sentence in a boss map — could not be written at all.
  Events now carry a *subject*, and the condition matches loosely (`zombie` works
  as well as `minecraft:zombie`) because an author writing JSON by hand should not
  have to remember which ids carry a namespace.
- **feat** `chance` condition — a percentage roll on any rule. The script layer was
  entirely deterministic, so an author could describe a game but never one that
  surprises you twice: no random events, no rare drops, no "one time in ten this
  door is already open".
- **feat** `aztecabyss:keyhunt` ships as a worked example — a named mob drops keys,
  ordinary kills drop them one time in twelve, and the vault door asks for one and
  **spends** it. Every line of it was impossible yesterday.
- **change** `EngineArena.rng()` is exposed so the script layer rolls the same dice
  the arena does, rather than starting a second source of randomness that a seed
  could never reproduce.

### Induction — nobody moves until they say what they are

- **feat** `MazeInduction` — arriving in the Glade now holds you where you stand
  until you take a trade. Arrival was the weakest moment in the whole loop: you
  appeared in the middle of a field with an empty inventory and no instructions,
  and the game's position was that you might like to read a sign at some point.
  Jobs were the spine of everything and were **optional**.
- **change** This is not a tutorial gate for its own sake. It is the one moment the
  whole group is standing in the same place with the same question in front of
  them, which is exactly when a party should be deciding who the Med-jack is.
- **feat** **Starter kits**, on the generous side of sensible. Materials are
  genuinely hard to come by here — no soil, no animals, an unbreakable floor — so
  arriving empty is not a challenge, it is an hour of nothing. Every kit carries
  bread, torches and something to swing, because those are survival rather than
  trade and a Track-hoe who cannot defend themselves at night is a casualty.
  - **Runner** — iron sword, leather helmet and boots, 32 torches, 8 signs, cooked
    beef, a golden apple. Light armour on purpose: a Runner in iron has stopped
    being able to outrun the thing chasing them.
  - **Builder** — iron axe, crafting table, 32 planks, 32 cobblestone, 16 sticks,
    8 iron, 12 coal, wool and carpet. Enough to build something on day one rather
    than spend it collecting sticks.
  - **Med-jack** — four bandages ready to use plus 24 string and 12 paper for a
    dozen more, two golden apples, stone sword. The point is being useful in the
    first five minutes, not after a week of accumulating string.
  - **Track-hoe** — iron hoe, water bucket, 24 wheat seeds, 12 each of carrots,
    potatoes and beetroot, 16 bone meal, saplings. Everything the Glade eats grows
    from this.
- **change** **One kit per game.** Changing trade later is free and gives you
  nothing, because a kit per switch is a vending machine. The Box's role crates
  cover anybody who changes their mind, one dawn later — a real cost measured in a
  day rather than a wasted week.
- **change** Kit state is **saved**, not held in memory. Otherwise a restart hands
  everybody a second kit for the price of a reconnect, which a group finds inside
  a day.
- **change** Creative and spectator are exempt — an operator fixing the map is not
  a Greenie.

### The Chart Floor — the maze from above, revealed only where you have been

- **feat** `ChartFloor` — a 42×42 sunken mosaic in the Glade you walk on. It
  **starts black**. The only thing visible on day one is the Glade's own square in
  the middle, because that is the only ground anybody has stood on. Everything
  else fills in **live** as Runners move: a corridor somebody ran appears as a
  line, a dead end as a stub, and the shape of the maze assembles itself out of
  other people's legs over a week.
- **change** Charting existed and had nowhere to go — it lived in a SavedData and
  could be printed into chat. That is a debug readout, not a map: you cannot stand
  round a chat message with four people and argue about which way the south
  passage bends.
- **feat** **It cannot draw what nobody walked.** Nothing in the renderer reads the
  world. A fog-of-war map that quietly knows the answer is a minimap, and a minimap
  makes Runners pointless — the only way a lane appears is that somebody walked it
  and came back.
- **feat** **Live Runner positions** in light blue, but only on the chart standing
  tonight. A dot on last Tuesday's chart would be a lie about where somebody is.
- **feat** **One chart per layout**, and the dial on the south edge turns the page.
  A route is only true on the layout it was found on, so a single shared chart
  cannot express the thing most worth writing down.
- **feat** Charts are labelled **Chart I, II, III in the order the Glade met them**
  — never by which day they are. Working out that Chart IV is the one that comes
  back every seventh night is something the Glade has to do for itself.
- **change** Pixels are sampled as a **union** over the ~2.3 cells each covers, not
  a midpoint. Sampling the middle cell would make single-width corridors flicker in
  and out depending on which side of a boundary they fell, and a map that drops
  lanes is worse than no map.
- **change** Refreshes **diff against what is drawn** and touch only what moved —
  1,764 blocks a second would not be acceptable, a handful is.
- **change** Geometry version 6: the floor is laid and the homestead moved east.
  The homestead can be anywhere; the map wants the biggest uninterrupted square in
  the clearing and there is exactly one of those.

### Skills — what you have become, as opposed to what you are

- **feat** `MazeSkills` — twelve skills, three per trade, three ranks each.
  `/maze skills` to read your sheet, `/maze learn <skill>` to spend, `/maze forget`
  to put every point in a trade back **free**. Jobs answered "what do you do here"
  and never answered "what have you become" — two Runners a fortnight in were
  identical, which makes a fortnight worth nothing.
- **feat** **Points come from doing the job.** Track-hoes earn by harvesting,
  Med-jacks by treating, Builders by making and marking, Runners by charting **and
  by distance covered** — the last one matters most, because a Runner's job is
  ground and the game only paid them for ground that was *new*. Sprinting a known
  route to check it still goes through earned nothing, which is backwards.
- **change** Each trade converts experience at **its own rate** (Med-jack 30,
  Builder 40, Track-hoe 50, Runner 55). A Med-jack treats six people in a game and
  a Track-hoe pulls three hundred carrots; charging both the same is how one trade
  becomes the obvious one to grind.
- **change** Every buff is deliberately **sideways, not upward**. Nothing raises
  your health, nothing lets you fight a Griever, nothing shortens the maze. Speed
  is hard-capped at II however you stack it, because Speed III plus sprinting
  outruns a Griever by enough that the night stops mattering.
- **feat** Forged gear now **carries its maker's skill in the object**. A sword
  does not get sharper because the smith studied afterwards, and does not get
  blunter when handed to somebody untrained.
- **feat** **Bandages.** `/maze bandage` turns 2 string and 1 paper into two — or
  **three for a Med-jack**, half again for the same materials, and theirs mend
  longer. The trade could hold off a Changing and, at the top, cure one; both are
  rare and dramatic and useless on an ordinary Tuesday. This is the small version
  of the same idea, and it turns the role from an emergency service into a supply
  line.
- **feat** Notable hooks: **Cartographer** charts up to three cells around you
  (feeding the Glade's shared map), **Antivenom** raises your sting threshold,
  **Second Wind** gives a Runner ten seconds once a day when it is genuinely going
  wrong, **Salvage** gets a Builder some of the Glade back when they rearrange it,
  **Green Thumb** takes the best farmer in the Glade rather than the sum — one
  field does not grow four times over because four people stand in it.

### The Box does the job it is named for

- **feat** `TheBox` — every dawn the lift comes up loaded. The Box was the
  centrepiece of the Glade, the thing every Glader arrived in, and a decorative
  cage. Meanwhile the maze gave you nothing to build with — no seeds, no saplings,
  no string, no iron, no way to replace a broken tool — so everyone's inventory
  only ever went down and the Glade could never become anything.
- **feat** The **staples crate** carries what the dimension structurally cannot:
  seeds and saplings (there is no soil out there), string, leather and feathers
  (those come off animals and there are none), iron, coal and cobblestone (the
  floor does not break). Generous on what you cannot otherwise have, thin on what
  you can.
- **feat** **Two cures in the first crate.** Day one is the only day nobody has had
  a chance to earn one, and a Glade whose first Changing is unanswerable teaches
  the wrong lesson about the entire system.
- **feat** **Role crates** — one per job somebody is actually doing. No Med-jack,
  no medical crate. That sounds harsh and is the point: jobs are a decision the
  group makes together, and a decision with no consequence is not one.
- **change** Scaled per head at **half rate**, not one-for-one. Four people do not
  eat four times the wheat, they clear the field four times as fast — so straight
  scaling would make a big Glade richer per person than a small one.
- **change** Crates **top up** rather than being replaced. A delivery system that
  quietly eats what you stored in it is one nobody stores anything in.

### Nightlife — the maze has something living in it

- **feat** `MazeNight` — 20 to 35 zombies, skeletons, spiders and husks through the
  corridors at dusk, cleared at dawn. The night had exactly one inhabitant and it
  was unkillable in practice, so a night you survived was a night in which nothing
  happened.
- **feat** **One night in nine is a bad one: eighty.** The rare night matters more
  than the common one — a dusk that is usually survivable and occasionally is not
  makes every dusk a real question.
- **feat** Skeletons and spiders are deliberately over-represented, because string,
  bone, arrows and gunpowder do not otherwise exist here. A Glade that wants bows,
  beds or bonemeal has to send somebody out after dark — a far better reason to be
  in the maze at night than "you failed to get back".
- **change** They scale with the day at **half** the Grievers' rate. These are the
  loot, and loot that outgrows the players stops being loot.

### The caches are worth the walk now

- **feat** Iron armour at tier 2 and up, the occasional diamond piece and iron
  sword in the far corners, plus string, arrows, leather, coal and seeds. Walking
  four hundred cells to find two steaks is not a reason to walk four hundred cells.

### The maze stops being square, and the exit stops being a gap in a wall

- **feat** `PortalAnnex` — every exit now **protrudes out of the square**. A walled
  lane 10 blocks wide and 40 long runs out of the maze into ground that is not
  maze, ending in a chamber with the way out in it. The maze is a perfect 96×96
  and should be; the exit is the one place that breaks, so from inside a corridor
  the doorway visibly leads somewhere that is not more corridor.
- **feat** **The Last Stand.** Sixty of them, standing in the lane between you and
  the portal, raised once a day the first time anybody walks in. Finding the way
  out used to be the whole game *and* the end of it — you stepped through and won,
  so the hardest thing you ever did was the walking and arrival asked nothing of
  you. Now everything the Glade spent the week building is for this, in a corridor
  narrow enough that four people can hold a line and one probably cannot.
  Configurable (`mazeLastStandCount`) and scaled by the day like everything else.
- **change** `atExit` moved to the chamber portal. The doorway in the maze wall is
  now where the last fight *starts*.
- **fix** **The sky lid was never placed.** `SKY_LID_Y` was `WALL_TOP_Y + 4` = 82,
  and the dimension is 80 blocks tall from y=0 — so the highest writable block is
  79 and every `setBlock` for the barrier roof silently did nothing. The maze has
  had no roof at all this whole time, despite the code saying it did. It is now at
  `WALL_TOP_Y + 1`, inside the world.

### Griever holes — they come from somewhere and they go somewhere

- **feat** `GrieverHoles` — sixteen shafts sunk through the corridor floor into lit
  chambers, at fixed points a Runner can chart. Grievers **come up out of the
  nearest one** at dusk and **go back down** at dawn.
- **fix** They used to appear in whatever corridor the dice picked, which meant the
  map had no geography of danger — every corridor was equally likely to produce
  one, so no corridor was frightening for a *reason*. And at dawn they were
  teleported to a map corner and deleted, which is the least interesting way for a
  monster to stop existing.
- **feat** Every shaft has a ladder the whole way up. An unbreakable floor and
  unbreakable walls around a pit is not a Griever hole, it is a place a player is
  deleted for being curious.
- **change** Geometry version 5: the lid moved inside the world, the seven annexes
  were built, and the holes were dug. The annexes and holes are stamped a row at a
  time off the builder's existing staging — 5,600 columns and 16 shafts is not
  something to do on one tick.

### The maze gets its own clock, and a game gets a beginning and an end

- **fix** **The maze was not running on a clock at all.** Every schedule in it read
  `level.getDayTime()`, which for any dimension that is not the overworld *is the
  overworld's time*. Someone sleeping in a bed on the surface skipped the maze's
  night. `/time set day` threw the doors open. The day counter counted the
  overworld's days, so a maze first entered on a mature world opened on "day 400".
- **feat** `MazeClock` — the maze keeps its own time, persisted with the world.
  `mazeDaySeconds` and `mazeNightSeconds`, **600 each by default**, so a night is
  exactly ten minutes and every other timing in the place is derived from those two
  numbers rather than being a magic tick constant.
- **feat** The sky follows. `setDayTime` is a no-op off the overworld, so each
  player in the maze is sent a time packet every tick with the phase mapped onto a
  vanilla day and the daylight-cycle flag off. Daylight always spans sunrise to
  sunset whatever the real length is — the sky moves at a different speed rather
  than skipping any of it. Step out and the real sky is back within a second.
- **feat** **A game has an end.** It runs from the first person walking in to the
  last one leaving, however they leave; when the maze empties, that is the end of
  it. The next game re-rolls which of the seven layouts is day one. They still run
  in order after that — a game that opens on Saturday's maze goes Sunday, Monday,
  Tuesday; the next might open on Wednesday's.
- **change** The reshape now happens **at midnight**, not at dawn. It was named for
  midnight, described as midnight, and actually fired at the day rollover.
  `todaysLayout` tells the truth about this: after midnight the standing walls are
  already tomorrow's, so anyone caught out overnight is walking tomorrow's maze
  before tomorrow arrives.
- **change** Which layout is standing is now tracked **by name**, so a restart, a
  midnight reshape and a brand new game are one code path instead of three pieces
  of bookkeeping that could each go stale alone.
- **change** The runtime ticks every tick rather than every twentieth. A clock read
  once a second is wrong by up to a second, which is the difference between getting
  through the door and not. The expensive work is still gated to once a second.

### The reshape, given a voice

- **feat** Eight seconds either side of midnight: a Warden roar to open it, then
  grinding stone laid over hammer-falls, dust, and a low note when it stops. Loud
  in the corridors and distant from the Glade — the difference between those two
  places is the entire point of the Glade.
- **feat** Anyone standing **in** the maze when it moves gets six seconds of not
  being able to trust their footing, and a subtitle that says so. The single most
  characteristic thing this place does used to be one stone-break sound and an
  action-bar line you would miss if you were in your inventory.

### Day 12 no longer plays like day 3

- **fix** The only thing that moved with the calendar was the Griever cap, and it
  moved once a **week** — so a fortnight-long run got two extra spiders and was
  otherwise identical. The maze had a day counter and no difficulty curve, which
  made the number decorative.
- **feat** `Griever.dayScale()` — health, damage and reach all ride on the day, one
  config number (`mazeDayScalingPercent`, default 12). Day 10 is roughly double day
  1; day 20 hits the 3× ceiling. Speed climbs at a quarter of that rate and stops
  at +25%, because a Griever that badly outruns a sprinting runner is not harder,
  it is unplayable.
- **change** The cap climbs every **other day** instead of every week, and they
  arrive faster on later nights — the cap is where a night ends up, the arrival
  rate is what it feels like getting there.
- **feat** The status bar now shows the countdown to the next phase and the night's
  danger multiplier. Knowing the doors seal in four minutes is a decision; knowing
  it is "day" is not.

### Builder and Track-hoe get the jobs their names promise

- **feat** **Builder** — anything they craft comes out with **+40% durability** and
  hits for **+20%**. Stamped on the *object*, not the player: a sword a Builder made
  is still a better sword after they hand it over, and after they are dead.
  Durability is written into the item so the number is visible in the tooltip.
- **feat** **Track-hoe** — **double drops from every farmable block**. Rolled from
  the block's own loot table rather than a hand-written list, so bonus wheat comes
  with a bonus seed at the game's own odds and a crop this code has never heard of
  still doubles correctly. Matched on block *class*, so wheat, carrots, potatoes,
  beetroot, nether wart, berries, cocoa, cane and both gourds are all covered
  without naming any of them.

### Jobs — the Glade stops being a waiting room

The Glade is half the clock. Sixty minutes of daylight and thirty of night, and
until now every minute of it that was not *inside the maze* was dead time — you
stood in a clearing full of buildings you could not use until the doors opened.
Four jobs, each one wired into something the map already had and was refusing to
use.

- **feat** `MazeJobs` — `/maze job` to take one, `/maze jobs` for the roster. Four
  levels each, earned by doing the work. Experience is kept **per job**, so
  changing your mind is free; a Glade where switching burns a week is a Glade
  where nobody ever tries the other three.
- **feat** The **Job Board** by the Box — four posts, one per trade, where
  everyone lands. A job you have to go looking for is a job nobody takes.
- **feat** **Runner** — Speed I outside the Glade (II at level 3), and the only
  job paid for charting. At level 4 the day's exit *section* is named to you as
  you leave the Glade: a quarter of the guesswork, not the route.
- **feat** **Builder** — may leave carpet in the corridors (wool at 2, lanterns
  and banners at 3), and a marked cell shows as `✚` on the Glade's map for
  everyone. At level 4 a mark also **charts** the cell for the whole Glade — the
  one perk that pays other people rather than the person who earned it.
- **feat** **Med-jack** — `/maze treat` on a Changing runner within five blocks
  buys them 30 seconds (45 at level 2); at level 3 it cures outright, once a day;
  at level 4 the cure stops costing the day. The Changing was a private
  catastrophe nobody else could touch.
- **feat** **Track-hoe** — harvesting a mature crop in the Glade fills the
  **larder**, the one number in the maze one player raises and another spends.
  `/maze rations` draws bread from it. The field was farmland, a water channel, a
  fence and three crops, drawn in and left as a backdrop.
- **fix** **You could break inside the Glade but never place.** A rule that only
  ever destroys is not a rule; you could pull your own hut apart and never put it
  back. Placement is now allowed inside the Glade — up to a **12-block ceiling**,
  because the Glade is open to the sky and an uncapped height is a pillar to the
  wall tops and a walk over the entire maze. The old blanket ban closed that
  exploit by accident.
- **fix** **Marks were permanent.** Signs and torches could be placed in the
  corridors and never removed, so one torch on the wrong wall stayed there for the
  life of the world and a chart could only ever be added to. Marks now break back
  down outside the Glade — and only marks; the walls still do not come apart.
- **feat** **The field grows at dawn**, explicitly, rather than relying on vanilla
  random ticks. This is a bespoke dimension with a barrier lid over most of it, so
  vanilla growth would have made the Track-hoe's job quietly work on some worlds
  and not others — the worst kind of bug, because it looks like bad luck. Harvested
  ground reseeds itself, and the field is sown at mixed ages so it can be worked on
  day one.
- **change** A day in the Glade is now a day the field moved, whether or not
  anybody ran the maze. The day counter had nothing to accumulate in before this.
- **change** Geometry version 4, so existing worlds restamp and get the Job Board.

### The Map Room — charting finally means something

- **feat** `MazeCharts` — every corridor cell you stand in is recorded, per player
  and for the Glade as a whole, persisted across deaths and days. The best idea in
  the source material is that Runners chart the maze and the Gladers assemble it;
  the ingredients were all there (section colours, placeable signs and torches) and
  nothing ever *collected* any of it.
- **feat** The **Map Room** in the Glade, and `/maze map` — a drawn window centred
  on the Glade: your cells solid, cells other Runners brought back dimmer, unknown
  ground dark. Plus percentage charted and a per-section breakdown.
- **change** This works because the base graph is stamped once and never moves —
  only 200 toggles shift nightly. Charting is durable knowledge, which the game
  previously refused to acknowledge.
- **fix** The Glade had **zero interactions anywhere in the maze package**. A
  homestead, huts, a field, deadheads, woods and a firepit, every one of them
  scenery. The Map Room is the first building in the clearing with a job.
- **feat** The nightly reshape is audible — grinding stone and a message. The
  entire maze rearranged itself at midnight in total silence, which made the map
  feel arbitrary rather than alive.
- **change** Geometry version 3, so existing worlds restamp and get the Map Room.

### Hunger Games — scattered spawns and a closing border

- **feat** `"spawns": "scattered"` — one `[Spawn]` each, remembered per player so a
  respawn returns you to your own pedestal. Every mode until now wanted players
  together; a battle royale wants the exact opposite, and that could not be asked.
- **feat** `"border": { from, to, seconds, wait_seconds }` — closes vanilla's own
  world border, so the red wall, the sound and the damage outside come free and the
  shrink is smooth. Set once, not re-issued, or the interpolation would restart
  every tick and the border would never arrive.
- **feat** Scattered spawns **plus** respawn off ends the run when one player is
  left and fires `run_won`. Deliberately only that combination — it is the shape of
  a battle royale and nothing else.
- **feat** `aztecabyss:hunger` ships as a worked example: a reaping countdown, a
  border on a 90-second fuse, and a payout for the winner.

### `delay` and `every` — the script layer learns about later

- **feat** `{ "delay": { "seconds": 30, "do": [...] } }` and
  `{ "every": { "seconds": 10, "times": 5, "do": [...] } }`. The script layer could
  say "when this happens, do that" and had no way to say "in thirty seconds, do
  that" — so every countdown, delayed gate, staged reveal and timed penalty was
  faked by polling `tick` against a hand-incremented variable. That is the shape of
  a missing feature, not a technique.
- **change** Both work in both modes. A countdown is not a free-mode idea.
- **change** `Script.runActions` is now the single path for running an action list,
  so delayed and immediate work cannot drift apart.
- **change** The queue is capped at 256 and cleared when a run ends — a delayed
  action firing into a finished run would act on an arena nobody is in.
- **feat** `/arena status` reports how many actions are queued.

### Fix the build (second attempt)

- **fix** The per-gate edit used unanchored whole-file string replacement, so the
  gate tag and the burst loop were injected into **every** matching site — landing
  in `spawnAt()`, the boss spawner, which has no `gate`, `pick` or `burst` in
  scope. Seven errors, all in a method the change was never meant to touch.
- **process** Two build failures in a row from scripted edits I did not read back.
  Verifying the edit landed where intended costs one command; not verifying cost
  three builds and an hour.

### Fix the build

- **fix** `rulesetId()` was declared twice in `EngineArena` — the block-events
  iteration added an accessor that already existed 300 lines above it. One line,
  and it broke two builds: the per-gate commit stacked on top of an already-broken
  block-events commit before either had verified.

### Per-gate tuning, and a full marker reference

- **feat** `[Horde]` gains `weight=`, `burst=`, `mobs=`, `health=`, `damage=`,
  `from_round=`, `until_round=`. Every gate was equally likely and identically
  scaled, which made a map's four ways in interchangeable however different the
  rooms behind them were.
- **change** `health=` / `damage=` are **percentages on top of** the round curve,
  not absolutes. `200` means "twice as tough as whatever this round is", which
  still means something at round 40; an absolute stops meaning anything by 10.
- **feat** `burst=` sends several out of one gate at once — a pack arriving
  together is a different problem from the same number trickling in, and trickle
  was the only thing the engine could do.
- **feat** `mobs=` restricts a gate to named entities, drawn from the ruleset table
  so scaling, roles and equipment still apply. A gate naming something absent
  falls back to the table rather than sending nothing.
- **docs** `MARKERS.md` — every marker, every option, and what people actually
  build with each, plus a table of which markers each kind of game needs.

### Blocks you can react to, and round-mode parity

- **feat** `use_block` and `break_block` events with a `block` condition. Rounds
  answered *when*, regions answered *where somebody stands*, and nothing answered
  *what did they just pull* — so a map could ask you to reach a place but never to
  operate anything. Levers, buttons, plates and mining are the foundation of every
  puzzle and switch.
- **change** The `region` on a block event resolves from the **block's** position,
  not the player's — "the lever in the vault", not "a lever pulled by someone
  standing in the vault".
- **change** Interactions are not cancelled; the lever still flips. A trigger that
  ate the interaction would mean every switch needing a rule to behave like one.
- **fix** `tick` and `set_bar` were free-mode only, making round mode a
  second-class citizen of its own engine for no reason but build order. Both work
  in both modes now; round mode appends the round number to a custom bar.
- **feat** `aztecabyss:vault` ships as a worked example — three levers, then the
  door.

### Respawning and kits — and a defect in shipped content

- **fix** `aztecabyss:capture` shipped two iterations ago with **permadeath**,
  because death in the engine was unconditionally final. First death and that
  player spectated the rest of the match. Capture the flag where the first death
  removes a player is not capture the flag.
- **feat** `"respawn": { "enabled": true, "seconds": 5 }` — off by default, since
  a survival arena needs death to be final and anything competitive needs the
  opposite. No death screen: healed, sent to your side's spawn, brief resistance
  and slowness so spawn camping is not a strategy.
- **change** Respawning takes precedence over downing — two different answers to
  the same moment, and the map already chose one.
- **feat** `"kit": "<pool>"` — handed out on every spawn, first and after. Gives
  every entry rather than drawing one, because a loadout is a list of what you get
  and rolling it would start teammates with different equipment.
- **fix** First join used the map's single spawn even on a team map, so players
  only reached their own side after dying once.

### The script layer becomes observable

- **fix** A mistyped action hit `default -> {}` and did nothing, silently; a
  mistyped condition was ignored. Both are the right *runtime* behaviour — a map
  written for a later engine must still run on an earlier one — and both meant a
  rule that loaded perfectly and never did anything, with no symptom to chase.
  Unknown events, conditions and actions are now collected at load and reported by
  `/arena rules`.
- **feat** `/arena trace` — live per-rule tracing: what fired, what was skipped.
- **feat** `/arena vars` — every variable the run currently holds. Variables are
  the substrate of every non-arena game and were completely invisible.
- **feat** `/arena teams` — who is on which side.
- **change** This is the same failure mode this project keeps producing — accepts
  input, does nothing, says nothing — applied to the primary authoring surface.

### Teams — the engine learns that players can be on different sides

- **feat** `Teams` — named sides with colours, membership and even balancing.
  Previously every player was on the same side permanently, which is not a
  limitation of the arena mode but the absence of a concept: capture the flag,
  team deathmatch, hunters and runners, infection and attack/defend were all one
  idea away and none were reachable.
- **feat** `[Spawn] team=` marks a side's spawn; a map with teams but one spawn
  still plays, symmetrically.
- **feat** Actions `join_team`, `balance_teams`, `team_message`, `add_team_var`,
  `set_team_var`, `teleport_to_spawn`. Conditions `team` and `team_var`.
- **change** Membership rides vanilla scoreboard teams, buying name colouring,
  glow and friendly-fire-off for free rather than reimplementing three systems.
- **change** `balance_teams` fills smallest-first, not round-robin — round-robin is
  only even if everybody arrives at once, which on a server never happens.
- **change** Team scores are normal variables under a prefixed name
  (`team:red:score`), so every existing condition and readout keeps working.
- **feat** `aztecabyss:capture` ships as a worked example — capture the flag,
  three to win.

### Free mode — the engine can host a game with no horde in it

- **fix/feat** `startIn` **refused** any map without `[Horde]` markers. That single
  guard made round-survival not one mode but the only thing the engine could
  express — a race, an escape room, a heist and a puzzle have no horde by
  definition, so no amount of scripting could reach them.
- **feat** `"rounds": { "mode": "free" }` — no rounds, nothing spawns, no wave.
  The map is regions, variables and script; the script ends it.
- **feat** `tick` event, once a second — the only recurring event a map without
  rounds has, and what a deadline hangs off.
- **feat** `set_bar` action and an automatic run clock, so a race has a time
  without the author building one.
- **feat** `seconds` condition with `at_least` / `at_most`.
- **feat** `aztecabyss:heist` ships as a worked example — three idols, one way out,
  five minutes, ~30 lines, a complete game with no Java.
- **change** Validation now calls a missing horde a warning that names free mode,
  not an error.

### Variables and regions — the engine stops being only an arena

- **feat** `Vars` — run-scoped and per-player integers. The script layer could do
  a lot and could not count, so the only state a map had was the round number and
  which doors were open. Almost everything that is not round-survival is counting.
- **feat** `[Region] id= radius= height=` firing `region_enter` / `region_leave`,
  edge-triggered. Rounds let a map react to *when*; regions let it react to
  *where*, which is the substrate of checkpoints, capture points and finish lines.
- **feat** Conditions `var`, `my_var` (with `equals`/`at_least`/`at_most`, and
  `total` to sum a per-player name across the squad) and `region`.
- **feat** Actions `set_var`, `add_var`, `set_my_var`, `add_my_var`, `win`, `lose`.
- **change** `win`/`lose` end a run *with an outcome*. `end_run` said nothing about
  whether that was a good thing, and a game has to be winnable on its own terms.
- **change** Still integers only, no expressions — that covers counting, flags,
  timers and scores and cannot hang a server. A downloaded map stays safe to run.

### Marker Blocks replace signs entirely — dealers included

- **change** `/arena marker dealer` now gives a Marker Block. Every marker kind is
  a block; nothing is a sign any more, so a finished map has nothing on its walls
  explaining itself to the engine.
- **feat** Interactive kinds (`dealer`, `box`, `perk`, `upgrade`, `loot`, `door`,
  `trap`, `objective`) keep a clickable outline in survival while staying
  invisible. The rest stay completely intangible — a `[Horde]` marker should be as
  absent to a player as the air it looks like.
- **feat** Look-at prompts. An invisible shop has to announce itself or it is a
  secret, not a shop: face one within five blocks and the action bar shows what it
  sells and what it costs, greyed out if you cannot afford it.
- **change** `DealerSign` parses a plain list of lines, so a sign front, a sign
  back and a Marker Block all feed one implementation.
- **compat** Existing maps built on signs keep working — both surfaces still feed
  the same parser.

### The portal screen was unreadable

- **fix** Every string on the picker was drawn with `dropShadow = false`.
  Minecraft's font is designed around that shadow; without it, small text on a
  dark ground goes thin and shimmers. That was the "fizzy", and the blur was only
  half the story.
- **fix** Card bodies were `0x99`–`0xCC` alpha, so each one was a slightly
  different muddy grey depending on what happened to be behind it. Opaque now — a
  card is a surface, not a tint.
- **change** Contrast raised throughout: blurbs `0x9A9A9A` → `0xC8C4BA`, titles to
  near-white, "Never attempted" off near-black. The difficulty pill is solid
  rather than `0x66` alpha.
- **fix** Same shadow and contrast problems fixed on the Records screen, which had
  inherited them.

### Griever gets a face

- **feat** `GrieverLayer` — dark segmented plate over the whole model and eight
  burning eyes drawn with `RenderType.eyes`, so it is full-bright in a dark
  corridor. A Griever no longer reads as a large spider.
- **change** Done as a render layer on the shared spider renderer rather than a
  new entity: a spider already moves the way this should move, and the animation
  is the half that sells it. Ordinary spiders are untouched — the layer checks the
  tag and returns.

### `5a3b0ba` — Reaching the maze exit crashed the game

- **fix** `tickRunners` walked the live player list and called `changeDimension`
  from inside it, which removes the player from the list being iterated.
  `ConcurrentModificationException` out of the server tick, taking the world down.
  The hardest thing in the mod ended in a crash **every time**. Escapees are now
  collected and sent home after the loop, and the loop walks a copy.
- **change** Griever darkness removed. Being blinded near one took the corridor
  away exactly when you most needed to read it.

### `632bfdb` — Maze caches, a real payout, records for every map

- **feat** 28 chests per night, re-scattered with each reshape, weighted toward
  dead ends and richer further from the Glade. Tier 3 can hold an enchanted golden
  apple or the serum.
- **change** Escape payout raised hard — diamonds, netherite, enchanted apples,
  1500 XP × tier. A netherite block and an enchanted book are reserved for a clean
  sub-three-minute route.
- **feat** `Leaderboards` — records keyed by **string**, so the Maze (scored in
  seconds) and published maps (files, no enum index) can have them. Previously
  keyed by an `int` index into `ArenaMap`, so **a map you made recorded nothing**.
- **feat** Solo and group kept as separate boards. Four people reaching round
  thirty is a different result from one person doing it, not a better one.
- **feat** **Records** button on the portal picker. Requested on press rather than
  pushed with the picker, so opening a portal costs no packet.
- **change** Dying still counts — the board is how far you got.

### `a19c732` — Pools, dealer back face, blur fix

- **feat** `ItemPool` — weighted lists with count ranges and enchant levels, one
  mechanism for the Box, supply caches and (next) loadouts. The Box was thirteen
  items hard-coded in a Java array.
- **feat** Three levels of override, most specific wins: `items=` on the marker →
  `pool=` naming a ruleset pool → the built-in list.
- **feat** Dealers read **both faces** of the sign — eight lines. The four-line
  cap was never the format, it was the front of the sign.
- **feat** Dealer options `enchant=`, `round=` (sealed until then), `limit=` (per
  run, per sign — the squad shares one stock).
- **fix** Picker was blurry: it painted at `0xE0` over vanilla's blur pass, so 12%
  of a blurred moving world came through behind the cards. Opaque now, and the
  blur hook is overridden away rather than painted over.
- **change** An empty pool is reported by `/arena rules` — it is almost always a
  misspelled item id.

### `58e258d` — Publishing: a map becomes a place on the portal

- **feat** `/arena publish <name>` stamps a map into a permanent slot in the Abyss
  and puts it on the picker. `/arena unpublish`, `/arena published`.
- **feat** `<world>/aztecabyss/` — a folder that exists to be opened. A readable
  JSON per map beside its `.nbt`, an index of what is on the portal, and a README.
  Hand-editable, then `/arena reloadmaps`, no restart.
- **change** Published maps run on the **engine**, not the round manager.
  `ArenaMap` is an enum wired into bosses and scoring; a published map cannot be an
  enum constant, and the engine already does all of this.
- **change** Picking a published map **joins** a run in progress rather than
  starting a second one.

### `cbfc7ae` — Marker Blocks

- **feat** A marker block holding **8 lines × 256 characters**, same grammar as
  the signs. `/arena line <n> <text>` — a command argument has no character cap.
- **feat** Invisible in survival, no collision, and its outline exists only for a
  creative player — otherwise a map is full of invisible things swallowing clicks
  meant for the wall behind them. Shows an ember to anyone in creative.
- **change** Settles the sign-era tension: markers no longer have to be either
  left visible on every wall or deleted so the author cannot see their own map.
- **change** Dealers stay signs — a shop front is meant to be walked up to.

### `6c1fe33` — Map Creator opens with a password

- **change** Was operator-only, which handed out far more than Creator or kept out
  exactly the people it exists for. `/creator <password>`, remembered per player;
  operators skip it. `/creator lock <player>` revokes.
- **feat** `creatorPassword` in the mod config.

### `263e08a` — The maze: real boundaries and a real deadline

- **fix** A ring of corridor ran the whole way round outside the Glade wall, so
  **all four doors opened onto the same lane**. Every ring-to-ring edge sealed.
- **change** Nothing outside the Glade breaks. The floor breaks nowhere — one hole
  is a way under a wall.
- **feat** Barrier lid four blocks above the wall tops. Grievers still walk the
  wall tops beneath it; the Glade keeps its open sky.
- **change** Signs and torches are the only placeable blocks. Charting the maze is
  the job, and the section colours exist to be written down.
- **change** The Changing is two phases: 90 seconds of symptoms with the clock on
  screen, **then** lethal. It used to kill you across the same 90 seconds it spent
  telling you to run somewhere.
- **change** Grievers thrown out of the Glade rather than deleted; recalled to the
  corners at dawn.
- **change** Grievers 150 HP, 12 damage, 2.4× scale, soot and soul particles.
- **fix** Day rollover reset nothing — run clocks counted through it and sting
  tallies survived a night's sleep.
- **feat** Exit portal hums and throws light for 60 blocks.
- **feat** Glade wall dressed: plinth, banded course, buttresses, toothed skyline,
  lanterns on the inward face only.
- **feat** Geometry version marker — existing worlds restamp themselves.
- **change** The Workshop is a genuine flat world from `y=0`, not a void with a
  platform in it.

### `4684acc` — Nothing enters the Abyss except through a gate

- **fix** Mobs appearing inside the temple were **zombie reinforcements** — on
  Hard a damaged zombie summons another beside itself, so fighting in the pyramid
  bred zombies in the pyramid. Untagged, so they counted toward no round and
  survived the end-of-round sweep. `SPAWN_REINFORCEMENTS_CHANCE` zeroed.
- **feat** Join guard: during a live run, any monster without a mod tag is refused
  entry to the Abyss.
- **feat** Map Creator on the picker as its own mode.

### `cedd749` — Special rounds and two mute markers

- **fix** Specials took the first match in file order, so with `every: 5` above
  `every: 10` the ten-round special **could never fire** — every multiple of ten
  is also a multiple of five. Shipped `brutal.json` had exactly that. Rarest wins.
- **feat** `/arena validate` now catches an objective with a bad kind or a
  nonexistent `item=`, and a teleport pad with no partner.

### `c3592df` — Bleed-out and defend objectives

- **fix** Bleed-out never killed. The killing blow was struck while the victim was
  still in the `downed` map, and the damage interception that keeps a downed player
  alive cancelled it — marked dead, stuck at 1 HP, unrevivable and unkillable.
- **fix** Defend objectives took damage **per tick**, not per second. Ten mobs =
  50 HP/s, so `hp=600` lasted twelve seconds and every defend objective in every
  map was unwinnable.

---

## Earlier engine work

Condensed; see `git log` for the full sequence.

| Commit | What |
|---|---|
| `d20a00c` | Datapack map manifests — shared maps arrive with name and rules |
| `49cf703` | Dealer repair-and-reload; maps get a verb |
| `68ab57d` | Downed & revive; special rounds |
| `34dd381` | Every entity usable by a spawner, and findable via `/arena mobs` |
| `57c826c` | Traps, teleporters, mob roles that do something |
| `0c8773e` | A map is a fixture, not a consumable — the engine restores what it overwrites |
| `e9db2b5` | Power-ups; the round bar survives a relog |
| `12e326b` | More than one person can play |
| `b0deaa9` | Extraction — a map can be won, not only lost |
| `11dea89` | Three worked rulesets |
| `8e05b32` | `/arena set` — retune a marker without retyping it |
| `fab23c8` | Prefabs |
| `3a0dece` | Copy, paste, rotate, mirror, undo |
| `2440905` | Map identity — title, author, blurb, difficulty |
| `23de3d9` | The Director — pressure-based pacing |
| `9e8f496` | The script layer — triggers and actions |
| `85f6c6f` | The Workshop, the selection wand, marker signs |
| `f714943` | **The engine first plays a map nobody wrote code for** |
| `e2557c2` | Rulesets from datapacks, reloadable live |
| `e879cc0` | Save a build to a file and place it back |
| `50a4b1b` | Markers, world scanning, validation |
| `57063fc` | **Engine begins** — currencies and dealer signs |

---

## Recurring failure modes

Kept here because the same shapes keep coming back.

**Modify-while-iterating.** Three separate bugs: the bleed-out kill, the maze exit
crash, and the downed-map removal. Any "act on a player from inside a loop over
players" is suspect — collect, then act after the loop.

**Features that accept bad input, do nothing, and say nothing.** Ruleset typos,
dead markers, nonexistent entity and item ids, empty pools, lone teleport pads.
Every one of these now reports. The rule: *every documented marker does something,
and anything that cannot do its job says so.*

**Compiling green proves nothing.** Every correctness bug in this project was
found by tracing what a person does. Roughly thirty green builds have caught zero
design faults.
