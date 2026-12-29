## ui/ui.ts — tiny immediate-mode canvas UI: panels, buttons, bars, tooltips —
## all drawn in the parchment-and-ink fantasy style so HUD and menus feel like
## one piece.
##
## Same API as the TS, on Ctx. The TS module's shared instance (`ui`) is
## `UI.ui`. A frame's input (TS `UIFrameInput`) is a Dictionary:
## {mx, my, clicked, rightClicked, alt?, leftHeld?, rightHeld?, ctrlHeld?,
## shiftHeld?, wheel?}. Widget options are Dictionaries too, with the TS
## option names.
class_name UI
extends RefCounted

static var _shared: UI = null

## The shared instance (TS: `export const ui = new UI()`).
static var ui: UI:
	get:
		if _shared == null:
			_shared = UI.new()
		return _shared

var ctx: Ctx
var mx := 0.0
var my := 0.0
var clicked := false  ## left release this frame
var rightClicked := false
var alt := false  ## Alt held this frame (used for minimap pings)
# Held state and the wheel, for screens that drag and zoom (the map editor).
var leftHeld := false
var rightHeld := false
var ctrlHeld := false
var shiftHeld := false
var wheel := 0.0  ## scroll delta this frame, 0 when still
## Set true by any widget that consumed the pointer this frame.
var pointerConsumed := false
var hoveredTooltip = null  ## {text: Array, x, y} or null
## Interface scale currently in force. 1 = canvas pixels.
var scale := 1.0
var scaleStack: Array = []
var scrollStack: Array = []
## Rects, in canvas pixels, that must act inside the DOM event rather than a
## frame later. Rebuilt every frame by whatever is drawn; read by the click
## handler between frames, so it always reflects what the player was looking
## at when they clicked. See engine/fullscreen.ts for why this exists.
var gestureZones: Array = []  ## of {id, x, y, w, h}


## Draw the next block of UI at `s`× size. Widgets lay out in a *smaller*
## space (pass W/s, H/s) and the transform blows them up, so a scaled HUD is
## genuinely larger rather than a stretched bitmap. Pointer coordinates are
## divided to match, which is what keeps hit-testing honest — every widget
## tests `ui.mx` against its own layout coordinates and neither knows nor
## cares that a transform is in force.
func pushScale(s: float) -> void:
	ctx.save()
	ctx.scale(s, s)
	scaleStack.append(scale)
	mx /= s
	my /= s
	scale = s


func popScale() -> void:
	var prev: float = scaleStack.pop_back() if not scaleStack.is_empty() else 1.0
	mx *= scale
	my *= scale
	scale = prev
	ctx.restore()


## Draw the next block of UI scrolled up by `dy` and clipped to `clip`
## ({x, y, w, h}).
##
## The same bargain as `pushScale`: the context is translated and the pointer
## is moved to match, so every widget keeps testing `ui.my` against its own
## layout coordinates and never learns a scroll is in force.
##
## A screen that lays its panels out by accumulating `y` downward has no idea
## how tall it will end up, and on a short window the things at the bottom
## simply leave the viewport — which is how the Skirmish setup screen ended up
## with its "To Battle!" button below the fold and unclickable.
func pushScroll(dy: float, clip = null) -> void:
	ctx.save()
	if clip != null:
		ctx.beginPath()
		ctx.rect(clip.x, clip.y, clip.w, clip.h)
		ctx.clip()
	ctx.translate(0, -dy)
	scrollStack.append(dy)
	my += dy


func popScroll() -> void:
	var dy: float = scrollStack.pop_back() if not scrollStack.is_empty() else 0.0
	my -= dy
	ctx.restore()


## A slim indicator that there is more above or below. Drawn outside the
## scrolled block, in screen coordinates.
func scrollbar(x: float, y: float, h: float, offset: float, contentH: float) -> void:
	if contentH <= h:
		return
	var frac := h / contentH
	var thumbH := maxf(24, h * frac)
	var t := y + (h - thumbH) * (offset / maxf(1, contentH - h))
	ctx.fillStyle = "rgba(255,255,255,0.06)"
	ctx.beginPath(); ctx.roundRect(x, y, 5, h, 2.5); ctx.fill()
	ctx.fillStyle = "rgba(255,233,176,0.45)"
	ctx.beginPath(); ctx.roundRect(x, t, 5, thumbH, 2.5); ctx.fill()


