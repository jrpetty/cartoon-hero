## ui/production_panel.ts — production overview (toggle with V): every
## production building at a glance — what it's training, how deep the queue is
## and current progress. Returns the id of a clicked row so the caller can
## select + jump to that building.
class_name ProductionPanel


static func itemLabel(item: String) -> String:
	if item.begins_with("u:"):
		var u = C.UNITS.get(item.substr(2))
		return u.name if u != null else item.substr(2)
	if item.begins_with("t:"):
		var up = C.UPGRADES.get(item.substr(2))
		return up.name if up != null else item.substr(2)
	if item == "a:age":
		return "Advance Age"
	return item


## The clicked building's id, or null.
static func drawProductionPanel(W: float, H: float, world: World, me: int):
	var ui := UI.ui
	var PAL: Dictionary = C.PAL
	var p := world.player(me)
	var prod: Array = []
	for e: Entity in world.entities:
		if not e.alive or e.team != me or e.kind != T.Kind.Building:
			continue
		var bd = C.BUILDINGS.get(e.type)
		var trains: int = (bd.trains as Array).size() if bd != null and bd.has("trains") else 0
		if trains > 0 or e.productionQueue.size() > 0:
			prod.append(e)
	# Active producers first, then grouped by type for a stable order.
	JS.sort_by_cmp(prod, func(a: Entity, b: Entity) -> float:
		var d := (1 if b.productionQueue.size() > 0 else 0) - (1 if a.productionQueue.size() > 0 else 0)
		if d != 0:
			return d
		if a.type != b.type:
			return -1 if a.type < b.type else 1
		return a.id - b.id)

	var w := 270.0
	var rowH := 44.0
	var headH := 38.0
	var x := 12.0
	var maxRows := maxi(1, int(floor((H * 0.52) / rowH)))
	var rows: Array = prod.slice(0, maxRows)
	var h := headH + maxi(1, rows.size()) * rowH + 24
	var y := maxf(70, H / 2 - h / 2)
	var ctx := ui.ctx

	Frames.draw(ctx, Frames.PANEL, x, y, w, h)
	ui.text("Production", x + 14, y + 24, {"size": 17, "bold": true, "color": PAL.uiAccent, "font": "Georgia, serif"})
	var active := 0
	for e: Entity in prod:
		if e.productionQueue.size() > 0:
			active += 1
	ui.text("%d active" % active, x + w - 14, y + 23, {"size": 11.5, "align": "right", "color": "#9a917b"})

	if rows.is_empty():
		ui.text("No production buildings.", x + 12, y + headH + 18, {"size": 12, "color": "#9a917b"})
		ui.blockPointer(x, y, w, h)
		return null

	var clicked = null
	var ry := y + headH
	for e: Entity in rows:
		var hover := ui.mx >= x and ui.mx <= x + w and ui.my >= ry and ui.my <= ry + rowH
		if hover:
			ctx.fillStyle = Palette.withAlpha(PAL.uiAccent, 0.12)
			ctx.fillRect(x + 6, ry, w - 12, rowH)
			if ui.clicked and not ui.pointerConsumed:
				ui.pointerConsumed = true
				clicked = e.id
		var tint := Color(Palette.teamColor(me).main)
		SpriteArt.picture(ctx, SpriteArt.building(e.type, p.faction, e.id, p.age), Rect2(x + 10, ry + 2, 40, 40), tint, 1.0 if e.productionQueue.size() > 0 else 0.6)
		var bd = C.BUILDINGS.get(e.type)
		ui.text(bd.name if bd != null else e.type, x + 58, ry + 17, {"size": 13, "bold": true, "color": "#e7ddc4"})
		if e.productionQueue.size() > 0:
			var item: String = e.productionQueue[0]
			var total := world.itemTime(item, p.age) * (p.boon.trainSpeedMult if item.begins_with("u:") else 1.0)
			var prog := clampf(1 - e.productionTime / total, 0, 1) if total > 0 else 0.0
			var qn := e.productionQueue.size()
			ui.text(itemLabel(item) + (" ×%d" % qn if qn > 1 else ""), x + 58, ry + 32, {"size": 11, "color": "#cabfa4"})
			if item.begins_with("u:") and C.UNITS.has(item.substr(2)):
				SpriteArt.picture(ctx, SpriteArt.unit(item.substr(2), p.faction), Rect2(x + w - 50, ry + 1, 36, 36), tint, 1.0, true)
			ui.bar(x + 58, ry + 36, w - 72, 5, prog, PAL.uiAccent)
		else:
			ui.text("idle", x + 58, ry + 32, {"size": 11, "color": "#8f866f"})
		ry += rowH
	ui.text("V to close", x + w / 2, y + h - 8, {"align": "center", "size": 10, "color": "#8f866f"})
	ui.blockPointer(x, y, w, h)  # after the rows, which take the click first
	return clicked
