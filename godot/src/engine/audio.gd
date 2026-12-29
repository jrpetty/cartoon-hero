## engine/audio.ts — everything you hear.
##
## The TS build synthesises bleeps live through WebAudio. Here every sound is a
## file in assets/audio, baked by tools/bake_audio.py (instruments, impacts and
## a hall modelled in numpy — no recordings). What this node adds:
##   - several takes of each effect, never the same one twice running, with a
##     little pitch and level drift, and a cap on how many of a kind overlap;
##   - `playAt`: a sound placed on the screen, so a fight on the left is heard
##     on the left and one off the edge is faint;
##   - music in two layers of equal length, a calm one and a battle one, faded
##     by how hot the fighting is, and a tune of its own for the title screen;
##   - the air: birds by day, crickets by night, rain.
##
## Autoload name `audio`, so call sites read as in TS: `audio.play("ui")`.
extends Node

const DIR := "res://assets/audio/"
## Effect -> how many takes there are (1 = a single file without a number).
const SFX := {
	"select": 4, "command": 4, "build": 4, "complete": 1, "sword": 7, "bow": 5, "arrowHit": 5, "siege": 4,
	"collapse": 3, "death": 5, "alert": 1, "ui": 3, "coin": 3, "tick": 2, "reveal": 1, "levelup": 1,
	"chop": 4, "pick": 4, "power": 2, "heal": 1, "victory": 1, "defeat": 1,
}
## Played over the music, which steps back for them.
const STINGERS := ["victory", "defeat", "levelup", "reveal", "alert"]
const TUNES := ["music_hearth", "music_road", "music_vigil"]
const TITLE := "music_title"
const AIRS := ["air_day", "air_night", "air_rain"]
const SAME_AT_ONCE := 4  ## of one effect
const MUSIC_LIFT := 5.0  ## dB: the baked music leaves headroom

var masterVol := 0.8
var sfxVol := 0.7
var musicVol := 0.35
var muted := false

var _takes: Dictionary = {}  # name -> Array[AudioStream]
var _last_take: Dictionary = {}
var _voices: Array[AudioStreamPlayer] = []
var _placed: Array[AudioStreamPlayer2D] = []
var _next_voice := 0
var _next_placed := 0
var _sounding: Dictionary = {}  # name -> Array of times its recent plays end
var _rng := RandomNumberGenerator.new()
var _on := false  ## false when headless: nothing is loaded or played

var _tune := ""
var _tune_player: AudioStreamPlayer
var _tune_sync: AudioStreamSynchronized
var _old_player: AudioStreamPlayer  ## the tune on its way out
var _tune_vol := 0.0
var _old_vol := 0.0
var _loops := 0
var _was_at := 0.0
var _tune_i := -1
var _war := 0.0
var _duck := 0.0
var _airs: Dictionary = {}
var _air_vol := {"air_day": 0.0, "air_night": 0.0, "air_rain": 0.0}
var _wanted: Dictionary = {}  # resources being loaded on a thread


func _ready() -> void:
	_rng.randomize()
	_ensure_bus("SFX")
	_ensure_bus("Music")
	_ensure_bus("Air")
	_on = DisplayServer.get_name() != "headless"
	if AudioServer.get_bus_effect_count(0) == 0:
		AudioServer.add_bus_effect(0, AudioEffectHardLimiter.new())  # a big battle must not crackle
	applyVolumes()
	if not _on:
		return
	for i in 16:
		var p := AudioStreamPlayer.new()
		p.bus = "SFX"
		add_child(p)
		_voices.append(p)
	for i in 24:
		var p := AudioStreamPlayer2D.new()
		p.bus = "SFX"
		p.attenuation = 1.4
		p.max_distance = 2600
		p.panning_strength = 0.8
		add_child(p)
		_placed.append(p)
	for n in SFX:
		_takes[n] = _load_takes(n)
	_want(TITLE)
	for n in AIRS:
		_want(n)


static func files_of(n: String) -> Array:
	var count: int = SFX.get(n, 1)
	if count == 1:
		return [DIR + n + ".ogg"]
	return range(1, count + 1).map(func(k): return "%s%s_%d.ogg" % [DIR, n, k])


