extends Node2D

# ==============================================================================
# OFFICIAL GODOT 4.4.1 HOST CONTROLLER (JavaScriptBridge <-> WebView)
# Menjalankan GDScript (.gd), Scene Teks (.tscn), dan Resource Pack (.pck)
# secara langsung di dalam Godot 4 SceneTree + RenderingServer.
# ==============================================================================

@onready var scene_root: Node = $SceneRoot
@onready var fx_rect: ColorRect = $FxLayer/FxRect

var current_time: float = 0.0
var duration_sec: float = 24.0
var is_playing: bool = false
var _last_step_t: float = 0.0
var active_scene_node: Node = null
var _js_callbacks: Array = []

const DEFAULT_GD_PATH := "res://scenes/default_godot.gd"


func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	if scene_root != null:
		scene_root.process_mode = Node.PROCESS_MODE_PAUSABLE
	get_tree().paused = not is_playing
	_setup_fx_shader()
	_load_default_scene()
	_register_js_bridge()


func _setup_fx_shader() -> void:
	if fx_rect == null:
		return
	var mat := fx_rect.material as ShaderMaterial
	if mat != null:
		mat.set_shader_parameter("time_sec", current_time)


func _process(delta: float) -> void:
	if is_playing:
		current_time = fmod(current_time + delta, maxf(0.1, duration_sec))
		_last_step_t = current_time
		_apply_time_recursive(active_scene_node, current_time, delta, false)
		_update_fx_time(current_time)


func _update_fx_time(t: float) -> void:
	if fx_rect != null and fx_rect.material is ShaderMaterial:
		(fx_rect.material as ShaderMaterial).set_shader_parameter("time_sec", t)


func _apply_time_recursive(node: Node, t: float, dt: float, is_manual_step: bool) -> void:
	if node == null or not is_instance_valid(node):
		return
	var handled := false
	if node.has_method("_apply_time"):
		node.call("_apply_time", t)
		handled = true
	if node is AnimationPlayer:
		var ap := node as AnimationPlayer
		if not ap.current_animation.is_empty():
			var anim := ap.get_animation(ap.current_animation)
			if anim != null and anim.length > 0.0:
				ap.seek(fposmod(t, anim.length), true)
	if is_manual_step and not handled and dt > 0.0 and node.is_processing():
		node.call("_process", dt)
	for child in node.get_children():
		_apply_time_recursive(child, t, dt, is_manual_step)


func _clear_scene_root() -> void:
	active_scene_node = null
	for child in scene_root.get_children():
		scene_root.remove_child(child)
		child.queue_free()


func _load_default_scene() -> void:
	_clear_scene_root()
	if ResourceLoader.exists(DEFAULT_GD_PATH):
		var script_res := load(DEFAULT_GD_PATH) as GDScript
		if script_res != null:
			var node := Node2D.new()
			node.name = "GhibliValley"
			node.set_script(script_res)
			scene_root.add_child(node)
			active_scene_node = node
			_apply_time_recursive(active_scene_node, current_time, 0.0, false)


func _register_js_bridge() -> void:
	if not OS.has_feature("web"):
		return
	var native := JavaScriptBridge.get_interface("GodotNative")
	if native == null:
		return

	var cb_step := JavaScriptBridge.create_callback(_js_step_time)
	var cb_play := JavaScriptBridge.create_callback(_js_set_playing)
	var cb_dur := JavaScriptBridge.create_callback(_js_set_duration)
	var cb_size := JavaScriptBridge.create_callback(_js_set_viewport_size)
	var cb_gd := JavaScriptBridge.create_callback(_js_load_gdscript)
	var cb_tscn := JavaScriptBridge.create_callback(_js_load_tscn)
	var cb_pck := JavaScriptBridge.create_callback(_js_load_pck_base64)
	var cb_reset := JavaScriptBridge.create_callback(_js_reset_default)

	_js_callbacks = [cb_step, cb_play, cb_dur, cb_size, cb_gd, cb_tscn, cb_pck, cb_reset]

	native.stepTime = cb_step
	native.setPlaying = cb_play
	native.setDuration = cb_dur
	native.setViewportSize = cb_size
	native.loadGdScript = cb_gd
	native.loadTscn = cb_tscn
	native.loadPckBase64 = cb_pck
	native.resetDefault = cb_reset

	JavaScriptBridge.eval("window.GodotNative && window.GodotNative.onReady && window.GodotNative.onReady();")


