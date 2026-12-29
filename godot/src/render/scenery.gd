## Standing scenery laid out from a map's terrain: rock masses on the
## mountains, and the small growth that dresses every other kind of ground.
##
## Godot-only and purely visual. Placement is hashed from the cell, so a map
## always looks the same.
class_name Scenery
extends RefCounted

const Terrain = TerrainKinds.Terrain

const CRAGS := {
	"temperate": ["crag.grey1", "crag.grey2", "crag.grey3"],
	"arid": ["crag.red1", "crag.red2", "crag.red3"],
	"alpine": ["crag.snow1", "crag.snow2", "crag.grey1"],
	"wetland": ["crag.moss", "crag.moss", "crag.grey3"],
}
## What grows on each ground: chance per cell, then the pick.
const GROWTH := {
	Terrain.Grass: [0.34, ["decor.grass", "decor.grass", "decor.grass", "decor.grass", "decor.clover", "decor.clover", "decor.pebbles"]],
	Terrain.GrassDark: [0.44, ["decor.grass", "decor.grass", "decor.fern", "decor.clover", "decor.grass", "decor.shrub"]],
	Terrain.Dirt: [0.2, ["decor.pebbles", "decor.pebbles", "decor.drygrass", "decor.shrub"]],
	Terrain.Sand: [0.14, ["decor.drygrass", "decor.pebbles", "decor.shrub", "decor.skull"]],
	Terrain.Forest: [0.95, ["decor.fern", "decor.fern", "decor.fern", "decor.mushroom", "decor.log", "decor.shrub", "decor.grass"]],
	Terrain.Hill: [0.42, ["decor.grass", "decor.drygrass", "decor.pebbles", "decor.buttercup"]],
	Terrain.Marsh: [0.7, ["decor.reeds", "decor.reeds", "decor.grass", "decor.lily"]],
	Terrain.Snow: [0.3, ["decor.snowgrass", "decor.snowgrass", "decor.pebbles"]],
	Terrain.Shallow: [0.18, ["decor.reeds", "decor.lily"]],
}


## What each built-in map looks like (a custom map says so itself). Only the
## look: the ground rules are the same everywhere.
const CLIMATE := {"Riverlands": "wetland", "Highlands": "alpine", "Islands": "arid", "Gauntlet": "arid"}
const FLOWERS := ["decor.daisy", "decor.buttercup", "decor.poppy", "decor.bluebell"]


static func biomeOf(map: Dictionary) -> String:
	var b = JS.opt(map, "biome", null)
	if b is String and CRAGS.has(b):
		return b
	var n := str(JS.opt(map, "name", ""))
	for k in CLIMATE:
		if n.contains(k):
			return CLIMATE[k]
	return "temperate"


static func h(x: int, y: int, k: int) -> float:
	var n := (x * 374761393 + y * 668265263 + k * 2147483647) & 0xffffffff
	n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
	return float((n ^ (n >> 16)) & 0xffff) / 65535.0


## The rock masses: [y, x, sprite, scale, mirror] for each. Mountains are
## covered from the biggest blocks down, so a range reads as a few great peaks
## with smaller rocks filling the gaps.
static func crags(map: Dictionary, biome: String) -> Array:
	var cols: int = map.cols
	var rows: int = map.rows
	var terr: PackedByteArray = map.terrain
	var T_: float = C.TILE
	var used := PackedByteArray()
	used.resize(cols * rows)
	var out := []
	var list: Array = CRAGS[biome]
	for size in [4, 3, 2, 1]:
		for cy in rows - size + 1:
			for cx in cols - size + 1:
				var ok := true
				for dy in size:
					for dx in size:
						var i: int = (cy + dy) * cols + cx + dx
						if terr[i] != Terrain.Rock or used[i]:
							ok = false
							break
					if not ok:
						break
				if not ok:
					continue
				for dy in size:
					for dx in size:
						used[(cy + dy) * cols + cx + dx] = 1
				var sprite: int = SpriteArt.names[list[int(h(cx, cy, 3) * 2.999)]]
				var want: float = size * T_ * 1.3 + 8.0
				var scale: float = want / (SpriteArt.rect[sprite].size.x / SpriteArt.ppu[sprite]) * (0.94 + h(cx, cy, 5) * 0.16)
				out.append([(cy + size) * T_ - 1.0 + (h(cx, cy, 7) - 0.5) * 5.0, (cx + size / 2.0) * T_ + (h(cx, cy, 6) - 0.5) * 7.0,
					float(sprite), scale, 1.0 if h(cx, cy, 8) > 0.5 else 0.0])
	return out


