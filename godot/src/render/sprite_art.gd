## The painted art: one atlas of every figure, building, tree and effect, made
## by tools/bake_art.mjs, and how the game's types map onto it.
##
## Godot-only. The world draws it through WorldSprites (instanced, animated in
## a shader); menus and the Warband board draw single sprites with `draw`.
##
## A figure is two pictures: `atlas` holds it with its team cloth left grey,
## and `cloth` holds just the cloth (brightness, and how much of the pixel is
## cloth), to be tinted in the team's colour and laid over it.
class_name SpriteArt
extends RefCounted

const DIR := "res://assets/art/"
## How much brighter than its painted brightness the team colour is laid on.
const CLOTH_GAIN := 1.3
const GROUNDS := ["grass", "forest", "dirt", "sand", "dry", "rock", "snow", "marsh", "hill"]

static var loaded := false
static var atlas: ImageTexture = null
static var cloth: ImageTexture = null
static var ui: ImageTexture = null
static var painting: ImageTexture = null  ## the menu's backdrop
const MASK := 4
static var mask: Image  ## the figures' outlines (see `covers`)
static var maps: ImageTexture  ## the battlefields from above, for the skirmish cards
static var table: ImageTexture = null  ## the sprite table, for shaders
static var grounds: Texture2DArray = null
static var _groundTex := {}  ## one kind of ground as a picture of its own
static var sets := {}  ## unit look → first of its 8 sprites (front ×4, back ×4)
static var names := {}  ## other sprites by name
static var uiRects := {}  ## icon name → Rect2 in `ui`
static var rect: Array[Rect2] = []  ## sprite → place in the atlas
static var foot: PackedVector2Array  ## sprite → its feet, in its own pixels
static var ppu: PackedFloat32Array  ## sprite → pixels per world unit
static var _task := -1
static var _img := {}

## Unit types with a look of their own, the same in every faction.
const OWN := {
	"shieldbearer": "shieldbearer", "berserker": "berserker", "longbow": "yeoman", "yeoman": "yeoman",
	"cataphract": "cataphract", "battlemage": "battlemage", "bombard": "bombard", "catapult": "catapult",
	"ram": "ram", "trade_cart": "trade_cart", "hero": "hero", "trebuchet": "trebuchet", "sworn_blade": "sworn_blade",
	"lancer": "lancer", "ranger": "ranger", "halberdier": "halberdier", "great_bombard": "great_bombard",
	"royal_guard": "royal_guard", "legionary": "legion.militia", "samurai": "samurai2", "horse_archer": "horse_archer",
	"pulse_trooper": "ascendancy.crossbow", "skimmer": "ascendancy.horseman",
}
## Larger-than-life figures.
const SCALE := {"hero": 1.18, "king": 1.12, "royal_guard": 1.06, "great_bombard": 1.08}


## Start reading the art on a worker thread (the game calls it as it starts).
static func begin_load() -> void:
	if loaded or _task >= 0:
		return
	_task = WorkerThreadPool.add_task(_read)


static func _read() -> void:
	for n in ["atlas", "cloth", "ui", "menu", "maps"]:
		var im := Image.new()
		im.load_webp_from_buffer(FileAccess.get_file_as_bytes(DIR + n + ".webp"))
		im.convert(Image.FORMAT_LA8 if n == "cloth" else (Image.FORMAT_RGB8 if n == "menu" or n == "maps" else Image.FORMAT_RGBA8))
		if n == "atlas":  # who is where, for the pointer: a quarter the size, alpha only
			mask = im.duplicate()
			mask.resize(im.get_width() / MASK, im.get_height() / MASK, Image.INTERPOLATE_NEAREST)
			mask.convert(Image.FORMAT_LA8)
		im.generate_mipmaps()
		_img[n] = im
	var g: Array[Image] = []
	for n in GROUNDS:
		var im := Image.new()
		im.load_webp_from_buffer(FileAccess.get_file_as_bytes(DIR + "ground_%s.webp" % n))
		im.convert(Image.FORMAT_RGB8)
		im.generate_mipmaps()
		g.append(im)
	_img["grounds"] = g
	_img["json"] = JSON.parse_string(FileAccess.get_file_as_string(DIR + "atlas.json"))


## Wait for the art and put it on the GPU. Safe to call any number of times.
static func ensure() -> void:
	if loaded:
		return
	begin_load()
	WorkerThreadPool.wait_for_task_completion(_task)
	_task = -1
	atlas = ImageTexture.create_from_image(_img.atlas)
	cloth = ImageTexture.create_from_image(_img.cloth)
	ui = ImageTexture.create_from_image(_img.ui)
	painting = ImageTexture.create_from_image(_img.menu)
	maps = ImageTexture.create_from_image(_img.maps)
	grounds = Texture2DArray.new()
	grounds.create_from_images(_img.grounds)
	var j: Dictionary = _img.json
	for k in j.sets:
		sets[k] = int(j.sets[k])
	for k in j.names:
		names[k] = int(j.names[k])
	for k in j.ui:
		var r: Array = j.ui[k]
		uiRects[k] = Rect2(r[0], r[1], r[2], r[3])
	var list: Array = j.sprites
	var data := PackedFloat32Array()
	for s in list:
		rect.append(Rect2(s[0], s[1], s[2], s[3]))
		foot.append(Vector2(s[4], s[5]))
		ppu.append(s[6])
		data.append_array([s[0] / j.w, s[1] / j.h, s[2] / j.w, s[3] / j.h,
			s[2] / s[6], s[3] / s[6], s[4] / s[2], s[5] / s[3]])
	table = ImageTexture.create_from_image(
		Image.create_from_data(2, list.size(), false, Image.FORMAT_RGBAF, data.to_byte_array()))
	_img.clear()
	loaded = true


