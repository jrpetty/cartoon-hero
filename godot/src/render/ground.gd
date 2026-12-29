## The ground, painted by a shader.
##
## Godot-only: the TS bakes each map to a picture at half resolution and lays
## fine detail over it close up. Here nine painted ground textures are blended
## on the GPU from the map itself: edges between kinds wander with noise, and
## high ground is lit and shaded by its slopes. That is done once, into a
## texture (`BAKE`); each frame then only shows it (`SHOW`), putting back the
## finest grain of the paintings close up and adding what moves — ripples,
## glints and surf on the water, the shadows of clouds over the land.
class_name Ground
extends RefCounted

const Terrain = TerrainKinds.Terrain
const MAX_PX := 4096  ## the baked picture's largest side
const MARGIN := 14.0  ## tiles drawn past the map's edge, fading into the dark

## kind → [ground texture, tint] by biome (falling back to "temperate").
const LOOK := {
	"temperate": {
		Terrain.Grass: ["grass", Color(1.0, 1.0, 1.0)], Terrain.GrassDark: ["grass", Color(0.78, 0.86, 0.74)],
		Terrain.Dirt: ["dirt", Color(0.92, 1.0, 1.0)], Terrain.Water: ["sand", Color(0.72, 0.72, 0.62)],
		Terrain.Sand: ["sand", Color(0.98, 0.98, 0.94)], Terrain.Forest: ["forest", Color(1.55, 1.6, 1.4)],
		Terrain.Rock: ["rock", Color(0.8, 0.8, 0.82)], Terrain.Hill: ["hill", Color(1.0, 1.06, 0.95)],
		Terrain.Marsh: ["marsh", Color(1.5, 1.5, 1.4)], Terrain.Snow: ["snow", Color(0.92, 0.94, 0.98)],
		Terrain.Shallow: ["sand", Color(0.82, 0.82, 0.72)],
	},
	"arid": {
		Terrain.Grass: ["dry", Color(1.0, 1.04, 0.92)], Terrain.GrassDark: ["dry", Color(0.86, 0.92, 0.8)],
		Terrain.Dirt: ["dry", Color(1.0, 0.97, 0.92)], Terrain.Rock: ["rock", Color(1.12, 0.78, 0.62)],
		Terrain.Hill: ["hill", Color(1.2, 1.02, 0.8)], Terrain.Forest: ["dry", Color(0.72, 0.82, 0.6)],
	},
	"alpine": {
		Terrain.Grass: ["snow", Color(0.83, 0.86, 0.90)], Terrain.GrassDark: ["hill", Color(0.92, 1.0, 1.0)],
		Terrain.Dirt: ["rock", Color(0.95, 0.94, 0.94)], Terrain.Forest: ["hill", Color(0.74, 0.86, 0.86)],
		Terrain.Hill: ["snow", Color(0.92, 0.95, 1.0)], Terrain.Sand: ["snow", Color(0.80, 0.82, 0.86)],
		Terrain.Marsh: ["hill", Color(0.7, 0.85, 0.85)],
	},
	"wetland": {
		Terrain.Grass: ["grass", Color(0.86, 0.95, 0.88)], Terrain.GrassDark: ["grass", Color(0.68, 0.8, 0.7)],
		Terrain.Dirt: ["dirt", Color(0.86, 0.88, 0.82)],
	},
}

var item := RID()
var mat := ShaderMaterial.new()
var layer: GpuLayer = null  ## the baked ground (alpha: how deep the water is)
var scale := 1.0  ## baked pixels per world unit
static var _noise: ImageTexture = null
static var _bake: Shader = null
static var _show: Shader = null
static var _means: Array[Color] = []


