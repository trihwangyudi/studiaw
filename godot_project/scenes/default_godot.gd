extends Node2D

# ==============================================================================
# GHIBLI WINDY VALLEY — SKRIP RESMI GODOT 4.4.1 (GDScript + Node2D SceneTree)
# Kompatibel penuh dengan pratinjau real-time, seek timeline, & render MP4 16:9 / 9:16.
# Anda bisa mengedit skrip ini langsung di tab Studio -> Kode GDScript.
# ==============================================================================

var t: float = 0.0
var duration: float = 24.0

var cam: Camera2D
var sky_holder: Node2D
var far_holder: Node2D
var mid_holder: Node2D
var sky_layer: _SkyPainter
var far_hills_layer: _FarMountainsPainter
var mid_village_layer: _MidVillagePainter
var actors_layer: _CharactersPainter
var foreground_layer: _ForegroundMeadowPainter

const INK := Color(0.22, 0.14, 0.12, 1.0)


func _ready() -> void:
	_build_scene_tree()
	_apply_time(t)


func _build_scene_tree() -> void:
	if cam != null:
		return

	cam = Camera2D.new()
	cam.name = "GhibliCamera"
	cam.position = Vector2(640.0, 360.0)
	cam.enabled = true
	add_child(cam)

	# Gunakan Node2D paralaks eksplisit (bukan CanvasLayer terpisah)
	# agar sinkron 100% saat scene tree dijeda di pratinjau maupun render frame.
	sky_holder = Node2D.new()
	sky_holder.name = "SkyParallaxNode"
	sky_holder.z_index = -30
	add_child(sky_holder)

	sky_layer = _SkyPainter.new()
	sky_holder.add_child(sky_layer)

	far_holder = Node2D.new()
	far_holder.name = "FarMountainsParallaxNode"
	far_holder.z_index = -20
	add_child(far_holder)

	far_hills_layer = _FarMountainsPainter.new()
	far_holder.add_child(far_hills_layer)

	mid_holder = Node2D.new()
	mid_holder.name = "MidVillageParallaxNode"
	mid_holder.z_index = -10
	add_child(mid_holder)

	mid_village_layer = _MidVillagePainter.new()
	mid_holder.add_child(mid_village_layer)

	# 4. Tokoh Gadis & Kucing Hitam (World Space)
	actors_layer = _CharactersPainter.new()
	actors_layer.name = "CharactersNode"
	actors_layer.z_index = 0
	add_child(actors_layer)

	# 5. Rumput Depan, Bunga Liar & Partikel Angin
	foreground_layer = _ForegroundMeadowPainter.new()
	foreground_layer.name = "ForegroundMeadowNode"
	foreground_layer.z_index = 20
	add_child(foreground_layer)


func _set_duration(d: float) -> void:
	duration = maxf(1.0, d)


func _apply_time(new_t: float) -> void:
	t = new_t
	if cam == null:
		return

	# Sinematografi kamera lembut mengikuti hembusan angin
	var pan_x := sin(t * 0.34) * 34.0 + cos(t * 0.17) * 14.0
	var pan_y := sin(t * 0.48 + 0.5) * 10.0
	var cam_offset := Vector2(pan_x, pan_y)
	cam.position = Vector2(640.0, 360.0) + cam_offset

	# Terapkan paralaks deterministik terhadap pergeseran kamera
	if sky_holder != null:
		sky_holder.position = Vector2(cam_offset.x * 0.94, cam_offset.y * 0.96)
	if far_holder != null:
		far_holder.position = Vector2(cam_offset.x * 0.78, cam_offset.y * 0.86)
	if mid_holder != null:
		mid_holder.position = Vector2(cam_offset.x * 0.50, cam_offset.y * 0.70)

	# Normalisasi zoom terhadap ukuran viewport agar pas di pratinjau & ekspor (16:9 & 9:16)
	var vp_size := get_viewport_rect().size
	var fit_zoom := 1.0
	if vp_size.x > 0.0 and vp_size.y > 0.0:
		if vp_size.x >= vp_size.y:
			fit_zoom = minf(vp_size.x / 1280.0, vp_size.y / 720.0)
		else:
			fit_zoom = clampf(vp_size.y / 960.0, 0.52, 1.35)
	var breath := 1.0 + 0.025 * sin(t * 0.42)
	cam.zoom = Vector2.ONE * (fit_zoom * breath)

	for painter in [sky_layer, far_hills_layer, mid_village_layer, actors_layer, foreground_layer]:
		if painter != null:
			painter.t = t
			painter.queue_redraw()


