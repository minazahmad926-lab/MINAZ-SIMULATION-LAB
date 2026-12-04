package com.example.simulation

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.AttributeSet
import android.view.MotionEvent
import com.example.data.local.NpcProfileEntity
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Full 3D OpenGL ES Viewport synchronized 1:1 with Lab3DEngine / Godot 4 Virtual City state.
 * Renders perspective 3D grid floor, 2 roads, 4 city buildings, 4 bio-dome trees,
 * 4 containment pillars, 4 interactive objects, 3 glowing anomaly beacons,
 * A* path waypoints, peer NPC agents, dynamic Day/Night + Weather sky tint,
 * and the articulated primary NPC agent with interactive touch-orbit camera.
 */
class LabGlSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {

    @Volatile
    private var telemetryProvider: () -> NpcTelemetry = { NpcTelemetry() }
    @Volatile
    private var beaconsProvider: () -> List<WorldBeacon> = { emptyList() }
    @Volatile
    private var pillarsProvider: () -> List<Vector3f> = { emptyList() }
    @Volatile
    private var buildingsProvider: () -> List<CityBuilding> = { emptyList() }
    @Volatile
    private var roadsProvider: () -> List<CityRoad> = { emptyList() }
    @Volatile
    private var treesProvider: () -> List<CityTree> = { emptyList() }
    @Volatile
    private var objectsProvider: () -> List<InteractiveObject> = { emptyList() }
    @Volatile
    private var isHaltedProvider: () -> Boolean = { false }
    @Volatile
    private var secondaryAgentsProvider: () -> List<NpcProfileEntity> = { emptyList() }
    @Volatile
    private var activePathProvider: () -> List<Vector3f> = { emptyList() }

    private val renderer: Lab3DRenderer
    private var previousX = 0f
    private var previousY = 0f
    private var downX = 0f
    private var downY = 0f

    init {
        if (!isInEditMode) {
            setEGLContextClientVersion(2)
            renderer = Lab3DRenderer(
                telemetryProvider = { telemetryProvider() },
                beaconsProvider = { beaconsProvider() },
                pillarsProvider = { pillarsProvider() },
                buildingsProvider = { buildingsProvider() },
                roadsProvider = { roadsProvider() },
                treesProvider = { treesProvider() },
                objectsProvider = { objectsProvider() },
                isHaltedProvider = { isHaltedProvider() },
                secondaryAgentsProvider = { secondaryAgentsProvider() },
                activePathProvider = { activePathProvider() },
            )
            setRenderer(renderer)
            renderMode = RENDERMODE_CONTINUOUSLY
        } else {
            renderer = Lab3DRenderer(
                telemetryProvider = { NpcTelemetry() },
                beaconsProvider = { emptyList() },
                pillarsProvider = { emptyList() },
                buildingsProvider = { emptyList() },
                roadsProvider = { emptyList() },
                treesProvider = { emptyList() },
                objectsProvider = { emptyList() },
                isHaltedProvider = { false },
                secondaryAgentsProvider = { emptyList() },
                activePathProvider = { emptyList() },
            )
        }
        contentDescription = "Interactive 3D Virtual City and NPC simulation viewport"
    }

