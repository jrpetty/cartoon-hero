extends TestCase
# The painted art (render/sprite_art.gd): every unit and building has a picture
# in every faction, factions look like themselves, and whose something is can
# be read off it. (The TS suite makes the same checks of its canvas art:
# sim/factions.test.ts "Each faction looks like itself".)


static func pixels(tex: ImageTexture, i: int) -> Image:
	var r := SpriteArt.rect[i]
	return tex.get_image().get_region(Rect2i(r))


## How much of a sprite is team cloth: pixels, and as a share of the figure.
static func clothOf(cloth: Image, atlas: Image, i: int) -> Vector2:
	var r := SpriteArt.rect[i]
	var n := 0
	var all := 0
	for y in range(int(r.position.y), int(r.end.y), 2):
		for x in range(int(r.position.x), int(r.end.x), 2):
			if atlas.get_pixel(x, y).a > 0.5:
				all += 1
				if cloth.get_pixel(x, y).a > 0.5:
					n += 1
	return Vector2(n * 4, float(n) / maxf(1.0, all))


func test_every_unit_and_building_has_its_picture() -> void:
	SpriteArt.ensure()
	for f in C.FACTION_IDS:
		for type in C.UNITS:
			var i := SpriteArt.unit(type, f)
			check(type == "militia" or i != SpriteArt.sets["kingdom.militia"], "%s %s has no picture" % [f, type])
			for k in 8:
				var h := SpriteArt.rect[i + k].size.y / SpriteArt.ppu[i + k]
				check(h > 20 and h < 110, "%s %s frame %d stands %d units tall" % [f, type, k, h])
		for type in C.BUILDINGS:
			var i := SpriteArt.building(type, f)
			check(type == "house" or i != SpriteArt.names["b.%s.house" % f], "%s %s has no picture" % [f, type])
			var w := SpriteArt.rect[i].size.x / SpriteArt.ppu[i]
			var plot: float = C.BUILDINGS[type].tiles * C.TILE
			check(w > plot * 0.6 and w < plot * 1.7, "%s %s is %d wide on a %d plot" % [f, type, w, plot])


func test_factions_look_like_themselves() -> void:
	SpriteArt.ensure()
	for type in ["town_center", "barracks", "house", "castle"]:
		var seen := {}
		for f in C.FACTION_IDS:
			seen[SpriteArt.building(type, f)] = f
		eq(seen.size(), C.FACTION_IDS.size(), "each faction's own %s" % type)
	for type in ["villager", "militia", "archer", "knight"]:
		var seen := {}
		for f in C.FACTION_IDS:
			seen[SpriteArt.unit(type, f)] = f
		eq(seen.size(), C.FACTION_IDS.size(), "each faction's own %s" % type)


func test_you_can_tell_whose_it_is() -> void:
	SpriteArt.ensure()
	var cloth := SpriteArt.cloth.get_image()
	var atlas := SpriteArt.atlas.get_image()
	for f in C.FACTION_IDS:
		var tc := clothOf(cloth, atlas, SpriteArt.building("town_center", f))
		check(tc.x > 250, "%s's Town Centre barely shows whose it is (%d px)" % [f, tc.x])
		for type in ["villager", "militia", "spearman", "archer", "knight"]:
			var c := clothOf(cloth, atlas, SpriteArt.unit(type, f))
			check(c.y > 0.04, "%s %s barely shows whose it is (%.0f%%)" % [f, type, c.y * 100])


func test_units_and_buildings_draw() -> void:
	# Through a recording Ctx: each must put something on the canvas.
	var c := Ctx.new()
	c.measure_only = true
	for f in C.FACTION_IDS:
		Draw.setFactionResolver(func(_t): return f)
		for type in C.UNITS:
			var e := Entity.new()
			e.type = type
			e.radius = float(C.UNITS[type].radius)
			e.facing = 0.7
			e.attackInterval = 1.0
			e.attackCooldown = 0.9
			c.begin(RID())
			c.bounds_valid = false
			Draw.drawUnit(c, e, 1.0, 0)
			check(c.bounds_valid and c.bounds.size.x > e.radius, "%s %s drew" % [f, type])
		for type in C.BUILDINGS:
			var b := Entity.new()
			b.kind = T.Kind.Building
			b.type = type
			b.radius = C.BUILDINGS[type].tiles * C.TILE / 2.0
			c.begin(RID())
			c.bounds_valid = false
			Draw.drawBuilding(c, b, 1.0, 0)
			check(c.bounds_valid and c.bounds.size.x > 10, "%s %s drew" % [f, type])
	Draw.setFactionResolver(null)
