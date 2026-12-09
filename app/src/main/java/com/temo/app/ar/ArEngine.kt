package com.temo.app.ar

import android.app.Activity
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Build
import android.util.Log
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.sqrt

/** One frame's worth of AR state, handed from the GL thread to the UI. */
data class ArSnapshot(
    val tracking: Boolean = false,
    val failure: TrackingFailureReason = TrackingFailureReason.NONE,
    val hasFloor: Boolean = false,
    /** Reticle point in world space (x, y, z). */
    val point: FloatArray? = null,
    val floorY: Float = 0f,
    val camX: Float = 0f,
    val camZ: Float = 0f,
    /** Distance from the camera to the reticle, metres. */
    val distance: Float = 0f,
    /** View-projection matrix and the GL viewport size, for drawing world points on screen. */
    val viewProj: FloatArray = FloatArray(16),
    val width: Int = 1,
    val height: Int = 1,
    val autoHit: Boolean = false,
)

/** Draws the camera feed and works out where the centre reticle points, every frame. */
class ArEngine(private val activity: Activity) : GLSurfaceView.Renderer {
    @Volatile var session: Session? = null
    @Volatile var latest = ArSnapshot()
        private set
    /** Metres added to the auto distance by dragging (left = farther, right = closer). */
    @Volatile var distOffset = 0f
    /** Set to receive a JPEG of the next camera frame (already rotated by the caller). */
    @Volatile var photoRequest: ((ByteArray?) -> Unit)? = null

