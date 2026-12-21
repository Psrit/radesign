package love.xiaomu.radesign.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import love.xiaomu.radesign.core.AntennaGridResult

private const val SHADE_LEVELS = 12

/** colorKey = tBucket * SHADE_LEVELS + shadeBucket -> one shared path each. */
private const val COLOR_KEYS = SHADE_LEVELS * SHADE_LEVELS

/**
 * Model-space geometry of the pattern surface, built once per grid (fine or
 * coarse). Points are unit-sphere model coords; each triangle's flat color is
 * fixed (the light lives in model space), so rotating the view only
 * re-projects points, re-sorts depths and refills shared paths — zero
 * allocation per frame.
 */
private class Mesh3D {
    // Model-space points.
    lateinit var mx: FloatArray
    lateinit var my: FloatArray
    lateinit var mz: FloatArray
    // Per-triangle flat color (model-space Lambert, quantized) and key.
    lateinit var tr: FloatArray
    lateinit var tg: FloatArray
    lateinit var tb: FloatArray
    lateinit var tKey: IntArray
    // Per-frame scratch, reused across frames.
    lateinit var sx: FloatArray
    lateinit var sy: FloatArray
    lateinit var sz: FloatArray
    lateinit var tDepth: FloatArray
    lateinit var tOrder: IntArray
    var rowsN = 0
    var colsN = 0
    var triCount = 0
    var ptCount = 0

    // Element-plane patch + x/y/z axis arrows, model space.
    val plane = FloatArray(12) // 4 corners xyz
    val xAxis = FloatArray(6)  // base xyz + tip xyz (red, right)
    val yAxis = FloatArray(6)  // green, broadside normal
    val zAxis = FloatArray(6)  // blue, up along the face

    // Shared paths, one per color key (rewound, never reallocated).
    val paths = Array(COLOR_KEYS) { Path() }
    val pathUsed = BooleanArray(COLOR_KEYS)
    val keyColors = FloatArray(COLOR_KEYS * 3)

    // Size-keyed statics (labels / legend), rebuilt on resize only.
    var sizeW = -1f
    var sizeH = -1f
    var xLabel: TextLayoutResult? = null
    var yLabel: TextLayoutResult? = null
    var zLabel: TextLayoutResult? = null
    var floorLabel: TextLayoutResult? = null
    var peakLabel: TextLayoutResult? = null
    var barW = 0f
    var barH = 0f
    var barX = 0f
    var barY = 0f
    var barBrush: Brush? = null

    fun reset(nPts: Int, nTris: Int) {
        ptCount = nPts
        triCount = nTris
        if (!::mx.isInitialized || mx.size < nPts) {
            mx = FloatArray(nPts); my = FloatArray(nPts); mz = FloatArray(nPts)
            sx = FloatArray(nPts); sy = FloatArray(nPts); sz = FloatArray(nPts)
        }
        if (!::tr.isInitialized || tr.size < nTris) {
            tr = FloatArray(nTris); tg = FloatArray(nTris); tb = FloatArray(nTris)
            tKey = IntArray(nTris)
            tDepth = FloatArray(nTris); tOrder = IntArray(nTris)
        }
    }
}

/** Jet-like ramp: deep blue (floor) -> cyan -> yellow -> red (peak). */
private fun rampColor(t: Float): Color {
    val x = t.coerceIn(0f, 1f)
    val stops = floatArrayOf(0f, 0.15f, 0.4f, 0.65f, 0.9f, 1f)
    val cols = arrayOf(
        intArrayOf(8, 12, 120), intArrayOf(20, 80, 235), intArrayOf(20, 200, 215),
        intArrayOf(250, 215, 60), intArrayOf(245, 90, 40), intArrayOf(190, 25, 45),
    )
    for (i in 0 until stops.size - 1) {
        if (x <= stops[i + 1]) {
            val f = (x - stops[i]) / (stops[i + 1] - stops[i])
            val a = cols[i]; val b = cols[i + 1]
            return Color(
                red = (a[0] + f * (b[0] - a[0])) / 255f,
                green = (a[1] + f * (b[1] - a[1])) / 255f,
                blue = (a[2] + f * (b[2] - a[2])) / 255f,
            )
        }
    }
    return Color(190, 25, 45)
}

/**
 * Build the model-space mesh (points + per-triangle quantized colors + plane
 * patch) for one grid. Runs only when the grid (or floor / array shape)
 * changes — never per frame.
 */