func _init(map: Dictionary) -> void:
	SpriteArt.ensure()
	var cols: int = map.cols
	var rows: int = map.rows
	var terr: PackedByteArray = map.terrain
	var T_: float = C.TILE
	if _bake == null:
		_bake = Shader.new()
		_bake.code = BAKE
		_show = Shader.new()
		_show.code = SHOW
	var bake := ShaderMaterial.new()
	bake.shader = _bake
	mat.shader = _show
	var biome := Scenery.biomeOf(map)
	var layers := PackedInt32Array()
	var tints := PackedVector3Array()
	for k in 11:
		var l = LOOK.get(biome, {}).get(k, LOOK.temperate[k])
		layers.append(SpriteArt.GROUNDS.find(l[0]))
		tints.append(Vector3(l[1].r, l[1].g, l[1].b))
	var kinds := ImageTexture.create_from_image(Image.create_from_data(cols, rows, false, Image.FORMAT_R8, terr))
	bake.set_shader_parameter("layer_of", layers)
	bake.set_shader_parameter("tint_of", tints)
	bake.set_shader_parameter("kinds", kinds)
	bake.set_shader_parameter("fields", ImageTexture.create_from_image(_fields(terr, cols, rows)))
	bake.set_shader_parameter("grounds", SpriteArt.grounds)
	bake.set_shader_parameter("noise_tex", noise())
	bake.set_shader_parameter("map_size", Vector2(cols, rows))
	bake.set_shader_parameter("tile", T_)
	if biome == "alpine":
		bake.set_shader_parameter("beach_tint", Vector3(0.66, 0.74, 0.86))
	elif biome == "wetland":
		bake.set_shader_parameter("beach_tint", Vector3(0.62, 0.62, 0.5))
	var m := MARGIN * T_
	var whole := Rect2(-m, -m, cols * T_ + m * 2, rows * T_ + m * 2)
	scale = minf(1.0, MAX_PX / maxf(whole.size.x, whole.size.y))
	layer = GpuLayer.new(int(ceilf(whole.size.x * scale)), int(ceilf(whole.size.y * scale)))
	layer.keep(bake)
	var it := layer.item()
	RenderingServer.canvas_item_set_material(it, bake.get_rid())
	RenderingServer.canvas_item_set_transform(it, Transform2D(0.0, Vector2(scale, scale), 0.0, Vector2(m, m) * scale))
	RenderingServer.canvas_item_add_rect(it, whole, Color.WHITE)
	layer.render()

	RenderingServer.material_set_param(mat.get_rid(), "baked", layer.tex)
	mat.set_shader_parameter("noise_tex", noise())
	mat.set_shader_parameter("grounds", SpriteArt.grounds)
	mat.set_shader_parameter("kinds", kinds)
	mat.set_shader_parameter("layer_of", layers)
	mat.set_shader_parameter("map_size", Vector2(cols, rows))
	mat.set_shader_parameter("tile", T_)
	mat.set_shader_parameter("origin", whole.position)
	mat.set_shader_parameter("extent", whole.size)
	# How many mip levels of a painting (512 px over 7.3 tiles) the bake lost.
	mat.set_shader_parameter("lost", maxf(0.0, log(512.0 / (7.3 * T_ * scale)) / log(2.0)))
	item = RenderingServer.canvas_item_create()
	RenderingServer.canvas_item_set_material(item, mat.get_rid())
	RenderingServer.canvas_item_add_rect(item, whole, Color.WHITE)


