## Everything that stands on the ground, drawn on the GPU.
##
## Godot-only: this replaced drawing each figure every frame. The world only
## changes on a simulation tick, so once per tick `build` writes one instance
## per figure into a buffer: where it was, where it is, what it is doing and
## since when. The vertex shader does the rest every frame — sliding between
## ticks, walking, swinging, swaying in the wind, casting a shadow — so a
## frame costs the CPU nothing however many figures are on screen, and no
## crowd is ever too big to draw properly.
##
## Three instanced layers share that scheme: `marks` on the ground (contact
## shadows, team rings, selection, auras), `sprites` (the figures, sorted back
## to front; drawn twice, first as cast shadows) and `overs` (health bars and
## rank chevrons).
class_name WorldSprites
extends RefCounted

const STRIDE := 16  ## 8 floats of data, a colour, 4 custom
# What a sprite instance is (custom.y, low 4 bits) and what it is doing (the rest).
enum Kind { STATIC, UNIT, TREE, BUILDING, RISING, SCAFFOLD, SHOT, FLAME, FLAG_CLOTH }
const F_MIRROR := 16
const F_GHOST := 32
const F_WORKING := 64
const F_MOVING := 128
const F_HOVER := 256
const F_MOUNTED := 512
# Marks (custom.x)
enum Mark { FOOT, SELECT, SELECT_BUILDING, AURA, PAD, ZONE }

const MOUNTED := {"horseman": true, "knight": true, "scout": true, "raider": true, "cataphract": true, "horse_archer": true, "lancer": true, "hero": true}
const MACHINE := {"ram": true, "catapult": true, "trebuchet": true, "bombard": true, "great_bombard": true, "trade_cart": true}
const TREES := {
	"temperate": ["tree.oak", "tree.oak", "tree.maple", "tree.beech", "tree.birch", "tree.oldoak", "tree.fir", "tree.pine", "tree.apple"],
	"arid": ["tree.acacia", "tree.acacia", "tree.palm", "tree.palm", "tree.thorn", "tree.cactus"],
	"alpine": ["tree.snowpine", "tree.snowfir", "tree.snowfir", "tree.spruce", "tree.pine", "tree.frost", "tree.snowsmall"],
	"wetland": ["tree.willow", "tree.mosswillow", "tree.cypress", "tree.cypress", "tree.oldoak", "tree.birch", "tree.dead"],
}
const CHIPS := {"tree": Color(0.72, 0.52, 0.3), "gold_mine": Color(1.0, 0.82, 0.3), "berries": Color(0.55, 0.7, 0.3)}
const FIGURE := 0.88  ## figures against the ground they stand on
const BIG := 1.0e7


## One instanced layer: its buffer, its MultiMesh and the canvas items showing it.
class Layer extends RefCounted:
	var mm := RID()
	var cap := 0
	var n := 0
	var buf := PackedFloat32Array()
	var items: Array[RID] = []
	var mats: Array[ShaderMaterial] = []

	func _init(shaders: Array, room: int = 256) -> void:
		mm = RenderingServer.multimesh_create()
		RenderingServer.multimesh_set_mesh(mm, WorldSprites.quad().get_rid())
		grow(room)
		for sh in shaders:
			var it := RenderingServer.canvas_item_create()
			var m := ShaderMaterial.new()
			m.shader = sh
			RenderingServer.canvas_item_set_material(it, m.get_rid())
			RenderingServer.canvas_item_set_custom_rect(it, true, Rect2(-BIG, -BIG, BIG * 2, BIG * 2))
			RenderingServer.canvas_item_add_multimesh(it, mm)
			items.append(it)
			mats.append(m)

	func grow(to: int) -> void:
		cap = to
		buf.resize(cap * STRIDE)
		RenderingServer.multimesh_allocate_data(mm, cap, RenderingServer.MULTIMESH_TRANSFORM_2D, true, true)
		RenderingServer.multimesh_set_custom_aabb(mm, AABB(Vector3(-BIG, -BIG, -1), Vector3(BIG * 2, BIG * 2, 2)))

	func begin() -> void:
		n = 0

	## Room for one more instance: its offset in `buf`.
	func next() -> int:
		if n == cap:
			var keep := buf
			grow(cap * 2)
			buf = keep
			buf.resize(cap * STRIDE)
		n += 1
		return (n - 1) * STRIDE

	func upload() -> void:
		if n > 0:
			RenderingServer.multimesh_set_buffer(mm, buf)
		RenderingServer.multimesh_set_visible_instances(mm, n)

	func uniform(name: StringName, v) -> void:
		for m in mats:
			m.set_shader_parameter(name, v)

	func free_layer() -> void:
		for it in items:
			RenderingServer.free_rid(it)
		items.clear()
		mats.clear()
		if mm.is_valid():
			RenderingServer.free_rid(mm)
		mm = RID()


static var _quad: ArrayMesh = null

var marks: Layer
var sprites: Layer
var overs: Layer
var base := 0.0  ## sim time the instance times count from (keeps them small)
var _face := {}  ## unit id → facing bits, so a unit on the diagonal doesn't flicker
var _seen := {}  ## resource id → [last amount, time it was last worked]
var _cols: Array[Color] = []
var _fac: Array = []
var _age: PackedInt32Array
# Scenery that never moves, sorted by y: [y, x, sprite, scale, mirror].
var sceneY := PackedFloat32Array()
var sceneRow: Array[PackedFloat32Array] = []
var biome := "temperate"
var heard: Array = []  ## trees and gold struck in view since they were last asked for: [x, y, type]
var worked: Array = []  ## resources struck since the last build: [x, y, chip colour]
var felled: Array = []  ## trees cut down since the last build: [x, y, sprite, scale]
var count := 0  ## instances drawn, for the perf overlay
var picked: Array[Entity] = []  ## the entities laid out by the last build (read only between ticks)


static func quad() -> ArrayMesh:
	if _quad == null:
		var a := []
		a.resize(Mesh.ARRAY_MAX)
		a[Mesh.ARRAY_VERTEX] = PackedVector2Array([Vector2(0, 0), Vector2(1, 0), Vector2(1, 1), Vector2(0, 1)])
		a[Mesh.ARRAY_INDEX] = PackedInt32Array([0, 1, 2, 0, 2, 3])
		_quad = ArrayMesh.new()
		_quad.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, a)
	return _quad


