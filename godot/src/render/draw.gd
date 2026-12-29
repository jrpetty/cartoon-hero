## Single figures for the menus, the Warband board and the building ghost.
##
## The TS draws every unit and building with canvas shapes (render/draw.ts).
## Here they are the painted sprites of SpriteArt: the world shows them through
## WorldSprites, all at once on the GPU, and everything that shows one figure
## at a time — portraits, previews, the board — comes through this module, with
## the same calls the TS screens make.
class_name Draw


## content/daynight.ts isNight
static func isNight(phase: float) -> bool:
	return phase > 0.55 and phase < 0.95


## meta/rarity.ts rarityByIndex
static func rarityByIndex(i: int) -> Dictionary:
	var r: Array = C.RARITIES
	return r[clampi(i, 0, r.size() - 1)]


# Optional viewer-relative colour resolver (diplomacy colouring in team games).
# When set, entities are coloured by their relation to the viewer instead of by
# raw team. Null = use the global per-team colours (1v1 / FFA).
static var gColorResolver = null  ## Callable(team) -> Dictionary, or null


static func setTeamColorResolver(fn) -> void:
	gColorResolver = fn


static func tcol(team: int) -> Dictionary:
	return gColorResolver.call(team) if gColorResolver != null else Palette.teamColor(team)


# Which faction each team is: its figures and buildings are drawn in that
# faction's style. Null (or no faction) = the Kingdom's.
static var gFactionResolver = null  ## Callable(team) -> String or null


static func setFactionResolver(fn) -> void:
	gFactionResolver = fn


static func factionOf(team: int):
	return gFactionResolver.call(team) if gFactionResolver != null else null


static func shadow(ctx: Ctx, x: float, y: float, rx: float, ry: float, alpha: float = 0.3) -> void:
	var g := ctx.createRadialGradient(x, y, 0, x, y, rx * 1.25)
	g.addColorStop(0, Color(0.03, 0.04, 0.06, alpha * 1.5))
	g.addColorStop(1, Color(0.03, 0.04, 0.06, 0))
	ctx.fillStyle = g
	ctx.beginPath()
	ctx.ellipse(x, y, rx * 1.25, ry * 1.25, 0, 0, PI * 2)
	ctx.fill()


## The sprite a unit shows right now: which way it faces, and where it is in
## its stride or its blow.
static func unitFrame(e: Entity, time: float) -> int:
	var i := SpriteArt.unit(e.type, factionOf(e.team))
	if sin(e.facing) < -0.35:
		i += 4
	var struck := e.attackInterval > 0 and e.attackCooldown > e.attackInterval * 0.5
	if struck:
		return i + 3
	if e.vx * e.vx + e.vy * e.vy > 16 and not WorldSprites.MACHINE.has(e.type):
		return i + (1 if fposmod(time * 1.2 + e.id * 0.37, 1.0) < 0.5 else 2)
	return i


static func drawUnit(ctx: Ctx, e: Entity, time: float, _lod: int = 0) -> void:
	SpriteArt.ensure()
	var i := unitFrame(e, time)
	var team := Color(tcol(e.team).main)
	var foot := e.y + e.radius * 0.55
	var rx := e.radius * (1.5 if WorldSprites.MOUNTED.has(e.type) or WorldSprites.MACHINE.has(e.type) else 1.15)
	shadow(ctx, e.x, foot, rx, rx * 0.48)
	# What it is worth: a glow and a ring in its rarity's colour.
	if e.variantRarity >= 1:
		var r := rarityByIndex(e.variantRarity)
		if e.variantRarity >= 2:
			ctx.fillStyle = Palette.withAlpha(r.color, 0.10 + 0.04 * e.variantRarity + 0.03 * sin(time * 3 + e.id))
			ctx.beginPath()
			ctx.ellipse(e.x, foot, rx * 1.5, rx * 0.75, 0, 0, PI * 2)
			ctx.fill()
		ctx.strokeStyle = Palette.withAlpha(r.color, 0.9)
		ctx.lineWidth = 2.0 if e.variantRarity >= 4 else 1.4
		ctx.beginPath()
		ctx.ellipse(e.x, foot, rx * 1.18, rx * 0.57, 0, 0, PI * 2)
		ctx.stroke()
	var moving := e.vx * e.vx + e.vy * e.vy > 16
	var lift := absf(sin((time * 2.4 + e.id * 0.37) * PI)) * 1.8 if moving else 0.0
	var push := 0.0
	if e.attackInterval > 0 and e.attackCooldown > e.attackInterval * 0.82:
		push = 5.0 * (e.attackCooldown / e.attackInterval - 0.82) / 0.18
	var side := -1.0 if cos(e.facing) < -0.05 else 1.0
	var scale: float = WorldSprites.FIGURE * SpriteArt.SCALE.get(e.type, 1.0)
	SpriteArt.draw(ctx, i, e.x + push * side, foot - lift, scale, team, side < 0)
	if e.hitFlash > 0:
		SpriteArt.draw(ctx, i, e.x + push * side, foot - lift, scale, Color(3, 3, 3), side < 0, e.hitFlash * 0.5)
	if e.veterancy > 0:
		var top := foot - SpriteArt.foot[i].y / SpriteArt.ppu[i] * scale - 5
		var col := "#ffe07a" if e.veterancy >= 3 else ("#ffd24a" if e.veterancy >= 2 else "#e8c98a")
		for sw in [["rgba(12,10,6,0.75)", 3.2], [col, 1.6]]:
			ctx.strokeStyle = sw[0]
			ctx.lineWidth = sw[1]
			for k in e.veterancy:
				var cx := e.x - (e.veterancy - 1) * 3.5 + k * 7
				ctx.beginPath()
				ctx.moveTo(cx - 2.6, top + 1.6)
				ctx.lineTo(cx, top - 1.6)
				ctx.lineTo(cx + 2.6, top + 1.6)
				ctx.stroke()


static func drawBuilding(ctx: Ctx, e: Entity, _time: float, _selectedTeamView: int = 0) -> void:
	SpriteArt.ensure()
	var half := e.radius
	var flat := e.type == "farm" or e.type == "bridge"
	var small := half < 20.0
	var i := SpriteArt.building(e.type, factionOf(e.team), maxi(0, e.id))
	if not flat:
		shadow(ctx, e.x, e.y + half * 0.5, half * 1.25, half * 0.62, 0.3)
	SpriteArt.draw(ctx, i, e.x, e.y + half * (1.0 if flat else (0.95 if small else 0.86)), 1.0, Color(tcol(e.team).main))


static func drawResource(ctx: Ctx, e: Entity, _time: float) -> void:
	SpriteArt.ensure()
	var name: String = {"tree": "tree.oak", "gold_mine": "gold.a"}.get(e.type, "berry.red")
	shadow(ctx, e.x, e.y + 8, e.radius * 1.2, e.radius * 0.5, 0.25)
	SpriteArt.draw(ctx, SpriteArt.names[name], e.x, e.y + 9, 1.0, Color.WHITE)
