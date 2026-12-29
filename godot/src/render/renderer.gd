## render/renderer.ts — frame rendering: terrain blit, y-sorted entities
## (fog-filtered), particles, fog-of-war overlay, command markers, placement
## ghost and drag box.
##
## Godot port. The drawing is the TS's, call for call, with three structural
## differences, all for speed:
##
## - **It draws from a Snapshot, not the live World.** `snapshot()` copies
##   what a frame needs (the on-screen entities' drawing fields, banners, the
##   fog when it is due, the team colours and factions) at a tick boundary,
##   and `render()` reads only that. The simulation can therefore run its next
##   ticks on a worker thread while the main thread draws (see main.gd,
##   "Threading"), and a frame can be re-drawn — camera moving, particles
##   flying — while a slow tick is still in flight. Field names on the
##   snapshot are the World's, so `render()` reads like the TS.
## - The per-pixel and per-cell canvas work moved to the GPU: the terrain is a
##   baked texture (TerrainArt), the fog is uploaded raw when vision changes
##   and blurred by a shader into a tiny offscreen layer, the night layer and
##   the vignette are offscreen/shader layers, and the ground detail is
##   captured once into meshes (TerrainArt.GroundDetail).
## - Two contexts: `ctx` is the world (camera space) and `octx` the
##   screen-space overlays drawn over it (night, vignette, drag box); the
##   HUD has its own. They are separate canvas layers, drawn in that order.
class_name Renderer
extends RefCounted

## How dark ground you have scouted but cannot currently see is drawn.
##
## Was a flat 110 of near-black, which crushed remembered woodland and
## buildings into a colourless grey mush — everything under it read as the
## same smudge. Lighter, and tinted very slightly blue, so memory reads as dusk
## rather than dirt and a treeline is still recognisably a treeline.
const FOG_SEEN_ALPHA := 88

## How far past the view (world units, at zoom 1) the snapshot reaches, so a
## frame re-drawn while a tick is in flight still has what the camera pans to.
const SNAPSHOT_MARGIN := 240.0


class Floater extends RefCounted:
	var y0 := 0.0  ## where it started
	var x := 0.0
	var y := 0.0
	var vy := 0.0
	var text := ""
	var color := ""
	var age := 0.0
	var life := 0.0
	var size := 13.0


## What render() reads: the World's fields it needs, copied at a tick
## boundary. The figures themselves go straight to the GPU (WorldSprites).
class Snapshot extends RefCounted:
	var valid := false
	var tick := -1
	var time := 0.0
	var banners: Array = []  ## {x, y, radius, color}
	var idleFarms := PackedVector2Array()  ## your finished farms with nobody working them
	var lights: Array = []  ## [from, to, radius, strength] of everything lit at night
	var mode := "conquest"
	var hillX := 0.0
	var hillY := 0.0
	var hillR := 0.0
	var revealAll := false
	var numTeams := 2
	var worldW := 0.0
	var worldH := 0.0
	var fogCols := 0
	var fogRows := 0
	var factions: Array = []
	var colors: Array = []  ## per team: the drawing colours (relation-based in team games), or null
	var map: Dictionary = {}


var ctx: LayerCtx  ## the world layer
var octx: LayerCtx  ## screen-space overlays over the world
var ground: Ground = null
var growth: Array = []  ## grass, flowers and ferns, laid once a map: [rect, layer] a square
var figures: WorldSprites = null
var fx: BattleFx = null
var hide := {}  ## layers left out, for measuring what each costs (tests/shots gpuprobe)
var clock := 0.0  ## seconds of play shown, for everything that sways or flows
var _built := Rect2()  ## the part of the world the last build covered
var _builtKey := []
var forceBuild := true
var fogLayer: GpuLayer = null
var fogItem := RID()
var fogTex: ImageTexture = null
var fogMat: ShaderMaterial = null
var fogDirtyTimer := 0.0
var fogTeam := -1
var shakeX := 0.0
var shakeY := 0.0
var shakeAmp := 0.0
var floaters: Array = []
var dayPhase := 0.18 ## 0..1 around the day/night cycle
var aggressiveLod := false ## "Reduce effects" → simplify units sooner
var vignetteItem := RID()
var vignetteMat: ShaderMaterial = null
var vignetteSize := Vector2i.ZERO
var nightLayer := Nightlight.NightLayer.new()
var lights: Array = []
var snap := Snapshot.new()
var _factionResolver: Callable
var _colorResolver: Callable
## Lines from builders to a site just placed, fading out (set by the App).
var builderLines: Array = []
var ghostEntity: Entity = null
## Per-frame costs (ms), for the performance overlay.
var lastSnapshotMs := 0.0
var lastRenderMs := 0.0
## Where render()'s time went last frame, by phase (ms), for profiling.
var phaseMs := {}
var _pt := 0