func _init() -> void:
	SpriteArt.ensure()
	marks = Layer.new([_shader("marks", HEAD + MARKS)])
	sprites = Layer.new([_shader("shadow", "#define SHADOW\n", HEAD + SPRITES), _shader("sprites", "", HEAD + SPRITES)])
	overs = Layer.new([_shader("overs", HEAD + OVERS)])
	for m in sprites.mats:
		m.set_shader_parameter("atlas", SpriteArt.atlas)
		m.set_shader_parameter("cloth", SpriteArt.cloth)
		m.set_shader_parameter("sprite_table", SpriteArt.table)


static var _shaders := {}


static func _shader(key: String, a: String, b: String = "") -> Shader:
	if not _shaders.has(key):
		var sh := Shader.new()
		sh.code = "shader_type canvas_item;\nrender_mode skip_vertex_transform, unshaded, blend_premul_alpha;\n" + a + b
		_shaders[key] = sh
	return _shaders[key]


func free_gpu() -> void:
	for l: Layer in [marks, sprites, overs]:
		l.free_layer()


# ------------------------------------------------------------- per match --

## New ground: forget the last match and lay out this map's standing scenery.
func prepare(map: Dictionary) -> void:
	_face.clear()
	_seen.clear()
	picked.clear()
	base = 0.0
	biome = Scenery.biomeOf(map)
	var rows := Scenery.crags(map, biome)
	rows.sort_custom(func(a, b): return a[0] < b[0])
	sceneY = PackedFloat32Array()
	sceneRow.clear()
	for r in rows:
		sceneY.append(r[0])
		sceneRow.append(PackedFloat32Array(r))


# -------------------------------------------------------------- per tick --

## Write the instances for everything in view. Runs between simulation ticks.
func build(world: World, viewTeam: int, colors: Array, x0: float, y0: float, x1: float, y1: float, hoveredId: int) -> void:
	var now: float = world.time
	if now - base > 600.0 or now < base:
		base = now
	var t := now - base
	var nt := world.numTeams
	_cols.resize(nt)
	_fac.resize(nt)
	_age.resize(nt)
	for i in nt:
		var p = world.player(i)
		_cols[i] = Color(colors[i].main if colors[i] != null else Palette.teamColor(i).main)
		_fac[i] = p.faction if p.faction != null else "kingdom"
		_age[i] = p.age
	marks.begin()
	sprites.begin()
	overs.begin()

	# Zones: a commander's banner, and the hill to hold.
	for b in world.banners:
		_put_in(marks, b.x, b.y, b.x, b.y, b.power.radius, b.power.radius, 0.0, 0.0, Color(b.power.color), Mark.ZONE, 0.0, 0.0, 0.0)
	if world.mode == "koth":
		_put_in(marks, world.hillX, world.hillY, world.hillX, world.hillY, world.hillR, world.hillR, 0.0, 0.0, Color("#ffe07a"), Mark.ZONE, 0.0, 0.0, 0.0)

	# Pick what is in view, and sort it back to front with one integer key each.
	worked.clear()
	felled.clear()
	for e in picked:
		if not e.alive and e.kind == T.Kind.Resource and e.type == "tree" and _seen.has(e.id):
			var l: PackedFloat32Array = _seen[e.id][2]
			felled.append([e.x + l[2], e.y + l[3], int(l[0]), l[1]])
			_seen.erase(e.id)
	picked.clear()
	_crowd.clear()
	var keys := PackedInt64Array()
	var fog: PackedByteArray = world.fog[viewTeam] if not world.revealAll else PackedByteArray()
	var fcols := world.fogCols
	var fcell := world.worldW / maxf(1.0, fcols)
	for e: Entity in world.entities:
		var ey := e.y
		if ey < y0 or ey > y1 or not e.alive:
			continue
		var ex := e.x
		if ex < x0 or ex > x1:
			continue
		if e.kind == T.Kind.Resource:
			if not fog.is_empty() and fog[mini(int(ey / fcell), world.fogRows - 1) * fcols + mini(int(ex / fcell), fcols - 1)] == World.FOG_UNSEEN:
				continue
		elif not world.visibleTo(viewTeam, e):
			continue
		# Flat things sort by their far edge: units on them stand on top.
		var sy := ey
		if e.kind == T.Kind.Building:
			sy = ey - e.radius - 2.0 if e.type == "farm" or e.type == "bridge" else ey + e.radius * 0.25
		elif e.kind == T.Kind.Projectile:
			sy = ey + 24.0
		elif e.kind == T.Kind.Unit:
			_crowd.append(e)
			var o = _off.get(e.id)
			if o != null:
				sy += o.y
		keys.append((int(sy * 8.0 + 80000.0) << 20) | picked.size())
		picked.append(e)
	var from := sceneY.bsearch(y0)
	var to := sceneY.bsearch(y1 + 160.0)
	for i in range(from, to):
		var sx := sceneRow[i][1]
		if sx > x0 - 80.0 and sx < x1 + 80.0:
			keys.append((int(sceneY[i] * 8.0 + 80000.0) << 20) | 0x80000 | i)
	keys.sort()
	_spreadOut(world.tickCount)

	for k in keys:
		if k & 0x80000:
			var r := sceneRow[k & 0x7ffff]
			_put(r[1], r[0], r[1], r[0], 0.0, 0.0, r[3], 0.0, Color.WHITE, r[2], F_MIRROR if r[4] > 0.0 else 0, 0.0, 0.0)
			continue
		var e := picked[k & 0x7ffff]
		match e.kind:
			T.Kind.Unit: _unit(e, t, now, viewTeam, hoveredId)
			T.Kind.Resource: _resource(e, t)
			T.Kind.Building: _building(e, t, now, world, viewTeam, hoveredId)
			T.Kind.Projectile: _shot(e, t)
	marks.upload()
	sprites.upload()
	overs.upload()
	count = marks.n + sprites.n + overs.n


## Give a crowd elbow room. Units may stand almost inside each other (the rules
## let them), which draws as a heap; so each figure is drawn a little aside
## from the ones it overlaps: up to NUDGE from where it really is, easing there
## and back over several ticks. Only the picture moves.
const NUDGE := 14.0
var _crowd: Array[Entity] = []
var _off := {}  ## unit id → how far aside it is drawn
var _offWas := {}  ## and a tick ago
var _spreadTick := -1


