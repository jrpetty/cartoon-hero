## render/terrain.ts — the minimap's picture of the ground, and the value noise
## it is mottled with. (The ground itself is painted by Ground, on the GPU.)
class_name TerrainArt


class ValueNoise:
	var g: PackedFloat32Array
	var gw := 0
	var step := 1.0

	func _init(rng: RNG, cols: int, rows: int, step_: float) -> void:
		step = step_
		gw = int(ceil(cols / step)) + 2
		var gh := int(ceil(rows / step)) + 2
		g = PackedFloat32Array()
		g.resize(gw * gh)
		for i in g.size():
			g[i] = rng.range(0, 1)

	func at(cx: float, cy: float) -> float:
		var fx := cx / step
		var fy := cy / step
		var x0 := int(floor(fx))
		var y0 := int(floor(fy))
		var tx := fx - x0
		var ty := fy - y0
		tx = tx * tx * (3 - 2 * tx)
		ty = ty * ty * (3 - 2 * ty)
		var a: float = g[y0 * gw + x0]
		var b: float = g[y0 * gw + x0 + 1]
		var c: float = g[(y0 + 1) * gw + x0]
		var d: float = g[(y0 + 1) * gw + x0 + 1]
		return a + (b - a) * tx + (c - a) * ty + (a - b - c + d) * tx * ty


static func makeNoise(rng: RNG, cols: int, rows: int, step: float) -> ValueNoise:
	return ValueNoise.new(rng, cols, rows, step)


## The baked cache: a texture (RID) of the whole map at `scale` pixels per


## Small terrain image for the minimap background: a `size`×`size` layer
## (texture `layer.tex`), one nearest-filtered cell colour per cell.
static func buildMinimapBase(map: Dictionary, size: int) -> GpuLayer:
	var cols: int = map.cols
	var rows: int = map.rows
	var terr: PackedByteArray = map.terrain
	var rng := RNG.new(int(map.seed) ^ 0xfeed)
	var noise := makeNoise(rng, cols, rows, 6)
	var img := Image.create(cols, rows, false, Image.FORMAT_RGBA8)
	# The colours the ground itself is painted in, a little brighter.
	var biome := Scenery.biomeOf(map)
	var cols_of: Array[Color] = []
	for k in 11:
		cols_of.append(Ground.meanColor(k, biome).lightened(0.10))
	for cy in rows:
		for cx in cols:
			var base := cols_of[terr[cy * cols + cx]]
			var sh := (noise.at(cx, cy) - 0.5) * 0.12
			img.set_pixel(cx, cy, base.lightened(sh) if sh > 0 else base.darkened(-sh))
	var layer := GpuLayer.new(size, size, false)
	var tex := ImageTexture.create_from_image(img)
	layer.keep(tex)
	var it := layer.item()
	RenderingServer.canvas_item_set_default_texture_filter(it, RenderingServer.CANVAS_ITEM_TEXTURE_FILTER_NEAREST)
	RenderingServer.canvas_item_add_texture_rect(it, Rect2(0, 0, size, size), tex.get_rid())
	layer.render()
	return layer