func _init(world_ctx: LayerCtx = null, overlay_ctx: LayerCtx = null) -> void:
	ctx = world_ctx if world_ctx != null else LayerCtx.new()
	octx = overlay_ctx if overlay_ctx != null else LayerCtx.new()
	_factionResolver = func(team: int):
		return snap.factions[team] if team >= 0 and team < snap.numTeams and team < snap.factions.size() else null
	_colorResolver = func(team: int) -> Dictionary:
		if team >= 0 and team < snap.colors.size() and snap.colors[team] != null:
			return snap.colors[team]
		return Palette.teamColor(team)


## True when it is visually night — gameplay layers can read this later.
var isNight: bool:
	get:
		return dayPhase > 0.55 and dayPhase < 0.95


func addFloater(x: float, y: float, text: String, color: String, size: float = 13) -> void:
	# Blows raining on one spot add up in one number instead of piling up.
	if text.is_valid_int():
		for i in range(floaters.size() - 1, maxi(-1, floaters.size() - 24), -1):
			var o: Floater = floaters[i]
			if o.age < 0.4 and o.color == color and absf(o.x - x) < 16 and absf(o.y0 - y) < 16 and o.text.is_valid_int():
				o.text = str(o.text.to_int() + text.to_int())
				o.age = maxf(0.0, o.age - 0.15)
				o.size = minf(14, o.size + 0.35)
				return
	var f := Floater.new()
	f.y0 = y
	f.x = x + (randf() - 0.5) * 10
	f.y = y
	f.vy = -26
	f.text = text
	f.color = color
	f.life = 0.9
	f.size = size
	floaters.append(f)
	if floaters.size() > 80:
		floaters.pop_front()


func clearFx() -> void:
	if fx != null:
		fx.clear()
	floaters.clear()


func addShake(amp: float) -> void:
	shakeAmp = minf(10, shakeAmp + amp)


func prepare(map: Dictionary) -> void:
	if figures == null:
		figures = WorldSprites.new()
		fx = BattleFx.new()
	if ground != null:
		ctx.forget(ground.item)
		ground.free_gpu()
	ground = Ground.new(map)
	figures.prepare(map)
	_freeGrowth()
	growth = Scenery.growth(map)
	if fogLayer != null:
		fogLayer.free_layer()
	fogLayer = null
	fogTex = null
	fogTeam = -1
	fogDirtyTimer = 0
	forceBuild = true
	snap = Snapshot.new()
	snap.map = map


# --------------------------------------------------------------- snapshot --

## Copy what the next frames draw out of the world. Call at a tick boundary
## (the simulation not running): the world isn't touched again until the next
## snapshot. `W`/`H` is the canvas size the camera views. The figures are only
## laid out again when the world has moved on, or the view has moved past what
## was laid out.
func snapshot(world: World, cam: Camera, viewTeam: int, W: float, H: float, hoveredId: int = -1) -> void:
	var t0 := Time.get_ticks_usec()
	var s := snap
	s.valid = true
	s.time = world.time
	s.mode = world.mode
	s.hillX = world.hillX
	s.hillY = world.hillY
	s.hillR = world.hillR
	s.revealAll = world.revealAll
	s.numTeams = world.numTeams
	s.worldW = world.worldW
	s.worldH = world.worldH
	s.fogCols = world.fogCols
	s.fogRows = world.fogRows
	s.map = world.map

	var view := Rect2(cam.x - W / 2 / cam.zoom, cam.y - H / 2 / cam.zoom, W / cam.zoom, H / cam.zoom)
	var key := [world.tickCount, viewTeam, world.revealAll, hoveredId, world.get_instance_id()]
	if forceBuild or key != _builtKey or not _built.encloses(view):
		forceBuild = false
		_builtKey = key
		_built = view.grow(SNAPSHOT_MARGIN / cam.zoom)
		_teams(world, viewTeam)
		s.banners.clear()
		for b in world.banners:
			s.banners.append({"x": b.x, "y": b.y, "radius": float(b.power.radius), "color": b.power.color})
		# A margin below the view for the tall things standing there.
		figures.build(world, viewTeam, s.colors, _built.position.x - 70, _built.position.y - 20, _built.end.x + 70, _built.end.y + 130, hoveredId)
		_lightsAndFarms(world, viewTeam)
		# What was worked or cut down since the last look.
		for w in figures.worked:
			fx.chips(w[0], w[1], w[2])
		for f in figures.felled:
			fx.timber(f[0], f[1], f[2], f[3])

	# The fog, when it is due (TS: re-read every 0.12s), straight to the GPU.
	if not world.revealAll and (fogDirtyTimer <= 0 or fogTeam != viewTeam):
		fogDirtyTimer = 0.12
		fogTeam = viewTeam
		_uploadFog(world.fog[viewTeam], world.fogCols, world.fogRows)
	lastSnapshotMs = (Time.get_ticks_usec() - t0) / 1000.0