# ==============================================================================
# LAYER 1: LANGIT CAT AIR & AWAN CUMULUS GHIBLI
# ==============================================================================
class _SkyPainter extends Node2D:
	var t: float = 0.0

	func _draw() -> void:
		# Gradien langit lebar agar bebas garis tepi saat pan kamera
		var top_y := -420.0
		var bot_y := 1180.0
		var bands := [
			[top_y, 90.0, Color(0.24, 0.51, 0.78), Color(0.41, 0.69, 0.89)],
			[90.0, 290.0, Color(0.41, 0.69, 0.89), Color(0.69, 0.87, 0.94)],
			[290.0, 520.0, Color(0.69, 0.87, 0.94), Color(0.95, 0.91, 0.78)],
			[520.0, bot_y, Color(0.95, 0.91, 0.78), Color(0.96, 0.85, 0.68)],
		]
		for b in bands:
			var y0: float = b[0]
			var y1: float = b[1]
			var c0: Color = b[2]
			var c1: Color = b[3]
			var pts := PackedVector2Array([
				Vector2(-420.0, y0), Vector2(1700.0, y0),
				Vector2(1700.0, y1), Vector2(-420.0, y1),
			])
			var cols := PackedColorArray([c0, c0, c1, c1])
			draw_polygon(pts, cols)

		# Matahari lembut dengan halo hangat
		var sun_pos := Vector2(1040.0, 128.0)
		draw_circle(sun_pos, 150.0, Color(1.0, 0.95, 0.80, 0.14))
		draw_circle(sun_pos, 96.0, Color(1.0, 0.96, 0.84, 0.28))
		draw_circle(sun_pos, 46.0, Color(1.0, 0.98, 0.90, 0.85))

		# Awan cumulus bergaya lukisan tangan
		var drift1 := fposmod(t * 11.0, 1880.0) - 320.0
		var drift2 := fposmod(t * 7.5 + 780.0, 1880.0) - 320.0
		var drift3 := fposmod(t * 14.5 + 1320.0, 1880.0) - 320.0
		_draw_cumulus(Vector2(drift1, 165.0), 1.05)
		_draw_cumulus(Vector2(drift2, 118.0), 0.78)
		_draw_cumulus(Vector2(drift3, 232.0), 0.66)

		# Kawanan burung kecil melintas di kejauhan
		for k in range(5):
			var bx := fposmod(t * 46.0 + k * 72.0, 1680.0) - 200.0
			var by := 145.0 + sin(t * 2.2 + k * 0.9) * 18.0 + k * 11.0
			var flap := sin(t * 9.5 + k * 1.3) * 5.0
			draw_line(Vector2(bx - 8.0, by - flap), Vector2(bx, by), Color(0.28, 0.34, 0.45, 0.65), 1.8, true)
			draw_line(Vector2(bx, by), Vector2(bx + 8.0, by - flap), Color(0.28, 0.34, 0.45, 0.65), 1.8, true)

	func _draw_cumulus(center: Vector2, sc: float) -> void:
		var puffs := [
			[Vector2(-86, 12), 48.0],
			[Vector2(-38, -14), 64.0],
			[Vector2(24, -22), 72.0],
			[Vector2(84, -2), 54.0],
			[Vector2(126, 18), 38.0],
			[Vector2(16, 22), 56.0],
		]
		# Bayangan bawah ungu-biru lembut
		for p in puffs:
			var offset: Vector2 = p[0]
			var rad: float = p[1]
			draw_circle(center + (offset + Vector2(0, 11)) * sc, rad * sc, Color(0.66, 0.76, 0.89, 0.72))
		# Isi awan krem hangat
		for p in puffs:
			var offset: Vector2 = p[0]
			var rad: float = p[1]
			draw_circle(center + offset * sc, rad * sc, Color(0.99, 0.97, 0.92, 0.95))
		# Sorotan cahaya puncak awan
		draw_circle(center + Vector2(-18, -32) * sc, 42.0 * sc, Color(1.0, 1.0, 0.97, 0.80))
		draw_circle(center + Vector2(36, -34) * sc, 46.0 * sc, Color(1.0, 1.0, 0.97, 0.80))