private fun buildMesh(
    mesh: Mesh3D,
    grid: AntennaGridResult,
    floorDb: Float,
    cols: Int,
    rows: Int,
    dxLambda: Double,
    dyLambda: Double,
) {
    val els = grid.elDeg
    val azs = grid.azDeg
    val gains = grid.gainsDb
    val rowsN = els.size
    val colsN = azs.size
    val n = rowsN * colsN
    val nTris = (rowsN - 1) * (colsN - 1) * 2
    mesh.reset(n, nTris)
    mesh.rowsN = rowsN
    mesh.colsN = colsN

    // Points in model space. World convention: array face in x–z (+x right,
    // +z up), +y normal/broadside. Model = world rotated by Rot_x(-90°)
    // (det +1): mx = +x right, my = +z up, mz = -y broadside — keeps the
    // projected view right-handed.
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
            mesh.mx[k] = l
            mesh.my[k] = nn
            mesh.mz[k] = -m
            k++
        }
    }

    // Lambert shading in model space: the light direction is fixed, so each
    // triangle's color never changes while the view rotates. Ramp position
    // and shade are quantized to SHADE_LEVELS buckets each; all triangles of
    // one (ramp, shade) key share one flat color and one path.
    val lx = -0.42f; val ly = 0.62f; val lz = 0.66f
    for (tb in 0 until SHADE_LEVELS) {
        val base = rampColor((tb + 0.5f) / SHADE_LEVELS)
        for (sb in 0 until SHADE_LEVELS) {
            val shade = 0.4f + 0.6f * (sb + 0.5f) / SHADE_LEVELS
            val key = tb * SHADE_LEVELS + sb
            mesh.keyColors[key * 3] = base.red * shade
            mesh.keyColors[key * 3 + 1] = base.green * shade
            mesh.keyColors[key * 3 + 2] = base.blue * shade
        }
    }
    var t = 0
    for (i in 0 until rowsN - 1) {
        for (j in 0 until colsN - 1) {
            val jn = (j + 1) % colsN
            val v00 = i * colsN + j
            val v10 = (i + 1) * colsN + j
            val v01 = i * colsN + jn
            val g = gains[v00].toFloat().coerceAtLeast(floorDb)
            val tt = ((g - floorDb) / (-floorDb)).coerceIn(0f, 1f)
            // Normal from the model-space quad (two-sided lighting).
            val e1x = mesh.mx[v10] - mesh.mx[v00]
            val e1y = mesh.my[v10] - mesh.my[v00]
            val e1z = mesh.mz[v10] - mesh.mz[v00]
            val e2x = mesh.mx[v01] - mesh.mx[v00]
            val e2y = mesh.my[v01] - mesh.my[v00]
            val e2z = mesh.mz[v01] - mesh.mz[v00]
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val nl = sqrt(nx * nx + ny * ny + nz * nz)
            val diff = if (nl <= 1e-9f) {
                0f
            } else {
                abs((nx * lx + ny * ly + nz * lz) / nl)
            }
            val tBucket = (tt * SHADE_LEVELS).toInt().coerceIn(0, SHADE_LEVELS - 1)
            val sBucket = (diff * SHADE_LEVELS).toInt().coerceIn(0, SHADE_LEVELS - 1)
            val key = tBucket * SHADE_LEVELS + sBucket
            // tri 2t: v00 v10 v01 ; tri 2t+1: v01 v10 v11
            mesh.tr[t] = mesh.keyColors[key * 3]
            mesh.tg[t] = mesh.keyColors[key * 3 + 1]
            mesh.tb[t] = mesh.keyColors[key * 3 + 2]
            mesh.tKey[t] = key
            t++
            mesh.tr[t] = mesh.keyColors[key * 3]
            mesh.tg[t] = mesh.keyColors[key * 3 + 1]
            mesh.tb[t] = mesh.keyColors[key * 3 + 2]
            mesh.tKey[t] = key
            t++
        }
    }
    mesh.triCount = t
    for (idx in 0 until t) mesh.tOrder[idx] = idx

    // Element plane patch + x/y/z axis arrows in model space. The patch lies
    // in the array plane (mx right, my = -z up), offset slightly behind the
    // face along the normal (mz). Axis arrows float just OUTSIDE the unit
    // sphere (pattern radius peak-normalized to exactly 1), so they are
    // never wrapped by the surface.
    val maxDim = max(
        max(1, cols - 1) * dxLambda,
        max(1, rows - 1) * dyLambda,
    ).coerceAtLeast(1e-6)
    val halfX = (0.38 * ((cols - 1) * dxLambda / maxDim)).toFloat()
    val halfZ = (0.38 * ((rows - 1) * dyLambda / maxDim)).toFloat()
    // The face plane passes exactly through the origin (the array's x–z
    // plane); drawn as an always-on-top translucent overlay, no z-fighting.
    val nOff = 0f
    val pc = mesh.plane
    pc[0] = -halfX; pc[1] = -halfZ; pc[2] = nOff
    pc[3] = halfX; pc[4] = -halfZ; pc[5] = nOff
    pc[6] = halfX; pc[7] = halfZ; pc[8] = nOff
    pc[9] = -halfX; pc[10] = halfZ; pc[11] = nOff
    val r0 = 1.06f
    val r1 = 1.31f
    // X: right (red).
    mesh.xAxis[0] = r0; mesh.xAxis[1] = 0f; mesh.xAxis[2] = 0f
    mesh.xAxis[3] = r1; mesh.xAxis[4] = 0f; mesh.xAxis[5] = 0f
    // Y: broadside normal (green) = model -z under the Rot_x(-90°) mapping.
    mesh.yAxis[0] = 0f; mesh.yAxis[1] = 0f; mesh.yAxis[2] = -r0
    mesh.yAxis[3] = 0f; mesh.yAxis[4] = 0f; mesh.yAxis[5] = -r1
    // Z: up along the face (blue) = model +y.
    mesh.zAxis[0] = 0f; mesh.zAxis[1] = r0; mesh.zAxis[2] = 0f
    mesh.zAxis[3] = 0f; mesh.zAxis[4] = r1; mesh.zAxis[5] = 0f
}

