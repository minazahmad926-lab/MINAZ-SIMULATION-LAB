extends Node
class_name WorldTelemetry

static func compute_beacon_distances(agent_pos: Vector3, beacons: Array[Node3D]) -> Dictionary:
	var nearest_id: String = "beacon_alpha"
	var nearest_dist: float = 999.0
	for beacon in beacons:
		if beacon == null:
			continue
		var d: float = agent_pos.distance_to(beacon.global_position)
		if d < nearest_dist:
			nearest_dist = d
			nearest_id = beacon.name
	return {
		"nearest_id": nearest_id,
		"nearest_dist": nearest_dist
	}

static func build_telemetry_packet(
	tick: int,
	agent: CharacterBody3D,
	nearest_id: String,
	nearest_dist: float,
	clearance: float,
	awareness: float,
	energy: float,
	observer_detected: bool,
	action_name: String
) -> Dictionary:
	return {
		"tick": tick,
		"x": snapped(agent.global_position.x, 0.001),
		"y": snapped(agent.global_position.y, 0.001),
		"z": snapped(agent.global_position.z, 0.001),
		"vx": snapped(agent.velocity.x, 0.001),
		"vy": snapped(agent.velocity.y, 0.001),
		"vz": snapped(agent.velocity.z, 0.001),
		"yaw": snapped(agent.rotation.y, 0.001),
		"nearest_beacon": nearest_id,
		"nearest_dist": snapped(nearest_dist, 0.001),
		"clearance": snapped(clearance, 0.001),
		"awareness": snapped(awareness, 0.001),
		"energy": snapped(energy, 0.001),
		"observer_detected": observer_detected,
		"action": action_name
	}