func _spreadOut(tick: int) -> void:
	if tick == _spreadTick:
		return
	_spreadTick = tick
	var n := _crowd.size()
	var px := PackedFloat32Array()
	var py := PackedFloat32Array()
	var room := PackedFloat32Array()
	var mx := PackedFloat32Array()
	var my := PackedFloat32Array()
	px.resize(n); py.resize(n); room.resize(n); mx.resize(n); my.resize(n)
	var cells := {}
	for i in n:
		var e := _crowd[i]
		var o: Vector2 = _off.get(e.id, Vector2.ZERO)
		px[i] = e.x + o.x
		py[i] = (e.y + o.y) * 1.6  # seen from above at a slant: depth counts for more
		room[i] = 24.0 if MACHINE.has(e.type) else (15.0 if MOUNTED.has(e.type) else 10.0)
		var key := floori(px[i] / 32.0) * 65536 + floori(py[i] / 32.0)
		if cells.has(key):
			cells[key].append(i)
		else:
			cells[key] = PackedInt32Array([i])
	for key: int in cells:
		var here: PackedInt32Array = cells[key]
		for step: int in [0, 1, 65535, 65536, 65537]:
			var there: PackedInt32Array = here if step == 0 else cells.get(key + step, PackedInt32Array())
			for a in here.size():
				var i := here[a]
				for b in range(a + 1 if step == 0 else 0, there.size()):
					var j := there[b]
					var dx := px[j] - px[i]
					var dy := py[j] - py[i]
					var want := room[i] + room[j]
					var d2 := dx * dx + dy * dy
					if d2 >= want * want:
						continue
					var d := sqrt(d2)
					if d < 0.5:  # on the very same spot: part by who they are
						var turn := _crowd[i].id * 2.4
						dx = cos(turn)
						dy = sin(turn)
						d = 1.0
					var push := (want - d) * 0.22 / d
					var share := room[j] / want
					mx[i] -= dx * push * share
					my[i] -= dy * push * share
					mx[j] += dx * push * (1.0 - share)
					my[j] += dy * push * (1.0 - share)
	_offWas = _off
	_off = {}
	for i in n:
		var id := _crowd[i].id
		var o: Vector2 = (_offWas.get(id, Vector2.ZERO) + Vector2(mx[i], my[i] / 1.6)) * 0.9
		if o.length_squared() > 0.09:
			_off[id] = o.limit_length(NUDGE)


## Whoever is drawn under the point (wx, wy), or null: what the pointer is on is
## what the player sees there, a tree's crown or a castle's tower included, not
## only the ground it stands on. Soldiers come before scenery and buildings;
## then whoever stands in front. For an `order` your own soldiers come last, so
## a villager can be sent to the tree another is already standing at.
func at(world: World, viewer: int, wx: float, wy: float, team = null, order := false) -> Entity:
	SpriteArt.ensure()
	var best: Entity = null
	var bestKey := -INF
	for e: Entity in world.spatial.query(wx, wy + 70.0, 130.0):
		if not e.alive or e.kind == T.Kind.Projectile or (team != null and e.team != team):
			continue
		if absf(e.x - wx) > 110.0 or e.y < wy - 70.0:
			continue
		var x := e.x
		var y := e.y
		var hit := false
		var rank := 1.0
		match e.kind:
			T.Kind.Unit:
				var aside: Vector2 = _off.get(e.id, Vector2.ZERO)
				x += aside.x
				y += aside.y + e.radius * 0.55
				var k := FIGURE * float(SpriteArt.SCALE.get(e.type, 1.0))
				var bits: int = _face.get(e.id, 0)
				var i := SpriteArt.unit(e.type, _fac[e.team] if e.team >= 0 and e.team < _fac.size() else null) + (4 if bits & 2 else 0)
				for d: Vector2 in SLACK:
					if SpriteArt.covers(i, wx + d.x - x, wy + d.y - y, k, bits & 1):
						hit = true
						break
				rank = 0.0 if order and not world.areHostile(viewer, e.team) else 2.0
			T.Kind.Resource:
				var look: PackedFloat32Array = _seen[e.id][2] if _seen.has(e.id) else _resource_look(e)
				x += look[2]
				y += look[3]
				for d: Vector2 in SLACK:
					if SpriteArt.covers(int(look[0]), wx + d.x - x, wy + d.y - y, look[1], look[5] > 0.0):
						hit = true
						break
			T.Kind.Building:
				var flat := e.type == "farm" or e.type == "bridge"
				y += e.radius * (1.0 if flat else (0.95 if e.radius < 20.0 else 0.86))
				if flat:  # plain ground: anything standing on it is in front
					hit = absf(wx - e.x) <= e.radius and absf(wy - e.y) <= e.radius
					y -= 2.0 * e.radius
				else:
					var i := SpriteArt.building(e.type, _fac[e.team] if e.team >= 0 and e.team < _fac.size() else null, e.id, _age[e.team] if e.team >= 0 and e.team < _age.size() else 0, e.gateOpen)
					hit = SpriteArt.covers(i, wx - x, wy - y, 1.0, false)
		if hit and rank * 1e6 + y > bestKey and world.visibleTo(viewer, e):
			bestKey = rank * 1e6 + y
			best = e
	return best


## How far the pointer may miss a soldier or a tree and still mean it.
const SLACK: Array[Vector2] = [Vector2.ZERO, Vector2(-4, 0), Vector2(4, 0), Vector2(0, -4), Vector2(0, 4)]


func _put(px: float, py: float, x: float, y: float, a: float, b: float, c: float, d: float, col: Color, sprite: float, flags: float, flash: float, extra: float) -> void:
	var o := sprites.next()
	var q := sprites.buf
	q[o] = px
	q[o + 1] = py
	q[o + 2] = x
	q[o + 3] = y
	q[o + 4] = a
	q[o + 5] = b
	q[o + 6] = c
	q[o + 7] = d
	q[o + 8] = col.r
	q[o + 9] = col.g
	q[o + 10] = col.b
	q[o + 11] = col.a
	q[o + 12] = sprite
	q[o + 13] = flags
	q[o + 14] = flash
	q[o + 15] = extra