func begin(c: Ctx, input: Dictionary) -> void:
	ctx = c
	mx = float(input.get("mx", 0.0))
	my = float(input.get("my", 0.0))
	clicked = bool(input.get("clicked", false))
	rightClicked = bool(input.get("rightClicked", false))
	alt = bool(input.get("alt", false))
	leftHeld = bool(input.get("leftHeld", false))
	rightHeld = bool(input.get("rightHeld", false))
	ctrlHeld = bool(input.get("ctrlHeld", false))
	shiftHeld = bool(input.get("shiftHeld", false))
	wheel = float(input.get("wheel", 0.0))
	clock = float(input.get("clock", Time.get_ticks_usec() / 1e6))
	pointerConsumed = false
	hoveredTooltip = null
	scale = 1.0
	scaleStack.clear()
	scrollStack.clear()
	gestureZones.clear()
	_poked = 3 if clicked or rightClicked or wheel != 0.0 or leftHeld != _wasLeft else maxi(0, _poked - 1)
	_wasLeft = leftHeld


## Record that this layout rect should act on the raw click. Converted to
## canvas pixels through the live transform, so it stays exact under the UI
## scale slider and inside a scrolled panel without either knowing about it.
## A part of the interface that keeps what it drew and is only drawn again when
## something can have changed: the pointer is on it (or was a moment ago), a
## click landed anywhere, or `every` seconds went by. `draw` must read the
## canvas from `ctx` when it runs. (Godot-only; the TS redraws everything.)
class Part extends RefCounted:
	var ctx := LayerCtx.new()
	var item := RID()
	var at := -1000.0  ## when it was drawn, in seconds
	var live := false
	var xf := Transform2D()
	var alpha := 1.0
	var frame := -1
	var key: Variant = null
	var zones: Array = []  ## the gesture zones it registered


var clock := 0.0  ## seconds, for the parts' redraw timers
var _parts := {}
var _poked := 0  ## frames left in which every part is drawn, after a click
var _wasLeft := false


func part(id: String, x: float, y: float, w: float, h: float, every: float, draw: Callable) -> void:
	if not (ctx is LayerCtx) or ctx.measure_only:
		draw.call()
		return
	var p: Part = _parts.get(id)
	if p == null:
		p = Part.new()
		p.item = RenderingServer.canvas_item_create()
		_parts[id] = p
	var host: Ctx = ctx
	var xf := host.getTransform()
	var now := clock
	var frame := Engine.get_process_frames()
	var live := hit(x, y, w, h) or (leftHeld and p.live)
	if live or p.live or _poked > 0 or now - p.at >= every or p.frame != frame - 1 or p.xf != xf or p.alpha != host.globalAlpha:
		p.at = now
		p.xf = xf
		p.alpha = host.globalAlpha
		p.ctx.begin(p.item, host.canvas.width, host.canvas.height)
		p.ctx.setTransform(xf)
		p.ctx.globalAlpha = host.globalAlpha
		ctx = p.ctx
		var first := gestureZones.size()
		draw.call()
		p.zones = gestureZones.slice(first)
		ctx = host
	else:
		gestureZones.append_array(p.zones)
	p.live = live
	p.frame = frame
	(host as LayerCtx).external(p.item, Color.WHITE, true)


## A part that never reacts to the pointer: drawn again only when `key` (what
## it depends on) changes, or it was away.
func still(id: String, key: Variant, draw: Callable) -> void:
	if not (ctx is LayerCtx) or ctx.measure_only:
		draw.call()
		return
	var p: Part = _parts.get(id)
	if p == null:
		p = Part.new()
		p.item = RenderingServer.canvas_item_create()
		_parts[id] = p
	var host: Ctx = ctx
	var xf := host.getTransform()
	if p.key != key or p.xf != xf or p.at < 0.0:
		p.key = key
		p.at = clock
		p.xf = xf
		p.ctx.begin(p.item, host.canvas.width, host.canvas.height)
		p.ctx.setTransform(xf)
		ctx = p.ctx
		draw.call()
		ctx = host
	(host as LayerCtx).external(p.item, Color.WHITE, true)


## Draw every part afresh for a few frames (something they show has changed).
func poke() -> void:
	_poked = 3


func free_parts() -> void:
	for p: Part in _parts.values():
		p.ctx.reset()
		RenderingServer.free_rid(p.item)
	_parts.clear()


func registerGestureZone(id: String, x: float, y: float, w: float, h: float) -> void:
	var m := ctx.getTransform()
	var p0 := m * Vector2(x, y)
	var p1 := m * Vector2(x + w, y + h)
	gestureZones.append({
		"id": id, "x": minf(p0.x, p1.x), "y": minf(p0.y, p1.y), "w": absf(p1.x - p0.x), "h": absf(p1.y - p0.y),
	})


