## Battle effects: sparks, dust, blood, smoke, explosions, bodies that fall,
## buildings that come down, and the marks all of it leaves on the ground.
##
## Godot-only and purely visual. Each effect is written once, when it happens,
## into a ring of GPU instances with where it started, how it moves and how
## long it lasts; the vertex shader works out the rest from the clock, so a
## battlefield full of them costs nothing per frame. `ground` lies under the
## figures, `air` over them.
class_name BattleFx
extends RefCounted

const STRIDE := WorldSprites.STRIDE
enum Kind { PARTICLE, SEQUENCE, BODY, DECAL, COLLAPSE, RING }
const GLOW := 8  ## added to the kind: light, not paint
const DISC := -1.0
const SOFT := -2.0
const STREAK := -3.0


## A ring of instances: new effects take the oldest one's place.
class Ring extends RefCounted:
	var layer: WorldSprites.Layer
	var at := 0
	var last := 0.0  ## when the longest-lived effect ends
	var dirty := false

	func _init(cap: int) -> void:
		layer = WorldSprites.Layer.new([WorldSprites._shader("fx", FX)])
		layer.grow(cap)
		layer.n = cap
		for i in cap:
			layer.buf[i * STRIDE + 4] = -1.0e6
		dirty = true
		var m := layer.mats[0]
		m.set_shader_parameter("atlas", SpriteArt.atlas)
		m.set_shader_parameter("cloth", SpriteArt.cloth)
		m.set_shader_parameter("sprite_table", SpriteArt.table)

	func put(x: float, y: float, vx: float, vy: float, born: float, life: float, size: float, rot: float, col: Color, sprite: float, kind: float, p1: float, p2: float) -> void:
		var o := at * STRIDE
		at = (at + 1) % layer.cap
		var q := layer.buf
		q[o] = x
		q[o + 1] = y
		q[o + 2] = vx
		q[o + 3] = vy
		q[o + 4] = born
		q[o + 5] = life
		q[o + 6] = size
		q[o + 7] = rot
		q[o + 8] = col.r
		q[o + 9] = col.g
		q[o + 10] = col.b
		q[o + 11] = col.a
		q[o + 12] = sprite
		q[o + 13] = kind
		q[o + 14] = p1
		q[o + 15] = p2
		last = maxf(last, born + life)
		dirty = true

	func clear() -> void:
		for i in layer.cap:
			layer.buf[i * STRIDE + 4] = -1.0e6
		last = 0.0
		dirty = true

	## Ready to draw? (Nothing alive: skip the layer altogether.)
	func frame(clock: float, cam: Vector3) -> bool:
		if clock > last:
			return false
		if dirty:
			dirty = false
			RenderingServer.multimesh_set_buffer(layer.mm, layer.buf)
			RenderingServer.multimesh_set_visible_instances(layer.mm, layer.cap)
		layer.mats[0].set_shader_parameter("cam", cam)
		layer.mats[0].set_shader_parameter("clock", clock)
		return true


var ground := Ring.new(512)
var air := Ring.new(1536)
var clock := 0.0
var density := 1.0  ## thinned by "reduce effects"


func clear() -> void:
	ground.clear()
	air.clear()


func free_gpu() -> void:
	ground.layer.free_layer()
	air.layer.free_layer()


static func _r(a: float, b: float) -> float:
	return a + randf() * (b - a)


## `n` bits flung out from a point.
func burst(x: float, y: float, n: int, col: Color, speed: float, life: float, size: float, gravity := 0.0, glow := false, up := 0.0, sprite := DISC, grow := 0.4) -> void:
	for i in maxi(1, int(n * density)):
		var a := randf() * TAU
		var s := speed * _r(0.35, 1.0)
		air.put(x, y, cos(a) * s, sin(a) * s * 0.7 - up * _r(0.5, 1.0), clock, life * _r(0.6, 1.1), size * _r(0.6, 1.25),
			a if sprite == STREAK else randf() * TAU, col, sprite, Kind.PARTICLE + (GLOW if glow else 0), gravity, grow)