func _put_in(l: Layer, px: float, py: float, x: float, y: float, a: float, b: float, c: float, d: float, col: Color, k: float, u: float, v: float, w: float) -> void:
	var o := l.next()
	var q := l.buf
	q[o] = px
	q[o + 1] = py
	q[o + 2] = x
	q[o + 3] = y
	q[o + 4] = a
	q[o + 5] = b
	q[o + 6] = c
	q[o + 7] = d
	q[o + 8] = col.r
	q[o + 9] = col.g
	q[o + 10] = col.b
	q[o + 11] = col.a
	q[o + 12] = k
	q[o + 13] = u
	q[o + 14] = v
	q[o + 15] = w


func _unit(e: Entity, t: float, now: float, viewTeam: int, hoveredId: int) -> void:
	var type := e.type
	var now_off: Vector2 = _off.get(e.id, Vector2.ZERO)
	var was_off: Vector2 = _offWas.get(e.id, now_off)
	var px := e.prevX + was_off.x
	var py := e.prevY + was_off.y
	var x := e.x + now_off.x
	var y := e.y + now_off.y
	var team := e.team
	var col: Color = _cols[team] if team >= 0 and team < _cols.size() else Color("#9a8f7a")
	var fac = _fac[team] if team >= 0 and team < _fac.size() else null
	# Which way it faces: right or left, toward us or away — with some give, so
	# a unit marching along the edge between two doesn't flicker.
	var bits: int = _face.get(e.id, 0)
	var c := cos(e.facing)
	var s := sin(e.facing)
	if c < (0.12 if bits & 1 else -0.12):
		bits |= 1
	else:
		bits &= ~1
	if s < (-0.22 if bits & 2 else -0.42):
		bits |= 2
	else:
		bits &= ~2
	_face[e.id] = bits
	var moving := e.vx * e.vx + e.vy * e.vy > 16.0
	var flags := Kind.UNIT
	if bits & 1:
		flags |= F_MIRROR
	if moving:
		flags |= F_MOVING
	elif (e.order.kind == T.OrderKind.Gather or e.order.kind == T.OrderKind.Build or e.order.kind == T.OrderKind.Repair) and e.attack < 8.0:
		flags |= F_WORKING
	if MOUNTED.has(type):
		flags |= F_MOUNTED
	if type == "skimmer" or (fac == "ascendancy" and MOUNTED.has(type) and not SpriteArt.OWN.has(type)):
		flags |= F_HOVER
	var sprite := SpriteArt.unit(type, fac) + (4 if bits & 2 else 0)
	var scale: float = FIGURE * SpriteArt.SCALE.get(type, 1.0) * (1.0 + 0.04 * minf(3.0, e.veterancy))
	var since := e.attackInterval - e.attackCooldown if e.attackCooldown > 0.0 else 99.0
	var foot := e.radius * 0.55
	var machine := MACHINE.has(type)
	var rx := e.radius * (1.5 if flags & F_MOUNTED or machine else 1.15)
	_put(px, py + foot, x, y + foot, t - since, float(e.id % 97) * 0.37, scale,
		minf(0.5, e.attackInterval * 0.55), col, sprite, flags, e.hitFlash, 0.0 if machine else 1.0)
	_put_in(marks, px, py + foot, x, y + foot, rx, rx * 0.48, 0.0, 0.0, col, Mark.FOOT, 1.0 if e.selected else 0.0, 0.0, 0.0)
	# What it carries home.
	if e.carry > 0.0 and e.carryKind != null and type == "villager":
		var side := -5.0 if bits & 1 else 5.0
		_put(px - side, py + foot - 9.0, x - side, y + foot - 9.0, 0.0, 0.0, FIGURE, 0.0, Color.WHITE,
			SpriteArt.names["carry." + str(e.carryKind)], 0.0, 0.0, 0.0)
	# Auras: a sworn or champion's glow, and whatever power is on it.
	var aura = null
	var strength := 0.8
	if e.abilityActive > 0.0 and C.ABILITIES.has(type):
		aura = C.ABILITIES[type].color
	elif e.rallyTimer > 0.0:
		aura = "#ffcf5a"
	elif e.slowTimer > 0.0:
		aura = "#8ad6ff"
	elif type == "hero" or type == "king":
		aura = "#ffd24a"
		strength = 0.5
	elif e.variantRarity >= 2:
		aura = Draw.rarityByIndex(e.variantRarity).color
		strength = 0.18 * e.variantRarity
	if aura != null:
		var ac := Color(aura)
		ac.a = strength
		_put_in(marks, px, py + foot, x, y + foot, rx * 1.75, rx * 0.86, e.id % 31, 0.0, ac, Mark.AURA, 0.0, 0.0, 0.0)
	if e.selected:
		var sc := Color("#8dff7a") if team == viewTeam else Color("#ffe26a")
		_put_in(marks, px, py + foot, x, y + foot, rx + 3.5, (rx + 3.5) * 0.5, 0.0, 0.0, sc, Mark.SELECT, 0.0, 0.0, 0.0)
	var top := (58.0 if flags & F_MOUNTED else 46.0) * scale
	if e.selected or e.id == hoveredId or (e.hp < e.maxHp and now - e.lastDamageTime < 6.0):
		_bar(e, 11.0 if not flags & F_MOUNTED else 14.0, top - foot, 0.0, now_off, was_off)
	var pips := e.heroLevel if type == "hero" else e.veterancy
	if pips > 0:
		_put_in(overs, px, py - top - 5.0 + foot, x, y - top - 5.0 + foot, 4.0 * pips, 3.4, pips, 0.0,
			Color("#ffd24a") if pips >= 2 or type == "hero" else Color("#f0d9a0"), 1.0 if type != "hero" else 2.0, 0.0, 0.0, 0.0)


func _bar(e: Entity, half: float, up: float, seg: float, off := Vector2.ZERO, was := Vector2.ZERO) -> void:
	var f := clampf(e.hp / e.maxHp, 0.0, 1.0)
	var col := Color("#63d64f") if f > 0.6 else (Color("#f0c23c") if f > 0.3 else Color("#ea4a36"))
	_put_in(overs, e.prevX + was.x, e.prevY + was.y - up, e.x + off.x, e.y + off.y - up, half, 2.3, f, seg, col, 0.0, 0.0, 0.0, 0.0)