## Smooth fields the shader reads between cells: R how far into the water (or
## out of it: 0.5 is the shoreline, a step of 1 is 8 cells), G how high the
## ground stands, B how wooded, A how close to a mountain.
static func _fields(terr: PackedByteArray, cols: int, rows: int) -> Image:
	var n := cols * rows
	var land := PackedFloat32Array()
	var sea := PackedFloat32Array()
	land.resize(n)
	sea.resize(n)
	for i in n:
		var w := terr[i] == Terrain.Water
		land[i] = 0.0 if w else 9.0
		sea[i] = 9.0 if w else 0.0
	_spread(land, cols, rows)
	_spread(sea, cols, rows)
	var im := Image.create(cols, rows, false, Image.FORMAT_RGBA8)
	var shore := PackedFloat32Array()
	shore.resize(n)
	for y in rows:
		for x in cols:
			var i := y * cols + x
			var d := sea[i] - 0.5 if sea[i] > 0.0 else 0.5 - land[i]
			shore[i] = d
	# Round off the corners the cells leave in a shoreline: two soft passes…
	for pass_ in 2:
		var from := shore.duplicate()
		for y in rows:
			for x in cols:
				var sum := 0.0
				for dy in range(-1, 2):
					for dx in range(-1, 2):
						sum += from[clampi(y + dy, 0, rows - 1) * cols + clampi(x + dx, 0, cols - 1)] * (2 - absi(dx)) * (2 - absi(dy))
				shore[y * cols + x] = sum / 16.0
	# …but keep every cell on its own side (the shore is where units stop), by
	# a hair along a coast and firmly for a one-cell pond, islet or channel.
	for y in rows:
		for x in cols:
			var i := y * cols + x
			var k := terr[i]
			var wet := k == Terrain.Water
			var odd := 0
			for dy in range(-1, 2):
				for dx in range(-1, 2):
					if (terr[clampi(y + dy, 0, rows - 1) * cols + clampi(x + dx, 0, cols - 1)] == Terrain.Water) != wet:
						odd += 1
			var hold := 0.45 if odd >= 7 else (0.3 if odd == 6 else (0.34 if odd == 5 else (0.06 if odd == 4 else 0.16)))
			var d := maxf(shore[i], hold) if wet else minf(shore[i], -hold)
			im.set_pixel(x, y, Color(0.5 + d / 8.0, 1.0 if k == Terrain.Hill else (0.75 if k == Terrain.Rock else 0.0),
				1.0 if k == Terrain.Forest else 0.0, 1.0 if k == Terrain.Rock else 0.0))
	im.resize(cols * 2, rows * 2, Image.INTERPOLATE_CUBIC)
	return im


## Turn "0 here, 9 elsewhere" into the distance to the nearest 0, in cells.
static func _spread(d: PackedFloat32Array, cols: int, rows: int) -> void:
	for y in rows:
		for x in cols:
			var i := y * cols + x
			var v := d[i]
			if x > 0: v = minf(v, d[i - 1] + 1.0)
			if y > 0:
				v = minf(v, d[i - cols] + 1.0)
				if x > 0: v = minf(v, d[i - cols - 1] + 1.4)
				if x < cols - 1: v = minf(v, d[i - cols + 1] + 1.4)
			d[i] = v
	for y in range(rows - 1, -1, -1):
		for x in range(cols - 1, -1, -1):
			var i := y * cols + x
			var v := d[i]
			if x < cols - 1: v = minf(v, d[i + 1] + 1.0)
			if y < rows - 1:
				v = minf(v, d[i + cols] + 1.0)
				if x < cols - 1: v = minf(v, d[i + cols + 1] + 1.4)
				if x > 0: v = minf(v, d[i + cols - 1] + 1.4)
			d[i] = v


## The colour a kind of ground averages out to (the minimap paints with it).
static func meanColor(kind: int, biome: String) -> Color:
	if kind == Terrain.Water:
		return Color(0.13, 0.32, 0.46)
	var l = LOOK.get(biome, {}).get(kind, LOOK.temperate[kind])
	if _means.is_empty():
		SpriteArt.ensure()
		for i in SpriteArt.GROUNDS.size():
			var im := SpriteArt.grounds.get_layer_data(i)
			if im == null:  # no graphics card to read it back from (headless)
				_means.append(Color(0.4, 0.42, 0.28))
				continue
			im.resize(1, 1, Image.INTERPOLATE_TRILINEAR)
			_means.append(im.get_pixel(0, 0))
	return _means[SpriteArt.GROUNDS.find(l[0])] * l[1]


## A tiling noise picture: four independent channels, coarse to fine.
static func noise() -> ImageTexture:
	if _noise == null:
		var ims: Array[Image] = []
		for i in 4:
			var n := FastNoiseLite.new()
			n.seed = 7 + i * 13
			n.frequency = [0.012, 0.03, 0.06, 0.11][i]
			n.fractal_octaves = 3
			ims.append(n.get_seamless_image(256, 256))
		var data := PackedByteArray()
		data.resize(256 * 256 * 4)
		var ch: Array[PackedByteArray] = []
		for im in ims:
			im.convert(Image.FORMAT_L8)
			ch.append(im.get_data())
		for i in 256 * 256:
			data[i * 4] = ch[0][i]
			data[i * 4 + 1] = ch[1][i]
			data[i * 4 + 2] = ch[2][i]
			data[i * 4 + 3] = ch[3][i]
		var out := Image.create_from_data(256, 256, false, Image.FORMAT_RGBA8, data)
		out.generate_mipmaps()
		_noise = ImageTexture.create_from_image(out)
	return _noise