# ==============================================================================
# LAYER 2: PEGUNUNGAN BIRU ATMOSFERIK & KABUT LEMBAH
# ==============================================================================
class _FarMountainsPainter extends Node2D:
	var t: float = 0.0

	func _draw() -> void:
		# Puncak gunung terjauh
		var back_pts := PackedVector2Array([
			Vector2(-400, 960), Vector2(-400, 390),
			Vector2(-120, 325), Vector2(140, 365), Vector2(390, 275),
			Vector2(630, 345), Vector2(880, 255), Vector2(1130, 330),
			Vector2(1420, 285), Vector2(1680, 355), Vector2(1680, 960),
		])
		draw_colored_polygon(back_pts, Color(0.45, 0.64, 0.77, 0.85))

		# Kabut lembah tipis bergerak perlahan
		var mist_shift := sin(t * 0.25) * 30.0
		draw_rect(Rect2(-400 + mist_shift, 365, 2080, 95), Color(0.89, 0.93, 0.91, 0.24))

		# Pegunungan hijau kebiruan lapis kedua
		var mid_pts := PackedVector2Array([
			Vector2(-400, 980), Vector2(-400, 445),
			Vector2(-80, 405), Vector2(210, 370), Vector2(460, 420),
			Vector2(760, 362), Vector2(1030, 408), Vector2(1320, 368),
			Vector2(1680, 430), Vector2(1680, 980),
		])
		draw_colored_polygon(mid_pts, Color(0.32, 0.54, 0.56, 0.94))

		# Danau cermin di lembah
		var lake_pts := PackedVector2Array([
			Vector2(260, 472), Vector2(1040, 472),
			Vector2(1140, 528), Vector2(180, 528),
		])
		draw_colored_polygon(lake_pts, Color(0.48, 0.74, 0.84, 0.90))
		for i in range(6):
			var shimmer := sin(t * 2.6 + i * 1.1) * 14.0
			var y := 482.0 + i * 7.0
			draw_line(
				Vector2(420 + i * 45 + shimmer, y),
				Vector2(510 + i * 45 + shimmer, y),
				Color(1.0, 0.96, 0.84, 0.52),
				2.0,
				true,
			)