func _resource(e: Entity, t: float) -> void:
	var seen = _seen.get(e.id)
	if seen == null:
		seen = [e.amount, -99.0, _resource_look(e)]
		_seen[e.id] = seen
	elif seen[0] != e.amount:
		seen[0] = e.amount
		seen[1] = base + t
		if worked.size() < 24:
			worked.append([e.x, e.y, CHIPS.get(e.type, Color.WHITE)])
		if heard.size() < 12 and e.type in ["tree", "gold_mine"]:
			heard.append([e.x, e.y, e.type])
	var look: PackedFloat32Array = seen[2]
	var sprite := look[0]
	var x := e.x + look[2]
	var y := e.y + look[3]
	var scale := look[1]
	if e.type == "gold_mine":
		if e.amount < 260.0:
			sprite = SpriteArt.names["gold.low"]
	elif e.type == "berries":
		scale *= 0.75 + 0.25 * minf(1.0, e.amount / 100.0)
	_put(x, y, x, y, seen[1] - base, look[4], scale, 0.0, Color.WHITE, sprite,
		(Kind.TREE if e.type == "tree" else Kind.STATIC) | (F_MIRROR if look[5] > 0.0 else 0), 0.0, 0.0)
	if e.selected:
		_put_in(marks, e.x, e.y + 6.0, e.x, e.y + 6.0, e.radius + 7.0, (e.radius + 7.0) * 0.55, 0.0, 0.0, Color("#ffe26a"), Mark.SELECT, 0.0, 0.0, 0.0)


func _resource_look(e: Entity) -> PackedFloat32Array:
	var h := JS.u32(e.id * 2654435761)
	var r1 := float(h & 255) / 255.0
	var r2 := float((h >> 8) & 255) / 255.0
	var r3 := float((h >> 16) & 255) / 255.0
	if e.type == "tree":
		var list: Array = TREES[biome]
		# Neighbouring trees tend to be the same kind, so woods read as woods.
		var patch := int(absf(sin(floorf(e.x / 170.0) * 12.9898 + floorf(e.y / 170.0) * 78.233) * 43758.5453))
		var pick: String = list[(patch if r1 < 0.7 else h >> 5) % list.size()]
		return PackedFloat32Array([SpriteArt.names[pick], 0.84 + r2 * 0.42, (r1 - 0.5) * 17.0, 7.0 + (r3 - 0.5) * 13.0, r1 * 6.28, 1.0 if r3 > 0.5 else 0.0])
	if e.type == "gold_mine":
		return PackedFloat32Array([SpriteArt.names["gold.a" if r1 < 0.5 else "gold.b"], 1.0, 0.0, 12.0, 0.0, 1.0 if r3 > 0.5 else 0.0])
	return PackedFloat32Array([SpriteArt.names["berry.red" if r1 < 0.6 else "berry.blue"], 1.0, 0.0, 9.0, 0.0, 1.0 if r3 > 0.5 else 0.0])


func _building(e: Entity, t: float, now: float, world: World, viewTeam: int, hoveredId: int) -> void:
	var team := e.team
	var col: Color = _cols[team] if team >= 0 and team < _cols.size() else Color("#9a8f7a")
	var fac = _fac[team] if team >= 0 and team < _fac.size() else null
	var type := e.type
	var half := e.radius
	var flat := type == "farm" or type == "bridge"
	var small := half < 20.0
	var y := e.y + half * (1.0 if flat else (0.95 if small else 0.86))
	var sprite := SpriteArt.building(type, fac, e.id, _age[team] if team >= 0 and team < _age.size() else 0, e.gateOpen)
	var ghost := F_GHOST if team != viewTeam and not world.revealAll and world.fogAt(viewTeam, e.x, e.y) != World.FOG_VISIBLE else 0
	var hurt := 1.0 - e.hp / e.maxHp
	if type == "farm":
		# The crop follows the work: tilled, growing, ripe, stubble.
		if e.buildState != T.BuildState.Done or not (team != viewTeam or world.farmWorked(e)):
			sprite = SpriteArt.names["farm.0"]
		else:
			sprite = SpriteArt.names["farm.%d" % [1, 2, 2, 3][int(now / 22.0 + e.id * 0.7) % 4]]
	if e.buildState != T.BuildState.Done:
		var p := clampf(e.buildProgress, 0.0, 1.0) if e.buildState == T.BuildState.UnderConstruction else 0.0
		if flat:
			col.a = 0.3 + 0.7 * p
			_put(e.x, y, e.x, y, 0.0, 0.0, 1.0, 0.0, col, sprite, Kind.STATIC | ghost, 0.0, 0.0)
		else:
			var k := half / 48.0
			if not small:
				_put(e.x, y + 4.0 * k, e.x, y + 4.0 * k, 0.0, 0.0, k, 0.0, Color.WHITE, SpriteArt.names["site.pad"], Kind.STATIC | ghost, 0.0, 0.0)
			# What it will be, faintly, and the part already built rising out of it.
			var hint := col
			hint.a = 0.22 * (1.0 - p)
			_put(e.x, y, e.x, y, 0.0, 0.0, 1.0, 0.0, hint, sprite, Kind.STATIC | ghost, 0.0, 0.0)
			if p > 0.0:
				_put(e.x, y, e.x, y, 0.0, 0.0, 1.0, p, col, sprite, Kind.RISING | ghost, e.hitFlash, 0.0)
				if not small:
					_put(e.x, y, e.x, y, 0.0, 0.0, k * 0.96, p, Color(1, 1, 1, clampf((1.0 - p) * 4.0, 0.0, 0.95)), SpriteArt.names["site.frame"], Kind.SCAFFOLD | ghost, 0.0, 0.0)
	else:
		var kind := Kind.STATIC if flat else Kind.BUILDING
		_put(e.x, y, e.x, y, 0.0, float(e.id % 53), 1.0, hurt, col, sprite, kind | ghost, e.hitFlash * 0.6, 0.0)
		if ghost == 0:
			if type == "watchfire":
				_put(e.x, y - half * 0.7, e.x, y - half * 0.7, 0.0, e.id % 17, 0.85, 0.0, Color.WHITE, SpriteArt.names["fx.flame1"], Kind.FLAME, 0.0, 0.0)
			elif hurt > 0.5 and not flat:
				# It burns where it has been broken into, worse as it gets worse.
				var r := SpriteArt.rect[sprite].size / SpriteArt.ppu[sprite]
				for i in 1 + int((hurt - 0.5) * (4.0 if small else 11.0)):
					var h := JS.u32((e.id * 31 + i) * 2654435761)
					var fx := e.x + (float(h & 255) / 255.0 - 0.5) * r.x * 0.62
					var fy := y - r.y * (0.12 + float((h >> 9) & 255) / 255.0 * 0.45)
					_put(fx, fy, fx, fy, 0.0, float(h >> 20 & 31), 0.55 + hurt * 0.6, 0.0, Color.WHITE, SpriteArt.names["fx.flame1"], Kind.FLAME, 0.0, 0.0)
	if not flat and not small:
		_put_in(marks, e.x, e.y + half * 0.35, e.x, e.y + half * 0.35, half * 1.3, half * 0.72, 0.0, 0.0, Color(0, 0, 0, 0.5), Mark.PAD, 0.0, 0.0, 0.0)
	if e.selected:
		var sc := Color("#8dff7a") if team == viewTeam else Color("#ffe26a")
		_put_in(marks, e.x, e.y, e.x, e.y, half + 6.0, half + 6.0, 0.0, 0.0, sc, Mark.SELECT_BUILDING, 0.0, 0.0, 0.0)
	var up := SpriteArt.rect[sprite].size.y / SpriteArt.ppu[sprite] - (y - e.y) + 4.0
	if e.buildState != T.BuildState.Done:
		if e.buildState == T.BuildState.UnderConstruction and team == viewTeam:
			_put_in(overs, e.x, e.y - up, e.x, e.y - up, half * 0.7, 2.6, clampf(e.buildProgress, 0.0, 1.0), 0.0, Color("#f2c14e"), 0.0, 0.0, 0.0, 0.0)
	elif e.selected or e.id == hoveredId or (e.hp < e.maxHp and now - e.lastDamageTime < 6.0):
		_bar(e, maxf(14.0, half * 0.72), up, 0.0 if small else 8.0)