## Which gesture zone, if any, a raw canvas-space click landed in.
func gestureAt(x: float, y: float) -> Variant:
	# Last drawn wins, matching what is on top.
	for i in range(gestureZones.size() - 1, -1, -1):
		var z: Dictionary = gestureZones[i]
		if x >= z.x and x <= z.x + z.w and y >= z.y and y <= z.y + z.h:
			return z.id
	return null


func hit(x: float, y: float, w: float, h: float) -> bool:
	return mx >= x and mx <= x + w and my >= y and my <= y + h


## Mark a rect as consuming the pointer (e.g. HUD panels over the world).
func blockPointer(x: float, y: float, w: float, h: float) -> void:
	if hit(x, y, w, h):
		pointerConsumed = true


## A framed panel. Same parchment-and-gold as ever, with some depth: a soft
## shadow under it, a gradient that is a shade lighter at the top, a dark
## outer rim, and the gold line inset from it like a picture frame.
## opts: {light}
func panel(x: float, y: float, w: float, h: float, opts: Dictionary = {}) -> void:
	Frames.draw(ctx, Frames.PANEL_LIGHT if opts.get("light", false) else Frames.PANEL, x, y, w, h)
	blockPointer(x, y, w, h)


## A bar right across, like the one along the top of a match.
func strip(x: float, y: float, w: float, h: float) -> void:
	Frames.draw(ctx, Frames.BAR, x, y, w, h)
	blockPointer(x, y, w, h)


## Signs that are drawn as painted icons wherever they turn up in a text.
const ICONS := {"🍖": "food", "🪵": "wood", "🪙": "gold", "👥": "pop", "⚔": "attack", "🛡": "armor", "👟": "move"}
var _runs := {}  ## text with icons in it → its runs ([is an icon, what]), or null


## `s` split where its icons are; null when it has none.
func _split(s: String):
	if _runs.has(s):
		return _runs[s]
	var out = null
	var from := 0
	for i in s.length():
		if s.unicode_at(i) < 0x2694 or not ICONS.has(s[i]):
			continue
		if out == null:
			out = []
		if i > from:
			out.append([false, s.substr(from, i - from)])
		out.append([true, ICONS[s[i]]])
		from = i + 1
	if out != null and from < s.length():
		out.append([false, s.substr(from)])
	if _runs.size() > 1000:
		_runs.clear()
	_runs[s] = out
	return out


## How wide `s` comes out in the current font, icons included.
func measure(s: String, size: float) -> float:
	var runs = _split(s)
	if runs == null:
		return ctx.measureText(s).width
	var w := 0.0
	for r in runs:
		w += size * 1.4 if r[0] else ctx.measureText(r[1]).width
	return w


## opts: {size, color, align, bold, italic, font}
func text(s: String, x: float, y: float, opts: Dictionary = {}) -> void:
	var size = opts.get("size")
	ctx.font = ("italic " if opts.get("italic", false) else "") + ("bold " if opts.get("bold", false) else "") + JS.num(14.0 if size == null else float(size)) + "px " + str(opts.get("font", "\"Trebuchet MS\", sans-serif"))
	ctx.fillStyle = opts.get("color", C.PAL.uiParchment)
	ctx.textAlign = opts.get("align", "left")
	ctx.textBaseline = "middle"
	var runs = _split(s)
	if runs == null:
		ctx.fillText(s, x, y)
	else:
		var px := 14.0 if size == null else float(size)
		var at := x
		var al: String = opts.get("align", "left")
		if al != "left":
			at -= measure(s, px) * (0.5 if al == "center" else 1.0)
		ctx.textAlign = "left"
		var faint: float = clampf(Ctx.parse_color(ctx.fillStyle).a, 0, 1) if ctx.fillStyle is String else 1.0
		for r in runs:
			if r[0]:
				SpriteArt.icon(ctx, r[1], at - px * 0.05, y - px * 0.72, px * 1.4, px * 1.4, faint)
				at += px * 1.4
			else:
				ctx.fillText(r[1], at, y)
				at += ctx.measureText(r[1]).width
	ctx.textAlign = "left"


