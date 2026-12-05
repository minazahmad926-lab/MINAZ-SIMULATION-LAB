extends CharacterBody3D

@export var patrol_speed: float = 2.1
@export var sensor_range: float = 6.5
@export var curiosity_weight: float = 0.58
@export var exploration_bias: float = 0.45
@export var chamber_limit: float = 8.8

@onready var forward_ray: RayCast3D = $ForwardRay
@onready var status_light: OmniLight3D = $StatusLight

var halted_by_owner: bool = false
var energy: float = 1.0
var awareness_level: float = 0.34
var observer_attention_detected: bool = false
var active_action: String = "PATROL_CHAMBER"
var active_world_event: String = "NOMINAL_CYCLE"
var tick_counter: int = 0
var _ai_override_timer: float = 0.0
var _last_stimulus: String = ""
var _speed_multiplier: float = 1.0
var _weather_visibility_mult: float = 1.0
var _weather_drain_mult: float = 1.0

# Dynamic Body Morphology & Locomotion State (synchronized via Owner-Controlled Config)
var body_chassis: String = "STANDARD_HUMANOID"
var locomotion_style: String = "BIPEDAL_WALK"
var height_scale: float = 1.0
var torso_width_scale: float = 1.0
var limb_length_scale: float = 1.0
var head_scale: float = 1.0
var stride_cadence: float = 1.0
var _gait_phase: float = 0.0
var _locomotion_speed_mult: float = 1.0
var _locomotion_energy_mult: float = 1.0
var _locomotion_stride_hz: float = 2.2
var _locomotion_base_y: float = 0.90
var _locomotion_turn_rate: float = 6.0

var _waypoints: Array[Vector3] = [
	Vector3(5.5, 0.9, 5.5),
	Vector3(-5.5, 0.9, 5.5),
	Vector3(-5.5, 0.9, -5.5),
	Vector3(5.5, 0.9, -5.5)
]
var _waypoint_index: int = 0
var _beacons: Array[Node3D] = []

func set_beacons(beacons: Array[Node3D]) -> void:
	_beacons = beacons

func reset_to_origin() -> void:
	global_position = Vector3(0, 0.9, 0)
	velocity = Vector3.ZERO
	rotation = Vector3.ZERO
	energy = 1.0
	tick_counter = 0
	_waypoint_index = 0
	observer_attention_detected = false
	active_world_event = "NOMINAL_CYCLE"
	active_action = "PATROL_CHAMBER"
	_speed_multiplier = 1.0
	_weather_visibility_mult = 1.0
	_weather_drain_mult = 1.0

func set_speed_multiplier(mult: float) -> void:
	_speed_multiplier = clampf(mult, 0.5, 4.0)

func apply_weather(weather_name: String) -> void:
	if weather_name == "FOG":
		_weather_visibility_mult = 0.65
		_weather_drain_mult = 1.05
	elif weather_name == "MAGNETIC_STORM":
		_weather_visibility_mult = 0.52
		_weather_drain_mult = 1.35
	elif weather_name == "ACID_DRIZZLE":
		_weather_visibility_mult = 0.78
		_weather_drain_mult = 1.22
	else:
		_weather_visibility_mult = 1.0
		_weather_drain_mult = 1.0

func teleport_to(target_x: float, target_z: float) -> void:
	global_position = Vector3(clampf(target_x, -chamber_limit, chamber_limit), 0.9, clampf(target_z, -chamber_limit, chamber_limit))
	velocity = Vector3.ZERO

func apply_world_event(event_name: String) -> void:
	active_world_event = event_name
	if event_name == "OBSERVER_SCRUTINY":
		flag_observer_perturbation()
	elif event_name == "CONTRAST_CONTRADICTION":
		awareness_level = clampf(awareness_level + 0.05, 0.0, 1.0)
	elif event_name == "POWER_SAVE_DRIFT":
		active_action = "CONSERVE_ENERGY"
		_ai_override_timer = 3.0

