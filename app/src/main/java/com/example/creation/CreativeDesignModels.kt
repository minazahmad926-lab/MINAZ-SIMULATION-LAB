package com.example.creation

import org.json.JSONArray
import org.json.JSONObject

enum class AssetCategory(
    val code: String,
    val label: String,
    val alloyCost: Double,
    val timberCost: Double,
    val crystalCost: Double,
    val energyCost: Double,
    val workRequired: Double,
) {
    HOUSE("HOUSE", "Modular House", 14.0, 14.0, 2.0, 6.0, 4.0),
    VEHICLE("VEHICLE", "Autonomous Vehicle", 16.0, 4.0, 4.0, 10.0, 3.5),
    TOOL("TOOL", "Precision Tool", 7.0, 2.0, 4.0, 4.0, 2.0),
    MACHINE("MACHINE", "Energy / Production Machine", 12.0, 4.0, 6.0, 8.0, 3.0),
    INFRASTRUCTURE("INFRASTRUCTURE", "Shared Infrastructure", 18.0, 10.0, 4.0, 8.0, 4.5),
}

enum class ComponentShape(val label: String) {
    BOX("Structural Box"),
    CYLINDER("Cylindrical Column"),
    ROOF_PRISM("Angled Roof"),
    WHEEL("Drive Wheel"),
    WING("Stabilizer Fin"),
    SOLAR_ARRAY("Photovoltaic Panel"),
    ANTENNA("Telemetry Mast"),
    DOOR("Entry Portal"),
}

enum class DesignMaterial(
    val label: String,
    val densityKgPerM3: Double,
    val strengthFactor: Double,
    val hexColor: String,
) {
    TITANIUM_ALLOY("Titanium Alloy", 420.0, 1.35, "#64748B"),
    BIO_TIMBER("Bio-Composite Timber", 180.0, 0.85, "#B45309"),
    COMPOSITE("Carbon Composite", 240.0, 1.25, "#0F766E"),
    GLASS("Tempered Quartz Glass", 210.0, 0.72, "#38BDF8"),
    CRYSTAL_CORE("Resonant Crystal Core", 310.0, 1.15, "#A855F7"),
}

data class ProceduralComponent3D(
    val name: String,
    val shape: ComponentShape,
    val material: DesignMaterial,
    val offsetX: Float,
    val offsetY: Float,
    val offsetZ: Float,
    val sizeX: Float,
    val sizeY: Float,
    val sizeZ: Float,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("shape", shape.name)
        put("material", material.name)
        put("ox", offsetX.toDouble())
        put("oy", offsetY.toDouble())
        put("oz", offsetZ.toDouble())
        put("sx", sizeX.toDouble())
        put("sy", sizeY.toDouble())
        put("sz", sizeZ.toDouble())
    }

    companion object {
        fun fromJson(obj: JSONObject): ProceduralComponent3D = ProceduralComponent3D(
            name = obj.optString("name", "part"),
            shape = ComponentShape.entries.firstOrNull { it.name == obj.optString("shape") } ?: ComponentShape.BOX,
            material = DesignMaterial.entries.firstOrNull { it.name == obj.optString("material") } ?: DesignMaterial.COMPOSITE,
            offsetX = obj.optDouble("ox", 0.0).toFloat(),
            offsetY = obj.optDouble("oy", 0.5).toFloat(),
            offsetZ = obj.optDouble("oz", 0.0).toFloat(),
            sizeX = obj.optDouble("sx", 0.5).toFloat().coerceAtLeast(0.1f),
            sizeY = obj.optDouble("sy", 0.5).toFloat().coerceAtLeast(0.1f),
            sizeZ = obj.optDouble("sz", 0.5).toFloat().coerceAtLeast(0.1f),
        )

        fun parseList(json: String): List<ProceduralComponent3D> = runCatching {
            val arr = JSONArray(json)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    add(fromJson(arr.getJSONObject(i)))
                }
            }
        }.getOrDefault(emptyList())
    }
}

data class DesignValidationResult(
    val structuralValid: Boolean,
    val collisionValid: Boolean,
    val integrityScore: Double,
    val noveltyScore: Double,
    val efficiencyScore: Double,
    val massKg: Double,
    val notes: String,
)

data class DesignCandidateSpec(
    val category: AssetCategory,
    val title: String,
    val objective: String,
    val designConcept: String,
    val components: List<ProceduralComponent3D>,
    val featureVector: List<Double>,
    val posX: Float,
    val posZ: Float,
    val width: Float,
    val height: Float,
    val depth: Float,
    val massKg: Double,
    val maxSpeed: Double,
    val steeringRate: Double,
    val cargoCapacity: Int,
    val validation: DesignValidationResult,
) {
    val compositeUtility: Double
        get() = (validation.integrityScore * 0.35 +
            validation.noveltyScore * 0.30 +
            validation.efficiencyScore * 0.35) *
            (if (validation.structuralValid && validation.collisionValid) 1.0 else 0.45)
}