## Each team is drawn in its faction's style, and in colours by relation to
## the viewer (you/ally/enemy) when there are alliances. Spectators see
## absolute per-realm colours, every side distinct.
func _teams(world: World, viewTeam: int) -> void:
	var s := snap
	s.factions.resize(world.numTeams)
	s.colors.resize(world.numTeams)
	var diplo := not world.revealAll and world.hasTeamAlliances()
	var PAL: Dictionary = C.PAL
	for team in world.numTeams:
		s.factions[team] = world.player(team).faction
		if diplo:
			var rel := world.relationTo(viewTeam, team)
			s.colors[team] = PAL.diplomacy.self if rel == "self" else (PAL.diplomacy.ally if rel == "ally" \
				else PAL.diplomacy.enemies[world.enemyIndexOf(viewTeam, team) % PAL.diplomacy.enemies.size()])
		else:
			s.colors[team] = null


## What glows after dark, and which of your farms lie idle.
func _lightsAndFarms(world: World, viewTeam: int) -> void:
	var s := snap
	s.idleFarms.clear()
	s.lights.clear()
	var lighting := DayNight.nightAmount(dayPhase) > 0.01
	var lanterns := lighting and not aggressiveLod and not world.revealAll
	for e in figures.picked:
		if e.kind == T.Kind.Building:
			if e.type == "farm" and e.team == viewTeam and not world.revealAll and e.buildState == T.BuildState.Done and not world.farmWorked(e):
				s.idleFarms.append(Vector2(e.x, e.y))
			# A remembered enemy building is a memory, not a light source.
			if lighting and (e.team == viewTeam or world.revealAll or world.fogAt(viewTeam, e.x, e.y) == World.FOG_VISIBLE):
				var li := Nightlight.lightFor(e, world.time, false)
				if li != null:
					s.lights.append([Vector2(li.x, li.y), Vector2(li.x, li.y), li.r, li.s])
		elif lanterns and e.kind == T.Kind.Unit and e.team == viewTeam:
			var li := Nightlight.lightFor(e, world.time, true)
			if li != null:
				s.lights.append([Vector2(e.prevX, e.prevY), Vector2(e.x, e.y), li.r, li.s])


## Take a selection made since the last snapshot now rather than next tick.
func refreshSelection(_world: World) -> void:
	forceBuild = true


## A figure's sprite and colour, for the effects its end sets off.
func lookOf(team: int) -> Array:
	var f = snap.factions[team] if team >= 0 and team < snap.factions.size() else null
	return [f, Color(_colorResolver.call(team).main)]


func _uploadFog(fog: PackedByteArray, cols: int, rows: int) -> void:
	if cols <= 0 or rows <= 0:
		return
	var img := Image.create_from_data(cols, rows, false, Image.FORMAT_R8, fog)
	if fogLayer == null or fogLayer.w != cols or fogLayer.h != rows or fogTex == null:
		fogLayer = GpuLayer.new(cols, rows, true)
		fogTex = ImageTexture.create_from_image(img)
		if fogMat == null:
			fogMat = ShaderMaterial.new()
			var sh := Shader.new()
			sh.code = FOG_BLUR_SHADER
			fogMat.shader = sh
		fogMat.set_shader_parameter("radius", FogBlur.FOG_BLUR_RADIUS)
		fogMat.set_shader_parameter("fog", fogTex)
		fogMat.set_shader_parameter("seen", FOG_SEEN_ALPHA / 255.0)
		fogItem = fogLayer.item()
		RenderingServer.canvas_item_set_material(fogItem, fogMat.get_rid())
		RenderingServer.canvas_item_add_texture_rect(fogItem, Rect2(0, 0, cols, rows), fogTex.get_rid())
	else:
		fogTex.update(img)
	fogLayer.render()


## The fog mask, as the TS builds it on the CPU every 0.12s: each cell's alpha
## (unseen 255, explored FOG_SEEN_ALPHA, visible 0), box-blurred by
## FOG_BLUR_RADIUS (two separable passes, clamped at the edges — i.e. the mean
## of the clamped (2r+1)² neighbourhood), in the colour (10, 9, 14). One
## fragment per cell; the world pass then upscales it bilinearly.
const FOG_BLUR_SHADER := """
shader_type canvas_item;
uniform int radius;
uniform float seen;
uniform sampler2D fog : filter_nearest;
float alphaAt(ivec2 p, ivec2 size) {
	ivec2 q = clamp(p, ivec2(0), size - ivec2(1));
	float v = texelFetch(fog, q, 0).r * 255.0;
	return v < 0.5 ? 1.0 : (v < 1.5 ? seen : 0.0);
}
void fragment() {
	ivec2 size = textureSize(fog, 0);
	ivec2 c = ivec2(floor(UV * vec2(size)));
	float sum = 0.0;
	for (int dy = -radius; dy <= radius; dy++) {
		for (int dx = -radius; dx <= radius; dx++) {
			sum += alphaAt(c + ivec2(dx, dy), size);
		}
	}
	float n = float((2 * radius + 1) * (2 * radius + 1));
	COLOR = vec4(10.0 / 255.0, 9.0 / 255.0, 14.0 / 255.0, sum / n);
}
"""