func _shot(e: Entity, t: float) -> void:
	var src := e.projArmorClassBonusFrom
	var name := "shot.arrow"
	var scale := 1.0
	var arc := 16.0
	var spin := 0.0
	match src:
		"catapult", "trebuchet":
			name = "shot.boulder"
			arc = 62.0
			spin = 7.0
			scale = 1.35 if src == "trebuchet" else 1.0
		"bombard", "great_bombard":
			name = "shot.cannonball"
			arc = 14.0
			spin = 4.0
			scale = 1.3 if src == "great_bombard" else 1.0
		"javelin": name = "shot.javelin"
		"crossbow": name = "shot.bolt"
		"handcannon":
			name = "shot.lead"
			arc = 3.0
		"skirmisher": name = "shot.stone"
		"battlemage":
			name = "shot.lightning"
			arc = 6.0
			spin = 11.0
		"pulse_trooper", "skimmer":
			name = "shot.plasma"
			arc = 3.0
		"tower": name = "shot.firearrow"
	# The painted shot is centred, not standing: lift it to chest height.
	_put(e.prevX, e.prevY, e.x, e.y, t - e.projElapsed, maxf(0.05, e.projDuration), scale, e.facing, Color.WHITE,
		SpriteArt.names[name], Kind.SHOT, arc, spin)


# ------------------------------------------------------------- per frame --

## Point the shaders at this frame's camera and moment.
func frame(simTime: float, alpha: float, zoom: float, ox: float, oy: float, sun: Vector3, clock: float) -> void:
	var cam := Vector3(zoom, ox, oy)
	var now := simTime - base + (alpha - 1.0) * float(C.SIM_DT)
	for l: Layer in [marks, sprites, overs]:
		for m in l.mats:
			m.set_shader_parameter("cam", cam)
			m.set_shader_parameter("tween", alpha)
			m.set_shader_parameter("now", now)
			m.set_shader_parameter("clock", clock)
	sprites.mats[0].set_shader_parameter("sun", sun)


# --------------------------------------------------------------- shaders --

const HEAD := """
uniform vec3 cam = vec3(1.0, 0.0, 0.0); // zoom, then where world (0,0) is on screen
uniform float tween = 1.0;
uniform float now = 0.0;
uniform float clock = 0.0;
varying vec4 tint;
varying vec2 uv;
varying flat vec4 info;
varying flat vec4 data;
void unpack(mat4 m, out vec2 p, out vec4 d) {
	p = mix(vec2(m[0].x, m[1].x), vec2(m[2].x, m[3].x), tween);
	d = vec4(m[0].y, m[1].y, m[2].y, m[3].y);
}
"""