    private var texId = -1
    private var texSet = false
    private var program = 0
    private var aPos = 0
    private var aTex = 0
    private val quad: FloatBuffer = floatBuf(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val quadTex: FloatBuffer = floatBuf(FloatArray(8))
    private var w = 1
    private var h = 1
    private var smoothDist = 1.5f

    fun attach(s: Session) { session = s; texSet = false }

    fun configure(s: Session) {
        val cfg = Config(s)
        cfg.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
        cfg.focusMode = Config.FocusMode.AUTO
        cfg.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
        if (s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) cfg.depthMode = Config.DepthMode.AUTOMATIC
        s.configure(cfg)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        texId = t[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        program = link(
            """
            attribute vec4 a_Position;
            attribute vec2 a_TexCoord;
            varying vec2 v_TexCoord;
            void main() { gl_Position = a_Position; v_TexCoord = a_TexCoord; }
            """.trimIndent(),
            """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 v_TexCoord;
            uniform samplerExternalOES sTexture;
            void main() { gl_FragColor = texture2D(sTexture, v_TexCoord); }
            """.trimIndent(),
        )
        aPos = GLES20.glGetAttribLocation(program, "a_Position")
        aTex = GLES20.glGetAttribLocation(program, "a_TexCoord")
        texSet = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        w = width; h = height
        GLES20.glViewport(0, 0, width, height)
        session?.setDisplayGeometry(rotation(), width, height)
    }

    @Suppress("DEPRECATION")
    private fun rotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display?.rotation ?: 0
        else activity.windowManager.defaultDisplay.rotation

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val s = session ?: return
        if (!texSet) { s.setCameraTextureName(texId); s.setDisplayGeometry(rotation(), w, h); texSet = true }
        val frame = try { s.update() } catch (e: Exception) { Log.w("TEMO", "update failed", e); return }
        drawBackground(frame)
        photoRequest?.let { cb -> photoRequest = null; cb(grabJpeg(frame)) }
        val cam = frame.camera
        if (cam.trackingState != TrackingState.TRACKING) {
            latest = latest.copy(tracking = false, failure = cam.trackingFailureReason, width = w, height = h)
            return
        }
        val pose = cam.displayOrientedPose
        val cx = pose.tx(); val cy = pose.ty(); val cz = pose.tz()
        val z = pose.zAxis
        val fx = -z[0]; val fy = -z[1]; val fz = -z[2]
        // Floor = the lowest upward-facing plane being tracked.
        var floorY = Float.NaN
        for (p in s.getAllTrackables(Plane::class.java)) {
            if (p.trackingState == TrackingState.TRACKING && p.subsumedBy == null && p.type == Plane.Type.HORIZONTAL_UPWARD_FACING) {
                val y = p.centerPose.ty()
                if (floorY.isNaN() || y < floorY) floorY = y
            }
        }
        val hasFloor = !floorY.isNaN()
        if (!hasFloor) floorY = cy - 1.4f
        // What the centre of the screen hits: planes, depth, then feature points.
        var hitDist = Float.NaN
        for (hit in frame.hitTest(w / 2f, h / 2f)) {
            val t = hit.trackable
            val ok = (t is Plane && t.isPoseInPolygon(hit.hitPose)) || t is DepthPoint ||
                (t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL)
            if (ok) { hitDist = hit.distance; break }
        }
        val auto = !hitDist.isNaN()
        if (auto) smoothDist += (hitDist - smoothDist) * 0.35f
        val d = (smoothDist + distOffset).coerceIn(0.25f, 20f)
        val px = cx + fx * d; val py = cy + fy * d; val pz = cz + fz * d
        val proj = FloatArray(16); val view = FloatArray(16); val vp = FloatArray(16)
        cam.getProjectionMatrix(proj, 0, 0.05f, 100f)
        cam.getViewMatrix(view, 0)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        latest = ArSnapshot(
            tracking = true, hasFloor = hasFloor, point = floatArrayOf(px, py, pz), floorY = floorY,
            camX = cx, camZ = cz, distance = d, viewProj = vp, width = w, height = h, autoHit = auto,
        )
    }

    private fun drawBackground(frame: Frame) {
        if (frame.hasDisplayGeometryChanged()) {
            quad.position(0); quadTex.position(0)
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad, Coordinates2d.TEXTURE_NORMALIZED, quadTex)
        }
        if (frame.timestamp == 0L) return
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texId)
        GLES20.glUseProgram(program)
        quad.position(0); quadTex.position(0)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glVertexAttribPointer(aTex, 2, GLES20.GL_FLOAT, false, 0, quadTex)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glEnableVertexAttribArray(aTex)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aTex)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    /** The current camera image as JPEG (sensor orientation, not rotated). */
    private fun grabJpeg(frame: Frame): ByteArray? = try {
        frame.acquireCameraImage().use { img ->
            val iw = img.width; val ih = img.height
            val nv21 = ByteArray(iw * ih * 3 / 2)
            val y = img.planes[0]; val u = img.planes[1]; val v = img.planes[2]
            var o = 0
            val yb = y.buffer
            for (r in 0 until ih) {
                yb.position(r * y.rowStride)
                if (y.pixelStride == 1) { yb.get(nv21, o, iw); o += iw }
                else for (c in 0 until iw) nv21[o++] = yb.get(r * y.rowStride + c * y.pixelStride)
            }
            val vb = v.buffer; val ub = u.buffer
            for (r in 0 until ih / 2) for (c in 0 until iw / 2) {
                nv21[o++] = vb.get(r * v.rowStride + c * v.pixelStride)
                nv21[o++] = ub.get(r * u.rowStride + c * u.pixelStride)
            }
            val out = ByteArrayOutputStream()
            YuvImage(nv21, ImageFormat.NV21, iw, ih, null).compressToJpeg(Rect(0, 0, iw, ih), 88, out)
            out.toByteArray()
        }
    } catch (e: Exception) { Log.w("TEMO", "photo failed", e); null }

    private fun link(vs: String, fs: String): Int {
        fun sh(type: Int, src: String): Int {
            val id = GLES20.glCreateShader(type)
            GLES20.glShaderSource(id, src)
            GLES20.glCompileShader(id)
            return id
        }
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, sh(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, sh(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        return p
    }

    private fun floatBuf(a: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }

    companion object {
        /** World point → screen pixels, or null when it is behind the camera. */
        fun project(s: ArSnapshot, x: Float, y: Float, z: Float): Pair<Float, Float>? {
            val m = s.viewProj
            val cx = m[0] * x + m[4] * y + m[8] * z + m[12]
            val cy = m[1] * x + m[5] * y + m[9] * z + m[13]
            val cw = m[3] * x + m[7] * y + m[11] * z + m[15]
            if (cw <= 0.01f) return null
            return ((cx / cw + 1f) / 2f * s.width) to ((1f - cy / cw) / 2f * s.height)
        }

        fun dist2(ax: Float, az: Float, bx: Float, bz: Float) = sqrt((ax - bx) * (ax - bx) + (az - bz) * (az - bz))
    }
}