# ==============================================================================
# LAYER 3: BUKIT ZAMRUD, PONDOK ATAP TERAKOTA & KINCIR ANGIN
# ==============================================================================
class _MidVillagePainter extends Node2D:
	var t: float = 0.0

	func _draw() -> void:
		# Bukit kiri belakang
		var left_hill := PackedVector2Array()
		left_hill.append(Vector2(-400, 1020))
		for i in range(25):
			var x := lerpf(-400.0, 980.0, float(i) / 24.0)
			var y := 478.0 + sin(x * 0.0045) * 42.0 - maxf(0.0, (x - 420.0) * 0.05)
			left_hill.append(Vector2(x, y))
		left_hill.append(Vector2(980, 1020))
		draw_colored_polygon(left_hill, Color(0.42, 0.68, 0.34, 1.0))

		# Bukit kanan cerah tempat kincir & pondok berdiri
		var right_hill := PackedVector2Array()
		right_hill.append(Vector2(380, 1020))
		for i in range(25):
			var x := lerpf(380.0, 1680.0, float(i) / 24.0)
			var y := 515.0 - sin((x - 420.0) * 0.0042) * 58.0
			right_hill.append(Vector2(x, y))
		right_hill.append(Vector2(1680, 1020))
		draw_colored_polygon(right_hill, Color(0.49, 0.74, 0.36, 1.0))

		# Pondok Ghibli + cerobong asap
		_draw_cottage(Vector2(890.0, 446.0))
		# Kincir angin kayu dengan baling-baling berputar
		_draw_windmill(Vector2(1010.0, 424.0))

		# Pohon rimbun di sisi kiri & kanan bukit
		_draw_tree(Vector2(768.0, 476.0), 1.05)
		_draw_tree(Vector2(822.0, 482.0), 0.78)
		_draw_tree(Vector2(1098.0, 470.0), 0.96)

	func _draw_cottage(base: Vector2) -> void:
		# Asap cerobong naik bergelombang
		var chimney_top := base + Vector2(-28.0, -76.0)
		for s in range(6):
			var phase := fposmod(t * 0.38 + float(s) / 6.0, 1.0)
			var sx := chimney_top.x - phase * 42.0 + sin(t * 1.8 + s) * 8.0
			var sy := chimney_top.y - phase * 74.0
			var sr := lerpf(7.0, 22.0, phase)
			draw_circle(Vector2(sx, sy), sr, Color(0.98, 0.96, 0.92, (1.0 - phase) * 0.45))

		# Dinding krem hangat
		var wall := Rect2(base.x - 48, base.y - 44, 96, 48)
		draw_rect(wall, Color(0.95, 0.89, 0.75))
		draw_rect(wall, INK, false, 2.0)

		# Cerobong bata
		draw_rect(Rect2(base.x - 35, base.y - 80, 14, 34), Color(0.76, 0.42, 0.33))
		draw_rect(Rect2(base.x - 35, base.y - 80, 14, 34), INK, false, 1.8)

		# Atap terakota melengkung khas pedesaan Ghibli
		var roof := PackedVector2Array([
			base + Vector2(-60, -40),
			base + Vector2(0, -78),
			base + Vector2(60, -40),
		])
		draw_colored_polygon(roof, Color(0.80, 0.35, 0.25))
		draw_polyline(PackedVector2Array([roof[0], roof[1], roof[2], roof[0]]), INK, 2.2, true)

		# Jendela menyala keemasan
		draw_rect(Rect2(base.x - 24, base.y - 28, 18, 18), Color(1.0, 0.86, 0.48))
		draw_rect(Rect2(base.x - 24, base.y - 28, 18, 18), INK, false, 1.6)
		draw_rect(Rect2(base.x + 8, base.y - 24, 16, 28), Color(0.45, 0.28, 0.20))
		draw_rect(Rect2(base.x + 8, base.y - 24, 16, 28), INK, false, 1.6)

	func _draw_windmill(base: Vector2) -> void:
		var tower := PackedVector2Array([
			base + Vector2(-24, 24),
			base + Vector2(-15, -52),
			base + Vector2(15, -52),
			base + Vector2(24, 24),
		])
		draw_colored_polygon(tower, Color(0.92, 0.86, 0.74))
		draw_polyline(PackedVector2Array([tower[0], tower[1], tower[2], tower[3], tower[0]]), INK, 2.0, true)

		var cap := PackedVector2Array([
			base + Vector2(-19, -50),
			base + Vector2(0, -72),
			base + Vector2(19, -50),
		])
		draw_colored_polygon(cap, Color(0.32, 0.46, 0.56))
		draw_polyline(PackedVector2Array([cap[0], cap[1], cap[2], cap[0]]), INK, 2.0, true)

		var hub := base + Vector2(0, -44)
		var rot := t * 0.95
		for b in range(4):
			var ang := rot + float(b) * PI * 0.5
			var dir := Vector2(cos(ang), sin(ang))
			var perp := Vector2(-dir.y, dir.x)
			var tip := hub + dir * 68.0
			draw_line(hub, tip, Color(0.38, 0.24, 0.16), 3.6, true)
			var sail := PackedVector2Array([
				hub + dir * 16.0,
				tip,
				tip + perp * 16.0,
				hub + dir * 16.0 + perp * 14.0,
			])
			draw_colored_polygon(sail, Color(0.98, 0.95, 0.86, 0.92))
			draw_polyline(PackedVector2Array([sail[0], sail[1], sail[2], sail[3], sail[0]]), INK, 1.5, true)
		draw_circle(hub, 5.5, Color(0.38, 0.24, 0.16))
		draw_arc(hub, 5.5, 0.0, TAU, 16, INK, 1.5, true)

	func _draw_tree(base: Vector2, sc: float) -> void:
		draw_line(base, base + Vector2(0, -46) * sc, Color(0.39, 0.25, 0.18), 9.0 * sc, true)
		var blobs := [
			[Vector2(-24, -56), 28.0, Color(0.24, 0.52, 0.28)],
			[Vector2(24, -54), 26.0, Color(0.24, 0.52, 0.28)],
			[Vector2(0, -76), 34.0, Color(0.33, 0.64, 0.32)],
			[Vector2(-12, -84), 22.0, Color(0.46, 0.76, 0.36)],
		]
		for bl in blobs:
			var pos: Vector2 = bl[0]
			var r: float = bl[1]
			var col: Color = bl[2]
			var sway := sin(t * 1.9 + base.x * 0.02) * 3.2 * sc
			draw_circle(base + pos * sc + Vector2(sway, 0), r * sc, col)


