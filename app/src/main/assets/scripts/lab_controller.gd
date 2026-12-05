extends Node3D

@onready var npc_agent: CharacterBody3D = $NpcAgent
@onready var camera_rig: Node3D = $CameraRig
@onready var main_camera: Camera3D = $CameraRig/MainCamera
@onready var beacon_alpha: Node3D = $BeaconAlpha
@onready var beacon_beta: Node3D = $BeaconBeta
@onready var beacon_gamma: Node3D = $BeaconGamma
@onready var sun_light: DirectionalLight3D = $SunLight
@onready var world_env: WorldEnvironment = $WorldEnvironment

var _orbit_angle: float = 0.0
var _observer_focus_override: Vector3 = Vector3.ZERO
var _focus_override_timer: float = 0.0
var _sim_hour: float = 8.0
var _speed_mult: float = 1.0
var _dynamic_assets_root: Node3D = null
var _dynamic_asset_nodes: Dictionary = {}

func _ready() -> void:
	var beacons: Array[Node3D] = [beacon_alpha, beacon_beta, beacon_gamma]
	if npc_agent != null and npc_agent.has_method("set_beacons"):
		npc_agent.call("set_beacons", beacons)

	MinazBridge.config_received.connect(_on_config_received)
	MinazBridge.kill_switch_updated.connect(_on_kill_switch_updated)
	MinazBridge.observer_focus_shifted.connect(_on_observer_focus_shifted)
	MinazBridge.stimulus_received.connect(_on_stimulus_received)
	MinazBridge.ai_action_received.connect(_on_ai_action_received)
	MinazBridge.reset_received.connect(_on_reset_received)
	MinazBridge.world_event_received.connect(_on_world_event_received)
	MinazBridge.weather_changed.connect(_on_weather_changed)
	MinazBridge.speed_changed.connect(_on_speed_changed)
	MinazBridge.teleport_requested.connect(_on_teleport_requested)
	MinazBridge.world_assets_received.connect(_on_world_assets_received)

	_dynamic_assets_root = Node3D.new()
	_dynamic_assets_root.name = "DynamicAssets"
	add_child(_dynamic_assets_root)

	var initial_json := MinazBridge.request_initial_config()
	if not initial_json.is_empty():
		_on_config_received(initial_json)

	if MinazBridge.request_initial_halted():
		_on_kill_switch_updated(true)

func _process(delta: float) -> void:
	_orbit_angle += delta * 0.18
	_sim_hour = fmod(_sim_hour + delta * 0.05 * _speed_mult, 24.0)
	if sun_light != null:
		var day_factor: float = clampf(1.0 - (absf(_sim_hour - 12.0) / 12.0) * 0.72, 0.25, 1.35)
		sun_light.light_energy = day_factor
		sun_light.rotation.x = -deg_to_rad(15.0 + day_factor * 45.0)

	if camera_rig != null and main_camera != null:
		if _focus_override_timer > 0.0:
			_focus_override_timer -= delta
			main_camera.look_at(_observer_focus_override, Vector3.UP)
		else:
			camera_rig.rotation.y = _orbit_angle
			if npc_agent != null:
				main_camera.look_at(npc_agent.global_position * 0.5, Vector3.UP)

	for idx in range(3):
		var node: Node3D = [beacon_alpha, beacon_beta, beacon_gamma][idx]
		if node != null:
			node.rotate_y(delta * (0.9 + idx * 0.25))

func _on_config_received(config_json: String) -> void:
	var parsed: Variant = JSON.parse_string(config_json)
	if parsed is Dictionary and npc_agent != null:
		npc_agent.call("apply_owner_approved_config", parsed)

func _on_kill_switch_updated(halted: bool) -> void:
	if npc_agent != null:
		npc_agent.call("set_halted", halted)

func _on_observer_focus_shifted(target_x: float, target_z: float) -> void:
	_observer_focus_override = Vector3(target_x, 0.8, target_z)
	_focus_override_timer = 3.5
	if npc_agent != null:
		npc_agent.call("flag_observer_perturbation")

func _on_stimulus_received(prompt: String) -> void:
	if npc_agent != null:
		npc_agent.call("react_to_stimulus", prompt)

func _on_ai_action_received(action_name: String) -> void:
	if npc_agent != null:
		npc_agent.call("apply_ai_action_hint", action_name)

func _on_reset_received() -> void:
	_orbit_angle = 0.0
	_focus_override_timer = 0.0
	_sim_hour = 8.0
	_speed_mult = 1.0
	if npc_agent != null:
		npc_agent.call("reset_to_origin")