var fogShow := RID()
var fogShowMat: ShaderMaterial = null


## Lay the fog over the world: drifting banks of cloud whose ragged edge
## follows the blurred mask.
func _showFog(at: Rect2, from: Rect2) -> void:
	if not fogShow.is_valid():
		fogShow = RenderingServer.canvas_item_create()
		fogShowMat = ShaderMaterial.new()
		var sh := Shader.new()
		sh.code = FOG_SHOW_SHADER
		fogShowMat.shader = sh
		fogShowMat.set_shader_parameter("noise_tex", Ground.noise())
		RenderingServer.canvas_item_set_material(fogShow, fogShowMat.get_rid())
		RenderingServer.canvas_item_set_default_texture_filter(fogShow, RenderingServer.CANVAS_ITEM_TEXTURE_FILTER_LINEAR)
	fogShowMat.set_shader_parameter("clock", clock)
	fogShowMat.set_shader_parameter("cells", Vector2(fogLayer.w, fogLayer.h))
	RenderingServer.canvas_item_clear(fogShow)
	RenderingServer.canvas_item_add_texture_rect_region(fogShow, at, fogLayer.tex, from)
	ctx.external(fogShow)


const FOG_SHOW_SHADER := """
shader_type canvas_item;
render_mode blend_premul_alpha;
uniform sampler2D noise_tex : filter_linear_mipmap, repeat_enable;
uniform float clock;
uniform vec2 cells;
void fragment() {
	vec2 wp = UV * cells;  // in cells
	vec4 a = texture(noise_tex, wp / 46.0 + vec2(clock * 0.0016, clock * 0.0007));
	vec4 b = texture(noise_tex, wp / 19.0 - vec2(clock * 0.0021, -clock * 0.0012));
	float billow = a.x * 0.62 + b.y * 0.38;
	float m = texture(TEXTURE, UV + (vec2(a.y, b.x) - 0.5) * 1.7 / cells).a;
	// Ragged only where it is an edge: clear stays clear, dark stays dark.
	m = clamp(m + (billow - 0.5) * 1.1 * m * (1.0 - m) * 4.0 * 0.5, 0.0, 1.0);
	float deep = smoothstep(0.55, 1.0, m);
	vec3 col = mix(vec3(0.03, 0.03, 0.045), mix(vec3(0.045, 0.043, 0.058), vec3(0.115, 0.105, 0.12), smoothstep(0.28, 0.78, billow)), deep);
	COLOR = vec4(col * m, m);
}
"""


# ----------------------------------------------------------------- ghost --