## opts: {disabled, accent, danger, size, tooltip (Array of lines), badge,
##   art: Callable(Rect2, alpha) — a picture, with the label small under it,
##   bare: true — the picture alone}
func button(label: String, x: float, y: float, w: float, h: float, opts: Dictionary = {}) -> bool:
	var PAL: Dictionary = C.PAL
	var disabled: bool = opts.get("disabled", false)
	var accent: bool = opts.get("accent", false)
	var danger: bool = opts.get("danger", false)
	var over := hit(x, y, w, h)
	var hover := over and not disabled
	if over:
		pointerConsumed = true

	# A bronze plate: brighter under the pointer, sunk a pixel while pressed.
	var pressed := hover and leftHeld
	var oy := 1.0 if pressed else 0.0
	var kind := Frames.DISABLED
	if not disabled:
		kind = (Frames.DANGER if danger else (Frames.ACCENT if accent else Frames.BUTTON)) + (2 if pressed else (1 if hover else 0))
	Frames.draw(ctx, kind, x, y, w, h)

	# A soft shadow under the label keeps it readable on any fill.
	var lsize = opts.get("size", 14)
	var art = opts.get("art")
	if art != null:
		var bare: bool = opts.get("bare", false)
		(art as Callable).call(Rect2(x + 4, y + 4 + oy, w - 8, h - (8.0 if bare else 19.0)), 0.38 if disabled else 1.0)
		if not bare:
			ctx.font = "bold 10.5px \"Trebuchet MS\", sans-serif"
			var lw := ctx.measureText(label).width
			for o in [[0.8, "rgba(0,0,0,0.85)"], [0.0, "#8a8172" if disabled else "#f6ead0"]]:
				text(label, x + w / 2, y + h - 10 + oy + o[0], {"align": "center", "size": minf(10.5, 10.5 * (w - 7) / maxf(1, lw)), "bold": true, "color": o[1]})
	elif not disabled:
		text(label, x + w / 2, y + h / 2 + 2 + oy, {"align": "center", "size": lsize, "color": "rgba(0,0,0,0.45)", "bold": true})
	if art == null:
		text(label, x + w / 2, y + h / 2 + 1 + oy, {
			"align": "center",
			"size": lsize,
			"color": "#7a7264" if disabled else ("#fff0cc" if accent else PAL.uiParchment),
			"bold": true,
		})

	var badge = opts.get("badge")
	if badge != null and str(badge) != "":
		ctx.fillStyle = PAL.uiAccent
		ctx.beginPath()
		ctx.roundRect(x + w - 22, y - 6, 24, 16, 8)
		ctx.fill()
		text(str(badge), x + w - 10, y + 2, {"align": "center", "size": 11, "color": "#1c150c", "bold": true})

	# Show the tooltip even when disabled — so you can read an item's cost and
	# requirements before you can afford or unlock it.
	var tip = opts.get("tooltip")
	if over and tip != null and not (tip as Array).is_empty():
		hoveredTooltip = {"text": tip, "x": mx, "y": y}
	return hover and clicked and not disabled


func bar(x: float, y: float, w: float, h: float, frac: float, color, bg = "rgba(0,0,0,0.55)") -> void:
	ctx.fillStyle = bg
	ctx.beginPath()
	ctx.roundRect(x, y, w, h, h / 2)
	ctx.fill()
	if frac > 0.01:
		ctx.fillStyle = color
		ctx.beginPath()
		ctx.roundRect(x + 1, y + 1, maxf(h - 2, (w - 2) * minf(1, frac)), h - 2, (h - 2) / 2)
		ctx.fill()


## Queue a tooltip for whatever is under the pointer (call when hovering).
func tooltip(lines: Array) -> void:
	if not lines.is_empty():
		hoveredTooltip = {"text": lines, "x": mx, "y": my}


## Draw the queued tooltip last so it sits above everything.
func flushTooltip(canvasW: float, canvasH: float) -> void:
	if hoveredTooltip == null:
		return
	var PAL: Dictionary = C.PAL
	var lines: Array = hoveredTooltip.text
	ctx.font = "13px 'Trebuchet MS', sans-serif"
	var maxW := 0.0
	for l in lines:
		maxW = maxf(maxW, measure(str(l), 13))
	var w := maxW + 20
	var h := lines.size() * 18 + 14
	var x := minf(hoveredTooltip.x + 14, canvasW - w - 8)
	var y: float = hoveredTooltip.y - h - 10
	if y < 8:
		y = hoveredTooltip.y + 26
	Frames.draw(ctx, Frames.TIP, x, y, w, h)
	for i in lines.size():
		text(str(lines[i]), x + 10, y + 16 + i * 18, {
			"size": 13,
			"color": PAL.uiAccent if i == 0 else PAL.uiParchment,
			"bold": i == 0,
		})


## A slider; returns the (possibly updated) value while dragging.
func slider(x: float, y: float, w: float, value: float, dragging: bool) -> float:
	var PAL: Dictionary = C.PAL
	bar(x, y - 3, w, 6, value, PAL.uiAccent)
	var hx := x + value * w
	ctx.fillStyle = PAL.uiParchment
	ctx.beginPath()
	ctx.arc(hx, y, 7, 0, PI * 2)
	ctx.fill()
	if hit(x - 8, y - 12, w + 16, 24):
		pointerConsumed = true
		if dragging:
			return maxf(0, minf(1, (mx - x) / w))
	return value