func _on_world_event_received(event_name: String) -> void:
	if npc_agent != null:
		npc_agent.call("apply_world_event", event_name)

func _on_weather_changed(weather_name: String) -> void:
	if world_env != null and world_env.environment != null:
		var env := world_env.environment
		if weather_name == "FOG":
			env.fog_enabled = true
			env.fog_density = 0.04
			env.fog_light_color = Color(0.45, 0.55, 0.65)
		elif weather_name == "MAGNETIC_STORM":
			env.fog_enabled = true
			env.fog_density = 0.03
			env.fog_light_color = Color(0.48, 0.25, 0.78)
		elif weather_name == "ACID_DRIZZLE":
			env.fog_enabled = true
			env.fog_density = 0.025
			env.fog_light_color = Color(0.15, 0.65, 0.45)
		else:
			env.fog_enabled = false
	if npc_agent != null and npc_agent.has_method("apply_weather"):
		npc_agent.call("apply_weather", weather_name)

func _on_speed_changed(speed_multiplier: float) -> void:
	_speed_mult = clampf(speed_multiplier, 0.5, 4.0)
	if npc_agent != null and npc_agent.has_method("set_speed_multiplier"):
		npc_agent.call("set_speed_multiplier", _speed_mult)

func _on_teleport_requested(target_x: float, target_z: float) -> void:
	if npc_agent != null and npc_agent.has_method("teleport_to"):
		npc_agent.call("teleport_to", target_x, target_z)

func _on_world_assets_received(assets_json: String) -> void:
	if _dynamic_assets_root == null:
		return
	var parsed: Variant = JSON.parse_string(assets_json)
	if not (parsed is Array):
		return
	var active_ids: Dictionary = {}
	for item in parsed:
		if not (item is Dictionary):
			continue
		var asset_id := str(item.get("id", ""))
		if asset_id.is_empty():
			continue
		active_ids[asset_id] = true
		var node: Node3D = _dynamic_asset_nodes.get(asset_id, null)
		if node == null:
			node = _build_procedural_asset_node(asset_id, item)
			_dynamic_assets_root.add_child(node)
			_dynamic_asset_nodes[asset_id] = node
		node.position = Vector3(float(item.get("posX", 0.0)), 0.0, float(item.get("posZ", 0.0)))
		node.rotation.y = float(item.get("yawRadians", 0.0))
		var progress := clampf(float(item.get("progress", 1.0)), 0.25, 1.0)
		node.scale = Vector3(1.0, progress, 1.0)

	for existing_id in _dynamic_asset_nodes.keys():
		if not active_ids.has(existing_id):
			var old_node: Node3D = _dynamic_asset_nodes[existing_id]
			if old_node != null:
				old_node.queue_free()
			_dynamic_asset_nodes.erase(existing_id)

func _build_procedural_asset_node(asset_id: String, spec: Dictionary) -> Node3D:
	var root := Node3D.new()
	root.name = "Asset_" + asset_id
	var components: Variant = spec.get("components", [])
	if components is Array and not components.is_empty():
		for part in components:
			if not (part is Dictionary):
				continue
			var mesh_inst := MeshInstance3D.new()
			var box := BoxMesh.new()
			box.size = Vector3(float(part.get("sx", 0.5)), float(part.get("sy", 0.5)), float(part.get("sz", 0.5)))
			mesh_inst.mesh = box
			mesh_inst.position = Vector3(float(part.get("ox", 0.0)), float(part.get("oy", 0.25)), float(part.get("oz", 0.0)))
			var mat := StandardMaterial3D.new()
			mat.albedo_color = _material_color(str(part.get("material", "COMPOSITE")))
			mesh_inst.material_override = mat
			root.add_child(mesh_inst)
	else:
		var fallback := MeshInstance3D.new()
		var box := BoxMesh.new()
		box.size = Vector3(float(spec.get("width", 1.0)), float(spec.get("height", 1.0)), float(spec.get("depth", 1.0)))
		fallback.mesh = box
		fallback.position = Vector3(0.0, box.size.y * 0.5, 0.0)
		root.add_child(fallback)
	return root

func _material_color(mat_name: String) -> Color:
	match mat_name:
		"BIO_TIMBER":
			return Color(0.71, 0.33, 0.04)
		"TITANIUM_ALLOY":
			return Color(0.39, 0.45, 0.55)
		"GLASS":
			return Color(0.22, 0.74, 0.97)
		"CRYSTAL_CORE":
			return Color(0.66, 0.33, 0.97)
		_:
			return Color(0.06, 0.46, 0.43)