## The placement preview: the building itself, see-through, on a tile grid,
## outlined green or red; the resources a drop-off building would serve; and
## a line from each villager who'd build it.
func drawGhost(ctx: Ctx, ghost, time: float) -> void:
	for l in builderLines:
		var a := maxf(0, 1 - l.age / 1.6)
		ctx.strokeStyle = Palette.withAlpha("#9fe08a", 0.7 * a)
		ctx.lineWidth = 2
		ctx.setLineDash([6, 6])
		ctx.beginPath(); ctx.moveTo(l.x0, l.y0); ctx.lineTo(l.x1, l.y1); ctx.stroke()
	ctx.setLineDash([])
	if ghost == null:
		return
	var def = C.BUILDINGS.get(ghost.type)
	if def == null:
		return
	var TILE: float = C.TILE
	var tiles: float = def.tiles
	var half := (tiles * TILE) / 2
	var sx := GridSnap.snapBuilding(ghost.x, tiles)
	var sy := GridSnap.snapBuilding(ghost.y, tiles)
	var good := "#7df27d"
	var bad := "#f25d4a"

	# Coverage ring and highlighted resources.
	if ghost.get("coverage") != null:
		var c: Dictionary = ghost.coverage
		ctx.strokeStyle = Palette.withAlpha("#ffe9b0", 0.35)
		ctx.lineWidth = 2
		ctx.setLineDash([10, 8])
		ctx.beginPath(); ctx.arc(sx, sy, c.radius, 0, PI * 2); ctx.stroke()
		ctx.setLineDash([])
		for nd in c.nodes:
			ctx.strokeStyle = Palette.withAlpha("#ffe36a", 0.85)
			ctx.lineWidth = 2
			ctx.beginPath(); ctx.arc(nd.x, nd.y, maxf(8, nd.r + 3), 0, PI * 2); ctx.stroke()
	# Builders walking over.
	for b in ghost.get("builders", []):
		ctx.strokeStyle = Palette.withAlpha(good if ghost.valid else bad, 0.45)
		ctx.lineWidth = 1.5
		ctx.setLineDash([4, 6])
		ctx.beginPath(); ctx.moveTo(b.x, b.y); ctx.lineTo(sx, sy); ctx.stroke()
	ctx.setLineDash([])

	var cell := func(x: float, y: float, valid: bool, fill: bool) -> void:
		var cx := GridSnap.snapBuilding(x, tiles)
		var cy := GridSnap.snapBuilding(y, tiles)
		if fill:
			ctx.fillStyle = Palette.withAlpha(good, 0.22) if valid else Palette.withAlpha(bad, 0.3)
			ctx.fillRect(cx - half, cy - half, half * 2, half * 2)
		ctx.strokeStyle = good if valid else bad
		ctx.lineWidth = 2
		ctx.strokeRect(cx - half, cy - half, half * 2, half * 2)
	var line = ghost.get("line")
	if line != null and line.size() > 0:
		for pt in line:
			cell.call(pt.x, pt.y, pt.valid, true)
		return
	# A faint tile grid around the footprint, for lining things up.
	var R := half + TILE * 3
	ctx.strokeStyle = "rgba(255,255,255,0.09)"
	ctx.lineWidth = 1
	ctx.beginPath()
	var gx := JS.round((sx - R) / TILE) * TILE
	while gx <= sx + R:
		ctx.moveTo(gx, sy - R)
		ctx.lineTo(gx, sy + R)
		gx += TILE
	var gy := JS.round((sy - R) / TILE) * TILE
	while gy <= sy + R:
		ctx.moveTo(sx - R, gy)
		ctx.lineTo(sx + R, gy)
		gy += TILE
	ctx.stroke()
	# The building itself, see-through.
	if ghostEntity == null:
		ghostEntity = World.makeEntity()
	var e := ghostEntity
	e.kind = T.Kind.Building
	e.type = ghost.type
	e.team = ghost.get("team", 0)
	e.x = sx
	e.y = sy
	e.radius = half
	e.hp = 1
	e.maxHp = 1
	e.buildState = T.BuildState.Done
	e.buildProgress = 1
	e.productionQueue = []
	ctx.save()
	ctx.globalAlpha = 0.55 if ghost.valid else 0.35
	Draw.drawBuilding(ctx, e, time, ghost.get("team", 0))
	ctx.restore()
	cell.call(ghost.x, ghost.y, ghost.valid, not ghost.valid)


# ------------------------------------------------------------ decals, text --

static var _colorCache := {}


static func _color(c) -> Color:
	if c is Color:
		return c
	var k = _colorCache.get(c)
	if k == null:
		var p = Ctx.parse_color(c)
		k = p if p != null else Color.WHITE
		_colorCache[c] = k
	return k


func drawFloaters(ctx: Ctx, dt: float) -> void:
	ctx.textAlign = "center"
	var i := floaters.size() - 1
	while i >= 0:
		var f: Floater = floaters[i]
		f.age += dt
		if f.age >= f.life:
			floaters.remove_at(i)
			i -= 1
			continue
		i -= 1
		f.y += f.vy * dt
		var t := f.age / f.life
		ctx.globalAlpha = 1 - t * t
		# Popping in, then settling.
		var px := snappedf(f.size * (1.0 + 0.5 * maxf(0.0, 1.0 - f.age / 0.12)), 0.5)
		ctx.font = "bold %spx \"Trebuchet MS\", sans-serif" % JS.num(px)
		ctx.fillStyle = "rgba(20,8,4,0.8)"
		ctx.fillText(f.text, f.x + 0.7, f.y + 0.8)
		ctx.fillStyle = f.color
		ctx.fillText(f.text, f.x, f.y)
	ctx.globalAlpha = 1
	ctx.textAlign = "left"


# ----------------------------------------------------------------- render --

