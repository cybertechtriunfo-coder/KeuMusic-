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
        setZOrderOnTop(true)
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
        if (visibility == View.VISIBLE) onResume() else onPause()
    }
}

private class KeuHologram3DRenderer : GLSurfaceView.Renderer {
    @Volatile private var speaking = false
    @Volatile private var emotion = 0
    @Volatile private var pulse = 0.7f
    @Volatile private var targetGazeX = 0f
    @Volatile private var targetGazeY = 0f
    @Volatile private var touchReaction = 0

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
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0 || sphere == null) return
        GLES20.glUseProgram(program)
        val seconds = android.os.SystemClock.uptimeMillis() / 1000f
        val gazeX = targetGazeX
        val gazeY = targetGazeY
        val acknowledgementNod = if (touchReaction == 4) sin(seconds * 11f).toFloat() * 2.2f else 0f
        val headTurn = sin(seconds * 0.72f) * 3.5f + gazeX * 13f + acknowledgementNod
        val breathing = sin(seconds * 1.65f) * 0.018f
        val blinkPhase = seconds % 4.1f
        val blinking = blinkPhase in 3.82f..3.94f
        val eyeHeight = if (blinking) 0.008f else 0.042f
        // Speech-shaped movement: a slower, irregular syllabic envelope rather than a constant buzz.
        // The envelope is enabled only by the real TTS speaking callbacks.
        val syllableWave = (0.52f + 0.30f * sin(seconds * 6.4f) + 0.18f * sin(seconds * 10.1f + 0.7f)).coerceIn(0f, 1f)
        val mouthOpen = when {
            speaking -> 0.018f + 0.082f * syllableWave
            touchReaction == 3 -> 0.052f
            touchReaction == 2 -> 0.018f
            else -> 0.012f
        }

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

        // Floating energy field and shoulders: no armor, plates, antenna or mechanical joints.
        drawSphere(0f, -0.67f, -0.06f, 0.68f, 0.43f, 0.30f, 0.10f, 0.30f, 0.96f, 0.28f)
        drawSphere(0f, -0.56f, 0.12f, 0.54f, 0.36f, 0.22f, 0.20f, 0.56f, 1f, 0.52f)
        drawSphere(0f, -0.36f, 0.18f, 0.25f, 0.20f, 0.16f, 0.40f, 0.32f, 1f, 0.58f)
        drawSphere(0f, -0.86f, 0.18f, 0.42f, 0.12f, 0.12f, 0.18f, 0.86f, 1f, 0.62f)

        // Soft holographic head silhouette with a violet crown and luminous face.
        drawHeadSphere(0f, 0.34f, 0f, 0.57f, 0.76f + breathe, 0.43f, 0.10f, 0.28f, 0.90f, 0.48f, headTurn)
        drawHeadSphere(0f, 0.66f, -0.015f, 0.54f, 0.40f, 0.42f, 0.42f, 0.20f, 0.98f, 0.56f, headTurn)
        drawHeadSphere(0f, 0.31f, 0.365f, 0.43f, 0.57f, 0.16f, 0.16f, 0.67f, 1f, 0.82f, headTurn)
        drawHeadSphere(-0.32f, 0.31f, 0.37f, 0.13f, 0.28f, 0.10f, 0.30f, 0.34f, 1f, 0.62f, headTurn)
        drawHeadSphere(0.32f, 0.31f, 0.37f, 0.13f, 0.28f, 0.10f, 0.30f, 0.34f, 1f, 0.62f, headTurn)

        // Flowing luminous crown strands, like ribbons of light instead of robot hardware.
        val crownPulse = 0.58f + 0.30f * sin(seconds * 2.8f)
        drawHeadSphere(-0.25f, 0.84f, 0.12f, 0.22f, 0.16f, 0.24f, 0.50f, 0.18f, 1f, crownPulse, headTurn)
        drawHeadSphere(0.02f, 0.94f, 0.08f, 0.27f, 0.15f, 0.24f, 0.12f, 0.68f, 1f, crownPulse, headTurn)
        drawHeadSphere(0.27f, 0.83f, 0.10f, 0.19f, 0.17f, 0.22f, 0.16f, 0.34f, 1f, crownPulse, headTurn)

        // Expressive eyes with a soft neon iris; the gaze follows real touches on the avatar.
        val eyeColor = when (emotion) {
            2 -> floatArrayOf(0.78f, 0.40f, 1f)
            1 -> floatArrayOf(0.30f, 1f, 0.86f)
            else -> floatArrayOf(0.24f, 0.88f, 1f)
        }
        for (side in listOf(-1f, 1f)) {
            val eyeX = side * 0.18f
            drawHeadSphere(eyeX, 0.43f, 0.495f, 0.12f, eyeHeight + 0.018f, 0.035f, 0.035f, 0.18f, 0.42f, 0.94f, headTurn)
            if (!blinking) {
                drawHeadSphere(eyeX, 0.43f, 0.525f, 0.083f, 0.048f, 0.022f, eyeColor[0] * 0.55f, eyeColor[1] * 0.55f, eyeColor[2] * 0.55f, 1f, headTurn)
                drawHeadSphere(eyeX + eyeGazeX, 0.43f + eyeGazeY, 0.548f, 0.041f, 0.041f, 0.018f, eyeColor[0], eyeColor[1], eyeColor[2], 1f, headTurn)
                drawHeadSphere(eyeX + eyeGazeX, 0.43f + eyeGazeY, 0.562f, 0.016f, 0.018f, 0.010f, 0.96f, 1f, 1f, 1f, headTurn)
            }
        }

        // Gentle nose and animated smile; speech animation follows the actual TTS state.
        drawHeadSphere(0f, 0.29f, 0.535f, 0.045f, 0.095f, 0.025f, 0.56f, 0.83f, 1f, 0.64f, headTurn)
        val mouthOpen = if (speaking) 0.018f + 0.060f * speakingWave else if (happy) 0.036f else 0.012f
        drawHeadSphere(0f, 0.12f, 0.525f, 0.105f, mouthOpen, 0.025f, 0.72f, 0.36f, 1f, 0.92f, headTurn)
        drawHeadSphere(0f, 0.115f, 0.548f, 0.060f, (mouthOpen * 0.42f).coerceAtLeast(0.008f), 0.012f, 0.35f, 0.94f, 1f, 0.95f, headTurn)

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
        val corePulse = if (speaking) 0.55f + 0.40f * speakingWave else 0.45f + 0.18f * sin(seconds * 2.3f)
        drawSphere(0f, -0.57f, 0.34f, 0.12f, 0.055f, 0.035f, 0.18f, 0.88f, 1f, corePulse)
        drawSphere(0f, -0.57f, 0.37f, 0.055f, 0.025f, 0.018f, 0.92f, 0.34f, 1f, corePulse)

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