const SPRITES := """
uniform sampler2D atlas : filter_linear_mipmap, repeat_disable;
uniform sampler2D cloth : filter_linear_mipmap, repeat_disable;
uniform sampler2D sprite_table : filter_nearest, repeat_disable;
uniform vec3 sun = vec3(0.6, -0.3, 0.3); // where a shadow falls per unit of height, and how dark
varying flat vec4 rect;
varying float height;

vec2 rot(vec2 v, float a) { float c = cos(a), s = sin(a); return vec2(v.x * c - v.y * s, v.x * s + v.y * c); }

void vertex() {
	vec2 p; vec4 d;
	unpack(MODEL_MATRIX, p, d);
	int flags = int(INSTANCE_CUSTOM.y + 0.5);
	int kind = flags & 15;
	int sprite = int(INSTANCE_CUSTOM.x + 0.5);
	float flip = (flags & 16) != 0 ? -1.0 : 1.0;
	vec2 q = VERTEX;             // corner, 0..1
	vec2 push = vec2(0.0);       // a shift in world units
	float lean = 0.0, squash = 1.0, wide = 1.0;
	float lift = 0.0;
	if (kind == 1) {
		bool back = sprite % 8 >= 4;
		float since = now - d.x;
		float dur = max(d.w, 0.12);
		bool mounted = (flags & 512) != 0;
		bool hover = (flags & 256) != 0;
		if ((flags & 64) != 0) { // at work: swing, and swing again
			float w = fract(now * 1.15 + d.y);
			if (w < 0.38) { sprite += 3; lean = -0.10 * sin(w / 0.38 * PI); }
		} else if (since >= 0.0 && since < dur) {
			// A blow: a snap forward, a slower recovery.
			float k = since / dur;
			float hit = k < 0.28 ? k / 0.28 : 1.0 - (k - 0.28) / 0.72;
			hit = hit * hit * (3.0 - 2.0 * hit);
			sprite += 3;
			push = vec2(flip * 5.0, back ? -2.6 : 2.6) * hit * INSTANCE_CUSTOM.w;
			lean = 0.10 * hit * INSTANCE_CUSTOM.w;
			wide = 1.0 + 0.05 * hit;
		} else if ((flags & 128) != 0) {
			float rate = mounted ? 2.7 : 2.3;
			float phase = now * rate + d.y;
			float step = abs(sin(phase * PI));
			if (INSTANCE_CUSTOM.w > 0.5) {
				if (!hover) sprite += fract(phase * 0.5) < 0.5 ? 1 : 2;
				lift = step * (mounted ? 3.0 : 1.9);
				lean = (mounted ? 0.055 : 0.035) * sin(phase * PI) + 0.03;
				squash = 1.0 + 0.03 * (step - 0.5);
			} else {
				sprite += fract(phase * 0.6) < 0.5 ? 1 : 0;
				lift = step * 0.5;
			}
		} else if (INSTANCE_CUSTOM.w > 0.5) {
			squash = 1.0 + 0.014 * sin(now * 2.1 + d.y * 7.0);
		}
		if (hover) lift += 3.0 + 1.6 * sin(now * 2.6 + d.y * 5.0);
	} else if (kind == 7) {
		sprite += int(mod(clock * 9.0 + d.y, 3.0));
		squash = 1.0 + 0.10 * sin(clock * 13.0 + d.y * 3.0);
	}
	vec4 a = texelFetch(sprite_table, ivec2(0, sprite), 0);
	vec4 b = texelFetch(sprite_table, ivec2(1, sprite), 0);
	vec2 size = b.xy * d.z;
	vec2 local = (q - b.zw) * size; // feet at the origin, y up is negative
	height = -local.y;
	if (kind == 2) {
		// Trees lean with a wind that rolls across the map, and shake when struck.
		float up = clamp(height / 44.0, 0.0, 1.3);
		float gust = sin(clock * 0.9 + p.x * 0.011 + p.y * 0.007) * 0.6 + sin(clock * 2.3 + d.y + p.x * 0.03) * 0.4;
		float hurt = now - d.x;
		float shake = hurt >= 0.0 && hurt < 0.45 ? sin(hurt * 46.0) * (1.0 - hurt / 0.45) * 2.4 : 0.0;
		local.x += up * up * (gust * 1.7 + 0.8 + shake);
	} else if (kind == 6) {
		// A shot flies its arc, nose along it.
		float k = clamp((now - d.x) / d.y, 0.0, 1.0);
		float arc = INSTANCE_CUSTOM.z;
		lift = 15.0 * (1.0 - k * 0.55) + sin(k * PI) * arc;
		vec2 dir = vec2(cos(d.w), sin(d.w));
		float slope = cos(k * PI) * PI * arc / max(d.y * 330.0, 40.0);
		float ang = INSTANCE_CUSTOM.w > 0.0 ? now * INSTANCE_CUSTOM.w : atan(dir.y - slope, dir.x);
		local = rot((q - vec2(0.5)) * size, ang);
		height = -local.y * 0.2;
	}
	local.x *= flip * wide;
	local.y *= squash;
	if (lean != 0.0) local = rot(local, lean * flip);
	vec2 world;
#ifdef SHADOW
	float h = -local.y;
	if (kind == 6) {
		world = p + vec2(local.x, local.y * 0.45) + sun.xy * lift * 0.5;
	} else if (kind == 3 || kind == 4) {
		// A building's shadow starts from the middle of its plot.
		h = max(h - size.x * 0.24, 0.0);
		world = p + vec2(local.x * 0.96, -size.x * 0.24) + sun.xy * h;
	} else {
		world = p + push + vec2(local.x, 0.0) + sun.xy * (h + lift * 0.6);
	}
#else
	world = p + push + local - vec2(0.0, lift);
#endif
	VERTEX = world * cam.x + cam.yz;
	rect = a;
	uv = a.xy + q * a.zw;
	tint = COLOR;
	info = vec4(float(kind), kind == 6 ? 0.0 : INSTANCE_CUSTOM.z, d.w, (flags & 32) != 0 ? 1.0 : 0.0);
	data = vec4(q, b.w, size.y);
	UV = q;
}

void fragment() {
	int kind = int(info.x + 0.5);
	vec4 s = texture(atlas, uv, -0.6);
#ifdef SHADOW
	float on = kind == 0 && tint.a < 0.99 ? 0.0 : 1.0;
	if (kind == 5 || kind == 7) on = 0.0;
	if (kind == 4 && 1.0 - UV.y > info.z * 1.03) on = 0.0;
	float k = s.a * sun.z * on * tint.a * (1.0 - 0.5 * info.w);
	COLOR = vec4(vec3(0.03, 0.05, 0.11) * k, k);
#else
	vec2 c = texture(cloth, uv, -0.6).ra;
	vec3 rgb = s.rgb * max(s.a - c.y, 0.0) + tint.rgb * min(c.x * 1.3, 1.25) * c.y;
	float a = s.a;
	if (kind == 4) { // rising: cut off above the course being laid
		float line = info.z * 1.03;
		float h = 1.0 - UV.y;
		if (h > line) { rgb = vec3(0.0); a = 0.0; }
		else if (line - h < 0.02 && info.z < 0.99) rgb = mix(rgb, vec3(1.0, 0.85, 0.5) * a, 0.6);
	} else if (kind == 5) {
		float h = 1.0 - UV.y;
		a *= 1.0 - smoothstep(info.z + 0.25, info.z + 0.4, h);
		rgb *= a / max(s.a, 0.001);
	} else if (kind == 3) {
		// Battle damage: soot creeping up from the ground.
		float soot = smoothstep(0.25, 1.0, info.z) * (0.55 + 0.45 * UV.y);
		rgb = mix(rgb, vec3(dot(rgb, vec3(0.3, 0.5, 0.2))) * vec3(0.42, 0.36, 0.33), soot * 0.75);
	}
	rgb = mix(rgb, vec3(1.0, 0.97, 0.9) * a, clamp(info.y, 0.0, 1.0) * 0.7);
	if (info.w > 0.5) { // remembered, not seen
		rgb = mix(rgb, vec3(dot(rgb, vec3(0.33))) * vec3(0.8, 0.86, 1.0), 0.65);
		rgb *= 0.72; a *= 0.72;
	}
	COLOR = vec4(rgb, a) * tint.a;
#endif
}
"""