    fun bindProviders(
        telemetryProvider: () -> NpcTelemetry,
        beaconsProvider: () -> List<WorldBeacon>,
        pillarsProvider: () -> List<Vector3f>,
        buildingsProvider: () -> List<CityBuilding>,
        roadsProvider: () -> List<CityRoad>,
        treesProvider: () -> List<CityTree>,
        objectsProvider: () -> List<InteractiveObject>,
        isHaltedProvider: () -> Boolean,
        secondaryAgentsProvider: () -> List<NpcProfileEntity> = { emptyList() },
        activePathProvider: () -> List<Vector3f> = { emptyList() },
    ) {
        this.telemetryProvider = telemetryProvider
        this.beaconsProvider = beaconsProvider
        this.pillarsProvider = pillarsProvider
        this.buildingsProvider = buildingsProvider
        this.roadsProvider = roadsProvider
        this.treesProvider = treesProvider
        this.objectsProvider = objectsProvider
        this.isHaltedProvider = isHaltedProvider
        this.secondaryAgentsProvider = secondaryAgentsProvider
        this.activePathProvider = activePathProvider
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
                downX = event.x
                downY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - previousX
                val dy = event.y - previousY
                renderer.orbitYawDeg = (renderer.orbitYawDeg + dx * 0.35f) % 360f
                renderer.orbitPitchDeg = (renderer.orbitPitchDeg + dy * 0.25f).coerceIn(18f, 75f)
                previousX = event.x
                previousY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                val moved = abs(event.x - downX) + abs(event.y - downY)
                if (moved < 24f) {
                    performClick()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        // Accessibility click / tap cycles isometric camera preset
        renderer.orbitYawDeg = (renderer.orbitYawDeg + 45f) % 360f
        return true
    }

    fun zoomCamera(delta: Float) {
        renderer.cameraDistance = (renderer.cameraDistance + delta).coerceIn(9f, 28f)
    }
}

private class Lab3DRenderer(
    private val telemetryProvider: () -> NpcTelemetry,
    private val beaconsProvider: () -> List<WorldBeacon>,
    private val pillarsProvider: () -> List<Vector3f>,
    private val buildingsProvider: () -> List<CityBuilding>,
    private val roadsProvider: () -> List<CityRoad>,
    private val treesProvider: () -> List<CityTree>,
    private val objectsProvider: () -> List<InteractiveObject>,
    private val isHaltedProvider: () -> Boolean,
    private val secondaryAgentsProvider: () -> List<NpcProfileEntity>,
    private val activePathProvider: () -> List<Vector3f>,
) : GLSurfaceView.Renderer {

    @Volatile var orbitYawDeg = 35f
    @Volatile var orbitPitchDeg = 36f
    @Volatile var cameraDistance = 18.5f

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)

    private var programId = 0
    private var posHandle = 0
    private var mvpHandle = 0
    private var colorHandle = 0

