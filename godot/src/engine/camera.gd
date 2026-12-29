## Converts between world space and screen space, with pan + zoom.
## Port of game/src/engine/camera.ts. Scalars, not Vector2: the camera feeds
## world coordinates into commands, which the simulation must see in 64 bits.
class_name Camera
extends RefCounted

var x := 0.0 # world coord at screen center
var y := 0.0
var zoom := 1.0
var minZoom := 0.4
var maxZoom := 1.8
var viewW := 1280.0
var viewH := 720.0
var worldW := 4000.0
var worldH := 4000.0


func setViewport(w: float, h: float) -> void:
	viewW = w
	viewH = h
	clampToWorld()


func setWorld(w: float, h: float) -> void:
	worldW = w
	worldH = h


func worldToScreenX(wx: float) -> float:
	return (wx - x) * zoom + viewW / 2.0


func worldToScreenY(wy: float) -> float:
	return (wy - y) * zoom + viewH / 2.0


func screenToWorldX(sx: float) -> float:
	return (sx - viewW / 2.0) / zoom + x


func screenToWorldY(sy: float) -> float:
	return (sy - viewH / 2.0) / zoom + y


func pan(dxWorld: float, dyWorld: float) -> void:
	x += dxWorld
	y += dyWorld
	clampToWorld()


## Zoom toward a screen anchor point so the world point under the cursor stays put.
func zoomAt(sx: float, sy: float, factor: float) -> void:
	var wx := screenToWorldX(sx)
	var wy := screenToWorldY(sy)
	zoom = MathU.clamp(zoom * factor, minZoom, maxZoom)
	# Re-center so (wx,wy) stays under (sx,sy)
	x = wx - (sx - viewW / 2.0) / zoom
	y = wy - (sy - viewH / 2.0) / zoom
	clampToWorld()


# --- Glides (Godot-only): the same moves, eased over a few frames by step().

var _zoomTo := 0.0  ## where a zoom glide is headed; 0 when there is none
var _zoomX := 0.0  ## the screen point it keeps still
var _zoomY := 0.0
var _vx := 0.0  ## held-key panning speed, world units a second
var _vy := 0.0


## Like zoomAt, but the camera eases there.
func glideZoom(sx: float, sy: float, factor: float) -> void:
	var from := _zoomTo if _zoomTo > 0.0 else zoom
	_zoomTo = MathU.clamp(from * factor, minZoom, maxZoom)
	_zoomX = sx
	_zoomY = sy


## Pan at a wanted speed (0, 0 to stop): gathers way and coasts to a halt.
func drive(vx: float, vy: float, dt: float) -> void:
	var k := 1.0 - exp(-dt * (14.0 if vx != 0.0 or vy != 0.0 else 11.0))
	_vx += (vx - _vx) * k
	_vy += (vy - _vy) * k
	if absf(_vx) + absf(_vy) < 4.0:
		_vx = 0.0
		_vy = 0.0
		return
	pan(_vx * dt, _vy * dt)


func step(dt: float) -> void:
	if _zoomTo <= 0.0:
		return
	var f := pow(_zoomTo / zoom, 1.0 - exp(-dt * 13.0))
	zoomAt(_zoomX, _zoomY, f)
	if absf(_zoomTo / zoom - 1.0) < 0.002:
		zoomAt(_zoomX, _zoomY, _zoomTo / zoom)
		_zoomTo = 0.0


## Drop any glide (a jump elsewhere, a new match).
func settle() -> void:
	_zoomTo = 0.0
	_vx = 0.0
	_vy = 0.0


func centerOn(wx: float, wy: float) -> void:
	settle()
	x = wx
	y = wy
	clampToWorld()


func clampToWorld() -> void:
	# Allow a little overscroll margin so edges feel natural.
	var margin := 200.0
	x = MathU.clamp(x, -margin, worldW + margin)
	y = MathU.clamp(y, -margin, worldH + margin)