const CHUNK := 16  ## cells to a side of a growth chunk


## Grass, flowers, ferns and the rest: a layer of instances for each square of
## the map that has any, filled once — [where it lies, layer] for each.
static func growth(map: Dictionary) -> Array:
	var out := []
	for y0 in range(0, int(map.rows), CHUNK):
		for x0 in range(0, int(map.cols), CHUNK):
			var l := WorldSprites.Layer.new([WorldSprites._shader("sprites", "", WorldSprites.HEAD + WorldSprites.SPRITES)])
			_growChunk(map, l, x0, y0)
			if l.n == 0:
				l.free_layer()
				continue
			l.uniform("atlas", SpriteArt.atlas)
			l.uniform("cloth", SpriteArt.cloth)
			l.uniform("sprite_table", SpriteArt.table)
			out.append([Rect2(x0 * C.TILE, y0 * C.TILE, CHUNK * C.TILE, CHUNK * C.TILE).grow(24.0), l])
	return out


static func _growChunk(map: Dictionary, layer: WorldSprites.Layer, x0: int, y0: int) -> void:
	var cols: int = map.cols
	var rows: int = map.rows
	var terr: PackedByteArray = map.terrain
	var T_: float = C.TILE
	var dry := biomeOf(map) == "arid"
	var cold := biomeOf(map) == "alpine"
	layer.begin()
	for cy in range(y0, mini(rows, y0 + CHUNK)):
		for cx in range(x0, mini(cols, x0 + CHUNK)):
			var g = GROWTH.get(terr[cy * cols + cx])
			if g == null:
				continue
			# Growth clumps: a slow wave over the map thins and thickens it.
			var clump := 1.75 * pow(clampf(0.5 + 0.5 * sin(cx * 0.37 + sin(cy * 0.23) * 2.0) * cos(cy * 0.31), 0, 1), 2.2)
			var kind := terr[cy * cols + cx]
			var green := kind == Terrain.Grass or kind == Terrain.GrassDark or kind == Terrain.Hill
			# Flowers grow in drifts of one kind, not sprinkled evenly.
			var fx := floori((cx + sin(cy * 0.9) * 1.4) / 5.0)
			var fy := floori((cy + sin(cx * 0.8) * 1.4) / 4.0)
			var drift := green and h(fx, fy, 91) < (0.04 if dry else (0.015 if cold else 0.085))
			for k in 3 if drift else 2:
				if h(cx, cy, 20 + k) > (0.52 if drift else float(g[0]) * clump * (0.8 if k == 0 else 0.35)):
					continue
				var picks: Array = g[1]
				var pick: String = picks[int(h(cx, cy, 30 + k) * (picks.size() - 0.001))]
				if drift and h(cx, cy, 95 + k) < 0.75:
					pick = FLOWERS[int(h(fx, fy, 92) * 3.999)]
				elif green and dry:
					pick = "decor.drygrass" if h(cx, cy, 97 + k) < 0.6 else ("decor.shrub" if h(cx, cy, 98 + k) < 0.4 else "decor.pebbles")
				elif green and cold and h(cx, cy, 97 + k) < 0.75:
					pick = "decor.snowgrass"
				var sprite: int = SpriteArt.names[pick]
				var x := (cx + 0.1 + h(cx, cy, 40 + k) * 0.8) * T_
				var y := (cy + 0.2 + h(cx, cy, 50 + k) * 0.8) * T_
				var o := layer.next()
				var q := layer.buf
				q[o] = x
				q[o + 1] = y
				q[o + 2] = x
				q[o + 3] = y
				q[o + 4] = -99.0
				q[o + 5] = h(cx, cy, 60 + k) * 6.0
				q[o + 6] = 0.7 + h(cx, cy, 70 + k) * 0.45
				q[o + 7] = 0.0
				q[o + 8] = 1.0
				q[o + 9] = 1.0
				q[o + 10] = 1.0
				q[o + 11] = 1.0
				q[o + 12] = sprite
				q[o + 13] = WorldSprites.Kind.STATIC | (WorldSprites.F_MIRROR if h(cx, cy, 80 + k) > 0.5 else 0)
				q[o + 14] = 0.0
				q[o + 15] = 0.0
	layer.upload()