func _load_takes(n: String) -> Array:
	return files_of(n).map(func(f): return load(f)).filter(func(s): return s != null)


func _want(n: String) -> void:
	if _wanted.has(n) or not ResourceLoader.exists(DIR + n + ".ogg"):
		return
	_wanted[n] = null
	ResourceLoader.load_threaded_request(DIR + n + ".ogg")


## A long piece, once it has loaded; null until then.
func _got(n: String) -> AudioStream:
	_want(n)
	if _wanted.get(n) == null and _wanted.has(n):
		if ResourceLoader.load_threaded_get_status(DIR + n + ".ogg") != ResourceLoader.THREAD_LOAD_LOADED:
			return null
		var s := ResourceLoader.load_threaded_get(DIR + n + ".ogg") as AudioStreamOggVorbis
		if s != null:
			s.loop = true
		_wanted[n] = s
	return _wanted.get(n)


func _ensure_bus(bus_name: String) -> void:
	if AudioServer.get_bus_index(bus_name) == -1:
		AudioServer.add_bus()
		var i := AudioServer.bus_count - 1
		AudioServer.set_bus_name(i, bus_name)
		AudioServer.set_bus_send(i, "Master")


## Browser autoplay shims — nothing to do in Godot, kept so call sites port as-is.
func ensure() -> void:
	pass


func resume() -> void:
	pass


func applyVolumes() -> void:
	AudioServer.set_bus_volume_db(0, linear_to_db(0.0001 if muted else maxf(0.0001, masterVol)))
	AudioServer.set_bus_volume_db(AudioServer.get_bus_index("SFX"), linear_to_db(maxf(0.0001, sfxVol)))
	AudioServer.set_bus_volume_db(AudioServer.get_bus_index("Air"), linear_to_db(maxf(0.0001, sfxVol)))
	AudioServer.set_bus_volume_db(AudioServer.get_bus_index("Music"), linear_to_db(maxf(0.0001, musicVol)) + MUSIC_LIFT)


# ----------------------------------------------------------------- effects --

## A take of the effect that isn't the one just heard, or null when too many of
## its kind are already sounding.
func _take(n: String) -> AudioStream:
	var takes: Array = _takes.get(n, [])
	if muted or takes.is_empty():
		return null
	var now := Time.get_ticks_msec() / 1000.0
	var ends: Array = _sounding.get(n, []).filter(func(t): return t > now)
	if ends.size() >= SAME_AT_ONCE:
		return null
	var k := _rng.randi() % takes.size()
	if takes.size() > 1 and k == _last_take.get(n, -1):
		k = (k + 1) % takes.size()
	_last_take[n] = k
	ends.append(now + minf(0.5, takes[k].get_length()))
	_sounding[n] = ends
	return takes[k]


func play(sfx_name: String, gain: float = 1.0) -> void:
	var s := _take(sfx_name)
	if s == null:
		return
	if STINGERS.has(sfx_name):
		_duck = maxf(_duck, minf(5.0, s.get_length()) * 0.7)
	var p := _voices[_next_voice]
	_next_voice = (_next_voice + 1) % _voices.size()
	p.stream = s
	p.pitch_scale = 1.0 if SFX[sfx_name] == 1 else _rng.randf_range(0.95, 1.06)
	p.volume_db = linear_to_db(gain) + _rng.randf_range(-1.5, 0.5)
	p.play()


## A sound at a place on the screen (in pixels), panned and faded by where that
## is. `near` is how loud things are at this zoom: closer in, more of them.
func playAt(sfx_name: String, sx: float, sy: float, gain: float = 1.0) -> void:
	if not _on:
		return
	var view := get_viewport().get_visible_rect().size
	# Off the screen by more than half its width: too far away to hear.
	var out := maxf(absf(sx / view.x - 0.5), absf(sy / view.y - 0.5)) - 0.5
	if out > 0.5:
		return
	var s := _take(sfx_name)
	if s == null:
		return
	var p := _placed[_next_placed]
	_next_placed = (_next_placed + 1) % _placed.size()
	p.stream = s
	p.position = Vector2(sx, sy)
	p.pitch_scale = _rng.randf_range(0.93, 1.07)
	p.volume_db = linear_to_db(maxf(0.001, gain * (1.0 - maxf(0.0, out) * 1.6))) + _rng.randf_range(-2.0, 0.5)
	p.play()


