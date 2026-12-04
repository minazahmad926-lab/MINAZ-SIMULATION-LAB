extends Node
class_name SandboxEvaluator

# Restricted sandbox evaluator inside Godot 4.
# Security invariant: zero access to OS, FileAccess, DirAccess, JavaClass, or OwnerSecurityController.

const MIN_SPEED: float = 0.6
const MAX_SPEED: float = 4.5
const MIN_RANGE: float = 2.0
const MAX_RANGE: float = 12.0

var sandbox_active: bool = false
var verified_params: Dictionary = {
	"patrolSpeed": 2.1,
	"sensorRange": 6.5,
	"curiosityWeight": 0.58,
	"explorationBias": 0.45
}

func validate_and_apply_sandbox_params(candidate: Dictionary) -> Dictionary:
	var speed: float = clampf(float(candidate.get("patrolSpeed", 2.1)), MIN_SPEED, MAX_SPEED)
	var sensor_r: float = clampf(float(candidate.get("sensorRange", 6.5)), MIN_RANGE, MAX_RANGE)
	var curiosity: float = clampf(float(candidate.get("curiosityWeight", 0.58)), 0.05, 0.95)
	var bias: float = clampf(float(candidate.get("explorationBias", 0.45)), 0.0, 1.0)

	verified_params = {
		"patrolSpeed": speed,
		"sensorRange": sensor_r,
		"curiosityWeight": curiosity,
		"explorationBias": bias
	}
	sandbox_active = true
	return verified_params
