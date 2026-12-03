/*
 * KeuMusic (2026) | Modified work by MuwMix
 * KeuMusic IA | Procedural 3D hologram renderer
 * GPL-3.0 License
 */
package moe.rukamori.archivetune.ui.ai

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.View
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.sin
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Lightweight, genuinely 3D procedural bust. It uses OpenGL ES 2.0 already
 * available on Android, so no network model download or extra native SDK is needed.
 */
internal class KeuHologram3DView(context: Context) : GLSurfaceView(context) {
    private val hologramRenderer = KeuHologram3DRenderer()

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        setZOrderMediaOverlay(true)
        setRenderer(hologramRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        isClickable = false
        isFocusable = false
    }

    fun updateState(speaking: Boolean, emotion: Int, pulse: Float, gazeX: Float, gazeY: Float, touchReaction: Int) {
        hologramRenderer.updateState(speaking, emotion, pulse, gazeX, gazeY, touchReaction)
        requestRender()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        // MIUI may deliver repeated visibility callbacks; lifecycle failures must
        // never propagate into the host music application.
        runCatching {
            if (visibility == View.VISIBLE) onResume() else onPause()
        }
    }
}

private class KeuHologram3DRenderer : GLSurfaceView.Renderer {
    @Volatile private var speaking = false
    @Volatile private var emotion = 0
    @Volatile private var pulse = 0.7f
    @Volatile private var targetGazeX = 0f
    @Volatile private var targetGazeY = 0f
    @Volatile private var touchReaction = 0
    @Volatile private var rendererAvailable = true

    private var program = 0
    private var positionHandle = 0
    private var mvpHandle = 0
    private var colorHandle = 0
    private var alphaHandle = 0
    private var sphere: SphereMesh? = null
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val viewProjection = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private var surfaceRatio = 1f

