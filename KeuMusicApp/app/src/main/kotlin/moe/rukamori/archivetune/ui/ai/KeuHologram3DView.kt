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
        val headTurn = sin(seconds * 0.72f) * 3.5f + gazeX * 10f + acknowledgementNod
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

        // Metallic shoulders and chest: a compact upper-body silhouette.
        drawSphere(0f, -0.57f, 0f, 0.25f, 0.34f, 0.23f, 0.07f, 0.35f, 0.52f, 1f)
        drawSphere(0f, -0.92f, -0.02f, 0.63f, 0.42f, 0.31f, 0.035f, 0.18f, 0.31f, 0.95f)
        drawSphere(-0.48f, -0.79f, 0f, 0.25f, 0.31f, 0.25f, 0.06f, 0.39f, 0.58f, 0.95f)
        drawSphere(0.48f, -0.79f, 0f, 0.25f, 0.31f, 0.25f, 0.06f, 0.39f, 0.58f, 0.95f)
        drawSphere(0f, -0.83f, 0.285f, 0.20f, 0.17f, 0.045f, 0.08f, 0.82f, 1f, 1f)
        drawSphere(0f, -0.83f, 0.325f, 0.105f, 0.09f, 0.035f, 0.35f, 0.96f, 1f, 1f)

        // Articulated holographic arms and hands. The right hand rises to the ear while listening,
        // both hands make small open gestures while speaking, and both rest naturally otherwise.
        val listening = emotion == 3
        val happy = emotion == 1
        val handMotion = if (speaking || listening || happy || touchReaction == 4) sin(seconds * 3.7f) * 0.055f else 0f
        val leftLift = if (happy) 0.24f + handMotion else if (speaking) 0.10f + handMotion else 0f
        val rightLift = if (listening) 1.34f + handMotion else if (happy || touchReaction == 4) 0.24f + handMotion else if (speaking) 0.12f + handMotion else 0f
        drawSphere(-0.57f, -0.76f, 0.16f, 0.145f, 0.24f, 0.14f, 0.055f, 0.34f, 0.49f, 1f)
        drawSphere(-0.70f, -0.98f + leftLift * 0.18f, 0.23f, 0.115f, 0.25f, 0.115f, 0.075f, 0.48f, 0.64f, 1f)
        drawSphere(-0.78f, -1.20f + leftLift, 0.27f, 0.095f, 0.17f, 0.085f, 0.10f, 0.60f, 0.73f, 1f)
        drawSphere(-0.79f, -1.34f + leftLift, 0.29f, 0.105f, 0.12f, 0.065f, 0.12f, 0.70f, 0.82f, 1f)
        for (finger in 0..3) {
            drawSphere(-0.86f + finger * 0.045f, -1.47f + leftLift, 0.30f, 0.022f, 0.085f, 0.025f, 0.14f, 0.75f, 0.86f, 0.96f)
        }
        drawSphere(0.57f, -0.76f, 0.16f, 0.145f, 0.24f, 0.14f, 0.055f, 0.34f, 0.49f, 1f)
        if (listening || happy || speaking || touchReaction == 4) {
            val elbowY = if (listening) -0.39f else -0.57f
            val wristY = if (listening) 0.02f + handMotion else -0.91f + rightLift * 0.58f
            val palmY = if (listening) 0.22f + handMotion else -1.15f + rightLift
            drawSphere(0.69f, elbowY, 0.23f, 0.12f, 0.29f, 0.12f, 0.075f, 0.48f, 0.64f, 1f)
            drawSphere(0.76f, wristY, 0.27f, 0.105f, 0.25f, 0.105f, 0.10f, 0.60f, 0.73f, 1f)
            drawSphere(0.72f, palmY, 0.30f, 0.105f, 0.13f, 0.075f, 0.12f, 0.70f, 0.82f, 1f)
            for (finger in 0..3) {
                drawSphere(0.64f + finger * 0.045f, palmY + 0.14f, 0.31f, 0.022f, 0.085f, 0.025f, 0.14f, 0.75f, 0.86f, 0.96f)
            }
        } else {
            drawSphere(0.70f, -0.98f, 0.23f, 0.115f, 0.25f, 0.115f, 0.075f, 0.48f, 0.64f, 1f)
            drawSphere(0.78f, -1.20f, 0.27f, 0.095f, 0.17f, 0.085f, 0.10f, 0.60f, 0.73f, 1f)
            drawSphere(0.79f, -1.34f, 0.29f, 0.105f, 0.12f, 0.065f, 0.12f, 0.70f, 0.82f, 1f)
            for (finger in 0..3) {
                drawSphere(0.68f + finger * 0.045f, -1.47f, 0.30f, 0.022f, 0.085f, 0.025f, 0.14f, 0.75f, 0.86f, 0.96f)
            }
        }

        // Human-shaped holographic face with soft jaw and cheek volume.
        drawHeadSphere(0f, 0.30f, 0f, 0.535f, 0.70f + breathing, 0.445f, 0.12f, 0.47f, 0.61f, 1f, headTurn)
        drawHeadSphere(-0.49f, 0.25f, 0.015f, 0.105f, 0.17f, 0.13f, 0.10f, 0.38f, 0.55f, 1f, headTurn)
        drawHeadSphere(0.49f, 0.25f, 0.015f, 0.105f, 0.17f, 0.13f, 0.10f, 0.38f, 0.55f, 1f, headTurn)

        // Dark futuristic hair, shaped as a swept crown and side locks.
        drawHeadSphere(0f, 0.79f, -0.015f, 0.555f, 0.315f, 0.465f, 0.012f, 0.035f, 0.075f, 1f, headTurn)
        drawHeadSphere(-0.405f, 0.58f, 0.025f, 0.115f, 0.285f, 0.30f, 0.018f, 0.075f, 0.12f, 1f, headTurn)
        drawHeadSphere(0.405f, 0.58f, 0.025f, 0.115f, 0.285f, 0.30f, 0.018f, 0.075f, 0.12f, 1f, headTurn)
        drawHeadSphere(-0.18f, 1.015f, 0.035f, 0.22f, 0.115f, 0.22f, 0.025f, 0.095f, 0.15f, 1f, headTurn)
        drawHeadSphere(0.08f, 1.045f, 0.015f, 0.23f, 0.105f, 0.20f, 0.025f, 0.095f, 0.15f, 1f, headTurn)
        drawHeadSphere(0.27f, 0.98f, -0.015f, 0.17f, 0.10f, 0.19f, 0.018f, 0.065f, 0.12f, 1f, headTurn)
        // Small sculpted curls give Keu a softer, more individual silhouette instead of a smooth helmet.
        for (row in 0..1) {
            for (column in 0..5) {
                val curlX = -0.40f + column * 0.16f + if (row == 1) 0.045f else 0f
                val curlY = 0.99f + row * 0.105f + sin(column * 1.4f) * 0.025f
                drawHeadSphere(curlX, curlY, 0.17f, 0.095f, 0.085f, 0.105f, 0.012f, 0.045f, 0.085f, 1f, headTurn)
            }
        }

        // Brow, eyes, nose and mouth remain attached to the rotating head.
        val browY = if (touchReaction == 1) 0.59f else 0.55f
        drawHeadSphere(-0.19f, browY, 0.402f, 0.145f, 0.035f, 0.035f, 0.018f, 0.075f, 0.13f, 1f, headTurn)
        drawHeadSphere(0.19f, browY, 0.402f, 0.145f, 0.035f, 0.035f, 0.018f, 0.075f, 0.13f, 1f, headTurn)
        val eyeColor = when (emotion) {
            2 -> floatArrayOf(0.62f, 0.43f, 1f)
            1 -> floatArrayOf(0.22f, 0.96f, 1f)
            else -> floatArrayOf(0.24f, 0.88f, 1f)
        }
        // Natural eyes: cool ivory sclera, warm hazel irises, dark pupils and tiny catchlights.
        // A subtle gaze drift makes it clear where Keu is looking instead of two solid blue lights.
        val eyeGazeX = sin(seconds * 0.43f) * 0.006f + gazeX * 0.040f
        val eyeGazeY = sin(seconds * 0.31f + 0.8f) * 0.003f - gazeY * 0.022f
        val scleraHeight = when {
            blinking -> 0.008f
            touchReaction == 2 -> 0.040f
            else -> 0.052f
        }
        drawHeadSphere(-0.19f, 0.43f, 0.424f, 0.112f, scleraHeight, 0.045f, 0.70f, 0.86f, 0.91f, 1f, headTurn)
        drawHeadSphere(0.19f, 0.43f, 0.424f, 0.112f, scleraHeight, 0.045f, 0.70f, 0.86f, 0.91f, 1f, headTurn)
        if (!blinking) {
            // Irises retain a faint cyan holographic rim but read as human hazel eyes.
            drawHeadSphere(-0.19f + eyeGazeX, 0.43f + eyeGazeY, 0.466f, 0.047f, 0.047f, 0.018f, 0.34f, 0.22f, 0.12f, 1f, headTurn)
            drawHeadSphere(0.19f + eyeGazeX, 0.43f + eyeGazeY, 0.466f, 0.047f, 0.047f, 0.018f, 0.34f, 0.22f, 0.12f, 1f, headTurn)
            drawHeadSphere(-0.19f + eyeGazeX, 0.43f + eyeGazeY, 0.481f, 0.022f, 0.030f, 0.010f, 0.018f, 0.025f, 0.035f, 1f, headTurn)
            drawHeadSphere(0.19f + eyeGazeX, 0.43f + eyeGazeY, 0.481f, 0.022f, 0.030f, 0.010f, 0.018f, 0.025f, 0.035f, 1f, headTurn)
            drawHeadSphere(-0.205f + eyeGazeX, 0.448f + eyeGazeY, 0.491f, 0.009f, 0.009f, 0.006f, 0.92f, 0.98f, 1f, 1f, headTurn)
            drawHeadSphere(0.175f + eyeGazeX, 0.448f + gazeY, 0.491f, 0.009f, 0.009f, 0.006f, 0.92f, 0.98f, 1f, 1f, headTurn)
        }
        drawHeadSphere(0f, 0.28f, 0.455f, 0.055f, 0.115f, 0.065f, 0.20f, 0.64f, 0.78f, 1f, headTurn)
        drawHeadSphere(0f, 0.105f, 0.438f, 0.12f, mouthOpen, 0.028f, 0.035f, 0.012f, 0.022f, 1f, headTurn)
        drawHeadSphere(0f, 0.168f, 0.444f, 0.12f, 0.018f, 0.022f, 0.28f, 0.12f, 0.15f, 1f, headTurn)

        // Small luminous temple details and a cyan collar complete the Jarvis-like look.
        drawHeadSphere(-0.48f, 0.30f, 0.13f, 0.045f, 0.12f, 0.06f, 0.18f, 0.88f, 1f, 0.9f, headTurn)
        drawHeadSphere(0.48f, 0.30f, 0.13f, 0.045f, 0.12f, 0.06f, 0.18f, 0.88f, 1f, 0.9f, headTurn)
        drawSphere(0f, -0.58f, 0.205f, 0.27f, 0.055f, 0.035f, 0.12f, 0.78f, 0.96f, 1f)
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