func puff(x: float, y: float, size: float, life: float, col := Color(1, 1, 1, 0.75), rise := 12.0, name := "fx.dust1", delay := 0.0) -> void:
	air.put(x, y, _r(-9, 9), -rise * _r(0.6, 1.2), clock + delay, life * _r(0.8, 1.2), size, _r(-0.4, 0.4), col,
		SpriteArt.names[name], Kind.PARTICLE, -2.0, 1.9)


## Steel on steel.
func clash(x: float, y: float) -> void:
	burst(x, y - 14, 6, Color(1.0, 0.82, 0.45), 130, 0.24, 7.0, 160, true, 40, STREAK, 0.3)
	air.put(x + _r(-4, 4), y - 15 + _r(-4, 4), 0, 0, clock, 0.13, _r(0.32, 0.5), randf() * TAU, Color(1, 1, 1, 0.95), SpriteArt.names["fx.spark"], Kind.PARTICLE + GLOW, 0, 1.4)
	if randf() < 0.3:
		air.put(x, y - 14, 0, 0, clock, 0.17, _r(0.34, 0.46), _r(-0.7, 0.7), Color(1, 1, 1, 0.7), SpriteArt.names["fx.slash"], Kind.PARTICLE + GLOW, 0, 1.25)


func arrow_hit(x: float, y: float) -> void:
	burst(x, y - 8, 3, Color(0.85, 0.78, 0.62), 60, 0.3, 1.5, 120, false, 30)
	if randf() < 0.55:
		ground.put(x + _r(-6, 6), y + _r(0, 7), 0, 0, clock, _r(7, 11), 0.55, _r(0.9, 2.2), Color.WHITE, SpriteArt.names["shot.arrow"], Kind.DECAL, 0, 0)


## A boulder or a cannonball landing.
func blast(x: float, y: float, big := 1.0) -> void:
	air.put(x, y - 12, 0, 0, clock, 0.62, 0.95 * big, _r(-0.3, 0.3), Color.WHITE, SpriteArt.names["fx.boom1"], Kind.SEQUENCE, 0, 0)
	air.put(x, y, 0, 0, clock, 0.35, 46.0 * big, 0, Color(1.0, 0.86, 0.6, 0.55), DISC, Kind.RING, 0, 0)
	burst(x, y - 4, 12, Color(0.36, 0.28, 0.2), 170, 0.75, 2.6, 420, false, 150)
	burst(x, y - 6, 9, Color(1.0, 0.62, 0.22), 190, 0.45, 9.0, 200, true, 90, STREAK, 0.2)
	for i in 3:
		puff(x + _r(-16, 16) * big, y + _r(-6, 6), 0.55 * big, 1.1, Color(0.9, 0.84, 0.74, 0.7), 16, "fx.dust2", i * 0.05)
	scorch(x, y, 24.0 * big)


func scorch(x: float, y: float, size: float) -> void:
	ground.put(x, y, 0, 0, clock, 26.0, size, 0, Color(0.05, 0.04, 0.03, 0.55), SOFT, Kind.DECAL, 0, 0)


## A soldier falls: thrown back off its feet, then lying where it fell.
func death(x: float, y: float, sprite: int, team: Color, mounted: bool, machine: bool) -> void:
	if machine:
		blast(x, y, 0.8)
		ground.put(x, y + 6, 0, 0, clock, 14.0, 0.34, 0, Color.WHITE, SpriteArt.names["ruin.big"], Kind.DECAL, 0, 0)
		return
	var side := -1.0 if randf() < 0.5 else 1.0
	ground.put(x, y + 5, side * _r(6, 20), _r(-4, 8), clock, _r(9, 13), 1.0, side, team, sprite, Kind.BODY, _r(1.32, 1.6), 0.34 if not mounted else 0.46)
	ground.put(x + side * 9, y + 7, 0, 0, clock + 0.25, 9.0, _r(7, 11), 0, Color(0.30, 0.04, 0.03, 0.42), SOFT, Kind.DECAL, 0, 0)
	burst(x, y - 14, 7, Color(0.62, 0.07, 0.05), 90, 0.5, 2.1, 330, false, 60)
	puff(x + side * 8, y + 4, 0.26 if not mounted else 0.42, 0.7, Color(0.86, 0.8, 0.68, 0.55), 5, "fx.dust1", 0.28)
	if randf() < 0.35:
		ground.put(x - side * _r(6, 12), y + _r(4, 10), 0, 0, clock + 0.3, 16.0, 0.5, _r(-0.5, 0.5), Color.WHITE,
			SpriteArt.names["grave.gear" if randf() < 0.7 else "grave.sword"], Kind.DECAL, 0, 0)