# ==============================================================================
# LAYER 4: GADIS GHIBLI BERJUBAH ANGIN & KUCING HITAM PENDAMPING
# ==============================================================================
class _CharactersPainter extends Node2D:
	var t: float = 0.0

	func _draw() -> void:
		# Bukit pijakan karakter di kiri depan
		var ridge := PackedVector2Array()
		ridge.append(Vector2(-420, 1080))
		for i in range(28):
			var x := lerpf(-420.0, 900.0, float(i) / 27.0)
			var y := 602.0 - exp(-pow((x - 280.0) / 340.0, 2.0)) * 78.0 + sin(x * 0.012) * 6.0
			ridge.append(Vector2(x, y))
		ridge.append(Vector2(900, 1080))
		draw_colored_polygon(ridge, Color(0.35, 0.61, 0.29, 1.0))

		# Bayangan karakter di rumput
		draw_circle(Vector2(304, 530), 26.0, Color(0.16, 0.30, 0.15, 0.42))
		draw_circle(Vector2(376, 536), 17.0, Color(0.16, 0.30, 0.15, 0.42))

		_draw_girl(Vector2(304.0, 526.0))
		_draw_black_cat(Vector2(376.0, 533.0))

	func _draw_girl(foot: Vector2) -> void:
		var breath := sin(t * 2.2) * 2.5
		var wind := sin(t * 3.4) * 0.18 + cos(t * 5.2) * 0.06
		var hip := foot + Vector2(0, -68.0 + breath * 0.4)
		var shoulder := hip + Vector2(2.0, -50.0 + breath * 0.6)
		var head := shoulder + Vector2(3.0, -28.0)

		# Rambut belakang berkibar tertiup angin (rantai segmen lembut)
		var h0 := head + Vector2(-8, -6)
		var h1 := h0 + Vector2(-26, 6).rotated(wind * 0.8)
		var h2 := h1 + Vector2(-28, 12).rotated(wind * 1.4)
		var h3 := h2 + Vector2(-22, 16).rotated(wind * 2.0)
		var hair_poly := PackedVector2Array([
			h0 + Vector2(0, -14), h1 + Vector2(0, -12), h2 + Vector2(0, -9), h3,
			h2 + Vector2(0, 10), h1 + Vector2(0, 12), h0 + Vector2(0, 14),
		])
		draw_colored_polygon(hair_poly, Color(0.34, 0.19, 0.14))
		draw_polyline(hair_poly, INK, 2.0, true)

		# Kaki & sepatu coklat
		draw_line(hip + Vector2(-7, 2), foot + Vector2(-9, -4), Color(0.96, 0.84, 0.74), 7.5, true)
		draw_line(hip + Vector2(7, 2), foot + Vector2(8, -4), Color(0.96, 0.84, 0.74), 7.5, true)
		draw_circle(foot + Vector2(-9, -2), 5.5, Color(0.42, 0.24, 0.16))
		draw_circle(foot + Vector2(9, -2), 5.5, Color(0.42, 0.24, 0.16))

		# Rok gaun biru nila tertiup angin ke kanan-kiri
		var hem_sway := sin(t * 3.6) * 8.0
		var dress := PackedVector2Array([
			shoulder + Vector2(-13, 2),
			shoulder + Vector2(13, 2),
			hip + Vector2(28 + hem_sway, 42),
			hip + Vector2(-32 + hem_sway * 0.6, 40),
		])
		draw_colored_polygon(dress, Color(0.24, 0.38, 0.62))
		draw_polyline(PackedVector2Array([dress[0], dress[1], dress[2], dress[3], dress[0]]), INK, 2.2, true)

		# Pita gaun krem
		draw_line(hip + Vector2(-14, -2), hip + Vector2(14, -2), Color(0.97, 0.90, 0.74), 5.0, true)

		# Syal kuning mentega berkibar panjang
		var s0 := shoulder + Vector2(0, 2)
		var s1 := s0 + Vector2(-32, 4).rotated(wind * 1.1)
		var s2 := s1 + Vector2(-34, 6).rotated(wind * 1.7)
		var s3 := s2 + Vector2(-28, 8).rotated(wind * 2.3)
		draw_polyline(PackedVector2Array([s0, s1, s2, s3]), Color(0.97, 0.82, 0.34), 10.0, true)
		draw_polyline(PackedVector2Array([s0, s1, s2, s3]), INK, 1.8, true)

		# Lengan kanan terangkat pelan menyambut angin
		var arm_ang := -0.35 + sin(t * 2.0) * 0.12
		var hand := shoulder + Vector2(12, 4) + Vector2(22, 22).rotated(arm_ang)
		draw_line(shoulder + Vector2(10, 4), hand, Color(0.96, 0.84, 0.74), 6.5, true)
		draw_circle(hand, 4.2, Color(0.96, 0.84, 0.74))

		# Kepala & wajah
		draw_circle(head, 19.0, Color(0.98, 0.86, 0.76))
		draw_arc(head, 19.0, 0.0, TAU, 24, INK, 2.0, true)
		# Poni depan
		draw_arc(head + Vector2(1, -2), 18.5, PI * 0.95, PI * 2.1, 16, Color(0.34, 0.19, 0.14), 8.5, true)
		# Topi jerami & pita merah di belakang bahu/kepala
		draw_circle(head + Vector2(-10, -14), 13.0, Color(0.94, 0.82, 0.48))
		draw_arc(head + Vector2(-10, -14), 13.0, 0.0, TAU, 20, INK, 1.8, true)
		# Pipi merona & mata berkedip alami
		draw_circle(head + Vector2(8, 5), 3.5, Color(0.95, 0.58, 0.56, 0.55))
		var blink := fposmod(t, 4.2) > 4.05
		if blink:
			draw_line(head + Vector2(6, 0), head + Vector2(11, 0), INK, 2.0, true)
		else:
			draw_circle(head + Vector2(9, 0), 2.5, INK)
			draw_circle(head + Vector2(9.8, -0.8), 0.9, Color.WHITE)

	func _draw_black_cat(foot: Vector2) -> void:
		var bob := sin(t * 2.6 + 1.0) * 1.5
		var tail_wave := sin(t * 3.1) * 0.28

		# Ekor melengkung halus
		var t0 := foot + Vector2(-10, -8 + bob)
		var t1 := t0 + Vector2(-14, -12).rotated(tail_wave * 0.7)
		var t2 := t1 + Vector2(-12, -16).rotated(tail_wave * 1.4)
		var t3 := t2 + Vector2(-4, -14).rotated(tail_wave * 2.1)
		draw_polyline(PackedVector2Array([t0, t1, t2, t3]), Color(0.11, 0.10, 0.14), 5.5, true)

		# Badan & kepala kucing hitam
		var body_c := foot + Vector2(0, -15 + bob)
		var head_c := foot + Vector2(3, -34 + bob)
		draw_circle(body_c, 13.0, Color(0.11, 0.10, 0.14))
		draw_circle(head_c, 11.0, Color(0.11, 0.10, 0.14))

		# Telinga runcing
		var ear_l := PackedVector2Array([head_c + Vector2(-9, -4), head_c + Vector2(-12, -19), head_c + Vector2(-2, -10)])
		var ear_r := PackedVector2Array([head_c + Vector2(2, -10), head_c + Vector2(10, -19), head_c + Vector2(10, -3)])
		draw_colored_polygon(ear_l, Color(0.11, 0.10, 0.14))
		draw_colored_polygon(ear_r, Color(0.11, 0.10, 0.14))

		# Mata emas ekspresif & pita leher merah
		draw_line(foot + Vector2(-8, -24 + bob), foot + Vector2(11, -24 + bob), Color(0.86, 0.24, 0.24), 3.5, true)
		draw_circle(head_c + Vector2(1, -1), 2.4, Color(0.98, 0.86, 0.34))
		draw_circle(head_c + Vector2(7, -1), 2.4, Color(0.98, 0.86, 0.34))
		draw_circle(head_c + Vector2(1.4, -1), 1.0, Color(0.06, 0.06, 0.08))
		draw_circle(head_c + Vector2(7.4, -1), 1.0, Color(0.06, 0.06, 0.08))