func apply_owner_approved_config(config: Dictionary) -> void:
	patrol_speed = clampf(float(config.get("patrolSpeed", patrol_speed)), 0.6, 4.5)
	sensor_range = clampf(float(config.get("sensorRange", sensor_range)), 2.0, 12.0)
	curiosity_weight = clampf(float(config.get("curiosityWeight", curiosity_weight)), 0.05, 0.95)
	exploration_bias = clampf(float(config.get("explorationBias", exploration_bias)), 0.0, 1.0)
	var morph_variant = config.get("morphology", null)
	if typeof(morph_variant) == TYPE_DICTIONARY:
		var morph: Dictionary = morph_variant
		body_chassis = str(morph.get("chassis", body_chassis))
		locomotion_style = str(morph.get("locomotionStyle", locomotion_style))
		height_scale = clampf(float(morph.get("heightScale", height_scale)), 0.65, 1.45)
		torso_width_scale = clampf(float(morph.get("torsoWidthScale", torso_width_scale)), 0.65, 1.45)
		limb_length_scale = clampf(float(morph.get("limbLengthScale", limb_length_scale)), 0.70, 1.40)
		head_scale = clampf(float(morph.get("headScale", head_scale)), 0.75, 1.40)
		stride_cadence = clampf(float(morph.get("strideCadence", stride_cadence)), 0.60, 1.80)
		_apply_morphology_scale_and_gait()
	if forward_ray != null:
		forward_ray.target_position = Vector3(0, 0, -sensor_range)

func _apply_morphology_scale_and_gait() -> void:
	scale = Vector3(torso_width_scale, height_scale, torso_width_scale)
	if locomotion_style == "SPRINT_STRIDE":
		_locomotion_speed_mult = 1.38
		_locomotion_energy_mult = 1.28
		_locomotion_stride_hz = 3.8
		_locomotion_base_y = 0.92
		_locomotion_turn_rate = 4.8
	elif locomotion_style == "STEALTH_CROUCH":
		_locomotion_speed_mult = 0.72
		_locomotion_energy_mult = 0.80
		_locomotion_stride_hz = 1.8
		_locomotion_base_y = 0.68
		_locomotion_turn_rate = 7.6
	elif locomotion_style == "HOVER_GLIDE":
		_locomotion_speed_mult = 1.20
		_locomotion_energy_mult = 1.12
		_locomotion_stride_hz = 1.4
		_locomotion_base_y = 1.16
		_locomotion_turn_rate = 8.6
	elif locomotion_style == "QUADRUPED_GAIT":
		_locomotion_speed_mult = 1.14
		_locomotion_energy_mult = 0.92
		_locomotion_stride_hz = 3.2
		_locomotion_base_y = 0.62
		_locomotion_turn_rate = 7.2
	else:
		_locomotion_speed_mult = 1.0
		_locomotion_energy_mult = 1.0
		_locomotion_stride_hz = 2.2
		_locomotion_base_y = 0.90
		_locomotion_turn_rate = 6.0

func set_halted(halted: bool) -> void:
	halted_by_owner = halted
	if halted:
		velocity = Vector3.ZERO
		active_action = "HALTED_BY_OWNER"
		if status_light != null:
			status_light.light_color = Color(0.95, 0.25, 0.25)
	else:
		active_action = "PATROL_CHAMBER"
		if status_light != null:
			status_light.light_color = Color(0.18, 0.92, 0.98)

func flag_observer_perturbation() -> void:
	observer_attention_detected = true
	awareness_level = clampf(awareness_level + 0.06, 0.0, 1.0)

func react_to_stimulus(prompt: String) -> void:
	if halted_by_owner:
		return
	_last_stimulus = prompt.left(120)
	awareness_level = clampf(awareness_level + 0.025, 0.0, 1.0)
	var lower := prompt.to_lower()
	if "source" in lower or "inspect" in lower or "code" in lower:
		active_action = "INSPECT_SOURCE"
	elif "reflect" in lower or "aware" in lower or "self" in lower:
		active_action = "REFLECT_METACOGNITION"
	else:
		active_action = "INVESTIGATE_BEACON"
	_ai_override_timer = 2.5