## A building comes down: it shudders and drops into its own dust, and leaves
## a ruin smoking on the spot.
func collapse(x: float, y: float, sprite: int, team: Color, half: float) -> void:
	var small := half < 20.0
	var w := half / 48.0
	air.put(x, y + half * (0.95 if small else 0.86), 0, 0, clock, 1.15 if not small else 0.7, 1.0, 0, team, sprite, Kind.COLLAPSE, 0, 0)
	ground.put(x, y + half * 0.8, 0, 0, clock + 0.45, 60.0, w * (1.05 if not small else 1.3), 0, Color.WHITE,
		SpriteArt.names["ruin.big" if half > 40.0 else "ruin.small"], Kind.DECAL, 0, 0)
	scorch(x, y + half * 0.3, half * 1.5)
	for i in int((5 if small else 18) * maxf(0.5, density)):
		var a := randf() * TAU
		puff(x + cos(a) * half * _r(0.3, 1.1), y + half * 0.4 + sin(a) * half * 0.5, _r(0.5, 1.0) * (0.55 + w * 0.7), _r(1.0, 2.0),
			Color(0.88, 0.82, 0.72, 0.85), _r(8, 34), "fx.dust2" if randf() < 0.6 else "fx.dust1", _r(0.0, 0.8))
	for i in 5:
		puff(x + _r(-half, half) * 0.5, y - half * 0.2, _r(0.6, 0.9) * (0.5 + w * 0.6), _r(2.0, 3.6), Color(1, 1, 1, 0.55), _r(26, 48), "fx.smoke", _r(0.4, 2.4))
	burst(x, y - half * 0.4, 22, Color(0.42, 0.34, 0.26), 190, 1.0, 3.2, 420, false, 190)
	burst(x, y - half * 0.4, 14, Color(1.0, 0.6, 0.2), 150, 0.8, 2.0, 60, true, 90)


## Smoke off something burning (called now and then while it burns).
func smoke(x: float, y: float, dark: bool, size := 0.4) -> void:
	air.put(x, y, _r(2, 12), -_r(24, 40), clock, _r(1.6, 2.8), size * _r(0.8, 1.3), _r(-0.6, 0.6), Color(1, 1, 1, 0.5 if dark else 0.4),
		SpriteArt.names["fx.smoke" if dark else "fx.steam"], Kind.PARTICLE, -7.0, 2.3)


func ember(x: float, y: float) -> void:
	air.put(x, y, _r(-12, 12), -_r(30, 60), clock, _r(0.7, 1.4), _r(1.0, 1.9), 0, Color(1.0, 0.62, 0.2), DISC, Kind.PARTICLE + GLOW, -20.0, 0.2)


## A power is used, a champion rises, a relic wakes.
func power(x: float, y: float, col: Color) -> void:
	air.put(x, y + 10, 0, 0, clock, 0.55, 36.0, 0, Color(col.r, col.g, col.b, 0.7), DISC, Kind.RING + GLOW, 0, 0)
	air.put(x, y - 8, 0, -10, clock, 0.6, 0.5, 0, Color(1, 1, 1, 0.45), SpriteArt.names["fx.heal"], Kind.PARTICLE + GLOW, 0, 1.6)
	burst(x, y, 14, col, 70, 0.8, 2.0, -90, true, 45)


## Chips off a tree or a rock being worked, dust off a site being built.
func chips(x: float, y: float, col: Color) -> void:
	burst(x, y - 10, 3, col, 55, 0.45, 1.5, 260, false, 55)


