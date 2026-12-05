package com.example.simulation

import android.util.Log
import com.example.data.local.GeneratedAssetEntity
import com.example.security.OwnerSecurityController
import org.godotengine.godot.Godot
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.SignalInfo
import org.godotengine.godot.plugin.UsedByGodot
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "MinazGodotPlugin"

/**
 * Bidirectional Android <-> Godot 4.4 Plugin (`Engine.get_singleton("MinazLabBridge")`).
 * Enforces OwnerSecurityController checks before forwarding configuration, reset, or state.
 */
class MinazGodotPlugin(
    godot: Godot,
    private val securityController: OwnerSecurityController,
    private val labEngine: Lab3DEngine,
) : GodotPlugin(godot) {

    override fun getPluginName(): String = "MinazLabBridge"

    override fun getPluginSignals(): MutableSet<SignalInfo> = mutableSetOf(
        SignalInfo("config_updated", String::class.java),
        SignalInfo("kill_switch_changed", Boolean::class.javaObjectType),
        SignalInfo("observer_focus_shifted", Float::class.javaObjectType, Float::class.javaObjectType),
        SignalInfo("stimulus_injected", String::class.java),
        SignalInfo("ai_action_updated", String::class.java),
        SignalInfo("reset_requested", Boolean::class.javaObjectType),
        SignalInfo("world_event_changed", String::class.java),
        SignalInfo("weather_changed", String::class.java),
        SignalInfo("speed_changed", Float::class.javaObjectType),
        SignalInfo("teleport_requested", Float::class.javaObjectType, Float::class.javaObjectType),
        SignalInfo("world_assets_updated", String::class.java),
    )

    @UsedByGodot
    fun requestInitialConfig(): String {
        return labEngine.primaryConfig.value.toJson()
    }

    @UsedByGodot
    fun isSimulationHalted(): Boolean {
        return !securityController.state.value.policy.canRunSimulation
    }

    @UsedByGodot
    fun pushTelemetry(telemetryJson: String) {
        try {
            val json = JSONObject(telemetryJson)
            labEngine.ingestGodotTelemetry(
                tick = json.optLong("tick", 0L),
                x = json.optDouble("x", 0.0).toFloat(),
                y = json.optDouble("y", 0.9).toFloat(),
                z = json.optDouble("z", 0.0).toFloat(),
                vx = json.optDouble("vx", 0.0).toFloat(),
                vy = json.optDouble("vy", 0.0).toFloat(),
                vz = json.optDouble("vz", 0.0).toFloat(),
                yaw = json.optDouble("yaw", 0.0).toFloat(),
                nearestBeacon = json.optString("nearest_beacon", "BeaconAlpha"),
                nearestDist = json.optDouble("nearest_dist", 5.0).toFloat(),
                clearance = json.optDouble("clearance", 6.0).toFloat(),
                awareness = json.optDouble("awareness", 0.35).toFloat(),
                energy = json.optDouble("energy", 1.0).toFloat(),
                observerDetected = json.optBoolean("observer_detected", false),
                actionName = json.optString("action", "PATROL_CHAMBER")
            )
        } catch (e: Exception) {
            Log.w(TAG, "Malformed Godot telemetry packet ignored", e)
        }
    }

    @UsedByGodot
    fun reportContainmentCheck(status: String) {
        Log.d(TAG, "Godot containment status: $status")
    }

    fun emitOwnerApprovedConfig(config: SimulationConfig) {
        if (!securityController.state.value.policy.canRunSimulation) return
        runOnRenderThread {
            emitSignal("config_updated", config.toJson())
        }
    }

    fun emitKillSwitch(halted: Boolean) {
        runOnRenderThread {
            emitSignal("kill_switch_changed", halted)
        }
    }

    fun emitObserverFocusShift(targetX: Float, targetZ: Float) {
        if (!securityController.state.value.policy.canRunSimulation) return
        runOnRenderThread {
            emitSignal("observer_focus_shifted", targetX, targetZ)
        }
    }

    fun emitStimulus(prompt: String) {
        if (!securityController.state.value.policy.canRunSimulation) return
        runOnRenderThread {
            emitSignal("stimulus_injected", prompt)
        }
    }

    fun emitAiAction(action: NpcActionState) {
        if (!securityController.state.value.policy.canRunSimulation) return
        runOnRenderThread {
            emitSignal("ai_action_updated", action.name)
        }
    }

    fun emitResetSimulation() {
        runOnRenderThread {
            emitSignal("reset_requested", true)
        }
    }

    fun emitWorldEvent(event: WorldEventType) {
        runOnRenderThread {
            emitSignal("world_event_changed", event.name)
        }
    }

    fun emitWeatherChanged(weather: WeatherType) {
        runOnRenderThread {
            emitSignal("weather_changed", weather.name)
        }
    }

    fun emitSpeedChanged(speedMultiplier: Float) {
        runOnRenderThread {
            emitSignal("speed_changed", speedMultiplier.coerceIn(0.5f, 4.0f))
        }
    }

    fun emitTeleportRequested(targetX: Float, targetZ: Float) {
        if (!securityController.state.value.policy.canRunSimulation) return
        runOnRenderThread {
            emitSignal("teleport_requested", targetX.coerceIn(-8.8f, 8.8f), targetZ.coerceIn(-8.8f, 8.8f))
        }
    }

    fun emitWorldAssets(assets: List<GeneratedAssetEntity>) {
        if (!securityController.state.value.policy.canRunSimulation) return
        val arr = JSONArray()
        assets.filter { it.status != "RETIRED" }.forEach { asset ->
            arr.put(
                JSONObject().apply {
                    put("id", asset.id)
                    put("assetType", asset.assetType)
                    put("title", asset.title)
                    put("posX", asset.posX)
                    put("posZ", asset.posZ)
                    put("yawRadians", asset.yawRadians)
                    put("width", asset.width)
                    put("height", asset.height)
                    put("depth", asset.depth)
                    put("progress", asset.constructionProgress)
                    put("status", asset.status)
                    put("isVehicle", asset.isVehicle)
                    put("components", runCatching { JSONArray(asset.componentsJson) }.getOrDefault(JSONArray()))
                }
            )
        }
        runOnRenderThread {
            emitSignal("world_assets_updated", arr.toString())
        }
    }
}
