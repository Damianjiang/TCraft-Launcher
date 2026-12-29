package top.tcraft.launcher.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.NetworkSettings
import top.tcraft.launcher.Skins
import top.tcraft.launcher.ui.theme.FluentOut3
import java.net.URL
import java.util.Collections
import java.util.LinkedHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val SKIN_CACHE_MAX = 12
private val skinCache = Collections.synchronizedMap(LinkedHashMap<String, Bitmap>())
private val capeCache = Collections.synchronizedMap(LinkedHashMap<String, Bitmap>())

private fun prepareSkin(bitmap: Bitmap): Bitmap = when {
    bitmap.width > 512 -> Bitmap.createScaledBitmap(bitmap, 512, 512 * bitmap.height / bitmap.width, false)
    bitmap.width < 512 && 512 % bitmap.width == 0 -> {
        val factor = 512 / bitmap.width
        Bitmap.createScaledBitmap(bitmap, 512, bitmap.height * factor, false)
    }
    else -> bitmap
}

private fun putLimited(map: MutableMap<String, Bitmap>, key: String, value: Bitmap) {
    synchronized(map) {
        map[key] = value
        if (map.size > SKIN_CACHE_MAX) {
            val oldest = map.keys.firstOrNull()
            if (oldest != null) map.remove(oldest)
        }
    }
}

fun clearSkin3DCache() {
    skinCache.clear()
    capeCache.clear()
}