## A tree comes down.
func timber(x: float, y: float, sprite: int, scale: float) -> void:
	var side := -1.0 if randf() < 0.5 else 1.0
	ground.put(x, y, 0, 0, clock, 2.6, scale, side, Color.WHITE, sprite, Kind.BODY, 1.5, 0.75)
	ground.put(x, y + 1, 0, 0, clock, 75.0, 0.62 * scale, 0, Color.WHITE, SpriteArt.names["tree.stump"], Kind.DECAL, 0, 0)
	for i in 4:
		puff(x + side * _r(14, 44), y + _r(-4, 6), 0.3, 0.8, Color(0.84, 0.82, 0.66, 0.6), 7, "fx.dust1", 0.68)
	burst(x + side * 26, y - 12, 9, Color(0.35, 0.5, 0.2), 55, 1.0, 1.9, 60, false, 40)


## A new building finished, or a soldier stepping out of the gate.
func fanfare(x: float, y: float, half: float) -> void:
	air.put(x, y + half * 0.4, 0, 0, clock, 0.7, half * 1.8, 0, Color(1.0, 0.9, 0.55, 0.8), DISC, Kind.RING + GLOW, 0, 0)
	for i in 8:
		var a := randf() * TAU
		puff(x + cos(a) * half, y + half * 0.5 + sin(a) * half * 0.45, 0.4, 0.9, Color(0.92, 0.86, 0.72, 0.6), 8)
	burst(x, y - half * 0.4, 12, Color(1.0, 0.88, 0.45), 80, 1.0, 1.8, -20, true, 40)


