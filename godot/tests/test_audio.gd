extends TestCase
# Every sound the game asks for is in assets/audio, is audible, and the two
# layers of each tune line up.


static func samples(s: AudioStreamOggVorbis) -> PackedVector2Array:
	var pb := s.instantiate_playback()
	pb.start()
	var out := pb.mix_audio(1.0, int(minf(s.get_length(), 3.0) * AudioServer.get_mix_rate()))
	pb.stop()
	return out


func test_every_effect_is_there_and_audible() -> void:
	for n in audio.SFX:
		var files: Array = audio.files_of(n)
		eq(files.size(), audio.SFX[n], n)
		for f in files:
			var s := load(f) as AudioStreamOggVorbis
			check(s != null, f)
			var peak := 0.0
			for v in samples(s):
				peak = maxf(peak, maxf(absf(v.x), absf(v.y)))
			check(peak > 0.08 and peak < 1.05, "%s peaks at %.2f" % [f, peak])


func test_every_name_played_exists() -> void:
	var re := RegEx.create_from_string("(?:audio\\.play(?:At)?|sfx\\.call|at\\.call)\\(\"([a-zA-Z]+)\"")
	var n := 0
	for f in ["res://src/main.gd", "res://src/ui/hud.gd", "res://src/ui/screens.gd", "res://src/ui/warband_screen.gd", "res://src/ui/editor_screen.gd"]:
		if not FileAccess.file_exists(f):
			continue
		for m in re.search_all(FileAccess.get_file_as_string(f)):
			n += 1
			check(audio.SFX.has(m.get_string(1)), "%s plays %s" % [f, m.get_string(1)])
	check(n > 50, "found %d calls" % n)


func test_a_tunes_two_layers_are_the_same_length() -> void:
	for t in audio.TUNES:
		var a := load(audio.DIR + t + ".ogg") as AudioStreamOggVorbis
		var b := load(audio.DIR + t + "_war.ogg") as AudioStreamOggVorbis
		check(absf(a.get_length() - b.get_length()) < 0.01, "%s: %.3f and %.3f" % [t, a.get_length(), b.get_length()])
		check(a.get_length() > 60.0, "long enough not to nag")
