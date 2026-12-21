package love.xiaomu.radesign.ui.components

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.util.Log
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import love.xiaomu.radesign.core.AntennaGridResult
import love.xiaomu.radesign.core.AntennaParams
import love.xiaomu.radesign.core.antennaGrid

// ---------------------------------------------------------------------------
// GLSL sources
// ---------------------------------------------------------------------------

private const val SURFACE_VS = """
attribute vec3 aPos;
attribute vec3 aNormal;
attribute float aRamp;
uniform mat4 uMVP;
varying vec3 vNormal;
varying float vRamp;
void main() {
    vNormal = aNormal;
    vRamp = aRamp;
    gl_Position = uMVP * vec4(aPos, 1.0);
}
"""

private const val SURFACE_FS = """
precision mediump float;
varying vec3 vNormal;
varying float vRamp;
uniform vec3 uLight;
vec3 ramp(float t) {
    t = clamp(t, 0.0, 1.0);
    if (t < 0.15) return mix(vec3(0.031,0.047,0.471), vec3(0.078,0.314,0.922), t/0.15);
    if (t < 0.4)  return mix(vec3(0.078,0.314,0.922), vec3(0.078,0.784,0.843), (t-0.15)/0.25);
    if (t < 0.65) return mix(vec3(0.078,0.784,0.843), vec3(0.980,0.843,0.235), (t-0.4)/0.25);
    if (t < 0.9)  return mix(vec3(0.980,0.843,0.235), vec3(0.961,0.353,0.157), (t-0.65)/0.25);
    return mix(vec3(0.961,0.353,0.157), vec3(0.745,0.098,0.176), (t-0.9)/0.1);
}
void main() {
    float d = abs(dot(normalize(vNormal), normalize(uLight)));
    gl_FragColor = vec4(ramp(vRamp) * (0.4 + 0.6 * d), 1.0);
}
"""

private const val FLAT_VS = """
attribute vec3 aPos;
uniform mat4 uMVP;
uniform float uPointSize;
void main() {
    gl_Position = uMVP * vec4(aPos, 1.0);
    gl_PointSize = uPointSize;
}
"""

private const val FLAT_FS = """
precision mediump float;
uniform vec4 uColor;
void main() { gl_FragColor = uColor; }
"""

// ---------------------------------------------------------------------------
// 4x4 matrix helpers (column-major, GL convention)
// ---------------------------------------------------------------------------

private fun matPerspective(fovyDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
    val f = 1.0f / tan(Math.toRadians(fovyDeg / 2.0).toFloat())
    val nf = 1.0f / (near - far)
    // Standard GL perspective — no Y flip: GL NDC +y is already screen-up,
    // and the model mapping keeps world-up at model +y. (A compensating flip
    // here used to mirror the scene into a left-handed reading.)
    return floatArrayOf(
        f / aspect, 0f, 0f, 0f,
        0f, f, 0f, 0f,
        0f, 0f, (far + near) * nf, -1f,
        0f, 0f, 2f * far * near * nf, 0f,
    )
}

/** Orbit yaw about world up (model +y): x1 = x*ca - z*sa; z1 = x*sa + z*ca. */
private fun matRotY(ca: Float, sa: Float): FloatArray = floatArrayOf(
    ca, 0f, sa, 0f,
    0f, 1f, 0f, 0f,
    -sa, 0f, ca, 0f,
    0f, 0f, 0f, 1f,
)

/** Orbit pitch: the scene is rotated by -el here (the camera orbits the
 *  opposite way), so NEGATIVE el puts the camera above the horizontal plane
 *  (camera height above the orbit center is proportional to -sin(el);
 *  el = -30° looks DOWN at the scene, el = +30° looks up from below).
 *  y2 = y*ce + z1*se, z2 = -y*se + z1*ce (larger z2 = closer to the camera). */
private fun matRotX(ce: Float, se: Float): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f,
    0f, ce, -se, 0f,
    0f, se, ce, 0f,
    0f, 0f, 0f, 1f,
)

private fun matTranslateZ(d: Float): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f,
    0f, 0f, 1f, 0f,
    0f, 0f, d, 1f,
)

private fun matMul(a: FloatArray, b: FloatArray): FloatArray {
    val r = FloatArray(16)
    for (c in 0 until 4) {
        for (rw in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[k * 4 + rw] * b[c * 4 + k]
            r[c * 4 + rw] = s
        }
    }
    return r
}