func _notify_js_status(ok: bool, msg: String) -> void:
	if not OS.has_feature("web"):
		return
	var escaped := msg.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")
	var flag := "true" if ok else "false"
	JavaScriptBridge.eval("window.GodotNative && window.GodotNative.onStatus && window.GodotNative.onStatus(" + flag + ", \"" + escaped + "\");")


func _js_step_time(args: Array) -> void:
	if args.is_empty():
		return
	var next_t := maxf(0.0, float(args[0]))
	var dt := next_t - _last_step_t
	if dt <= 0.0 or dt > 0.25:
		dt = 1.0 / 24.0
	_last_step_t = next_t
	current_time = next_t
	_apply_time_recursive(active_scene_node, current_time, dt, true)
	_update_fx_time(current_time)
	RenderingServer.force_draw(true, dt)


func _js_set_playing(args: Array) -> void:
	if args.is_empty():
		return
	is_playing = bool(args[0])
	get_tree().paused = not is_playing


func _js_set_duration(args: Array) -> void:
	if args.is_empty():
		return
	duration_sec = maxf(1.0, float(args[0]))
	if active_scene_node != null and active_scene_node.has_method("_set_duration"):
		active_scene_node.call("_set_duration", duration_sec)


func _js_set_viewport_size(args: Array) -> void:
	if args.size() < 2:
		return
	var w := maxi(64, int(args[0]))
	var h := maxi(64, int(args[1]))
	get_viewport().size = Vector2i(w, h)
	get_window().content_scale_size = Vector2i(w, h)


func _js_reset_default(_args: Array) -> void:
	if fx_rect != null:
		fx_rect.visible = true
	current_time = 0.0
	_last_step_t = 0.0
	_load_default_scene()
	RenderingServer.force_draw(true, 1.0 / 24.0)
	_notify_js_status(true, "Godot 4.4.1 Resmi: Adegan Ghibli Valley aktif.")


func _js_load_gdscript(args: Array) -> void:
	if args.is_empty():
		return
	var code := str(args[0])
	var s := GDScript.new()
	s.source_code = code
	var err := s.reload()
	if err != OK:
		_notify_js_status(false, "Galat kompilasi GDScript (kode " + str(err) + "). Periksa sintaks skrip.")
		return
	if not s.can_instantiate():
		_notify_js_status(false, "Skrip GDScript tidak dapat diinstansiasi (pastikan memakai extends Node / Node2D).")
		return

	var inst = s.new()
	if not (inst is Node):
		_notify_js_status(false, "Skrip GDScript harus mewarisi Node atau Node2D.")
		return

	_clear_scene_root()
	if fx_rect != null:
		fx_rect.visible = true
	scene_root.add_child(inst)
	active_scene_node = inst
	if inst.has_method("_set_duration"):
		inst.call("_set_duration", duration_sec)
	_apply_time_recursive(active_scene_node, current_time, 0.0, false)
	RenderingServer.force_draw(true, 1.0 / 24.0)
	_notify_js_status(true, "Godot 4.4.1 Resmi (GDScript) siap.")