## Draw a frame from the snapshot. `markers` are {x, y, age, kind}; `ghost`
## a GhostPlacement Dictionary or null; `dragBox` {active, x0, y0, x1, y1};
## `rallyFrom` an Array of {x, y, rallyX, rallyY}. `alpha` is how far the
## frame sits between the last two sim ticks (0..1).
func render(world: Snapshot, cam: Camera, particles: Particles, dt: float, time: float, viewTeam: int,
		markers: Array, ghost, dragBox: Dictionary, rallyFrom: Array, hoveredId: int = -1, alpha: float = 1.0) -> void:
	var t0 := Time.get_ticks_usec()
	_pt = t0
	var W: float = ctx.canvas.width
	var H: float = ctx.canvas.height
	var PAL: Dictionary = C.PAL
	var TILE: float = C.TILE
	Draw.setFactionResolver(_factionResolver)
	Draw.setTeamColorResolver(_colorResolver)

	# Screen shake decay.
	shakeAmp *= pow(0.0015, dt)
	if shakeAmp < 0.05:
		shakeAmp = 0
	shakeX = (randf() - 0.5) * shakeAmp * 2
	shakeY = (randf() - 0.5) * shakeAmp * 2

	ctx.fillStyle = "#07080a"
	if not world.valid or ground == null:
		ctx.fillRect(0, 0, W, H)
		return
	clock += dt
	fx.clock = clock
	fx.density = 0.45 if aggressiveLod else 1.0
	var sx := W / 2 + shakeX - cam.x * cam.zoom
	var sy := H / 2 + shakeY - cam.y * cam.zoom
	var edge := Ground.MARGIN * TILE
	if sx > edge * cam.zoom or sy > edge * cam.zoom or sx + (world.worldW + edge) * cam.zoom < W or sy + (world.worldH + edge) * cam.zoom < H:
		ctx.fillRect(0, 0, W, H)

	ctx.save()
	ctx.translate(W / 2 + shakeX, H / 2 + shakeY)
	ctx.scale(cam.zoom, cam.zoom)
	ctx.translate(-cam.x, -cam.y)

	# Visible world rect for culling.
	var pad := 80.0
	var vx0 := cam.x - W / 2 / cam.zoom - pad
	var vy0 := cam.y - H / 2 / cam.zoom - pad
	var vx1 := cam.x + W / 2 / cam.zoom + pad
	var vy1 := cam.y + H / 2 / cam.zoom + pad

	# The ground, what grows on it, and what the fighting has left on it.
	var base := Vector3(cam.zoom, sx, sy)
	ground.frame(clock, cam.zoom, aggressiveLod)
	if not hide.has("ground"):
		ctx.external(ground.item)
	if cam.zoom > 0.5 and not aggressiveLod and not hide.has("growth"):
		var seen := Rect2(cam.x - W / 2 / cam.zoom, cam.y - H / 2 / cam.zoom, W / cam.zoom, H / cam.zoom)
		for g in growth:
			if seen.intersects(g[0]):
				g[1].uniform("cam", base)
				ctx.external(g[1].items[0], Color(1, 1, 1, clampf((cam.zoom - 0.5) * 6.0, 0, 1)), true)
	if fx.ground.frame(clock, base):
		ctx.external(fx.ground.layer.items[0], Color.WHITE, true)
	_phase("ground")

	# Commander banners: a waving standard (its reach is one of the marks).
	for b in world.banners:
		if b.x < vx0 - b.radius or b.x > vx1 + b.radius:
			continue
		var col = b.color
		# pole + waving flag
		ctx.strokeStyle = "#5a4632"
		ctx.lineWidth = 2.5
		ctx.beginPath()
		ctx.moveTo(b.x, b.y)
		ctx.lineTo(b.x, b.y - 26)
		ctx.stroke()
		ctx.fillStyle = col
		var w := 5 + sin(time * 6 + b.y) * 1.5
		ctx.beginPath()
		ctx.moveTo(b.x, b.y - 26)
		ctx.lineTo(b.x + 16, b.y - 23 + w * 0.4)
		ctx.lineTo(b.x, b.y - 16)
		ctx.fill()
		ctx.fillStyle = "#ffe07a"
		ctx.beginPath()
		ctx.arc(b.x, b.y - 27, 2, 0, PI * 2)
		ctx.fill()

	_phase("water+banners")
	# Rings, contact shadows and auras lie under every figure.
	figures.frame(world.time, alpha, cam.zoom, sx, sy, _sun(), clock)
	if not hide.has("marks"):
		ctx.external(figures.marks.items[0], Color.WHITE, true)
	# Your finished farms with nobody working them: a small pulsing marker, so
	# an idle field is as easy to spot as an idle villager.
	if not world.idleFarms.is_empty():
		var pulse := 0.55 + 0.45 * sin(time * 3)
		for f in world.idleFarms:
			ctx.fillStyle = Color(1.0, 200.0 / 255.0, 90.0 / 255.0, 0.75 * pulse)
			ctx.strokeStyle = "rgba(40, 24, 8, 0.8)"
			ctx.lineWidth = 1.5
			ctx.beginPath(); ctx.arc(f.x, f.y - 4, 5, 0, PI * 2); ctx.fill(); ctx.stroke()
			ctx.beginPath(); ctx.moveTo(f.x - 6, f.y + 8); ctx.quadraticCurveTo(f.x, f.y - 1, f.x + 6, f.y + 8); ctx.fill(); ctx.stroke()

	# Rally line from a selected production building.
	# Every selected production building's rally, not just the first.
	for rf in rallyFrom:
		if rf.rallyX < 0:
			continue
		ctx.strokeStyle = Palette.withAlpha("#7df27d", 0.5)
		ctx.lineWidth = 1.5
		ctx.setLineDash([6, 6])
		ctx.beginPath()
		ctx.moveTo(rf.x, rf.y)
		ctx.lineTo(rf.rallyX, rf.rallyY)
		ctx.stroke()
		ctx.setLineDash([])
		ctx.fillStyle = Palette.withAlpha("#7df27d", 0.8)
		ctx.beginPath()
		ctx.arc(rf.rallyX, rf.rallyY, 5, 0, PI * 2)
		ctx.fill()

	_phase("rings+rally")
	# The figures: first the shadows they cast, then themselves, then what
	# flies over them, then their health.
	if not aggressiveLod and not hide.has("shadows"):
		ctx.external(figures.sprites.items[0], Color.WHITE, true)
	if not hide.has("sprites"):
		ctx.external(figures.sprites.items[1], Color.WHITE, true)
	if fx.air.frame(clock, base) and not hide.has("fx"):
		ctx.external(fx.air.layer.items[0], Color.WHITE, true)
	ctx.external(figures.overs.items[0], Color.WHITE, true)
	lights.clear()
	for l in world.lights:
		var at: Vector2 = l[0].lerp(l[1], alpha)
		lights.append(Nightlight.Light.new(at.x, at.y, l[2], l[3]))
	_phase("entities")

	# Floating combat numbers above the fray.
	drawFloaters(ctx, dt)

	# Command markers (shrinking rings).
	for m in markers:
		var t: float = m.age / 0.7
		if t > 1:
			continue
		var r := 16 * (1 - t) + 4
		ctx.strokeStyle = Palette.withAlpha("#f25d4a" if m.kind == "attack" else "#7df27d", 1 - t)
		ctx.lineWidth = 2
		ctx.beginPath()
		ctx.arc(m.x, m.y, r, 0, PI * 2)
		ctx.stroke()

	_phase("floaters+markers")
	# Fog of war overlay (skipped entirely for spectators — they see all).
	fogDirtyTimer -= dt
	if not world.revealAll and fogLayer != null:
		# Same viewport culling as terrain — only upscale the visible fog slice.
		var fox := world.fogCols / world.worldW
		var foy := world.fogRows / world.worldH
		var cx0 := maxf(0, vx0)
		var cy0 := maxf(0, vy0)
		var cx1 := minf(world.worldW, vx1)
		var cy1 := minf(world.worldH, vy1)
		if cx1 > cx0 and cy1 > cy0:
			_showFog(Rect2(cx0, cy0, cx1 - cx0, cy1 - cy0), Rect2(cx0 * fox, cy0 * foy, (cx1 - cx0) * fox, (cy1 - cy0) * foy))

	# Building placement: drawn over the fog, so a site in the dark is as
	# readable as one in the open.
	if ghost != null or not builderLines.is_empty():
		drawGhost(ctx, ghost, time)

	ctx.restore()

	_phase("fog+ghost")
	# ---- screen-space overlays ----
	# Day/night sky over the whole battlefield (screen space, under HUD). By
	# day it is a plain tint; at night the lights gathered above cut through it.
	var tint := DayNight.skyTint(dayPhase)
	var flat := Color(0, 0, 0, 0)  # a plain tint, composited in the vignette's pass
	if tint[3] > 0.003:
		var night := DayNight.nightAmount(dayPhase)
		if night > 0.01 and not lights.is_empty():
			var ox := W / 2 + shakeX
			var oy := H / 2 + shakeY
			var z := cam.zoom
			var camx := cam.x
			var camy := cam.y
			nightLayer.draw(octx, W, H, tint, night, lights, cam.zoom,
				func(x: float, y: float) -> Vector2: return Vector2((x - camx) * z + ox, (y - camy) * z + oy))
		else:
			flat = Color8(int(tint[0]), int(tint[1]), int(tint[2]), int(clampf(tint[3], 0, 1) * 255.0 + 0.5))

	# Cinematic vignette — a radial falloff to 30% dark at the corners (the TS
	# caches it per canvas size; here it is a shader quad, rebuilt on resize).
	# The day's plain tint (a full-screen fill under it in the TS) is laid in
	# the same pass: tint, then vignette over it, as the two blends would.
	_vignette(W, H)
	vignetteMat.set_shader_parameter("tint", flat)
	octx.external(vignetteItem)

	# Drag selection box (screen space).
	if dragBox.active:
		octx.strokeStyle = Palette.withAlpha("#7df27d", 0.9)
		octx.fillStyle = Palette.withAlpha("#7df27d", 0.08)
		octx.lineWidth = 1.5
		var x := minf(dragBox.x0, dragBox.x1)
		var y := minf(dragBox.y0, dragBox.y1)
		var w := absf(dragBox.x1 - dragBox.x0)
		var h := absf(dragBox.y1 - dragBox.y0)
		octx.fillRect(x, y, w, h)
		octx.strokeRect(x, y, w, h)
	_phase("overlays")
	lastRenderMs = (Time.get_ticks_usec() - t0) / 1000.0