func frame(clock: float, zoom: float, simple: bool) -> void:
	mat.set_shader_parameter("clock", clock)
	mat.set_shader_parameter("grain", 0.0 if simple else clampf((zoom / scale - 0.8) * 2.5, 0.0, 1.0))
	mat.set_shader_parameter("far", zoom / scale < 0.75)
	mat.set_shader_parameter("simple", simple)


func free_gpu() -> void:
	if item.is_valid():
		RenderingServer.free_rid(item)
	item = RID()
	if layer != null:
		layer.free_layer()
	layer = null


const BAKE := """
shader_type canvas_item;
render_mode unshaded, blend_disabled;
const float SAND = 3.0; // its place in the ground pictures
uniform sampler2D kinds : filter_nearest, repeat_disable;
uniform sampler2D fields : filter_linear, repeat_disable;
uniform sampler2DArray grounds : filter_linear_mipmap, repeat_enable;
uniform sampler2D noise_tex : filter_linear_mipmap, repeat_enable;
uniform int layer_of[11];
uniform vec3 tint_of[11];
uniform vec2 map_size;
uniform float tile = 32.0;
uniform vec3 beach_tint = vec3(0.90, 0.93, 0.88);
uniform float beach_amount = 0.88;
varying vec2 wp; // where we are, in tiles

void vertex() { wp = VERTEX / tile; }

int kind_at(vec2 cell) {
	return int(texelFetch(kinds, ivec2(clamp(cell, vec2(0.0), map_size - 1.0)), 0).r * 255.0 + 0.5);
}

vec3 ground(int k, vec4 n) {
	float l = float(layer_of[k]);
	// Two sizes of the same painting, mixed by noise, hide its repeats.
	vec3 a = texture(grounds, vec3(wp / 7.3, l)).rgb;
	a = mix(a, texture(grounds, vec3(wp.yx / 11.9 + 0.37, l)).rgb, smoothstep(0.38, 0.62, n.x));
	a *= tint_of[k];
	// Bare earth is never quite bare: grass creeps back over it in patches.
	if (k == 2) a = mix(a, texture(grounds, vec3(wp / 6.1, float(layer_of[0]))).rgb * tint_of[0], smoothstep(0.50, 0.66, n.z) * 0.8);
	return a;
}

void fragment() {
	vec4 n1 = texture(noise_tex, wp / 41.0);
	vec4 n2 = texture(noise_tex, wp / 9.0 + 0.31);
	// Edges wander: look up the map a little off to the side.
	vec2 p = wp + (vec2(n2.y, n2.z) - 0.5) * 1.15 + (vec2(n1.z, n1.w) - 0.5) * 0.7 - 0.5;
	vec2 c = floor(p), f = p - c;
	f = smoothstep(0.04, 0.96, f);
	int k0 = kind_at(c), k1 = kind_at(c + vec2(1.0, 0.0)), k2 = kind_at(c + vec2(0.0, 1.0)), k3 = kind_at(c + vec2(1.0, 1.0));
	vec4 w = vec4((1.0 - f.x) * (1.0 - f.y), f.x * (1.0 - f.y), (1.0 - f.x) * f.y, f.x * f.y);
	// The same ground at several corners is looked up once.
	if (k1 == k0) { w.x += w.y; w.y = 0.0; }
	if (k2 == k0) { w.x += w.z; w.z = 0.0; } else if (k2 == k1) { w.y += w.z; w.z = 0.0; }
	if (k3 == k0) { w.x += w.w; w.w = 0.0; } else if (k3 == k1) { w.y += w.w; w.w = 0.0; } else if (k3 == k2) { w.z += w.w; w.w = 0.0; }
	vec3 col = vec3(0.0); float sum = 0.0;
	// Where two grounds meet, the brighter grains of each show through first.
	if (w.x > 0.004) { vec3 g = ground(k0, n1); float q = pow(w.x, 1.6) * (0.25 + dot(g, vec3(0.5))); col += g * q; sum += q; }
	if (w.y > 0.004) { vec3 g = ground(k1, n1); float q = pow(w.y, 1.6) * (0.25 + dot(g, vec3(0.5))); col += g * q; sum += q; }
	if (w.z > 0.004) { vec3 g = ground(k2, n1); float q = pow(w.z, 1.6) * (0.25 + dot(g, vec3(0.5))); col += g * q; sum += q; }
	if (w.w > 0.004) { vec3 g = ground(k3, n1); float q = pow(w.w, 1.6) * (0.25 + dot(g, vec3(0.5))); col += g * q; sum += q; }
	col /= max(sum, 0.0001);
	// Broad light and dark, warm and cool, over the whole map.
	float broad = (n1.x + texture(noise_tex, wp.yx / 58.0 + 0.23).x) * 0.5;
	col *= 0.84 + 0.32 * broad;
	col *= mix(vec3(0.96, 1.0, 1.05), vec3(1.05, 1.0, 0.93), n1.y);

	vec2 fuv = (wp + (n2.xy - 0.5) * 0.24) / map_size;
	vec2 e = 0.75 / map_size;
	vec4 fd = texture(fields, fuv);
	// Slopes: lit from the upper left, in shade on the far side.
	float hx = texture(fields, fuv + vec2(e.x, 0.0)).g - texture(fields, fuv - vec2(e.x, 0.0)).g;
	float hy = texture(fields, fuv + vec2(0.0, e.y)).g - texture(fields, fuv - vec2(0.0, e.y)).g;
	float slope = clamp((hx * 0.75 + hy) * 0.62, -0.45, 0.45);
	col *= 1.0 + slope * (slope > 0.0 ? 0.75 : 1.15);
	col *= mix(1.0, 0.74, smoothstep(0.1, 0.9, fd.a)); // the feet of mountains lie in shade
	col *= mix(1.0, 0.86, smoothstep(0.15, 0.8, fd.b));

	// Water. `deep` is cells in from the shore, below zero on land.
	float deep = (fd.r - 0.5) * 8.0 + (n2.z - 0.5) * 0.3;
	float ford = 0.0;
	if (k0 == 10) ford += w.x; if (k1 == 10) ford += w.y; if (k2 == 10) ford += w.z; if (k3 == 10) ford += w.w;
	float open = smoothstep(-0.03, 0.05, deep);
	float wet = max(open, ford * 0.62);
	if (deep > -2.4) {
		// A beach, darker where the water has just been.
		vec3 beach = texture(grounds, vec3(wp / 5.3, SAND)).rgb * beach_tint;
		col = mix(col, beach, smoothstep(-1.05, -0.4, deep + (n2.w - 0.5) * 0.9) * beach_amount);
		col *= 1.0 - 0.24 * smoothstep(-0.36, -0.02, deep);
	}
	if (wet > 0.001) {
		float d = 1.0 - exp(-max(deep, 0.0) * 0.55);
		vec3 bed = texture(grounds, vec3(wp / 5.3, SAND)).rgb;
		vec3 water = mix(vec3(0.27, 0.62, 0.68), vec3(0.085, 0.27, 0.42), d);
		water = mix(bed * vec3(0.62, 0.95, 0.98), water, 0.55 + 0.45 * smoothstep(0.0, 1.1, deep));
		water *= 1.0 + (n1.x - 0.5) * 0.25;
		float cover = deep < 0.0 ? 0.55 : mix(0.80, 1.0, smoothstep(0.0, 0.5, deep));
		col = mix(col, water, wet * cover);
	}

	// Past the edge of the map the land falls away into the dark.
	vec2 q = max(max(-wp, wp - map_size), vec2(0.0));
	float off = length(q) + (n2.x - 0.5) * 1.6 * step(0.01, max(q.x, q.y));
	col *= 1.0 - smoothstep(0.0, 9.0, off) * 0.97;
	if (max(q.x, q.y) > 0.0) col *= 0.80;
	COLOR = vec4(col, clamp((deep + 0.5) / 4.0, 0.0, 1.0));
}
"""