/** Iterative quicksort of triangle indices by depth (far = small z first). */
private fun sortTriIndices(order: IntArray, depth: FloatArray, count: Int) {
    if (count < 2) return
    val stack = IntArray(128)
    var sp = 0
    stack[sp++] = 0
    stack[sp++] = count - 1
    while (sp > 0) {
        val hi = stack[--sp]
        val lo = stack[--sp]
        if (lo >= hi) continue
        if (hi - lo < 16) {
            for (i in lo + 1..hi) {
                val v = order[i]
                val d = depth[v]
                var jj = i - 1
                while (jj >= lo && depth[order[jj]] > d) {
                    order[jj + 1] = order[jj]
                    jj--
                }
                order[jj + 1] = v
            }
            continue
        }
        val mid = (lo + hi) ushr 1
        val a = depth[order[lo]]
        val b = depth[order[mid]]
        val c = depth[order[hi]]
        val pivot = when {
            (a <= b && b <= c) || (c <= b && b <= a) -> b
            (b <= a && a <= c) || (c <= a && a <= b) -> a
            else -> c
        }
        var i = lo
        var j = hi
        while (i <= j) {
            while (depth[order[i]] < pivot) i++
            while (depth[order[j]] > pivot) j--
            if (i <= j) {
                val tmp = order[i]; order[i] = order[j]; order[j] = tmp
                i++; j--
            }
        }
        if (lo < j) {
            stack[sp++] = lo; stack[sp++] = j
        }
        if (i < hi) {
            stack[sp++] = i; stack[sp++] = hi
        }
    }
}

/** Scratch buffers shared by the single UI-thread draw phase. */
private val planeScratch = FloatArray(8)
private val arrowScratch = FloatArray(12)
private val planePath = Path()

private fun projectPoint(
    x: Float, y: Float, z: Float,
    ca: Float, sa: Float, ce: Float, se: Float,
    scale: Float, cx: Float, cy: Float,
    out: FloatArray, outIdx: Int,
) {
    val x1 = x * ca - z * sa
    val z1 = x * sa + z * ca
    val up = y * ce + z1 * se      // screen-up math value
    out[outIdx] = cx + x1 * scale
    out[outIdx + 1] = cy - up * scale
}