private fun transformPoint(m: FloatArray, x: Float, y: Float, z: Float): FloatArray {
    return floatArrayOf(
        m[0] * x + m[4] * y + m[8] * z + m[12],
        m[1] * x + m[5] * y + m[9] * z + m[13],
        m[2] * x + m[6] * y + m[10] * z + m[14],
        m[3] * x + m[7] * y + m[11] * z + m[15],
    )
}

// ---------------------------------------------------------------------------
// Mesh construction (model space, identical conventions to the canvas version)
// ---------------------------------------------------------------------------

private class GlMeshData(
    val verts: FloatBuffer,       // [x,y,z, nx,ny,nz, t] per vertex
    val idx: IntBuffer,           // triangle indices (uint)
    val triCount: Int,
    val planeFill: FloatBuffer,   // 6 verts (2 tris)
    val planeBorder: FloatBuffer, // 4 verts (LINE_LOOP)
    val xAxis: FloatBuffer,       // 2 verts (LINES), red
    val yAxis: FloatBuffer,       // 2 verts (LINES), green = normal
    val zAxis: FloatBuffer,       // 2 verts (LINES), blue = up
    val tips: FloatBuffer,        // 3 verts (POINTS): x, y, z tips
    val xTipModel: FloatArray,
    val yTipModel: FloatArray,
    val zTipModel: FloatArray,
)

private fun directFloats(n: Int): FloatBuffer =
    ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

private fun directInts(n: Int): IntBuffer =
    ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer()

/**
 * Builds interleaved position/normal/ramp vertices + indices from a grid.
 * Fine LODs can exceed the GLushort limit, so indices are 32-bit
 * (OES_element_index_uint is required by the Android compatibility
 * definition on all GLES2 devices).
 */