func _js_load_tscn(args: Array) -> void:
	if args.is_empty():
		return
	var tscn_text := str(args[0])
	var tmp_path := "user://imported_scene.tscn"
	var f := FileAccess.open(tmp_path, FileAccess.WRITE)
	if f == null:
		_notify_js_status(false, "Gagal menyimpan file .tscn sementara ke user://.")
		return
	f.store_string(tscn_text)
	f.close()

	var loaded_node: Node = null
	var packed := ResourceLoader.load(tmp_path, "", ResourceLoader.CACHE_MODE_IGNORE)
	if packed is PackedScene:
		loaded_node = (packed as PackedScene).instantiate()

	if loaded_node == null:
		loaded_node = _build_fallback_node_from_tscn_text(tscn_text)

	if loaded_node == null:
		_notify_js_status(false, "File .tscn tidak memiliki node yang dapat dimuat.")
		return

	_clear_scene_root()
	if fx_rect != null:
		fx_rect.visible = true
	scene_root.add_child(loaded_node)
	active_scene_node = loaded_node
	_apply_time_recursive(active_scene_node, current_time, 0.0, false)
	RenderingServer.force_draw(true, 1.0 / 24.0)
	_notify_js_status(true, "Scene Godot (.tscn) dimuat di Godot 4.4.1.")


func _js_load_pck_base64(args: Array) -> void:
	if args.is_empty():
		return
	var b64 := str(args[0])
	var pack_name := str(args[1]) if args.size() > 1 else "imported.pck"
	var raw := Marshalls.base64_to_raw(b64)
	if raw.is_empty():
		_notify_js_status(false, "File .pck kosong atau rusak.")
		return

	var pck_path := "user://imported_pack.pck"
	var f := FileAccess.open(pck_path, FileAccess.WRITE)
	if f == null:
		_notify_js_status(false, "Gagal menulis pack .pck ke penyimpanan WebView.")
		return
	f.store_buffer(raw)
	f.close()

	var ok := ProjectSettings.load_resource_pack(pck_path, true)
	if not ok:
		_notify_js_status(false, "Godot gagal memuat pack '" + pack_name + "'. Pastikan format .pck Godot 4.x.")
		return

	var main_scene_path := str(ProjectSettings.get_setting("application/run/main_scene", ""))
	if main_scene_path.is_empty() or not ResourceLoader.exists(main_scene_path):
		_notify_js_status(false, "Pack dimuat tetapi main_scene tidak ditemukan di project.binary.")
		return

	var packed := ResourceLoader.load(main_scene_path, "", ResourceLoader.CACHE_MODE_IGNORE)
	if not (packed is PackedScene):
		_notify_js_status(false, "main_scene pada .pck bukan PackedScene yang valid.")
		return

	var inst := (packed as PackedScene).instantiate()
	_clear_scene_root()
	if fx_rect != null:
		fx_rect.visible = false
	scene_root.add_child(inst)
	active_scene_node = inst
	if inst.has_method("_set_duration"):
		inst.call("_set_duration", duration_sec)
	_apply_time_recursive(active_scene_node, current_time, 0.0, false)
	RenderingServer.force_draw(true, 1.0 / 24.0)
	_notify_js_status(true, "Godot Pack '" + pack_name + "' dimuat!")