    fun updateState(isSpeaking: Boolean, newEmotion: Int, newPulse: Float, gazeX: Float, gazeY: Float, newTouchReaction: Int) {
        speaking = isSpeaking
        emotion = newEmotion
        pulse = newPulse.coerceIn(0.2f, 1f)
        targetGazeX = gazeX.coerceIn(-1f, 1f)
        targetGazeY = gazeY.coerceIn(-1f, 1f)
        touchReaction = newTouchReaction
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        rendererAvailable = runCatching {
            GLES20.glClearColor(0f, 0f, 0f, 0f)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            program = createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            mvpHandle = GLES20.glGetUniformLocation(program, "uMvp")
            colorHandle = GLES20.glGetUniformLocation(program, "uColor")
            alphaHandle = GLES20.glGetUniformLocation(program, "uAlpha")
            sphere = createSphere(24, 32)
            program != 0 && sphere != null
        }.getOrDefault(false)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        val safeWidth = width.coerceAtLeast(1)
        val safeHeight = height.coerceAtLeast(1)
        surfaceRatio = safeWidth.toFloat() / safeHeight.toFloat()
        GLES20.glViewport(0, 0, safeWidth, safeHeight)
        Matrix.frustumM(
            projection, 0,
            -surfaceRatio * 0.78f, surfaceRatio * 0.78f,
            -0.78f, 0.78f, 2.2f, 12f,
        )
        Matrix.setLookAtM(view, 0, 0f, 0f, 4.8f, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        runCatching {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            if (!rendererAvailable || program == 0 || sphere == null) return
            GLES20.glUseProgram(program)
        val seconds = android.os.SystemClock.uptimeMillis() / 1000f
        val gazeX = targetGazeX
        val gazeY = targetGazeY
        val acknowledgementNod = if (touchReaction == 4) sin(seconds * 11f).toFloat() * 2.2f else 0f
        // Keu is an elegant light-form holographic companion, not a metal robot.
        // Layered translucent cyan, blue, violet and magenta volumes create a soft
        // futuristic silhouette with a calm, expressive human-like face.
        val breathe = sin(seconds * 1.35f) * 0.025f
        val aura = 0.48f + 0.20f * sin(seconds * 2.1f)
        val listening = emotion == 3
        val happy = emotion == 1
        val speakingWave = (0.5f + 0.5f * sin(seconds * 8.2f)).coerceIn(0f, 1f)
        val headTurn = sin(seconds * 0.62f) * 2.2f + gazeX * 9f
        val eyeGazeX = gazeX * 0.045f
        val eyeGazeY = -gazeY * 0.032f
        val blinkPhase = seconds % 4.4f
        val blinking = blinkPhase in 4.12f..4.24f
        val eyeHeight = if (blinking) 0.009f else 0.060f

        // New Keu design: a young male holographic companion with a recognizable
        // human silhouette, swept dark hair, a luminous face and a clean half-bust.
        // The previous rounded alien/robot-like silhouette is intentionally replaced.
        drawSphere(0f, -0.72f, -0.06f, 0.63f, 0.34f, 0.28f, 0.025f, 0.16f, 0.34f, 0.36f)
        drawSphere(0f, -0.62f, 0.12f, 0.54f, 0.29f, 0.22f, 0.08f, 0.48f, 0.82f, 0.48f)
        drawSphere(0f, -0.30f, 0.13f, 0.18f, 0.28f, 0.16f, 0.12f, 0.62f, 0.96f, 0.58f)

        // Defined jaw and cheek planes give the face a softer, more human profile.
        drawHeadSphere(0f, 0.31f, 0f, 0.49f, 0.68f + breathe, 0.37f, 0.035f, 0.24f, 0.52f, 0.42f, headTurn)
        drawHeadSphere(0f, 0.34f, 0.29f, 0.405f, 0.53f, 0.19f, 0.30f, 0.78f, 1f, 0.72f, headTurn)
        drawHeadSphere(-0.31f, 0.28f, 0.30f, 0.105f, 0.20f, 0.12f, 0.18f, 0.58f, 0.94f, 0.72f, headTurn)
        drawHeadSphere(0.31f, 0.28f, 0.30f, 0.105f, 0.20f, 0.12f, 0.18f, 0.58f, 0.94f, 0.72f, headTurn)

        // Distinct dark indigo hair, swept to one side, with thin cyan light edges.
        drawHeadSphere(0f, 0.72f, 0.015f, 0.48f, 0.29f, 0.37f, 0.018f, 0.045f, 0.12f, 0.96f, headTurn)
        drawHeadSphere(-0.20f, 0.84f, 0.12f, 0.28f, 0.17f, 0.25f, 0.025f, 0.075f, 0.19f, 0.98f, headTurn)
        drawHeadSphere(0.08f, 0.91f, 0.10f, 0.34f, 0.13f, 0.24f, 0.025f, 0.065f, 0.17f, 0.98f, headTurn)
        drawHeadSphere(0.30f, 0.78f, 0.12f, 0.22f, 0.17f, 0.22f, 0.035f, 0.10f, 0.24f, 0.94f, headTurn)
        drawHeadSphere(-0.12f, 0.68f, 0.34f, 0.30f, 0.12f, 0.12f, 0.06f, 0.28f, 0.56f, 0.90f, headTurn)

        // Expressive eyes, brows and a subtle nose bridge.
        val eyeColor = when (emotion) {
            2 -> floatArrayOf(0.78f, 0.48f, 1f)
            1 -> floatArrayOf(0.34f, 1f, 0.88f)
            else -> floatArrayOf(0.36f, 0.92f, 1f)
        }
        for (side in listOf(-1f, 1f)) {
            val eyeX = side * 0.155f
            drawHeadSphere(eyeX, 0.40f, 0.465f, 0.112f, 0.024f, 0.026f, 0.018f, 0.12f, 0.27f, 0.90f, headTurn)
            drawHeadSphere(eyeX, 0.40f, 0.486f, 0.073f, eyeHeight, 0.022f, 0.08f, 0.48f, 0.82f, 0.98f, headTurn)
            if (!blinking) {
                drawHeadSphere(eyeX + eyeGazeX, 0.40f + eyeGazeY, 0.510f, 0.035f, 0.035f, 0.018f, eyeColor[0], eyeColor[1], eyeColor[2], 1f, headTurn)
                drawHeadSphere(eyeX + eyeGazeX, 0.40f + eyeGazeY, 0.523f, 0.014f, 0.016f, 0.010f, 0.96f, 1f, 1f, 1f, headTurn)
            }
            drawHeadSphere(eyeX, 0.485f, 0.455f, 0.115f, 0.025f, 0.035f, 0.025f, 0.09f, 0.22f, 0.94f, headTurn)
        }
        drawHeadSphere(0f, 0.29f, 0.49f, 0.035f, 0.09f, 0.025f, 0.64f, 0.90f, 1f, 0.78f, headTurn)

        // Animated mouth and soft cheek lights follow the speaking state.
        val mouthOpen = if (speaking) 0.014f + 0.052f * speakingWave else if (happy) 0.026f else 0.010f
        drawHeadSphere(0f, 0.12f, 0.482f, 0.083f, mouthOpen, 0.020f, 0.82f, 0.48f, 1f, 0.92f, headTurn)
        drawHeadSphere(-0.245f, 0.22f, 0.425f, 0.055f, 0.022f, 0.018f, 0.25f, 0.76f, 1f, 0.48f, headTurn)
        drawHeadSphere(0.245f, 0.22f, 0.425f, 0.055f, 0.022f, 0.018f, 0.25f, 0.76f, 1f, 0.48f, headTurn)

        // Orbiting light particles give the hologram life without cluttering its face.
        for (index in 0..5) {
            val angle = seconds * (0.55f + index * 0.035f) + index * (PI.toFloat() / 3f)
            val radius = 0.72f + 0.035f * sin(seconds * 2f + index)
            val px = kotlin.math.cos(angle) * radius
            val py = 0.28f + kotlin.math.sin(angle) * 0.82f
            val color = when (index % 3) {
                0 -> floatArrayOf(0.20f, 0.88f, 1f)
                1 -> floatArrayOf(0.68f, 0.30f, 1f)
                else -> floatArrayOf(1f, 0.30f, 0.76f)
            }
            drawSphere(px, py, 0.34f, 0.025f, 0.025f, 0.025f, color[0], color[1], color[2], aura)
        }

        // The chest light becomes a colorful audio pulse while Keu speaks.
        // J.A.R.V.I.S.-inspired arc-reactor: three compact orbital rings of light
        // remain attached to the bust, adding a technical HUD feel without replacing
        // the human hologram or covering its face.
        val corePulse = if (speaking) 0.55f + 0.40f * speakingWave else 0.45f + 0.18f * sin(seconds * 2.3f)
        drawSphere(0f, -0.57f, 0.34f, 0.12f, 0.055f, 0.035f, 0.18f, 0.88f, 1f, corePulse)
        drawSphere(0f, -0.57f, 0.37f, 0.055f, 0.025f, 0.018f, 0.92f, 0.34f, 1f, corePulse)
        for (ring in 0..2) {
            val ringRadius = 0.19f + ring * 0.075f
            val ringSpeed = if (ring % 2 == 0) 1f else -0.72f
            val ringAlpha = (0.24f + corePulse * 0.30f - ring * 0.035f).coerceIn(0.12f, 0.62f)
            for (segment in 0 until 20) {
                val angle = seconds * ringSpeed * (0.7f + ring * 0.16f) +
                    segment * (2f * PI.toFloat() / 20f) + ring * 0.55f
                val x = kotlin.math.cos(angle) * ringRadius
                val y = -0.57f + kotlin.math.sin(angle) * ringRadius * 0.46f
                val z = 0.385f + ring * 0.006f
                val dot = if (segment % 5 == 0) 0.014f else 0.008f
                val tint = if ((segment + ring) % 3 == 0) 0.62f else 0.22f
                drawSphere(x, y, z, dot, dot, 0.009f, tint, 0.82f, 1f, ringAlpha)
            }
        }
        // A small status beacon changes intensity with the listening/speaking state.
        val beaconAlpha = when {
            speaking -> 0.95f
            listening -> 0.78f
            else -> 0.42f + 0.18f * sin(seconds * 1.8f)
        }
        drawSphere(0f, -0.92f, 0.34f, 0.018f, 0.018f, 0.012f, 0.24f, 0.94f, 1f, beaconAlpha)
        }.onFailure {
            // A driver/shader failure disables only the hologram renderer, not the app.
            rendererAvailable = false
        }
    }

    private fun drawHeadSphere(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, alpha: Float,
        rotationY: Float,
    ) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, 0f, 0.30f, 0f)
        Matrix.rotateM(model, 0, rotationY, 0f, 1f, 0f)
        Matrix.translateM(model, 0, x, y - 0.30f, z)
        Matrix.scaleM(model, 0, sx, sy, sz)
        drawModel(model, r, g, b, alpha)
    }

    private fun drawFaceDetail(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        color: FloatArray,
    ) = drawSphere(x, y, z, sx, sy, sz, color[0], color[1], color[2], 1f)

    private fun drawSphere(
        x: Float, y: Float, z: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, alpha: Float,
    ) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        Matrix.scaleM(model, 0, sx, sy, sz)
        drawModel(model, r, g, b, alpha)
    }

    private fun drawModel(transform: FloatArray, r: Float, g: Float, b: Float, alpha: Float) {
        val mesh = sphere ?: return
        Matrix.multiplyMM(mvp, 0, viewProjection, 0, transform, 0)
        GLES20.glUniformMatrix4fv(mvpHandle, 1, false, mvp, 0)
        GLES20.glUniform3f(colorHandle, r, g, b)
        GLES20.glUniform1f(alphaHandle, alpha)
        mesh.vertices.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 12, mesh.vertices)
        mesh.indices.position(0)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.indexCount, GLES20.GL_UNSIGNED_SHORT, mesh.indices)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { GLES20.glGetShaderInfoLog(shader) }
            return shader
        }
        val vertex = compile(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        return GLES20.glCreateProgram().also { result ->
            GLES20.glAttachShader(result, vertex)
            GLES20.glAttachShader(result, fragment)
            GLES20.glLinkProgram(result)
            val status = IntArray(1)
            GLES20.glGetProgramiv(result, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] == GLES20.GL_TRUE) { GLES20.glGetProgramInfoLog(result) }
            GLES20.glDeleteShader(vertex)
            GLES20.glDeleteShader(fragment)
        }
    }

    private data class SphereMesh(
        val vertices: FloatBuffer,
        val indices: ShortBuffer,
        val indexCount: Int,
    )

    private fun createSphere(latitudeBands: Int, longitudeBands: Int): SphereMesh {
        val vertices = ArrayList<Float>()
        val indices = ArrayList<Short>()
        for (lat in 0..latitudeBands) {
            val theta = lat * PI.toFloat() / latitudeBands
            val sinTheta = kotlin.math.sin(theta)
            val cosTheta = kotlin.math.cos(theta)
            for (lon in 0..longitudeBands) {
                val phi = lon * 2f * PI.toFloat() / longitudeBands
                vertices += kotlin.math.cos(phi) * sinTheta
                vertices += cosTheta
                vertices += kotlin.math.sin(phi) * sinTheta
            }
        }
        for (lat in 0 until latitudeBands) {
            for (lon in 0 until longitudeBands) {
                val first = (lat * (longitudeBands + 1) + lon).toShort()
                val second = (first.toInt() + longitudeBands + 1).toShort()
                indices += first
                indices += second
                indices += (first.toInt() + 1).toShort()
                indices += second
                indices += (second.toInt() + 1).toShort()
                indices += (first.toInt() + 1).toShort()
            }
        }
        val vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                vertices.forEach { put(it) }
                position(0)
            }
        val indexBuffer = ByteBuffer.allocateDirect(indices.size * 2)
            .order(ByteOrder.nativeOrder()).asShortBuffer().apply {
                indices.forEach { put(it) }
                position(0)
            }
        return SphereMesh(vertexBuffer, indexBuffer, indices.size)
    }

    private companion object {
        const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            uniform mat4 uMvp;
            varying float vShade;
            void main() {
                vec3 normal = normalize(aPosition.xyz);
                vec3 lightDir = normalize(vec3(-0.35, 0.65, 0.85));
                vShade = 0.42 + 0.58 * max(dot(normal, lightDir), 0.0);
                gl_Position = uMvp * aPosition;
            }
        """
        const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform vec3 uColor;
            uniform float uAlpha;
            varying float vShade;
            void main() {
                gl_FragColor = vec4(uColor * vShade, uAlpha);
            }
        """
    }
}