const FX := """
uniform vec3 cam = vec3(1.0, 0.0, 0.0);
uniform float clock = 0.0;
uniform sampler2D atlas : filter_linear_mipmap, repeat_disable;
uniform sampler2D cloth : filter_linear_mipmap, repeat_disable;
uniform sampler2D sprite_table : filter_nearest, repeat_disable;
varying vec4 tint;
varying vec2 uv;
varying flat vec4 info; // kind, look (<0 procedural), age 0..1, glow
varying flat vec4 more;
vec2 rot(vec2 v, float a) { float c = cos(a), s = sin(a); return vec2(v.x * c - v.y * s, v.x * s + v.y * c); }
void vertex() {
	mat4 m = MODEL_MATRIX;
	vec2 p = vec2(m[0].x, m[1].x), v = vec2(m[2].x, m[3].x);
	float born = m[0].y, life = m[1].y, size = m[2].y, turn = m[3].y;
	float t = clock - born, k = t / life;
	int kf = int(INSTANCE_CUSTOM.y + 0.5);
	int kind = kf & 7;
	float look = INSTANCE_CUSTOM.x;
	vec2 world = vec2(0.0);
	tint = COLOR; uv = VERTEX; info = vec4(float(kind), look, k, (kf & 8) != 0 ? 1.0 : 0.0); more = vec4(0.0);
	if (t < 0.0 || k >= 1.0) {
		VERTEX = vec2(-9999.0); // over, or not yet: a quad of no size
	} else {
		vec2 at = p + v * (1.0 - exp(-3.6 * t)) / 3.6 + vec2(0.0, 0.5 * INSTANCE_CUSTOM.z * t * t);
		if (kind != 0) at = p;
		vec2 q = VERTEX;
		if (kind == 5) {
			float r = size * (1.0 - pow(1.0 - k, 3.0));
			world = p + (q * 2.0 - 1.0) * vec2(r, r * 0.55) * 1.1;
		} else if (look < 0.0) {
			float s = size * (kind == 0 ? mix(1.0, INSTANCE_CUSTOM.w, k) : 1.0);
			vec2 c = q * 2.0 - 1.0;
			if (look < -2.5) { // a streak along its flight
				vec2 dir = normalize(v * exp(-3.6 * t) + vec2(0.001, INSTANCE_CUSTOM.z * t));
				world = at + dir * c.x * s + vec2(-dir.y, dir.x) * c.y * 0.9;
			} else world = at + c * s * (look < -1.5 ? vec2(1.0, 0.55) : vec2(1.0));
		} else {
			int sprite = int(look + 0.5);
			if (kind == 1) { float f = min(k * 4.0, 3.999); sprite += int(f); size *= 0.8 + 0.35 * k; }
			vec4 a = texelFetch(sprite_table, ivec2(0, sprite), 0);
			vec4 b = texelFetch(sprite_table, ivec2(1, sprite), 0);
			vec2 full = b.xy * size;
			uv = a.xy + q * a.zw;
			if (kind == 2) {
				// Knocked off its feet: tips over with gathering speed, bounces once.
				float fall = clamp(t / INSTANCE_CUSTOM.w, 0.0, 1.0);
				float tip = fall * fall * INSTANCE_CUSTOM.z;
				float after = t - INSTANCE_CUSTOM.w;
				if (after > 0.0) tip = INSTANCE_CUSTOM.z - 0.10 * abs(sin(after * 11.0)) * exp(-after * 9.0);
				vec2 local = (q - b.zw) * full;
				local.x *= turn;
				local = rot(local, tip * turn);
				local.y *= mix(1.0, 0.72, fall);
				world = p + v * fall + local - vec2(0.0, sin(fall * PI) * 5.0);
				tint.a *= 1.0 - smoothstep(0.78, 1.0, k);
				more.x = 0.32 * smoothstep(0.0, 0.6, t);
			} else if (kind == 4) {
				float drop = k * k;
				vec2 local = (q - b.zw) * full;
				local.x += sin(t * 55.0) * 2.4 * (1.0 - k * 0.5);
				local = rot(local, sin(t * 21.0) * 0.012);
				world = p + local + vec2(0.0, drop * full.y * 0.95);
				more = vec4(0.0, p.y * cam.x + cam.z, drop, 0.0);
			} else {
				vec2 c = (q - 0.5) * full;
				float grow = kind == 0 ? mix(1.0, INSTANCE_CUSTOM.w, sqrt(k)) : 1.0;
				if (kind == 3) c = (q - vec2(0.5, 0.82)) * full;
				world = at + rot(c * grow, turn + (kind == 0 ? t * 0.35 * sign(turn) : 0.0));
			}
		}
		VERTEX = world * cam.x + cam.yz;
		if (kind == 4) more.z = VERTEX.y;
	}
}
void fragment() {
	int kind = int(info.x + 0.5);
	float k = info.z;
	vec4 o;
	if (kind == 5) {
		float r = length(uv * 2.0 - 1.0) * 1.1;
		float w = mix(0.34, 0.05, k);
		float a = (1.0 - smoothstep(0.0, w, abs(r - 1.0 + w))) * (1.0 - k) * tint.a;
		o = vec4(tint.rgb * a, a);
	} else if (info.y < 0.0) {
		vec2 c = uv * 2.0 - 1.0;
		float r = length(c);
		float a = info.y < -2.5 ? (1.0 - smoothstep(0.1, 1.0, abs(c.x))) * (1.0 - smoothstep(0.2, 1.0, abs(c.y)))
			: info.y < -1.5 ? 1.0 - smoothstep(0.15, 1.0, r) : 1.0 - smoothstep(0.62, 1.0, r);
		float fade = kind == 3 ? 1.0 - smoothstep(0.7, 1.0, k) : 1.0 - k * k;
		a *= tint.a * fade;
		o = vec4(tint.rgb * a, a);
	} else {
		vec4 s = texture(atlas, uv, -0.5);
		vec2 c = texture(cloth, uv, -0.5).ra;
		vec3 rgb = s.rgb * max(s.a - c.y, 0.0) + tint.rgb * min(c.x * 1.3, 1.25) * c.y;
		if (kind == 0) rgb = s.rgb * s.a * tint.rgb;
		rgb = mix(rgb, vec3(dot(rgb, vec3(0.3, 0.5, 0.2))) * vec3(0.72, 0.66, 0.62), more.x * 1.6);
		float a = tint.a;
		if (kind == 0) a *= smoothstep(0.0, 0.08, k) * (1.0 - smoothstep(0.35, 1.0, k));
		else if (kind == 3) a *= smoothstep(0.0, 0.01, k) * (1.0 - smoothstep(0.85, 1.0, k));
		else if (kind == 1) a *= 1.0 - smoothstep(0.8, 1.0, k);
		else if (kind == 4) { a *= 1.0 - smoothstep(0.82, 1.0, k); if (more.z > more.y) a = 0.0; rgb *= 1.0 - 0.35 * k; }
		o = vec4(rgb, s.a) * a;
	}
	o.a *= 1.0 - info.w; // light adds, it doesn't cover
	COLOR = o;
}
"""