private fun loadCape(uuid: String): Bitmap? {
    if (uuid.isBlank()) return null
    if (capeCache.containsKey(uuid)) return capeCache[uuid]
    val bitmap = runCatching {
        val connection = NetworkSettings.connection(URL("https://crafatar.com/capes/$uuid")).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val decoded = connection.inputStream.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching null
            if (decoded.width < 64 || decoded.height < 32) null
            else prepareSkin(decoded)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
    if (bitmap != null) putLimited(capeCache, uuid, bitmap)
    return bitmap
}

private fun loadSkin(uuid: String): Bitmap? {
    if (uuid.isBlank()) return null
    if (skinCache.containsKey(uuid)) return skinCache[uuid]
    val bitmap = runCatching {
        val connection = NetworkSettings.connection(URL("https://crafatar.com/skins/$uuid")).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val decoded = connection.inputStream.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching null
            if (decoded.width < 64 || decoded.height < 32 || decoded.width % 32 != 0) null
            else prepareSkin(decoded)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
    if (bitmap != null) putLimited(skinCache, uuid, bitmap)
    return bitmap
}

private fun loadLocalSkin(path: String): Bitmap? {
    if (skinCache.containsKey(path)) return skinCache[path]
    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    val decoded = runCatching { BitmapFactory.decodeFile(path, options) }.getOrNull() ?: return null
    val bitmap = if (decoded.width < 64 || decoded.height < 32 || decoded.width % 32 != 0) null
    else prepareSkin(decoded)
    if (bitmap != null) putLimited(skinCache, path, bitmap)
    return bitmap
}

private class SkinFace(
    val points: FloatArray,
    val u: Int,
    val v: Int,
    val w: Int,
    val h: Int,
    val nx: Float,
    val ny: Float,
    val nz: Float,
    val overlay: Boolean,
    val crop: Bitmap
)

private class ProjectedFace(
    val face: SkinFace,
    val sx: FloatArray,
    val sy: FloatArray,
    val depth: Float
)

@Composable
fun Skin3DView(
    uuid: String,
    modifier: Modifier = Modifier,
    skinFile: String? = null,
    animated: Boolean = true,
    zoomTarget: Float = 1f
) {
    val context = LocalContext.current
    val local = !skinFile.isNullOrBlank()
    val key = if (local) skinFile.orEmpty() else uuid.replace("-", "")
    val fallbackPath = remember(uuid) {
        runCatching { Skins.materialize(context, Skins.defaultGender(uuid)) }.getOrDefault("")
    }
    val skin by produceState<Bitmap?>(initialValue = skinCache[key], key1 = key) {
        value = skinCache[key]
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            if (local) {
                loadLocalSkin(skinFile.orEmpty()) ?: loadLocalSkin(fallbackPath)
            } else {
                loadSkin(key) ?: loadLocalSkin(fallbackPath)
            }
        }
    }
    val cape by produceState<Bitmap?>(initialValue = capeCache[key], key1 = key) {
        value = if (local) null else withContext(Dispatchers.IO) { loadCape(key) }
    }
    var yaw by remember(key) { mutableFloatStateOf(22f) }
    var pitch by remember(key) { mutableFloatStateOf(6f) }
    val zoom = remember { Animatable(1f) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(zoomTarget) {
        zoom.animateTo(zoomTarget, tween(260, easing = FluentOut3))
    }

    LaunchedEffect(skin, key, animated) {
        if (skin == null || !animated) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { }
            yaw = (yaw + 0.35f) % 360f
            tick++
        }
    }

    Box(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.16f))
    ) {
        val bitmap = skin
        if (bitmap == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                TclText("皮肤加载中…", 10f, Color(0xFF8A867C))
            }
        } else {
            val faces = remember(bitmap, cape) {
                buildFaces(bitmap) + buildCapeFace(cape)
            }
            val mesh = 6
            val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { setFilterBitmap(false) } }
            val shadowPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
            val strokePaint = remember {
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                    color = android.graphics.Color.argb(46, 0, 0, 0)
                }
            }
            val path = remember { Path() }
            val verts = remember { FloatArray((mesh + 1) * (mesh + 1) * 2) }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(key) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            yaw = (yaw + drag.x * 0.55f) % 360f
                            pitch = (pitch + drag.y * 0.35f).coerceIn(-42f, 42f)
                            tick++
                        }
                    }
            ) {
                tick
                val w = size.width
                val h = size.height
                val originX = w / 2f
                val originY = h / 2f + h * 0.02f
                val base = min(w, h)
                val focal = (base / 2f) / tan(22.5f * PI.toFloat() / 180f)
                val dist = 48f / max(0.55f, zoom.value)
                val rad = PI.toFloat() / 180f
                val cp = cos(pitch * rad)
                val sp = sin(pitch * rad)
                val cy = cos(yaw * rad)
                val sy = sin(yaw * rad)
                val projected = ArrayList<ProjectedFace>(faces.size)
                faces.forEach { face ->
                    val p = face.points
                    val sx = FloatArray(4)
                    val syArr = FloatArray(4)
                    var sumZ = 0f
                    var near = true
                    var mx = 0f
                    var my = 0f
                    var mz = 0f
                    for (i in 0 until 4) {
                        var x = p[i * 3]
                        var y = p[i * 3 + 1] - 2f
                        var z = p[i * 3 + 2]
                        val y1 = y * cp - z * sp
                        val z1 = y * sp + z * cp
                        val x2 = x * cy + z1 * sy
                        val z2 = -x * sy + z1 * cy
                        val d = dist - z2
                        if (d < 1f) near = false
                        sx[i] = originX + x2 * focal / d
                        syArr[i] = originY + y1 * focal / d
                        sumZ += z2
                        mx += x2 / 4f
                        my += y1 / 4f
                        mz += z2 / 4f
                    }
                    if (!near) return@forEach
                    var nx = face.nx * cy + (face.ny * sp + face.nz * cp) * sy
                    var ny = face.ny * cp - face.nz * sp
                    var nz = -face.nx * sy + (face.ny * sp + face.nz * cp) * cy
                    val facing = -nx * mx - ny * my + nz * (dist - mz)
                    if (facing <= 0) return@forEach
                    val len = sqrt(nx * nx + ny * ny + nz * nz)
                    if (len > 1e-6f) {
                        nx /= len
                        ny /= len
                        nz /= len
                    }
                    projected += ProjectedFace(face, sx, syArr, dist - sumZ / 4f)
                }
                projected.sortByDescending { it.depth }
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    projected.forEach { pf ->
                        val f = pf.face
                        val crop = f.crop
                        for (iy in 0..mesh) {
                            val t = iy.toFloat() / mesh
                            for (ix in 0..mesh) {
                                val s = ix.toFloat() / mesh
                                val x = lerp(lerp(f.points[0], f.points[3], s), lerp(f.points[9], f.points[6], s), t)
                                val y = lerp(lerp(f.points[1], f.points[4], s), lerp(f.points[10], f.points[7], s), t)
                                val z = lerp(lerp(f.points[2], f.points[5], s), lerp(f.points[11], f.points[8], s), t)
                                val y1 = (y - 2f) * cp - z * sp
                                val z1 = (y - 2f) * sp + z * cp
                                val x2 = x * cy + z1 * sy
                                val z2 = -x * sy + z1 * cy
                                val d = (dist - z2).coerceAtLeast(1f)
                                val idx = (iy * (mesh + 1) + ix) * 2
                                verts[idx] = originX + x2 * focal / d
                                verts[idx + 1] = originY + y1 * focal / d
                            }
                        }
                        native.drawBitmapMesh(crop, mesh, mesh, verts, 0, null, 0, paint)
                        path.reset()
                        path.moveTo(pf.sx[0], pf.sy[0])
                        path.lineTo(pf.sx[1], pf.sy[1])
                        path.lineTo(pf.sx[2], pf.sy[2])
                        path.lineTo(pf.sx[3], pf.sy[3])
                        path.close()
                        native.drawPath(path, strokePaint)
                        if (!f.overlay) {
                            val lx = -0.35f
                            val ly = -0.55f
                            val lz = 0.78f
                            val ln = sqrt(lx * lx + ly * ly + lz * lz)
                            val lambert = max(0f, (f.nx * lx + f.ny * ly + f.nz * lz) / ln)
                            val shade = (1f - (0.52f + 0.48f * lambert)) * 0.55f
                            if (shade > 0.02f) {
                                shadowPaint.color = android.graphics.Color.argb((shade * 255).toInt(), 0, 0, 0)
                                native.drawPath(path, shadowPaint)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun buildFaces(bitmap: Bitmap): List<SkinFace> {
    val legacy = bitmap.height < bitmap.width
    val slim = if (!legacy && bitmap.width >= 64 && bitmap.height >= 64) {
        val scale = bitmap.width / 64f
        val x = (54 * scale).toInt().coerceIn(0, bitmap.width - 1)
        val y = (20 * scale).toInt().coerceIn(0, bitmap.height - 1)
        (bitmap.getPixel(x, y) ushr 24) == 0
    } else false
    val arm = if (slim) 3 else 4
    val armX = (8 + arm) / 2f
    val faces = ArrayList<SkinFace>(48)
    fun box(w: Int, h: Int, d: Int, sx: Int, sy: Int, cx: Float, cy: Float, cz: Float, overlay: Boolean) {
        val hw = w / 2f
        val hh = h / 2f
        val hd = d / 2f
        val x0 = cx - hw
        val x1 = cx + hw
        val y0 = cy - hh
        val y1 = cy + hh
        val z0 = cz - hd
        val z1 = cz + hd
        fun face(points: FloatArray, u: Int, v: Int, fw: Int, fh: Int) {
            val ax = points[3] - points[0]
            val ay = points[4] - points[1]
            val az = points[5] - points[2]
            val bx = points[9] - points[0]
            val by = points[10] - points[1]
            val bz = points[11] - points[2]
            var nx = ay * bz - az * by
            var ny = az * bx - ax * bz
            var nz = ax * by - ay * bx
            val fx = (points[0] + points[3] + points[6] + points[9]) / 4f - cx
            val fy = (points[1] + points[4] + points[7] + points[10]) / 4f - cy
            val fz = (points[2] + points[5] + points[8] + points[11]) / 4f - cz
            if (nx * fx + ny * fy + nz * fz < 0) {
                nx = -nx
                ny = -ny
                nz = -nz
            }
            val scale = bitmap.width / 64f
            val left = (u * scale).toInt().coerceIn(0, bitmap.width - 1)
            val top = (v * scale).toInt().coerceIn(0, bitmap.height - 1)
            val right = ((u + fw) * scale).toInt().coerceIn(left + 1, bitmap.width)
            val bottom = ((v + fh) * scale).toInt().coerceIn(top + 1, bitmap.height)
            val crop = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
            faces += SkinFace(points, u, v, fw, fh, nx, ny, nz, overlay, crop)
        }
        face(floatArrayOf(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1), sx + d, sy + d, w, h)
        face(floatArrayOf(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0), sx + 2 * d + w, sy + d, w, h)
        face(floatArrayOf(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0), sx, sy + d, d, h)
        face(floatArrayOf(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1), sx + d + w, sy + d, d, h)
        face(floatArrayOf(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1), sx + d, sy, w, d)
        face(floatArrayOf(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1), sx + d + w, sy, w, d)
    }
    box(8, 8, 8, 0, 0, 0f, -10f, 0f, false)
    box(8, 12, 4, 16, 16, 0f, 0f, 0f, false)
    box(arm, 12, 4, 40, 16, -armX, 0f, 0f, false)
    box(arm, 12, 4, if (legacy) 40 else 32, if (legacy) 16 else 48, armX, 0f, 0f, false)
    box(4, 12, 4, 0, 16, -2f, 12f, 0f, false)
    box(4, 12, 4, if (legacy) 0 else 16, if (legacy) 16 else 48, 2f, 12f, 0f, false)
    if (!legacy) {
        box(8, 8, 8, 32, 0, 0f, -10f, 0f, true)
        box(8, 12, 4, 16, 32, 0f, 0f, 0f, true)
        box(arm, 12, 4, 40, 32, -armX, 0f, 0f, true)
        box(arm, 12, 4, 48, 48, armX, 0f, 0f, true)
        box(4, 12, 4, 0, 32, -2f, 12f, 0f, true)
        box(4, 12, 4, 0, 48, 2f, 12f, 0f, true)
    }
    return faces
}

private fun buildCapeFace(bitmap: Bitmap?): List<SkinFace> {
    if (bitmap == null) return emptyList()
    val scale = bitmap.width / 64f
    val left = (1 * scale).toInt().coerceIn(0, bitmap.width - 1)
    val top = (1 * scale).toInt().coerceIn(0, bitmap.height - 1)
    val right = (11 * scale).toInt().coerceIn(left + 1, bitmap.width)
    val bottom = (17 * scale).toInt().coerceIn(top + 1, bitmap.height)
    val crop = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
    val x0 = -5f
    val x1 = 5f
    val y0 = -6f
    val y1 = 10f
    val z = 2.35f
    return listOf(
        SkinFace(
            points = floatArrayOf(x0, y0, z, x1, y0, z, x1, y1, z, x0, y1, z),
            u = 1,
            v = 1,
            w = 10,
            h = 16,
            nx = 0f,
            ny = 0f,
            nz = 1f,
            overlay = false,
            crop = crop
        )
    )
}