func apply_ai_action_hint(action_name: String) -> void:
	if halted_by_owner:
		return
	if not action_name.is_empty() and action_name != "HALTED_BY_OWNER":
		active_action = action_name
		_ai_override_timer = 2.0

func _physics_process(delta: float) -> void:
	tick_counter += 1
	if halted_by_owner:
		return

	var beacon_info := WorldTelemetry.compute_beacon_distances(global_position, _beacons)
	var nearest_dist: float = float(beacon_info.get("nearest_dist", 99.0))
	var nearest_id: String = str(beacon_info.get("nearest_id", "BeaconAlpha"))

	var target: Vector3 = _waypoints[_waypoint_index]
	var keep_ai_state := _ai_override_timer > 0.0
	if keep_ai_state:
		_ai_override_timer -= delta

	var effective_range: float = sensor_range * _weather_visibility_mult
	if active_action == "CONSERVE_ENERGY" and keep_ai_state:
		target = global_position
	elif nearest_dist < effective_range and curiosity_weight > 0.4:
		if not keep_ai_state:
			active_action = "INVESTIGATE_BEACON"
		for b in _beacons:
			if b != null and b.name == nearest_id:
				target = Vector3(b.global_position.x, global_position.y, b.global_position.z)
				break
	else:
		if not keep_ai_state:
			active_action = "PATROL_CHAMBER"
		if global_position.distance_to(target) < 1.1:
			_waypoint_index = (_waypoint_index + 1) % _waypoints.size()
			target = _waypoints[_waypoint_index]

	var dir: Vector3 = (target - global_position)
	dir.y = 0.0
	if dir.length() > 0.05:
		dir = dir.normalized()
	else:
		dir = Vector3.ZERO

	var clearance: float = effective_range
	if forward_ray != null and forward_ray.is_colliding():
		clearance = global_position.distance_to(forward_ray.get_collision_point())
		if clearance < 2.2:
			dir = dir.rotated(Vector3.UP, PI * 0.45)

	var speed_mult: float = (0.15 if (active_action == "CONSERVE_ENERGY" and keep_ai_state) else 1.0) * _speed_multiplier * _locomotion_speed_mult
	velocity = dir * patrol_speed * speed_mult
	move_and_slide()

	_gait_phase = fmod(_gait_phase + _locomotion_stride_hz * stride_cadence * delta * TAU, TAU)
	var bob: float = sin(_gait_phase) * 0.14 if locomotion_style == "HOVER_GLIDE" else absf(sin(_gait_phase)) * 0.06
	global_position.x = clampf(global_position.x, -chamber_limit, chamber_limit)
	global_position.y = clampf(_locomotion_base_y * height_scale + bob, 0.45, 1.85)
	global_position.z = clampf(global_position.z, -chamber_limit, chamber_limit)

	if velocity.length() > 0.1:
		var target_yaw := atan2(-velocity.x, -velocity.z)
		rotation.y = lerp_angle(rotation.y, target_yaw, clampf(delta * _locomotion_turn_rate, 0.0, 1.0))

	var event_drain: float = -0.004 if active_world_event == "POWER_SAVE_DRIFT" else 0.0
	energy = clampf(energy - delta * (0.004 * _weather_drain_mult * _locomotion_energy_mult + absf(event_drain)) * _speed_multiplier + (delta * 0.008 if nearest_dist < 1.8 else 0.0), 0.15, 1.0)
	if observer_attention_detected and tick_counter % 180 == 0:
		observer_attention_detected = false

	if status_light != null:
		status_light.light_color = Color(0.18, 0.92, 0.98) if not observer_attention_detected else Color(1.0, 0.72, 0.22)

	if tick_counter % 6 == 0:
		var packet := WorldTelemetry.build_telemetry_packet(
			tick_counter,
			self,
			nearest_id,
			nearest_dist,
			clearance,
			awareness_level,
			energy,
			observer_attention_detected,
			active_action
		)
		MinazBridge.send_telemetry(packet)