const MARKS := """
void vertex() {
	vec2 p; vec4 d;
	unpack(MODEL_MATRIX, p, d);
	vec2 q = VERTEX * 2.0 - 1.0;
	float pad = 1.35;
	UV = q * pad;
	VERTEX = (p + q * d.xy * pad) * cam.x + cam.yz;
	tint = COLOR;
	info = INSTANCE_CUSTOM;
	data = vec4(d.xy * cam.x, d.z, 0.0);
}
void fragment() {
	int k = int(info.x + 0.5);
	float r = length(UV);
	float px = 1.4 / max(data.x, 1.0); // about a pixel, in ring radii
	vec4 o = vec4(0.0);
	if (k == 0) {
		// Contact shadow, and a thin ring in the team's colour.
		float sh = (1.0 - smoothstep(0.2, 1.05, r)) * 0.5;
		float ring = 1.0 - smoothstep(0.075, 0.075 + px * 1.6, abs(r - 0.96));
		float disc = (1.0 - smoothstep(0.9, 1.0, r)) * 0.26;
		vec3 c = tint.rgb;
		o = vec4(vec3(0.03, 0.04, 0.06) * sh, sh);
		o = vec4(c * disc, disc) + o * (1.0 - disc);
		float a = ring * 0.85;
		o = vec4(mix(c, vec3(1.0), 0.12) * a, a) + o * (1.0 - a);
	} else if (k == 1) {
		float breathe = 0.02 * sin(clock * 5.0);
		float ring = 1.0 - smoothstep(0.055, 0.055 + px * 1.8, abs(r - 1.0 - breathe));
		float glow = exp(-pow((r - 1.0) * 7.0, 2.0)) * 0.35;
		float a = clamp(ring * 0.95 + glow, 0.0, 1.0);
		o = vec4(tint.rgb * a, a * mix(0.55, 1.0, ring));
	} else if (k == 2) {
		// Corner brackets round a building's plot.
		vec2 v = abs(UV);
		float edge = max(v.x, v.y);
		float w = max(2.2 / max(data.x, 1.0), 0.02);
		float line = 1.0 - smoothstep(w, w * 1.7, abs(edge - 1.0));
		float corner = step(0.66, min(v.x, v.y));
		float glow = exp(-pow((edge - 1.0) * 16.0, 2.0)) * 0.22;
		float a = clamp(line * corner + glow, 0.0, 1.0);
		o = vec4(tint.rgb * a, a);
	} else if (k == 3) {
		float pulse = 0.7 + 0.3 * sin(clock * 4.0 + data.z);
		float glow = (1.0 - smoothstep(0.1, 1.15, r));
		float ring = 1.0 - smoothstep(0.03, 0.03 + px * 2.0, abs(r - 0.95));
		float a = (glow * 0.5 + ring * 0.6) * pulse * tint.a;
		o = vec4(tint.rgb * a, a * 0.55);
	} else if (k == 5) {
		// A zone: dashes marching round its edge, a faint fill.
		float w = max(1.5 / max(data.x, 1.0), 0.006);
		float n = floor(data.x / cam.x * 0.35);
		float dash = smoothstep(0.42, 0.5, abs(fract(atan(UV.y, UV.x) / TAU * n + clock * 0.4) - 0.5) * 2.0);
		float line = (1.0 - smoothstep(w, w * 1.8, abs(r - 1.0))) * dash * 0.75;
		float fill = (1.0 - smoothstep(0.98, 1.0, r)) * (0.03 + 0.10 * r * r);
		float a = clamp(line + fill, 0.0, 1.0);
		o = vec4(tint.rgb * a, a);
	} else {
		float sh = (1.0 - smoothstep(0.55, 1.15, r)) * tint.a;
		o = vec4(vec3(0.03, 0.04, 0.05) * sh, sh);
	}
	COLOR = o;
}
"""

const OVERS := """
void vertex() {
	vec2 p; vec4 d;
	unpack(MODEL_MATRIX, p, d);
	vec2 q = VERTEX * 2.0 - 1.0;
	int k = int(INSTANCE_CUSTOM.x + 0.5);
	// Bars keep a readable thickness however far out the camera is.
	vec2 half_px = d.xy * cam.x;
	if (k == 0) half_px = vec2(max(half_px.x, 9.0), clamp(half_px.y, 2.2, 5.0));
	vec2 pad = half_px + vec2(2.0);
	UV = q * pad;
	VERTEX = floor(p * cam.x + cam.yz) + q * pad;
	tint = COLOR;
	info = INSTANCE_CUSTOM;
	data = vec4(half_px, d.zw);
}
float box(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
void fragment() {
	int k = int(info.x + 0.5);
	vec4 o = vec4(0.0);
	if (k == 0) {
		float d = box(UV, data.xy + 1.0, 2.0);
		float a = (1.0 - smoothstep(-0.5, 0.7, d)) * 0.82;
		o = vec4(vec3(0.05, 0.045, 0.04) * a, a);
		float inner = 1.0 - smoothstep(-0.6, 0.4, box(UV, data.xy, 1.2));
		float at = (UV.x + data.x) / (2.0 * data.x);
		vec3 c = tint.rgb * (UV.y < 0.0 ? 1.18 : 0.86);
		if (data.w > 0.0) c *= fract(at * data.w) < 0.06 ? 0.55 : 1.0;
		float on = inner * step(at, data.z);
		o = mix(o, vec4(c, 1.0), on);
	} else {
		// Rank chevrons (or a champion's stars), side by side.
		float n = data.z;
		float cell = data.x * 2.0 / n;
		float x = UV.x + data.x;
		vec2 v = vec2(mod(x, cell) - cell * 0.5, UV.y);
		float s = min(cell, data.y * 2.0) * 0.42;
		float dist = k == 1 ? abs(v.y + s * 0.4 - abs(v.x) * 0.75) - s * 0.22 : length(v) - s * 0.62;
		if (k == 1) dist = max(dist, abs(v.x) - s);
		if (x < 0.0 || x > data.x * 2.0) dist = 9.0;
		float dark = (1.0 - smoothstep(0.8, 1.9, dist)) * 0.75;
		float on = 1.0 - smoothstep(-0.4, 0.6, dist);
		o = vec4(vec3(0.06, 0.05, 0.03) * dark, dark);
		o = mix(o, vec4(tint.rgb, 1.0), on);
	}
	COLOR = o;
}
"""