private fun buildGlMesh(
    grid: AntennaGridResult,
    floorDb: Float,
    cols: Int,
    rows: Int,
    dxLambda: Double,
    dyLambda: Double,
): GlMeshData {
    val els = grid.elDeg
    val azs = grid.azDeg
    val gains = grid.gainsDb
    val rowsN = els.size
    val colsN = azs.size
    val n = rowsN * colsN

    val px = FloatArray(n); val py = FloatArray(n); val pz = FloatArray(n)
    val nx = FloatArray(n); val ny = FloatArray(n); val nz = FloatArray(n)
    val tt = FloatArray(n)

    // Positions + ramp value. Model = world rotated by Rot_x(-90°) (det +1):
    // mx = +x right, my = +z up, mz = -y (broadside). Keeping world-up at
    // model +y lets the projection stay a pure rotation — the old (l, -n, m)
    // mapping plus the compensating Y flip in the projection matrix used to
    // mirror the whole scene (left-handed on screen).
    var k = 0
    for (i in 0 until rowsN) {
        val e = Math.toRadians(els[i])
        val ce = cos(e).toFloat()
        val se = sin(e).toFloat()
        for (j in 0 until colsN) {
            val g = gains[k].toFloat().coerceAtLeast(floorDb)
            val r = max(0.06f, (g - floorDb) / (-floorDb))
            val a = Math.toRadians(azs[j])
            val sa = sin(a).toFloat()
            val ca = cos(a).toFloat()
            val l = (r * sa * ce).toFloat()       // x: sin(az)·cos(el)
            val m = (r * ca * ce).toFloat()       // y: cos(az)·cos(el)
            val nn = (r * se).toFloat()           // z: sin(el)
            px[k] = l
            py[k] = nn
            pz[k] = -m
            tt[k] = ((g - floorDb) / (-floorDb)).coerceIn(0f, 1f)
            k++
        }
    }

    // Smooth per-vertex normals: accumulate adjacent quad face normals.
    for (i in 0 until rowsN - 1) {
        for (j in 0 until colsN - 1) {
            val v00 = i * colsN + j
            val v10 = v00 + colsN
            val v01 = v00 + 1
            val v11 = v10 + 1
            val e1x = px[v10] - px[v00]; val e1y = py[v10] - py[v00]; val e1z = pz[v10] - pz[v00]
            val e2x = px[v01] - px[v00]; val e2y = py[v01] - py[v00]; val e2z = pz[v01] - pz[v00]
            var fx = e1y * e2z - e1z * e2y
            var fy = e1z * e2x - e1x * e2z
            var fz = e1x * e2y - e1y * e2x
            val fl = sqrt(fx * fx + fy * fy + fz * fz)
            if (fl <= 1e-9f) continue
            fx /= fl; fy /= fl; fz /= fl
            nx[v00] += fx; ny[v00] += fy; nz[v00] += fz
            nx[v10] += fx; ny[v10] += fy; nz[v10] += fz
            nx[v01] += fx; ny[v01] += fy; nz[v01] += fz
            nx[v11] += fx; ny[v11] += fy; nz[v11] += fz
        }
    }
    for (i in 0 until n) {
        val l = sqrt(nx[i] * nx[i] + ny[i] * ny[i] + nz[i] * nz[i])
        if (l > 1e-6f) {
            nx[i] /= l; ny[i] /= l; nz[i] /= l
        } else {
            nx[i] = 0f; ny[i] = 1f; nz[i] = 0f
        }
    }

    val verts = directFloats(n * 7)
    for (i in 0 until n) {
        verts.put(px[i]); verts.put(py[i]); verts.put(pz[i])
        verts.put(nx[i]); verts.put(ny[i]); verts.put(nz[i])
        verts.put(tt[i])
    }
    verts.position(0)

    val triCount = (rowsN - 1) * (colsN - 1) * 2
    val idx = directInts(triCount * 3)
    for (i in 0 until rowsN - 1) {
        for (j in 0 until colsN - 1) {
            val v00 = i * colsN + j
            val v10 = v00 + colsN
            val v01 = v00 + 1
            val v11 = v10 + 1
            idx.put(v00); idx.put(v10); idx.put(v01)
            idx.put(v01); idx.put(v10); idx.put(v11)
        }
    }
    idx.position(0)

    // Element plane patch + x/y/z axis arrows (model space). Patch in the
    // array plane (mx right, my = -z up), offset behind the face (mz).
    // Axis arrows float just OUTSIDE the unit sphere — the pattern radius is
    // peak-normalized to exactly 1 — so they are never wrapped by it.
    val maxDim = max(
        max(1, cols - 1) * dxLambda,
        max(1, rows - 1) * dyLambda,
    ).coerceAtLeast(1e-6)
    val halfX = (0.38 * ((cols - 1) * dxLambda / maxDim)).toFloat()
    val halfZ = (0.38 * ((rows - 1) * dyLambda / maxDim)).toFloat()
    // The face plane passes exactly through the origin (the array's x–z
    // plane); drawn depth-test-off so no z-fighting with the surface.
    val nOff = 0f
    val c0 = floatArrayOf(-halfX, -halfZ, nOff)
    val c1 = floatArrayOf(halfX, -halfZ, nOff)
    val c2 = floatArrayOf(halfX, halfZ, nOff)
    val c3 = floatArrayOf(-halfX, halfZ, nOff)
    val planeFill = directFloats(18).apply {
        for (p in arrayOf(c0, c1, c2, c0, c2, c3)) { put(p[0]); put(p[1]); put(p[2]) }
        position(0)
    }
    val planeBorder = directFloats(12).apply {
        for (p in arrayOf(c0, c1, c2, c3)) { put(p[0]); put(p[1]); put(p[2]) }
        position(0)
    }
    val r0 = 1.06f
    val r1 = 1.31f
    val xBase = floatArrayOf(r0, 0f, 0f)
    val xTip = floatArrayOf(r1, 0f, 0f)
    // Model axes: +x = world x, +y = world z (up), -z = world y (broadside).
    val yBase = floatArrayOf(0f, 0f, -r0)
    val yTipM = floatArrayOf(0f, 0f, -r1)
    val zBase = floatArrayOf(0f, r0, 0f)
    val zTipM = floatArrayOf(0f, r1, 0f)
    val xAxis = directFloats(6).apply {
        for (p in arrayOf(xBase, xTip)) { put(p[0]); put(p[1]); put(p[2]) }
        position(0)
    }
    val yAxis = directFloats(6).apply {
        for (p in arrayOf(yBase, yTipM)) { put(p[0]); put(p[1]); put(p[2]) }
        position(0)
    }
    val zAxis = directFloats(6).apply {
        for (p in arrayOf(zBase, zTipM)) { put(p[0]); put(p[1]); put(p[2]) }
        position(0)
    }
    val tips = directFloats(9).apply {
        for (p in arrayOf(xTip, yTipM, zTipM)) { put(p[0]); put(p[1]); put(p[2]) }
        position(0)
    }

    return GlMeshData(
        verts, idx, triCount, planeFill, planeBorder, xAxis, yAxis, zAxis, tips,
        floatArrayOf(xTip[0], xTip[1], xTip[2]),
        floatArrayOf(yTipM[0], yTipM[1], yTipM[2]),
        floatArrayOf(zTipM[0], zTipM[1], zTipM[2]),
    )
}

// ---------------------------------------------------------------------------
// GL renderer controller: EGL + dedicated GL thread + on-demand rendering
// ---------------------------------------------------------------------------