# ------------------------------------------------------------------- music --

## `intensity` (0..1) is the battle heat; it brings up the battle layer.
## Paused, the music steps back instead of stopping.
func updateMusic(dt: float, playing: bool, intensity: float = 0.0, title: bool = false) -> void:
	if not _on:
		return
	_duck = maxf(0.0, _duck - dt)
	# Quick to rise, slow to settle, so a skirmish's lull isn't a silence.
	var want := smoothstep(0.12, 0.55, intensity)
	_war = move_toward(_war, want, dt / (1.6 if want > _war else 7.0))
	if title != (_tune == TITLE) or _tune == "" or _loops >= (99 if title else 2):
		_start(TITLE if title else TUNES[(_tune_i + 1) % TUNES.size()])
	if _tune_player != null and _tune_player.playing:
		var at := _tune_player.get_playback_position()
		if at < _was_at - 1.0:
			_loops += 1
		_was_at = at
		_tune_vol = move_toward(_tune_vol, 1.0, dt / 2.5)
		var level := _tune_vol * (1.0 if playing else 0.45) * (0.4 if _duck > 0.0 else 1.0)
		_tune_player.volume_db = lerpf(_tune_player.volume_db, linear_to_db(maxf(0.0001, level)), 1.0 - exp(-dt * 5.0))
		if _tune_sync != null and _tune_sync.stream_count > 1:
			_tune_sync.set_sync_stream_volume(0, linear_to_db(1.0 - _war * 0.35))
			_tune_sync.set_sync_stream_volume(1, linear_to_db(maxf(0.0001, _war)))
	if _old_player != null:
		_old_vol = move_toward(_old_vol, 0.0, dt / 2.0)
		_old_player.volume_db = linear_to_db(maxf(0.0001, _old_vol))
		if _old_vol <= 0.0:
			_old_player.queue_free()
			_old_player = null


func _start(n: String) -> void:
	var calm := _got(n)
	var war: AudioStream = _got(n + "_war") if n != TITLE else null
	if calm == null or (war == null and n != TITLE):
		return  # still loading
	if _old_player != null:
		_old_player.queue_free()
	_old_player = _tune_player
	_old_vol = _tune_vol
	_tune = n
	if n != TITLE:
		_tune_i = TUNES.find(n)
		_want(TUNES[(_tune_i + 1) % TUNES.size()])
	_loops = 0
	_was_at = 0.0
	_tune_vol = 0.0
	_tune_sync = AudioStreamSynchronized.new()
	_tune_sync.stream_count = 1 if war == null else 2
	_tune_sync.set_sync_stream(0, calm)
	if war != null:
		_tune_sync.set_sync_stream(1, war)
		_tune_sync.set_sync_stream_volume(1, -80.0)
	_tune_player = AudioStreamPlayer.new()
	_tune_player.bus = "Music"
	_tune_player.stream = _tune_sync
	_tune_player.volume_db = -80.0
	add_child(_tune_player)
	_tune_player.play()


## The air of the place: `night` 0..1, `rain` 0..1, `level` 0 to fade it out.
func updateAir(dt: float, night: float, rain: float, level: float) -> void:
	if not _on:
		return
	var want := {"air_day": (1.0 - night) * (1.0 - rain * 0.8) * level, "air_night": night * (1.0 - rain * 0.7) * level, "air_rain": rain * level}
	for n in AIRS:
		_air_vol[n] = move_toward(_air_vol[n], want[n], dt / 2.5)
		var p: AudioStreamPlayer = _airs.get(n)
		if _air_vol[n] <= 0.0:
			if p != null and p.playing:
				p.stop()
			continue
		if p == null:
			var s := _got(n)
			if s == null:
				continue
			p = AudioStreamPlayer.new()
			p.bus = "Air"
			p.stream = s
			add_child(p)
			_airs[n] = p
		p.volume_db = linear_to_db(_air_vol[n])
		if not p.playing:
			p.play(_rng.randf() * p.stream.get_length())