func _build_fallback_node_from_tscn_text(tscn_text: String) -> Node2D:
	var root := Node2D.new()
	root.name = "ImportedTscnRoot"

	var current_type := ""
	var current_name := ""
	var props := {}

	var flush_node := func() -> void:
		if current_type.is_empty():
			return
		var pos := _parse_vec2(str(props.get("position", "")), Vector2.ZERO)
		var scl := _parse_vec2(str(props.get("scale", "")), Vector2.ONE)
		var rot := float(str(props.get("rotation", "0")))
		match current_type:
			"Camera2D":
				var cam := Camera2D.new()
				cam.position = pos
				cam.zoom = _parse_vec2(str(props.get("zoom", "")), Vector2.ONE)
				cam.enabled = true
				root.add_child(cam)
			"ColorRect":
				var rect := ColorRect.new()
				rect.name = current_name
				var l := float(str(props.get("offset_left", str(pos.x))))
				var t := float(str(props.get("offset_top", str(pos.y))))
				var r := float(str(props.get("offset_right", str(l + 180.0))))
				var b := float(str(props.get("offset_bottom", str(t + 120.0))))
				rect.position = Vector2(l, t)
				rect.size = Vector2(maxf(4.0, r - l), maxf(4.0, b - t))
				rect.color = _parse_color(str(props.get("color", "")), Color(0.48, 0.72, 0.36, 1.0))
				root.add_child(rect)
			"Polygon2D":
				var poly := Polygon2D.new()
				poly.name = current_name
				poly.position = pos
				poly.scale = scl
				poly.rotation = rot
				poly.color = _parse_color(str(props.get("color", "")), Color(0.45, 0.68, 0.34, 1.0))
				var pts := _parse_packed_vec2(str(props.get("polygon", "")))
				if pts.size() >= 3:
					poly.polygon = pts
					root.add_child(poly)
			"CPUParticles2D", "GPUParticles2D":
				var p := CPUParticles2D.new()
				p.name = current_name
				p.position = pos
				p.amount = clampi(int(str(props.get("amount", "24"))), 4, 120)
				p.lifetime = 3.5
				p.emission_shape = CPUParticles2D.EMISSION_SHAPE_RECTANGLE
				p.emission_rect_extents = Vector2(540, 20)
				p.gravity = Vector2(18, 22)
				p.scale_amount_min = 4.0
				p.scale_amount_max = 8.0
				p.color = Color(1.0, 0.92, 0.94, 0.9)
				root.add_child(p)
			"Sprite2D", "AnimatedSprite2D", "CharacterBody2D":
				var marker := Polygon2D.new()
				marker.name = current_name
				marker.position = pos
				marker.scale = scl
				marker.rotation = rot
				marker.polygon = PackedVector2Array([
					Vector2(-30, -40), Vector2(30, -40), Vector2(30, 40), Vector2(-30, 40)
				])
				marker.color = _parse_color(str(props.get("modulate", "")), Color(0.95, 0.88, 0.74, 1.0))
				root.add_child(marker)

	for raw_line in tscn_text.split("\n"):
		var line := raw_line.strip_edges()
		if line.is_empty() or line.begins_with(";"):
			continue
		if line.begins_with("["):
			flush_node.call()
			current_type = ""
			current_name = ""
			props.clear()
			if line.begins_with("[node "):
				current_name = _extract_attr(line, "name")
				current_type = _extract_attr(line, "type")
		elif "=" in line and not current_type.is_empty():
			var idx := line.find("=")
			var k := line.substr(0, idx).strip_edges()
			var v := line.substr(idx + 1).strip_edges()
			props[k] = v

	flush_node.call()
	return root


func _extract_attr(header: String, key: String) -> String:
	var needle := key + "=\""
	var start := header.find(needle)
	if start < 0:
		return ""
	start += needle.length()
	var end := header.find("\"", start)
	if end < 0:
		return ""
	return header.substr(start, end - start)


func _parse_vec2(raw: String, def_val: Vector2) -> Vector2:
	var start := raw.find("Vector2(")
	if start < 0:
		return def_val
	var end := raw.find(")", start)
	if end < 0:
		return def_val
	var parts := raw.substr(start + 8, end - start - 8).split(",")
	if parts.size() < 2:
		return def_val
	return Vector2(float(parts[0].strip_edges()), float(parts[1].strip_edges()))


func _parse_color(raw: String, def_val: Color) -> Color:
	var start := raw.find("Color(")
	if start < 0:
		return def_val
	var end := raw.find(")", start)
	if end < 0:
		return def_val
	var parts := raw.substr(start + 6, end - start - 6).split(",")
	if parts.size() < 3:
		return def_val
	var a := float(parts[3].strip_edges()) if parts.size() >= 4 else 1.0
	return Color(float(parts[0].strip_edges()), float(parts[1].strip_edges()), float(parts[2].strip_edges()), a)


func _parse_packed_vec2(raw: String) -> PackedVector2Array:
	var out := PackedVector2Array()
	var start := raw.find("(")
	var end := raw.rfind(")")
	if start < 0 or end <= start:
		return out
	var parts := raw.substr(start + 1, end - start - 1).split(",")
	var i := 0
	while i + 1 < parts.size():
		out.append(Vector2(float(parts[i].strip_edges()), float(parts[i + 1].strip_edges())))
		i += 2
	return out