private class GlPatternController {
    private val glThread = HandlerThread("Pattern3DGL").apply { start() }
    private val handler = Handler(glThread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val renderQueued = AtomicBoolean(false)

    @Volatile var onGlUnavailable: (() -> Unit)? = null
    @Volatile var onAxisScreen: ((Offset, Offset, Offset) -> Unit)? = null
    /** Fires when zoom crosses an LOD threshold (finer/coarser grid request). */
    @Volatile var onLodChanged: ((Float) -> Unit)? = null
    @Volatile private var pendingMesh: GlMeshData? = null
    @Volatile private var viewW = 0
    @Volatile private var viewH = 0

    // GL-thread-only state.
    private var display: EGLDisplay? = null
    private var context: android.opengl.EGLContext? = null
    private var eglSurface: EGLSurface? = null
    private var ready = false
    private var failed = false
    private var surfProg = 0
    private var flatProg = 0
    private var surfAPos = 0
    private var surfANormal = 0
    private var surfARamp = 0
    private var surfUMVP = 0
    private var surfULight = 0
    private var flatAPos = 0
    private var flatUMVP = 0
    private var flatUColor = 0
    private var flatUPoint = 0
    private var vboVerts = 0
    private var vboIdx = 0
    private var vboPlane = 0
    private var vboBorder = 0
    private var vboXAxis = 0
    private var vboYAxis = 0
    private var vboZAxis = 0
    private var vboTips = 0
    private var triCount = 0
    private var meshOnGpu = false
    private var meshRef: GlMeshData? = null
    private var az = 45f
    private var el = -30f
    private var zoom = 1f
    private var reportedLod = 2f
    private var floorDb = -40f

    fun rotate(dx: Float, dy: Float) {
        az += dx * 0.5f
        el = (el - dy * 0.4f).coerceIn(-85f, 85f)
        schedule()
    }

    /** Multiplies the pinch-zoom factor (1 = default camera distance). */
    fun multiplyZoom(factor: Float) {
        zoom = (zoom * factor).coerceIn(0.6f, 3.2f)
        schedule()
        reportLod()
    }

    /** Double-tap: restore the default orbit and zoom. */
    fun resetView() {
        az = 45f
        el = -30f
        zoom = 1f
        schedule()
        reportLod()
    }

    private fun reportLod() {
        val lod = if (zoom >= 2.2f) 0.75f else if (zoom >= 1.5f) 1f else 2f
        if (lod != reportedLod) {
            reportedLod = lod
            mainHandler.post { onLodChanged?.invoke(lod) }
        }
    }

    fun setMesh(mesh: GlMeshData, floor: Float) {
        pendingMesh = mesh
        floorDb = floor
        schedule()
    }

    fun onSurfaceAvailable(st: SurfaceTexture, w: Int, h: Int) {
        viewW = w
        viewH = h
        handler.post { initGl(st) }
        schedule()
    }

    fun onSurfaceSizeChanged(w: Int, h: Int) {
        viewW = w
        viewH = h
        schedule()
    }

    /** UI thread (TextureView contract); the SurfaceTexture is released later. */
    fun onSurfaceDestroyed(st: SurfaceTexture) {
        handler.post {
            destroySurface()
            st.release()
        }
    }

    fun destroy() {
        handler.post {
            destroySurface()
            destroyContext()
            ready = false
        }
        glThread.quitSafely()
    }

    private fun schedule() {
        if (renderQueued.compareAndSet(false, true)) {
            handler.post {
                renderQueued.set(false)
                if (ready) renderFrame()
            }
        }
    }

    private fun fail(msg: String) {
        if (!failed) {
            failed = true
            ready = false
            android.util.Log.e("Pattern3DGL", "GL unavailable: $msg")
            mainHandler.post { onGlUnavailable?.invoke() }
        }
    }

    private fun configAttrs() = intArrayOf(
        EGL14.EGL_RED_SIZE, 8,
        EGL14.EGL_GREEN_SIZE, 8,
        EGL14.EGL_BLUE_SIZE, 8,
        EGL14.EGL_ALPHA_SIZE, 8,
        EGL14.EGL_DEPTH_SIZE, 24,
        EGL14.EGL_STENCIL_SIZE, 0,
        EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
        EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
        EGL14.EGL_NONE,
    )

    private var config: EGLConfig? = null

    private fun initGl(st: SurfaceTexture) {
        try {
            if (display == null) {
                val d = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
                if (d == EGL14.EGL_NO_DISPLAY || d == null) return fail("no display")
                val ver = IntArray(2)
                if (!EGL14.eglInitialize(d, ver, 0, ver, 1)) return fail("eglInitialize")
                val configs = arrayOfNulls<EGLConfig>(1)
                val num = IntArray(1)
                if (!EGL14.eglChooseConfig(d, configAttrs(), 0, configs, 0, 1, num, 0) || num[0] < 1) {
                    return fail("eglChooseConfig")
                }
                val cfg = configs[0] ?: return fail("no config")
                val ctxAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                val c = EGL14.eglCreateContext(d, cfg, EGL14.EGL_NO_CONTEXT, ctxAttrs, 0)
                if (c == null || c == EGL14.EGL_NO_CONTEXT) return fail("eglCreateContext")
                display = d
                context = c
                config = cfg
            }
            val d = display!!
            val c = context!!
            val cfg = config ?: return fail("no config")
            val s = EGL14.eglCreateWindowSurface(d, cfg, st, intArrayOf(EGL14.EGL_NONE), 0)
            if (s == null || s == EGL14.EGL_NO_SURFACE) return fail("eglCreateWindowSurface")
            eglSurface = s
            if (!EGL14.eglMakeCurrent(d, s, s, c)) return fail("eglMakeCurrent")

            if (surfProg == 0) {
                surfProg = makeProgram(SURFACE_VS, SURFACE_FS)
                surfAPos = GLES20.glGetAttribLocation(surfProg, "aPos")
                surfANormal = GLES20.glGetAttribLocation(surfProg, "aNormal")
                surfARamp = GLES20.glGetAttribLocation(surfProg, "aRamp")
                surfUMVP = GLES20.glGetUniformLocation(surfProg, "uMVP")
                surfULight = GLES20.glGetUniformLocation(surfProg, "uLight")
                flatProg = makeProgram(FLAT_VS, FLAT_FS)
                flatAPos = GLES20.glGetAttribLocation(flatProg, "aPos")
                flatUMVP = GLES20.glGetUniformLocation(flatProg, "uMVP")
                flatUColor = GLES20.glGetUniformLocation(flatProg, "uColor")
                flatUPoint = GLES20.glGetUniformLocation(flatProg, "uPointSize")

                val ids = IntArray(8)
                GLES20.glGenBuffers(ids.size, ids, 0)
                vboVerts = ids[0]; vboIdx = ids[1]; vboPlane = ids[2]
                vboBorder = ids[3]; vboXAxis = ids[4]; vboYAxis = ids[5]
                vboZAxis = ids[6]; vboTips = ids[7]
                meshOnGpu = false
                GLES20.glEnable(GLES20.GL_DEPTH_TEST)
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            }
            ready = true
        } catch (t: Throwable) {
            fail(t.message ?: "init exception")
        }
    }

    private fun makeProgram(vs: String, fs: String): Int {
        val v = GLES20.glCreateShader(GLES20.GL_VERTEX_SHADER)
        GLES20.glShaderSource(v, vs)
        GLES20.glCompileShader(v)
        val f = GLES20.glCreateShader(GLES20.GL_FRAGMENT_SHADER)
        GLES20.glShaderSource(f, fs)
        GLES20.glCompileShader(f)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        val status = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw IllegalStateException("link failed: $log")
        }
        return p
    }