func _vignette(W: float, H: float) -> void:
	var sz := Vector2i(int(W), int(H))
	if vignetteItem.is_valid() and sz == vignetteSize:
		return
	vignetteSize = sz
	if not vignetteItem.is_valid():
		vignetteItem = RenderingServer.canvas_item_create()
		vignetteMat = ShaderMaterial.new()
		var sh := Shader.new()
		sh.code = VIGNETTE_SHADER
		vignetteMat.shader = sh
		RenderingServer.canvas_item_set_material(vignetteItem, vignetteMat.get_rid())
	vignetteMat.set_shader_parameter("size_px", Vector2(W, H))
	vignetteMat.set_shader_parameter("r0", minf(W, H) * 0.42)
	vignetteMat.set_shader_parameter("r1", sqrt(W * W + H * H) * 0.62)
	RenderingServer.canvas_item_clear(vignetteItem)
	RenderingServer.canvas_item_add_rect(vignetteItem, Rect2(0, 0, W, H), Color.WHITE)


## createRadialGradient(W/2, H/2, min(W,H)·0.42, W/2, H/2, hypot(W,H)·0.62)
## from rgba(8,6,3,0) to rgba(8,6,3,0.30).
const VIGNETTE_SHADER := """
shader_type canvas_item;
render_mode blend_premul_alpha;
uniform vec2 size_px;
uniform float r0;
uniform float r1;
uniform vec4 tint;
varying vec2 pos;
void vertex() { pos = VERTEX; }
void fragment() {
	float d = length(pos - size_px * 0.5);
	float t = clamp((d - r0) / (r1 - r0), 0.0, 1.0);
	float va = 0.30 * t;
	vec3 vc = vec3(8.0, 6.0, 3.0) / 255.0;
	// tint over the scene, then the vignette over that, as one premultiplied
	// source: rgb = tint·a1·(1 − a2) + vc·a2, a = 1 − (1 − a1)(1 − a2).
	vec3 rgb = tint.rgb * tint.a * (1.0 - va) + vc * va;
	COLOR = vec4(rgb, 1.0 - (1.0 - tint.a) * (1.0 - va));
}
"""