# ==============================================================================
# LAYER 5: RUMPUT DEPAN BERGERAK, BUNGA LIAR & KELOPAK ANGIN
# ==============================================================================
class _ForegroundMeadowPainter extends Node2D:
	var t: float = 0.0

	func _draw() -> void:
		# Lapisan rumput depan gelap kaya kontras
		var fg := PackedVector2Array([
			Vector2(-420, 1100), Vector2(-420, 645),
			Vector2(180, 610), Vector2(640, 642), Vector2(1120, 595),
			Vector2(1680, 635), Vector2(1680, 1100),
		])
		draw_colored_polygon(fg, Color(0.21, 0.45, 0.22, 1.0))

		# Helai rumput bergoyang sinkron dengan hembusan angin
		for i in range(64):
			var gx := lerpf(-180.0, 1460.0, float(i) / 63.0)
			var gy := 618.0 + sin(gx * 0.008) * 18.0 + fposmod(float(i * 37), 28.0)
			var h := 24.0 + fposmod(float(i * 19), 24.0)
			var sway := sin(t * 3.2 + gx * 0.015) * 11.0 + cos(t * 1.9 + float(i)) * 4.0
			var col := Color(0.28, 0.56, 0.26) if i % 2 == 0 else Color(0.39, 0.68, 0.30)
			draw_line(Vector2(gx, gy + 24.0), Vector2(gx + sway, gy + 24.0 - h), col, 3.2, true)

			if i % 5 == 0:
				var fpos := Vector2(gx + sway, gy + 22.0 - h)
				var petal_col := Color(0.99, 0.94, 0.68) if i % 10 == 0 else Color(0.99, 0.85, 0.88)
				draw_circle(fpos, 4.8, petal_col)
				draw_circle(fpos, 1.9, Color(0.96, 0.66, 0.22))

		# Kupu-kupu menari di padang bunga
		for b in range(3):
			var bx := 420.0 + float(b) * 230.0 + sin(t * 0.9 + b * 2.1) * 95.0
			var by := 490.0 + float(b) * 28.0 + cos(t * 1.5 + b * 1.7) * 34.0
			var wing := 5.0 + absf(sin(t * 11.0 + b)) * 7.0
			var wcol := Color(1.0, 0.92, 0.52, 0.92) if b != 1 else Color(0.76, 0.91, 1.0, 0.92)
			draw_circle(Vector2(bx - wing * 0.45, by - 3.0), wing * 0.55, wcol)
			draw_circle(Vector2(bx + wing * 0.45, by - 3.0), wing * 0.55, wcol)

		# Kelopak bunga & benih dandelion tertiup angin melintasi layar (deterministik di t)
		for p in range(28):
			var seed_v := float(p) * 1.731
			var speed_x := 68.0 + fposmod(seed_v * 31.0, 58.0)
			var px := fposmod(t * speed_x + seed_v * 140.0, 1680.0) - 200.0
			var py := fposmod(seed_v * 97.0 + t * (16.0 + fposmod(seed_v * 7.0, 18.0)), 860.0) - 80.0
			py += sin(t * 2.3 + seed_v) * 18.0
			var col := Color(1.0, 0.94, 0.92, 0.84) if p % 3 != 0 else Color(1.0, 0.96, 0.74, 0.86)
			draw_circle(Vector2(px, py), 2.8 + fposmod(seed_v, 2.2), col)
