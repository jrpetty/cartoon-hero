## The interface's frames — panels, buttons, slots — as nine-patches from one
## sheet (assets/art/skin.png, made by tools/bake_skin.mjs). Godot-only: the TS
## build strokes the same frames as canvas paths. One textured command each
## instead of six filled and stroked paths, so they also cost a sixth as much.
class_name Frames
extends RefCounted

enum { PANEL, PANEL_LIGHT, BUTTON, BUTTON_HOVER, BUTTON_DOWN, ACCENT, ACCENT_HOVER, ACCENT_DOWN,
	DANGER, DANGER_HOVER, DANGER_DOWN, DISABLED, SLOT, TIP, FRAME, BAR }

const CELL := 160.0  ## one frame's cell in the sheet, in pixels
const PAD := 14.0  ## room round the frame in its cell, for shadow and glow
const MARGIN := 58.0  ## how much of the cell's edge never stretches
const PER_UNIT := 3.0  ## sheet pixels per interface unit

static var tex: ImageTexture = null
static var glowTex: ImageTexture = null  ## a soft round spot
static var ringTex: ImageTexture = null  ## a thin round ring


static func ensure() -> void:
	if tex != null:
		return
	var im := Image.new()
	im.load_png_from_buffer(FileAccess.get_file_as_bytes("res://assets/art/skin.png"))
	im.generate_mipmaps()
	tex = ImageTexture.create_from_image(im)
	var g := Image.create(64, 64, false, Image.FORMAT_LA8)
	for y in 64:
		for x in 64:
			var d := Vector2(x - 31.5, y - 31.5).length() / 31.5
			g.set_pixel(x, y, Color(1, 1, 1, pow(clampf(1.0 - d, 0, 1), 1.35)))
	g.generate_mipmaps()
	glowTex = ImageTexture.create_from_image(g)
	var r := Image.create(128, 128, false, Image.FORMAT_LA8)
	for y in 128:
		for x in 128:
			var d := Vector2(x - 63.5, y - 63.5).length()
			r.set_pixel(x, y, Color(1, 1, 1, clampf(3.4 - absf(d - 57.0), 0, 1)))
	r.generate_mipmaps()
	ringTex = ImageTexture.create_from_image(r)


static func free_all() -> void:
	tex = null
	glowTex = null
	ringTex = null


## Draw frame `kind` over the rect. Small rects get proportionally finer
## corners. `size` scales the whole frame's line weight.
static func draw(ctx: Ctx, kind: int, x: float, y: float, w: float, h: float, alpha: float = 1.0, size: float = 1.0) -> void:
	if w <= 0 or h <= 0:
		return
	ensure()
	var corner := MARGIN - PAD
	var k := minf(size / PER_UNIT, minf(w, h) / (2.0 * corner))
	var src := Rect2((kind % 8) * CELL, (kind / 8) * CELL, CELL, CELL)
	var m := Vector4(MARGIN, MARGIN, MARGIN, MARGIN)
	var at := Rect2(x - PAD * k, y - PAD * k, w + PAD * 2 * k, h + PAD * 2 * k)
	if kind == BAR:  # runs edge to edge
		src = Rect2(src.position + Vector2(20, 0), Vector2(120, CELL))
		m = Vector4(2, 40, 2, 40)
		at = Rect2(x, y - PAD * k, w, h + PAD * 2 * k)
	ctx.nine(tex.get_rid(), src, at, m, k, Color(1, 1, 1, alpha))


## A soft pool of colour (light, or shadow when it is black), `rx`×`ry` to
## where it has faded out.
static func glow(ctx: Ctx, x: float, y: float, rx: float, ry: float, color: Color) -> void:
	ensure()
	ctx.blit(glowTex.get_rid(), Rect2(0, 0, 64, 64), Rect2(x - rx, y - ry, rx * 2, ry * 2), color)


## A ring lying on the ground.
static func ring(ctx: Ctx, x: float, y: float, rx: float, ry: float, color: Color) -> void:
	ensure()
	var k := 64.0 / 57.0
	ctx.blit(ringTex.get_rid(), Rect2(0, 0, 128, 128), Rect2(x - rx * k, y - ry * k, rx * k * 2, ry * k * 2), color)