/// Software-rendered 3D pattern surface (depth-sorted triangles batched
/// into shared color-key paths, quantized Lambert shading). The model-space
/// mesh is prebuilt per grid; a rotation
/// frame only re-projects the coarse (4°) mesh, re-sorts depths and refills
/// shared paths — no allocation per frame. Vertical drags scroll the page;
/// horizontal drags rotate the view.
@Composable
fun Pattern3D(
    grid: AntennaGridResult,
    modifier: Modifier = Modifier,
    coarseGrid: AntennaGridResult? = null,
    floorDb: Double = -40.0,
    cols: Int = 16,
    rows: Int = 16,
    dxLambda: Double = 0.5,
    dyLambda: Double = 0.5,
) {
    var viewAz by remember { mutableFloatStateOf(45f) }
    var viewEl by remember { mutableFloatStateOf(-30f) }
    var dragging by remember { mutableStateOf(false) }
    val measurer = rememberTextMeasurer()
    val planeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelFont = MaterialTheme.typography.bodySmall.fontFamily

    // Prebuild fine + coarse meshes; rebuilt only when the inputs change.
    val fineMesh = remember(grid, floorDb, cols, rows, dxLambda, dyLambda) {
        Mesh3D().also {
            buildMesh(it, grid, floorDb.toFloat(), cols, rows, dxLambda, dyLambda)
        }
    }
    val coarseMesh = remember(coarseGrid, floorDb, cols, rows, dxLambda, dyLambda) {
        coarseGrid?.let {
            Mesh3D().also { m ->
                buildMesh(m, it, floorDb.toFloat(), cols, rows, dxLambda, dyLambda)
            }
        }
    }

    var zoom by remember { mutableFloatStateOf(1f) }

    Spacer(
        modifier
            .fillMaxWidth()
            .height(300.dp)
            // Direction-lock: horizontal intent rotates the view; vertical
            // intent is left unconsumed so the page keeps scrolling smoothly.
            // A second pointer (pinch) hands the gesture over to zoom.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var decided = false
                    var rotate = false
                    var totalX = 0f
                    var totalY = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val changes = event.changes
                        if (changes.all { !it.pressed }) break
                        if (changes.size > 1) {
                            // pinch in progress: zoom owns the gesture
                            rotate = false
                            decided = true
                            dragging = false
                            continue
                        }
                        var dx = 0f
                        var dy = 0f
                        for (c in changes) {
                            if (c.positionChanged()) {
                                dx += c.positionChange().x
                                dy += c.positionChange().y
                            }
                        }
                        totalX += dx
                        totalY += dy
                        if (!decided) {
                            val slop = viewConfiguration.touchSlop
                            if (abs(totalX) > slop || abs(totalY) > slop) {
                                rotate = abs(totalX) > abs(totalY)
                                decided = true
                                dragging = rotate
                            }
                        }
                        if (decided && rotate) {
                            for (c in changes) {
                                if (c.positionChanged()) c.consume()
                            }
                            viewAz += dx * 0.5f
                            viewEl = (viewEl - dy * 0.4f).coerceIn(-85f, 85f)
                        }
                    }
                    dragging = false
                }
            }
            // Pinch to zoom (consumes its events: the page does not scroll).
            .pointerInput(Unit) {
                detectTransformGestures { _, _, z, _ ->
                    if (z != 1f) zoom = (zoom * z).coerceIn(0.6f, 3.2f)
                }
            }
            // Double-tap resets orbit and zoom.
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    viewAz = 45f
                    viewEl = -30f
                    zoom = 1f
                })
            }
            .drawWithCache {
                val mesh = (if (dragging) coarseMesh else null) ?: fineMesh

                val az = Math.toRadians(viewAz.toDouble()).toFloat()
                val el = Math.toRadians(viewEl.toDouble()).toFloat()
                val ca = cos(az); val sa = sin(az)
                val ce = cos(el); val se = sin(el)
                val scale = min(size.width, size.height) / 2f * 0.70f * zoom
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Project all model points (no per-point trig).
                val n = mesh.ptCount
                for (k in 0 until n) {
                    val x = mesh.mx[k]; val y = mesh.my[k]; val z = mesh.mz[k]
                    val x1 = x * ca - z * sa
                    val z1 = x * sa + z * ca
                    val up = y * ce + z1 * se
                    mesh.sx[k] = cx + x1 * scale
                    mesh.sy[k] = cy - up * scale
                    // sz = -(pre-translate view z): grows away from the
                    // camera (larger = farther). The ascending sort below
                    // therefore appends NEAR triangles into the paths first —
                    // harmless, because each color key union-fills one shared
                    // path and the paths draw in key order regardless.
                    mesh.sz[k] = y * se - z1 * ce
                }

                // Mean per-triangle depth (larger = farther) and draw order.
                val nT = mesh.triCount
                var tIdx = 0
                for (i in 0 until mesh.rowsN - 1) {
                    for (j in 0 until mesh.colsN - 1) {
                        val v00 = i * mesh.colsN + j
                        val v10 = v00 + mesh.colsN
                        val v01 = v00 + 1
                        val v11 = v10 + 1
                        mesh.tDepth[tIdx] =
                            (mesh.sz[v00] + mesh.sz[v10] + mesh.sz[v01]) / 3f
                        tIdx++
                        mesh.tDepth[tIdx] =
                            (mesh.sz[v01] + mesh.sz[v10] + mesh.sz[v11]) / 3f
                        tIdx++
                    }
                }
                sortTriIndices(mesh.tOrder, mesh.tDepth, nT)

                // Refill the shared per-color-key paths (rewind = reuse).
                for (p in mesh.paths) p.rewind()
                mesh.pathUsed.fill(false)
                for (t in 0 until nT) {
                    val ti = mesh.tOrder[t]
                    val quad = ti shr 1
                    val first = ti and 1
                    val i = quad / (mesh.colsN - 1)
                    val j = quad % (mesh.colsN - 1)
                    val v00 = i * mesh.colsN + j
                    val v10 = v00 + mesh.colsN
                    val v01 = v00 + 1
                    val v11 = v10 + 1
                    val p = mesh.paths[mesh.tKey[ti]]
                    mesh.pathUsed[mesh.tKey[ti]] = true
                    if (first == 0) {
                        p.moveTo(mesh.sx[v00], mesh.sy[v00])
                        p.lineTo(mesh.sx[v10], mesh.sy[v10])
                        p.lineTo(mesh.sx[v01], mesh.sy[v01])
                    } else {
                        p.moveTo(mesh.sx[v01], mesh.sy[v01])
                        p.lineTo(mesh.sx[v10], mesh.sy[v10])
                        p.lineTo(mesh.sx[v11], mesh.sy[v11])
                    }
                    p.close()
                }

                // Size-keyed statics: labels and legend gradient.
                if (mesh.sizeW != size.width || mesh.sizeH != size.height) {
                    mesh.sizeW = size.width
                    mesh.sizeH = size.height
                    mesh.xLabel = measurer.measure(
                        AnnotatedString("X"),
                        TextStyle(fontFamily = labelFont, fontSize = 11.sp, color = Color(0xFFD03030)),
                    )
                    mesh.yLabel = measurer.measure(
                        AnnotatedString("Y"),
                        TextStyle(fontFamily = labelFont, fontSize = 11.sp, color = Color(0xFF2E8B57)),
                    )
                    mesh.zLabel = measurer.measure(
                        AnnotatedString("Z"),
                        TextStyle(fontFamily = labelFont, fontSize = 11.sp, color = Color(0xFF2B6CB8)),
                    )
                    mesh.floorLabel = measurer.measure(
                        AnnotatedString("${floorDb.toInt()} dB"),
                        TextStyle(fontFamily = labelFont, fontSize = 10.sp, color = Color(0xFF9A9AA0)),
                    )
                    mesh.peakLabel = measurer.measure(
                        AnnotatedString("0 dB"),
                        TextStyle(fontFamily = labelFont, fontSize = 10.sp, color = Color(0xFF9A9AA0)),
                    )
                    mesh.barW = min(150.dp.toPx(), size.width * 0.5f)
                    mesh.barH = 7.dp.toPx()
                    mesh.barX = cx - mesh.barW / 2f
                    mesh.barY = size.height - 30.dp.toPx()
                    mesh.barBrush = Brush.horizontalGradient(
                        0f to rampColor(0f),
                        0.25f to rampColor(0.25f),
                        0.5f to rampColor(0.5f),
                        0.75f to rampColor(0.75f),
                        1f to rampColor(1f),
                        startX = mesh.barX,
                        endX = mesh.barX + mesh.barW,
                    )
                }

                // Plane patch + axis arrows, projected for this frame.
                for (m in 0..3) {
                    projectPoint(
                        mesh.plane[m * 3], mesh.plane[m * 3 + 1], mesh.plane[m * 3 + 2],
                        ca, sa, ce, se, scale, cx, cy, planeScratch, m * 2,
                    )
                }
                projectPoint(
                    mesh.xAxis[0], mesh.xAxis[1], mesh.xAxis[2],
                    ca, sa, ce, se, scale, cx, cy, arrowScratch, 0,
                )
                projectPoint(
                    mesh.xAxis[3], mesh.xAxis[4], mesh.xAxis[5],
                    ca, sa, ce, se, scale, cx, cy, arrowScratch, 2,
                )
                projectPoint(
                    mesh.yAxis[0], mesh.yAxis[1], mesh.yAxis[2],
                    ca, sa, ce, se, scale, cx, cy, arrowScratch, 4,
                )
                projectPoint(
                    mesh.yAxis[3], mesh.yAxis[4], mesh.yAxis[5],
                    ca, sa, ce, se, scale, cx, cy, arrowScratch, 6,
                )
                projectPoint(
                    mesh.zAxis[0], mesh.zAxis[1], mesh.zAxis[2],
                    ca, sa, ce, se, scale, cx, cy, arrowScratch, 8,
                )
                projectPoint(
                    mesh.zAxis[3], mesh.zAxis[4], mesh.zAxis[5],
                    ca, sa, ce, se, scale, cx, cy, arrowScratch, 10,
                )
                planePath.rewind()
                planePath.moveTo(planeScratch[0], planeScratch[1])
                for (m in 1..3) {
                    planePath.lineTo(planeScratch[m * 2], planeScratch[m * 2 + 1])
                }
                planePath.close()

                onDrawBehind {
                    for (key in 0 until COLOR_KEYS) {
                        if (mesh.pathUsed[key]) {
                            drawPath(
                                mesh.paths[key],
                                Color(
                                    mesh.keyColors[key * 3],
                                    mesh.keyColors[key * 3 + 1],
                                    mesh.keyColors[key * 3 + 2],
                                ),
                            )
                        }
                    }
                    drawPath(planePath, Color(0x33667487))
                    drawPath(planePath, planeColor, style = Stroke(1.dp.toPx()))
                    drawLine(
                        Color(0xFFD03030),
                        Offset(arrowScratch[0], arrowScratch[1]),
                        Offset(arrowScratch[2], arrowScratch[3]),
                        2f, cap = StrokeCap.Round,
                    )
                    drawLine(
                        Color(0xFF2E8B57),
                        Offset(arrowScratch[4], arrowScratch[5]),
                        Offset(arrowScratch[6], arrowScratch[7]),
                        2f, cap = StrokeCap.Round,
                    )
                    drawLine(
                        Color(0xFF2B6CB8),
                        Offset(arrowScratch[8], arrowScratch[9]),
                        Offset(arrowScratch[10], arrowScratch[11]),
                        2f, cap = StrokeCap.Round,
                    )
                    mesh.xLabel?.let {
                        drawText(
                            it,
                            topLeft = Offset(arrowScratch[2] + 4.dp.toPx(), arrowScratch[3] - 8.dp.toPx()),
                        )
                    }
                    mesh.yLabel?.let {
                        drawText(
                            it,
                            topLeft = Offset(arrowScratch[6] + 4.dp.toPx(), arrowScratch[7] - 8.dp.toPx()),
                        )
                    }
                    mesh.zLabel?.let {
                        drawText(
                            it,
                            topLeft = Offset(arrowScratch[10] + 4.dp.toPx(), arrowScratch[11] - 8.dp.toPx()),
                        )
                    }
                    mesh.barBrush?.let { brush ->
                        drawRect(brush, topLeft = Offset(mesh.barX, mesh.barY), size = Size(mesh.barW, mesh.barH))
                    }
                    mesh.floorLabel?.let {
                        drawText(it, topLeft = Offset(mesh.barX, mesh.barY + mesh.barH + 2.dp.toPx()))
                    }
                    mesh.peakLabel?.let {
                        drawText(
                            it,
                            topLeft = Offset(mesh.barX + mesh.barW - it.size.width, mesh.barY + mesh.barH + 2.dp.toPx()),
                        )
                    }
                }
            },
    )
}

/// Card wrapper for the 3-D pattern: GPU (OpenGL ES) renderer with an
/// automatic fallback to the software canvas renderer.
@Composable
fun Pattern3DCard(
    params: love.xiaomu.radesign.core.AntennaParams,
    grid: AntennaGridResult,
    coarseGrid: AntennaGridResult?,
    cols: Int,
    rows: Int,
    dxLambda: Double,
    dyLambda: Double,
    modifier: Modifier = Modifier,
) {
    var useCanvas by remember { mutableStateOf(false) }
    if (useCanvas) {
        Column(modifier.fillMaxWidth()) {
            Pattern3D(
                grid = grid,
                coarseGrid = coarseGrid,
                cols = cols,
                rows = rows,
                dxLambda = dxLambda,
                dyLambda = dyLambda,
            )
        }
    } else {
        Pattern3DGL(
            params = params,
            initialGrid = grid,
            cols = cols,
            rows = rows,
            dxLambda = dxLambda,
            dyLambda = dyLambda,
            modifier = modifier,
            onGlUnavailable = { useCanvas = true },
        )
    }
}