    private lateinit var gridBuffer: FloatBuffer
    private var gridVertexCount = 0
    private lateinit var cubeBuffer: FloatBuffer
    private var pulsePhase = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.035f, 0.055f, 0.10f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        val vertexShader = compileShader(
            GLES20.GL_VERTEX_SHADER,
            """
            uniform mat4 uMVPMatrix;
            attribute vec4 vPosition;
            void main() {
                gl_Position = uMVPMatrix * vPosition;
            }
            """.trimIndent()
        )
        val fragmentShader = compileShader(
            GLES20.GL_FRAGMENT_SHADER,
            """
            precision mediump float;
            uniform vec4 vColor;
            void main() {
                gl_FragColor = vColor;
            }
            """.trimIndent()
        )
        programId = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vertexShader)
            GLES20.glAttachShader(it, fragmentShader)
            GLES20.glLinkProgram(it)
        }
        posHandle = GLES20.glGetAttribLocation(programId, "vPosition")
        mvpHandle = GLES20.glGetUniformLocation(programId, "uMVPMatrix")
        colorHandle = GLES20.glGetUniformLocation(programId, "vColor")

        gridBuffer = buildGridVertices()
        cubeBuffer = buildUnitCubeTriangles()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 48f, ratio, 0.5f, 90f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val telemetry = telemetryProvider()
        val halted = isHaltedProvider()
        val dayFactor = (1.0f - (abs(telemetry.simTimeHours - 12f) / 12f) * 0.7f).coerceIn(0.25f, 1.0f)
        when (telemetry.weatherType) {
            WeatherType.CLEAR -> GLES20.glClearColor(0.03f * dayFactor + 0.02f, 0.06f * dayFactor + 0.03f, 0.14f * dayFactor + 0.05f, 1.0f)
            WeatherType.FOG -> GLES20.glClearColor(0.11f * dayFactor, 0.14f * dayFactor, 0.18f * dayFactor, 1.0f)
            WeatherType.MAGNETIC_STORM -> GLES20.glClearColor(0.10f * dayFactor + 0.04f, 0.04f, 0.18f * dayFactor + 0.05f, 1.0f)
            WeatherType.ACID_DRIZZLE -> GLES20.glClearColor(0.03f, 0.10f * dayFactor + 0.03f, 0.08f * dayFactor + 0.04f, 1.0f)
        }
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glUseProgram(programId)

        pulsePhase += 0.05f

        val yawRad = Math.toRadians(orbitYawDeg.toDouble())
        val pitchRad = Math.toRadians(orbitPitchDeg.toDouble())
        val camX = (cameraDistance * cos(pitchRad) * sin(yawRad)).toFloat()
        val camY = (cameraDistance * sin(pitchRad)).toFloat()
        val camZ = (cameraDistance * cos(pitchRad) * cos(yawRad)).toFloat()

        Matrix.setLookAtM(
            viewMatrix, 0,
            camX, camY, camZ,
            0f, 0.8f, 0f,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        // 1. 3D chamber floor grid
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colorHandle, 0.10f, 0.36f, 0.48f, 1.0f)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 12, gridBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, gridVertexCount)

        // 2. Virtual City Roads & Centerline
        for (road in roadsProvider()) {
            val cx = (road.startX + road.endX) / 2f
            val cz = (road.startZ + road.endZ) / 2f
            val dx = abs(road.endX - road.startX)
            val dz = abs(road.endZ - road.startZ)
            val width = maxOf(dx, 2.0f)
            val depth = maxOf(dz, 2.0f)
            drawBox(cx, 0.02f, cz, width, 0.04f, depth, 0f, 0.12f, 0.18f, 0.27f)
            val lineW = if (dx >= dz) width else 0.14f
            val lineD = if (dz > dx) depth else 0.14f
            drawBox(cx, 0.045f, cz, lineW, 0.01f, lineD, 0f, 0.22f, 0.56f, 0.72f)
        }

        // 3. 4 Virtual City Buildings with illuminated roofs
        for ((idx, building) in buildingsProvider().withIndex()) {
            val height = 2.6f + (idx % 2) * 0.9f
            drawBox(building.x, height / 2f, building.z, building.width, height, building.depth, 0f, 0.11f, 0.20f, 0.33f)
            drawBox(building.x, height + 0.08f, building.z, building.width * 0.92f, 0.12f, building.depth * 0.92f, 0f, 0.10f, 0.65f, 0.85f)
        }

        // 4. 4 Bio-Dome Trees (trunk + foliage crown)
        for (tree in treesProvider()) {
            drawBox(tree.x, 0.45f, tree.z, 0.28f, 0.9f, 0.28f, 0f, 0.36f, 0.25f, 0.16f)
            drawBox(tree.x, 1.25f, tree.z, 0.95f, 0.9f, 0.95f, 15f, 0.09f, 0.68f, 0.45f)
        }

        // 5. 4 Containment Pillars
        for (pillar in pillarsProvider()) {
            drawBox(pillar.x, 1.8f, pillar.z, 1.1f, 3.6f, 1.1f, 0f, 0.22f, 0.29f, 0.42f)
        }

        // 6. 4 Interactive Objects
        for ((index, obj) in objectsProvider().withIndex()) {
            val active = obj.interactionCount > 0
            val r = if (active) 0.15f else 0.62f
            val g = if (active) 0.92f else 0.50f
            val b = 0.98f
            drawBox(obj.position.x, 0.32f, obj.position.z, 0.68f, 0.64f, 0.68f, 0f, 0.16f, 0.22f, 0.30f)
            drawBox(
                obj.position.x,
                0.85f + sin(pulsePhase + index) * 0.06f,
                obj.position.z,
                0.36f,
                0.36f,
                0.36f,
                pulsePhase * 28f,
                r, g, b
            )
        }

        // 7. 3 Glowing Anomaly Beacons
        for ((index, beacon) in beaconsProvider().withIndex()) {
            val bob = sin(pulsePhase + index) * 0.14f
            val r = if (beacon.discovered) 0.22f else 0.95f
            val g = if (beacon.discovered) 0.92f else 0.72f
            val b = if (beacon.discovered) 0.58f else 0.18f
            drawBox(
                beacon.position.x,
                0.85f + bob,
                beacon.position.z,
                0.55f,
                1.1f,
                0.55f,
                (pulsePhase * 40f + index * 30f),
                r, g, b
            )
        }

        // 8. NPC Agent torso + visor + awareness halo
        val npcX = telemetry.position.x
        val npcZ = telemetry.position.z
        val npcYawDeg = Math.toDegrees(telemetry.yawRadians.toDouble()).toFloat()

        val bodyR = if (halted) 0.92f else 0.78f
        val bodyG = if (halted) 0.22f else 0.88f
        val bodyB = if (halted) 0.25f else 0.96f
        drawBox(npcX, 0.8f, npcZ, 0.72f, 1.45f, 0.72f, npcYawDeg, bodyR, bodyG, bodyB)

        val visorR = if (telemetry.observerAttentionDetected) 1.0f else 0.98f
        val visorG = if (telemetry.observerAttentionDetected) 0.45f else 0.75f
        val visorB = 0.18f
        drawBox(npcX, 1.25f, npcZ, 0.82f, 0.20f, 0.82f, npcYawDeg, visorR, visorG, visorB)

        val ringScale = (1.1f + telemetry.awarenessLevel * 0.65f) + sin(pulsePhase * 2f) * 0.10f
        drawBox(
            npcX, 0.08f, npcZ,
            ringScale, 0.08f, ringScale,
            -npcYawDeg,
            if (halted) 0.95f else 0.1f,
            if (halted) 0.22f else 0.88f,
            if (halted) 0.25f else 0.95f
        )

        // 9. A* Active Path Waypoint Markers
        for (wp in activePathProvider()) {
            drawBox(wp.x, 0.10f, wp.z, 0.26f, 0.08f, 0.26f, 45f, 0.14f, 0.88f, 0.94f)
        }

        // 10. Secondary Peer NPC Agents
        for (peer in secondaryAgentsProvider().filter { !it.isPrimary }) {
            val px = peer.posX.toFloat()
            val pz = peer.posZ.toFloat()
            val pYaw = Math.toDegrees(peer.yawRadians).toFloat()
            val pr = if (peer.frozen) 0.92f else 0.65f
            val pg = if (peer.frozen) 0.24f else 0.54f
            val pb = if (peer.frozen) 0.24f else 0.98f
            drawBox(px, 0.72f, pz, 0.64f, 1.32f, 0.64f, pYaw, pr, pg, pb)
            drawBox(px, 1.15f, pz, 0.74f, 0.18f, 0.74f, pYaw, 0.2f, 0.95f, 0.68f)
        }

        GLES20.glDisableVertexAttribArray(posHandle)
    }

    private fun drawBox(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        yawDeg: Float,
        r: Float, g: Float, b: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (yawDeg != 0f) {
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        }
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(colorHandle, r, g, b, 1.0f)
        GLES20.glVertexAttribPointer(posHandle, 3, GLES20.GL_FLOAT, false, 12, cubeBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 36)
    }

    private fun compileShader(type: Int, code: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
        }
    }

    private fun buildGridVertices(): FloatBuffer {
        val lines = mutableListOf<Float>()
        for (i in -10..10 step 2) {
            val f = i.toFloat()
            lines.addAll(listOf(-10f, 0f, f, 10f, 0f, f))
            lines.addAll(listOf(f, 0f, -10f, f, 0f, 10f))
        }
        gridVertexCount = lines.size / 3
        return ByteBuffer.allocateDirect(lines.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(lines.toFloatArray())
                position(0)
            }
    }

    private fun buildUnitCubeTriangles(): FloatBuffer {
        val h = 0.5f
        val verts = floatArrayOf(
            -h, -h, h,  h, -h, h,  h, h, h,
            -h, -h, h,  h, h, h,  -h, h, h,
            -h, -h, -h,  -h, h, -h,  h, h, -h,
            -h, -h, -h,  h, h, -h,  h, -h, -h,
            -h, -h, -h,  -h, -h, h,  -h, h, h,
            -h, -h, -h,  -h, h, h,  -h, h, -h,
            h, -h, -h,  h, h, -h,  h, h, h,
            h, -h, -h,  h, h, h,  h, -h, h,
            -h, h, -h,  -h, h, h,  h, h, h,
            -h, h, -h,  h, h, h,  h, h, -h,
            -h, -h, -h,  h, -h, -h,  h, -h, h,
            -h, -h, -h,  h, -h, h,  -h, -h, h,
        )
        return ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(verts)
                position(0)
            }
    }
}