    private fun destroySurface() {
        val d = display ?: return
        eglSurface?.let {
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(d, it)
        }
        eglSurface = null
    }

    private fun destroyContext() {
        val d = display ?: return
        destroySurface()
        context?.let { EGL14.eglDestroyContext(d, it) }
        context = null
        EGL14.eglReleaseThread()
        display = null
    }

    private fun uploadMesh(m: GlMeshData) {
        meshRef = m
        triCount = m.triCount
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboVerts)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.verts.capacity() * 4, m.verts, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboIdx)
        GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.idx.capacity() * 4, m.idx, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPlane)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.planeFill.capacity() * 4, m.planeFill, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboBorder)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.planeBorder.capacity() * 4, m.planeBorder, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboXAxis)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.xAxis.capacity() * 4, m.xAxis, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboYAxis)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.yAxis.capacity() * 4, m.yAxis, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboZAxis)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.zAxis.capacity() * 4, m.zAxis, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboTips)
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.tips.capacity() * 4, m.tips, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        meshOnGpu = true
    }

    private fun renderFrame() {
        val d = display ?: return
        val s = eglSurface ?: return
        val c = context ?: return
        pendingMesh?.let { uploadMesh(it); pendingMesh = null }
        if (!meshOnGpu) return
        val w = viewW
        val h = viewH
        if (w == 0 || h == 0) return
        EGL14.eglMakeCurrent(d, s, s, c)
        GLES20.glViewport(0, 0, w, h)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val azR = Math.toRadians(az.toDouble()).toFloat()
        val elR = Math.toRadians(el.toDouble()).toFloat()
        val ca = cos(azR); val sa = sin(azR)
        val ce = cos(elR); val se = sin(elR)
        // View order (rightmost applied first): rotate az, then elevation,
        // then pull the scene away from the camera (pinch zoom), project.
        val dist = (4.8f / zoom).coerceIn(1.7f, 8f)
        val mvp = matMul(
            matPerspective(30f, w.toFloat() / h, 0.5f, 16f),
            matMul(matTranslateZ(-dist), matMul(matRotX(ce, se), matRotY(ca, sa))),
        )

        // Opaque surface first (depth write on).
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(surfProg)
        GLES20.glUniformMatrix4fv(surfUMVP, 1, false, mvp, 0)
        GLES20.glUniform3f(surfULight, -0.42f, 0.62f, 0.66f)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboVerts)
        GLES20.glEnableVertexAttribArray(surfAPos)
        GLES20.glVertexAttribPointer(surfAPos, 3, GLES20.GL_FLOAT, false, 28, 0)
        GLES20.glEnableVertexAttribArray(surfANormal)
        GLES20.glVertexAttribPointer(surfANormal, 3, GLES20.GL_FLOAT, false, 28, 12)
        GLES20.glEnableVertexAttribArray(surfARamp)
        GLES20.glVertexAttribPointer(surfARamp, 1, GLES20.GL_FLOAT, false, 28, 24)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, vboIdx)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, triCount * 3, GLES20.GL_UNSIGNED_INT, 0)
        GLES20.glDisableVertexAttribArray(surfANormal)
        GLES20.glDisableVertexAttribArray(surfARamp)

        // Translucent plane + hairline border + colored axes: drawn as an
        // always-visible gizmo (depth test off) so the axes stay readable
        // even where the surface would occlude them.
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glUseProgram(flatProg)
        GLES20.glUniformMatrix4fv(flatUMVP, 1, false, mvp, 0)
        GLES20.glUniform1f(flatUPoint, 6f)
        GLES20.glEnableVertexAttribArray(flatAPos)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboPlane)
        GLES20.glVertexAttribPointer(flatAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glUniform4f(flatUColor, 0.40f, 0.46f, 0.53f, 0.20f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboBorder)
        GLES20.glVertexAttribPointer(flatAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glUniform4f(flatUColor, 0.40f, 0.46f, 0.53f, 0.75f)
        GLES20.glDrawArrays(GLES20.GL_LINE_LOOP, 0, 4)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboXAxis)
        GLES20.glVertexAttribPointer(flatAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glUniform4f(flatUColor, 0.816f, 0.188f, 0.188f, 1f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboYAxis)
        GLES20.glVertexAttribPointer(flatAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glUniform4f(flatUColor, 0.18f, 0.545f, 0.341f, 1f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboZAxis)
        GLES20.glVertexAttribPointer(flatAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        GLES20.glUniform4f(flatUColor, 0.169f, 0.424f, 0.722f, 1f)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, 2)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboTips)
        GLES20.glVertexAttribPointer(flatAPos, 3, GLES20.GL_FLOAT, false, 12, 0)
        // Depth cue: tips pointing toward the viewer are bright, tips pointing
        // away are dimmed — makes the right-handed X→Y→Z order readable even
        // in a flat screenshot.
        val gm = meshRef
        if (gm != null) {
            val originZ = transformPoint(mvp, 0f, 0f, 0f)[2]
            val tipZ = floatArrayOf(
                transformPoint(mvp, gm.xTipModel[0], gm.xTipModel[1], gm.xTipModel[2])[2],
                transformPoint(mvp, gm.yTipModel[0], gm.yTipModel[1], gm.yTipModel[2])[2],
                transformPoint(mvp, gm.zTipModel[0], gm.zTipModel[1], gm.zTipModel[2])[2],
            )
            val colR = floatArrayOf(0.816f, 0.18f, 0.169f)
            val colG = floatArrayOf(0.188f, 0.545f, 0.424f)
            val colB = floatArrayOf(0.188f, 0.341f, 0.722f)
            for (i in 0 until 3) {
                // Clip z grows with distance from the camera, so a tip
                // CLOSER than the origin (smaller z) is the one pointing
                // toward the viewer. (This comparison was inverted before.)
                val alpha = if (tipZ[i] < originZ) 1f else 0.35f
                GLES20.glUniform4f(flatUColor, colR[i], colG[i], colB[i], alpha)
                GLES20.glDrawArrays(GLES20.GL_POINTS, i, 1)
            }
        }
        GLES20.glDisableVertexAttribArray(flatAPos)

        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        EGL14.eglSwapBuffers(d, s)

        // Project the axis tips for the Compose text overlay.
        val m = meshRef
        if (m != null) {
            val xt = transformPoint(mvp, m.xTipModel[0], m.xTipModel[1], m.xTipModel[2])
            val yt = transformPoint(mvp, m.yTipModel[0], m.yTipModel[1], m.yTipModel[2])
            val zt = transformPoint(mvp, m.zTipModel[0], m.zTipModel[1], m.zTipModel[2])
            // Handedness probe: axis directions in (screen-right, screen-up,
            // toward-viewer) space; (X×Y)·Z must stay +1 from every angle.
            fun scr(t: FloatArray): FloatArray {
                val w = t[3]
                return floatArrayOf(t[0] / w, t[1] / w, -t[2] / w)
            }
            fun cross(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
                a[1] * b[2] - a[2] * b[1],
                a[2] * b[0] - a[0] * b[2],
                a[0] * b[1] - a[1] * b[0],
            )
            runCatching {
                val origin = scr(transformPoint(mvp, 0f, 0f, 0f))
                val xs = scr(xt); val ys = scr(yt); val zs = scr(zt)
                // Triad vectors = tips minus the projected origin (the origin
                // does not land on the screen-space origin under perspective).
                for (i in 0 until 3) {
                    xs[i] -= origin[i]; ys[i] -= origin[i]; zs[i] -= origin[i]
                }
                val c = cross(xs, ys)
                val triple = c[0] * zs[0] + c[1] * zs[1] + c[2] * zs[2]
                Log.d(
                    "Pattern3DGL",
                    "az=$az el=$el handedness(X×Y)·Z=" + "%.3f".format(triple),
                )
            }
            if (xt[3] != 0f && yt[3] != 0f && zt[3] != 0f) {
                val xpx = (xt[0] / xt[3] * 0.5f + 0.5f) * w
                val xpy = (1f - (xt[1] / xt[3] * 0.5f + 0.5f)) * h
                val ypx = (yt[0] / yt[3] * 0.5f + 0.5f) * w
                val ypy = (1f - (yt[1] / yt[3] * 0.5f + 0.5f)) * h
                val zpx = (zt[0] / zt[3] * 0.5f + 0.5f) * w
                val zpy = (1f - (zt[1] / zt[3] * 0.5f + 0.5f)) * h
                mainHandler.post {
                    onAxisScreen?.invoke(Offset(xpx, xpy), Offset(ypx, ypy), Offset(zpx, zpy))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Compose integration
// ---------------------------------------------------------------------------

/**
 * GPU-rendered 3D pattern (OpenGL ES: z-buffer, per-pixel lighting). Pinch
 * zoom raises the grid LOD (2° → 1° → 0.75°, rebuilt off the UI thread after
 * a short debounce) so magnification actually reveals finer detail. Falls
 * back to the canvas renderer via [onGlUnavailable] when EGL init fails.
 */
@Composable
fun Pattern3DGL(
    params: AntennaParams,
    initialGrid: AntennaGridResult,
    cols: Int,
    rows: Int,
    dxLambda: Double,
    dyLambda: Double,
    modifier: Modifier = Modifier,
    floorDb: Double = -40.0,
    onGlUnavailable: () -> Unit = {},
) {
    val rampColors = remember {
        listOf(
            Color(8, 12, 120), Color(20, 80, 235), Color(20, 200, 215),
            Color(250, 215, 60), Color(245, 90, 40), Color(190, 25, 45),
        )
    }
    val controller = remember { GlPatternController() }
    var axisPos by remember { mutableStateOf<Triple<Offset, Offset, Offset>?>(null) }
    var lod by remember { mutableFloatStateOf(2f) }
    DisposableEffect(controller) {
        controller.onAxisScreen = { xTip, yTip, zTip -> axisPos = Triple(xTip, yTip, zTip) }
        controller.onLodChanged = { lod = it }
        controller.onGlUnavailable = onGlUnavailable
        onDispose {
            controller.onAxisScreen = null
            controller.onLodChanged = null
            controller.onGlUnavailable = null
        }
    }

    // Grid mesh: default LOD uses the pre-computed grid; finer LODs are
    // recomputed off the UI thread after the zoom gesture settles.
    LaunchedEffect(lod, params, floorDb, cols, rows, dxLambda, dyLambda) {
        val grid = if (lod == 2f) {
            initialGrid
        } else {
            delay(250) // debounce: wait for the pinch to settle
            withContext(Dispatchers.Default) {
                runCatching { antennaGrid(params, lod.toDouble()) }.getOrNull()
            } ?: initialGrid
        }
        val mesh = withContext(Dispatchers.Default) {
            buildGlMesh(grid, floorDb.toFloat(), cols, rows, dxLambda, dyLambda)
        }
        controller.setMesh(mesh, floorDb.toFloat())
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(300.dp)
            // Single gesture state machine: 1 finger = direction-locked orbit
            // (vertical drags pass through to page scroll), 2 fingers = pinch
            // zoom (consumed, so the page does not scroll), quick tap =
            // double-tap resets the view.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    var rotation = false
                    var multi = false
                    var decided = false
                    var totalX = 0f
                    var totalY = 0f
                    var pastA: Offset? = null
                    var pastB: Offset? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val changes = event.changes
                        val pressed = changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            multi = true
                            val a = pressed[0]
                            val b = pressed[1]
                            val pa = pastA
                            val pb = pastB
                            if (pa != null && pb != null) {
                                val prev = hypot(pa.x - pb.x, pa.y - pb.y)
                                val cur = hypot(a.position.x - b.position.x, a.position.y - b.position.y)
                                if (prev > 0f && cur > 0f) controller.multiplyZoom(cur / prev)
                            }
                            pastA = a.position
                            pastB = b.position
                            for (chg in changes) {
                                if (chg.positionChanged()) chg.consume()
                            }
                        } else if (!multi) {
                            var dx = 0f
                            var dy = 0f
                            for (chg in changes) {
                                if (chg.positionChanged()) {
                                    dx += chg.positionChange().x
                                    dy += chg.positionChange().y
                                }
                            }
                            totalX += dx
                            totalY += dy
                            if (!decided) {
                                val slop = viewConfiguration.touchSlop
                                if (abs(totalX) > slop || abs(totalY) > slop) {
                                    rotation = abs(totalX) > abs(totalY)
                                    decided = true
                                }
                            }
                            if (decided && rotation) {
                                for (chg in changes) {
                                    if (chg.positionChanged()) chg.consume()
                                }
                                controller.rotate(dx, dy)
                            }
                        } else {
                            // trailing finger after a pinch: swallow it so the
                            // page does not jump
                            for (chg in changes) {
                                if (chg.positionChanged()) chg.consume()
                            }
                        }
                    }
                    // Double-tap detection: quick, stationary, single-finger tap.
                    val elapsed = System.currentTimeMillis() - downTime
                    val still = abs(totalX) <= viewConfiguration.touchSlop &&
                        abs(totalY) <= viewConfiguration.touchSlop
                    if (!multi && !rotation && still && elapsed < 240) {
                        val now = System.currentTimeMillis()
                        val last = lastTapTime
                        val lp = lastTapPos
                        if (last > 0 && now - last < 320 && lp != null &&
                            hypot(lp.x - down.position.x, lp.y - down.position.y) < 60f
                        ) {
                            controller.resetView()
                            lastTapTime = 0L
                            lastTapPos = null
                        } else {
                            lastTapTime = now
                            lastTapPos = down.position
                        }
                    }
                }
            },
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            controller.onSurfaceAvailable(st, w, h)
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            controller.onSurfaceSizeChanged(w, h)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            controller.onSurfaceDestroyed(st)
                            return false // released on the GL thread after EGL teardown
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { controller.destroy() },
        )
        // Axis direction labels, projected from the GL view each frame.
        axisPos?.let { (xTip, yTip, zTip) ->
            Text(
                "X",
                color = Color(0xFFD03030),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.offset { IntOffset(xTip.x.toInt() + 8, xTip.y.toInt() - 16) },
            )
            Text(
                "Y",
                color = Color(0xFF2E8B57),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.offset { IntOffset(yTip.x.toInt() + 8, yTip.y.toInt() - 16) },
            )
            Text(
                "Z",
                color = Color(0xFF2B6CB8),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.offset { IntOffset(zTip.x.toInt() + 8, zTip.y.toInt() - 16) },
            )
        }
        // Colorbar legend (same look as the canvas version).
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .width(150.dp)
                .padding(bottom = 6.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .background(Brush.horizontalGradient(rampColors)),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "${floorDb.toInt()} dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9A9AA0),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "0 dB",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9A9AA0),
                )
            }
        }
    }
}

// Per-composable double-tap bookkeeping (inside the pointerInput closure the
// state must survive across gestures, so it lives in file-level holders keyed
// by nothing — only one Pattern3D instance exists).
private var lastTapTime = 0L
private var lastTapPos: Offset? = null