const SHOW := """
shader_type canvas_item;
render_mode unshaded, blend_disabled;
uniform sampler2D baked : filter_linear, repeat_disable;
uniform sampler2D kinds : filter_nearest, repeat_disable;
uniform sampler2DArray grounds : filter_linear_mipmap, repeat_enable;
uniform sampler2D noise_tex : filter_linear_mipmap, repeat_enable;
uniform int layer_of[11];
uniform vec2 map_size;
uniform vec2 origin;
uniform vec2 extent;
uniform float tile = 32.0;
uniform float clock = 0.0;
uniform float grain = 0.0; // how much of the paintings' finest grain to put back
uniform float lost = 1.0;
uniform bool far = false;
uniform bool simple = false;
varying vec2 wp;
void vertex() { wp = VERTEX / tile; UV = (VERTEX - origin) / extent; }
void fragment() {
	vec4 b;
	if (far) { // several baked pixels to one on screen: average them
		vec2 h = fwidth(UV) * 0.25;
		b = (texture(baked, UV + h) + texture(baked, UV - h) + texture(baked, UV + vec2(h.x, -h.y)) + texture(baked, UV + vec2(-h.x, h.y))) * 0.25;
	} else b = texture(baked, UV);
	vec3 col = b.rgb;
	float deep = b.a * 4.0 - 0.5;
	if (deep < 0.12 && grain > 0.01) {
		int k = int(texelFetch(kinds, ivec2(clamp(floor(wp), vec2(0.0), map_size - 1.0)), 0).r * 255.0 + 0.5);
		vec3 at = vec3(wp / 7.3, float(layer_of[k]));
		vec3 fine = texture(grounds, at, -0.5).rgb, soft = textureLod(grounds, at, lost + 0.7).rgb;
		col *= mix(vec3(1.0), clamp((fine + 0.04) / (soft + 0.04), 0.5, 1.7), grain);
	}
	if (deep > 0.0) {
		vec4 na = texture(noise_tex, wp / 17.0 + vec2(clock * 0.006, clock * 0.004));
		vec4 nb = texture(noise_tex, wp / 11.0 - vec2(clock * 0.005, -clock * 0.007) + 0.5);
		vec2 r1 = na.yz, r2 = nb.zw;
		float ripple = r1.x + r2.x - 1.0;
		col *= 1.0 + ripple * 0.42;
		// Light through the ripples, dancing on the bed near the shore.
		float caustic = pow(1.0 - abs(r1.y + r2.y - 1.0), 16.0);
		col += caustic * vec3(0.16, 0.22, 0.19) * (0.2 + 0.8 * exp(-deep * 0.55));
		// Glints.
		float glint = smoothstep(0.66, 0.74, r1.x * 0.5 + r2.y * 0.5) * smoothstep(0.5, 0.65, nb.x);
		col += glint * vec3(0.55, 0.60, 0.58);
		// Surf: lines of foam that run in to the shore and break there.
		float line = deep + ripple * 0.35;
		float run = fract(line * 0.85 + clock * 0.16 + na.x * 0.8);
		float foam = smoothstep(0.80, 0.93, run) * smoothstep(1.0, 0.96, run) * smoothstep(1.7, 0.3, line) * (0.35 + 0.65 * r2.x) * 0.75;
		foam += smoothstep(0.24, 0.10, line) * (0.45 + 0.55 * smoothstep(0.35, 0.65, r2.x + 0.25 * sin(clock * 0.8 + na.x * 9.0)));
		col = mix(col, vec3(0.93, 0.97, 0.96), clamp(foam, 0.0, 1.0) * 0.85 * smoothstep(0.0, 0.05, deep));
	}
	if (!simple) {
		float cloud = texture(noise_tex, wp / 120.0 + vec2(clock * 0.0022, clock * 0.0011)).x;
		col *= 1.0 - 0.17 * smoothstep(0.52, 0.72, cloud);
	}
	COLOR = vec4(col, 1.0);
}
"""