func _freeGrowth() -> void:
	for g in growth:
		for it in g[1].items:
			ctx.forget(it)
		g[1].free_layer()
	growth = []


## Where the sun stands: how far a shadow falls per unit of height, and how
## dark it is. Long and soft at dawn and dusk, short at noon, faint by moonlight.
func _sun() -> Vector3:
	var night := DayNight.nightAmount(dayPhase)
	var noon := clampf(1.0 - absf(fposmod(dayPhase + 0.02, 1.0) - 0.27) / 0.30, 0.0, 1.0)
	return Vector3(lerpf(1.05, 0.5, noon), lerpf(-0.42, -0.26, noon), lerpf(lerpf(0.26, 0.40, noon), 0.13, night))


## Free everything this renderer holds on the RenderingServer, now (the
## game calls it on the way out, while the server is still up).
func free_gpu() -> void:
	for it in [vignetteItem]:
		if (it as RID).is_valid():
			ctx.forget(it)
			octx.forget(it)
			RenderingServer.free_rid(it)
	vignetteItem = RID()
	if figures != null:
		for l: WorldSprites.Layer in [figures.marks, figures.sprites, figures.overs, fx.ground.layer, fx.air.layer]:
			for it in l.items:
				ctx.forget(it)
			l.free_layer()
	_freeGrowth()
	figures = null
	fx = null
	if ground != null:
		ctx.forget(ground.item)
		ground.free_gpu()
	ground = null
	if fogLayer != null:
		fogLayer.free_layer()
	fogLayer = null
	if fogShow.is_valid():
		ctx.forget(fogShow)
		RenderingServer.free_rid(fogShow)
		fogShow = RID()
	if nightLayer.layer != null:
		nightLayer.layer.free_layer()
		nightLayer.layer = null


func _phase(name: String) -> void:
	var t := Time.get_ticks_usec()
	phaseMs[name] = (t - _pt) / 1000.0
	_pt = t