## A kind of ground as an ordinary tiling picture (the Warband board's floor).
static func groundTex(kind: String) -> ImageTexture:
	ensure()
	if not _groundTex.has(kind):
		var im := grounds.get_layer_data(GROUNDS.find(kind))
		if im == null:  # no graphics card to read it back from (headless)
			im = Image.create(8, 8, false, Image.FORMAT_RGB8)
		_groundTex[kind] = ImageTexture.create_from_image(im)
	return _groundTex[kind]


## Forget everything (the game calls it on the way out).
static func free_all() -> void:
	if _task >= 0:
		WorkerThreadPool.wait_for_task_completion(_task)
		_task = -1
	_img.clear()
	atlas = null
	cloth = null
	ui = null
	painting = null
	maps = null
	mask = null
	table = null
	grounds = null
	_groundTex.clear()
	loaded = false
	sets.clear()
	names.clear()
	uiRects.clear()
	rect.clear()
	foot.clear()
	ppu.clear()


## The first of a unit's eight sprites: front idle, walk A, walk B, attack,
## then the same four from behind.
static func unit(type: String, faction) -> int:
	if not loaded:
		ensure()
	if OWN.has(type):
		return sets[OWN[type]]
	var f: String = faction if faction is String and sets.has("%s.%s" % [faction, type]) else "kingdom"
	return sets.get("%s.%s" % [f, type], sets["kingdom.militia"])


## A finished building's sprite. `age` is its realm's age, `seed` varies houses.
static func building(type: String, faction, seed: int = 0, age: int = 0, open: bool = false) -> int:
	if not loaded:
		ensure()
	var f: String = faction if faction is String and names.has("b.%s.house" % faction) else "kingdom"
	match type:
		"house": return names["b.%s.%s" % [f, ["house", "house2", "house3"][seed % 3]]]
		"town_center": return names["b.%s.%s" % [f, "town_center2" if age >= 3 else "town_center"]]
		"stone_wall": return names["b.%s.wall" % f]
		"gate": return names["b.%s.%s" % [f, "gate_open" if open else "gate"]]
		"palisade": return names["wall.palisade"]
		"bridge": return names["bridge"]
		"farm": return names["farm.1"]
		"watchfire": return names["fire.camp"]
	return names.get("b.%s.%s" % [f, type], names["b.%s.house" % f])


## Draw one sprite with its feet at (x, y), `scale` screen units per world unit.
static func draw(ctx: Ctx, i: int, x: float, y: float, scale: float, team: Color, flip: bool = false, alpha: float = 1.0) -> void:
	ensure()
	var r := rect[i]
	var k := scale / ppu[i]
	var at := Rect2(-foot[i].x * k, -foot[i].y * k, r.size.x * k, r.size.y * k)
	ctx.save()
	ctx.translate(x, y)
	if flip:
		ctx.scale(-1, 1)
	ctx.blit(atlas.get_rid(), r, at, Color(1, 1, 1, alpha))
	ctx.blit(cloth.get_rid(), r, at, Color(team.r * CLOTH_GAIN, team.g * CLOTH_GAIN, team.b * CLOTH_GAIN, alpha))
	ctx.restore()


## A sprite as a picture in a box: the whole of it, or with `bust` its upper
## part, larger (how a figure looks at you from a button).
static func picture(ctx: Ctx, i: int, box: Rect2, team: Color, alpha: float = 1.0, bust: bool = false) -> void:
	ensure()
	var r := rect[i]
	if bust and r.size.y > r.size.x * 0.8:
		r.size.y *= clampf(1.15 - 0.36 * r.size.y / r.size.x, 0.6, 1.0)
	var k := minf(box.size.x / r.size.x, box.size.y / r.size.y)
	var at := Rect2(box.position + Vector2((box.size.x - r.size.x * k) / 2.0, box.size.y - r.size.y * k), r.size * k)
	ctx.blit(atlas.get_rid(), r, at, Color(1, 1, 1, alpha))
	ctx.blit(cloth.get_rid(), r, at, Color(team.r * CLOTH_GAIN, team.g * CLOTH_GAIN, team.b * CLOTH_GAIN, alpha))


## Is the point (dx, dy) world units from sprite `i`'s foot, drawn at `scale`,
## on the figure itself rather than the empty paper around it?
static func covers(i: int, dx: float, dy: float, scale: float, mirror: bool) -> bool:
	var k := ppu[i] / scale
	var r := rect[i]
	var x := foot[i].x + (-dx if mirror else dx) * k
	var y := foot[i].y + dy * k
	if x < 0.0 or y < 0.0 or x >= r.size.x or y >= r.size.y:
		return false
	return mask.get_pixel(int((r.position.x + x) / MASK), int((r.position.y + y) / MASK)).a > 0.35


## A battlefield from above (tools/bake_maps.py): `i` counts along
## MapGen.PRESETS, and the one past the last stands for "Random".
static func mapPicture(ctx: Ctx, i: int, x: float, y: float, size: float) -> void:
	ensure()
	var n := maps.get_height()
	ctx.blit(maps.get_rid(), Rect2(i * n, 0, n, n), Rect2(x, y, size, size))


## Draw an interface picture (an icon, "emblem.<faction>", "commander.<id>").
## False when there is none by that name.
static func icon(ctx: Ctx, name: String, x: float, y: float, w: float, h: float, alpha: float = 1.0) -> bool:
	ensure()
	if not uiRects.has(name):
		return false
	ctx.blit(ui.get_rid(), uiRects[name], Rect2(x, y, w, h), Color(1, 1, 1, alpha))
	return true
