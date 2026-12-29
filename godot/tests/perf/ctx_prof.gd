## Where a screen's drawing time goes, by canvas call: how many of each a frame
## and what they cost together, on a finished Warband shop round.
##   xvfb-run -a godot --rendering-driver opengl3 --path godot res://tests/perf/ctx_prof.tscn
extends Node2D

const N := 25


class Prof extends LayerCtx:
	var us := {}
	var n := {}
	var shadowed := 0
	func hit(k: String, t0: int) -> void:
		us[k] = us.get(k, 0) + Time.get_ticks_usec() - t0
		n[k] = n.get(k, 0) + 1
	func fill(rule: String = "nonzero") -> void:
		var t := Time.get_ticks_usec(); super.fill(rule); hit("fill (shadow)" if shadowBlur > 0 and _shadow_col.a > 0 else ("fill (gradient)" if not (_fill_paint is Color) else "fill"), t)
	func stroke() -> void:
		var t := Time.get_ticks_usec(); super.stroke(); hit("stroke (shadow)" if shadowBlur > 0 and _shadow_col.a > 0 else "stroke", t)
	func fillRect(x: float, y: float, w: float, h: float) -> void:
		var t := Time.get_ticks_usec(); super.fillRect(x, y, w, h); hit("fillRect" if _fill_paint is Color else "fillRect (gradient)", t)
	func fillText(s: String, x: float, y: float, m: float = -1.0) -> void:
		var t := Time.get_ticks_usec(); super.fillText(s, x, y, m); hit("fillText (shadow)" if shadowBlur > 0 and _shadow_col.a > 0 else "fillText", t)
	func measureText(s: String) -> TextMetrics:
		var t := Time.get_ticks_usec(); var r = super.measureText(s); hit("measureText", t); return r
	func arc(x: float, y: float, r: float, a0: float, a1: float, ccw: bool = false) -> void:
		var t := Time.get_ticks_usec(); super.arc(x, y, r, a0, a1, ccw); hit("path: arc", t)
	func ellipse(x: float, y: float, rx: float, ry: float, rot: float, a0: float, a1: float, ccw: bool = false) -> void:
		var t := Time.get_ticks_usec(); super.ellipse(x, y, rx, ry, rot, a0, a1, ccw); hit("path: ellipse", t)
	func roundRect(x: float, y: float, w: float, h: float, r = 0.0) -> void:
		var t := Time.get_ticks_usec(); super.roundRect(x, y, w, h, r); hit("path: roundRect", t)
	func quadraticCurveTo(a: float, b: float, c: float, d: float) -> void:
		var t := Time.get_ticks_usec(); super.quadraticCurveTo(a, b, c, d); hit("path: quad", t)
	func save() -> void:
		var t := Time.get_ticks_usec(); super.save(); hit("save", t)
	func restore() -> void:
		var t := Time.get_ticks_usec(); super.restore(); hit("restore", t)
	func blit(a: RID, b: Rect2, c: Rect2, d: Color = Color.WHITE) -> void:
		var t := Time.get_ticks_usec(); super.blit(a, b, c, d); hit("blit", t)


var ctx := Prof.new()
var screen := WarbandScreen.new()
var run: Warband.WarbandRun
var time := 1.0
var frames := 0
var total := 0


func _ready() -> void:
	get_window().size = Vector2i(1600, 900)
	run = Warband.WarbandRun.new(21, "marshal")
	var guard := 0
	while run.round < 7 and guard < 100:
		guard += 1
		match run.phase:
			"augment": run.pickAugment(0)
			"draft": run.takeCarousel(0)
			"shop":
				for k in 5: run.buy(k)
				run.fight()
			"result": run.next()
	run.shop = ["militia", "scout", "pikeman", "longbow", "hero"]


func _process(_dt: float) -> void:
	time += 1.0 / 60.0
	queue_redraw()


func _draw() -> void:
	ctx.begin(self)
	UI.ui.begin(ctx, {"mx": 700.0, "my": 300.0, "clicked": false, "rightClicked": false, "clock": time})
	frames += 1
	if frames == 10:
		ctx.us.clear(); ctx.n.clear(); total = 0
	var t := Time.get_ticks_usec()
	screen.draw(1600, 900, time, run)
	total += Time.get_ticks_usec() - t
	if frames == 10 + N:
		print("frame: %.1f ms" % (total / 1000.0 / (N + 1)))
		var ks: Array = ctx.us.keys()
		ks.sort_custom(func(a, b): return ctx.us[a] > ctx.us[b])
		var sum := 0.0
		for k in ks:
			sum += ctx.us[k]
			print("%-20s %5.1f a frame  %6.2f ms" % [k, float(ctx.n[k]) / (N + 1), ctx.us[k] / 1000.0 / (N + 1)])
		print("everything else: %.2f ms" % ((total - sum) / 1000.0 / (N + 1)))
		get_tree().quit()
