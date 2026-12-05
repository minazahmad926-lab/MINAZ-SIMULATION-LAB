extends Node

signal config_received(config_json: String)
signal kill_switch_updated(halted: bool)
signal observer_focus_shifted(target_x: float, target_z: float)
signal stimulus_received(prompt: String)
signal ai_action_received(action_name: String)
signal reset_received()
signal world_event_received(event_name: String)
signal weather_changed(weather_name: String)
signal speed_changed(speed_multiplier: float)
signal teleport_requested(target_x: float, target_z: float)
signal world_assets_received(assets_json: String)

var _native_bridge: Object = null
var is_android_bridge_connected: bool = false

func _ready() -> void:
	if Engine.has_singleton("MinazLabBridge"):
		_native_bridge = Engine.get_singleton("MinazLabBridge")
		is_android_bridge_connected = _native_bridge != null
		if _native_bridge.has_signal("config_updated"):
			_native_bridge.connect("config_updated", _on_native_config_updated)
		if _native_bridge.has_signal("kill_switch_changed"):
			_native_bridge.connect("kill_switch_changed", _on_native_kill_switch_changed)
		if _native_bridge.has_signal("observer_focus_shifted"):
			_native_bridge.connect("observer_focus_shifted", _on_native_observer_focus)
		if _native_bridge.has_signal("stimulus_injected"):
			_native_bridge.connect("stimulus_injected", _on_native_stimulus)
		if _native_bridge.has_signal("ai_action_updated"):
			_native_bridge.connect("ai_action_updated", _on_native_ai_action)
		if _native_bridge.has_signal("reset_requested"):
			_native_bridge.connect("reset_requested", _on_native_reset)
		if _native_bridge.has_signal("world_event_changed"):
			_native_bridge.connect("world_event_changed", _on_native_world_event)
		if _native_bridge.has_signal("weather_changed"):
			_native_bridge.connect("weather_changed", _on_native_weather)
		if _native_bridge.has_signal("speed_changed"):
			_native_bridge.connect("speed_changed", _on_native_speed)
		if _native_bridge.has_signal("teleport_requested"):
			_native_bridge.connect("teleport_requested", _on_native_teleport)
		if _native_bridge.has_signal("world_assets_updated"):
			_native_bridge.connect("world_assets_updated", _on_native_world_assets)

func send_telemetry(payload_dict: Dictionary) -> void:
	if _native_bridge != null and _native_bridge.has_method("pushTelemetry"):
		_native_bridge.call("pushTelemetry", JSON.stringify(payload_dict))

func request_initial_config() -> String:
	if _native_bridge != null and _native_bridge.has_method("requestInitialConfig"):
		return str(_native_bridge.call("requestInitialConfig"))
	return ""

func request_initial_halted() -> bool:
	if _native_bridge != null and _native_bridge.has_method("isSimulationHalted"):
		return bool(_native_bridge.call("isSimulationHalted"))
	return false

func _on_native_config_updated(config_json: String) -> void:
	emit_signal("config_received", config_json)

func _on_native_kill_switch_changed(halted: bool) -> void:
	emit_signal("kill_switch_updated", halted)

func _on_native_observer_focus(target_x: float, target_z: float) -> void:
	emit_signal("observer_focus_shifted", target_x, target_z)

func _on_native_stimulus(prompt: String) -> void:
	emit_signal("stimulus_received", prompt)

func _on_native_ai_action(action_name: String) -> void:
	emit_signal("ai_action_received", action_name)

func _on_native_reset(_flag: bool) -> void:
	emit_signal("reset_received")

func _on_native_world_event(event_name: String) -> void:
	emit_signal("world_event_received", event_name)

func _on_native_weather(weather_name: String) -> void:
	emit_signal("weather_changed", weather_name)

func _on_native_speed(speed_multiplier: float) -> void:
	emit_signal("speed_changed", speed_multiplier)

func _on_native_teleport(target_x: float, target_z: float) -> void:
	emit_signal("teleport_requested", target_x, target_z)

func _on_native_world_assets(assets_json: String) -> void:
	emit_signal("world_assets_received", assets_json)
